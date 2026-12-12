package app.flux.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import app.flux.data.db.Net

/** Per-app bytes for one window, keyed by uid. */
data class UidBytes(var rx: Long = 0, var tx: Long = 0, var fg: Long = 0)

/**
 * Thin wrapper over Android's NetworkStatsManager — the same counters the system
 * Settings → Data usage screen reads. Needs the "Usage access" special permission.
 */
class StatsAccess(private val context: Context) {

    private val nsm = context.getSystemService(NetworkStatsManager::class.java)

    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun usageAccessIntent(): Intent {
        val withPackage = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
        return if (withPackage.resolveActivity(context.packageManager) != null) withPackage
        else Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }

    /** Android 9 and older need the subscriber id for mobile queries; 10+ accepts null. */
    @SuppressLint("MissingPermission", "HardwareIds")
    private fun subscriberId(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            @Suppress("DEPRECATION")
            context.getSystemService(TelephonyManager::class.java)?.subscriberId
        }.getOrNull()
    }

    /** Per-uid traffic on one network between [from] and [to]. Empty if access is missing. */
    fun perUid(net: Int, from: Long, to: Long): Map<Int, UidBytes> {
        val out = HashMap<Int, UidBytes>()
        val type = if (net == Net.MOBILE) ConnectivityManager.TYPE_MOBILE else ConnectivityManager.TYPE_WIFI
        val stats: NetworkStats = runCatching {
            nsm.querySummary(type, if (net == Net.MOBILE) subscriberId() else null, from, to)
        }.getOrNull() ?: return out
        val bucket = NetworkStats.Bucket()
        try {
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val b = out.getOrPut(bucket.uid) { UidBytes() }
                b.rx += bucket.rxBytes
                b.tx += bucket.txBytes
                if (bucket.state == NetworkStats.Bucket.STATE_FOREGROUND) b.fg += bucket.rxBytes + bucket.txBytes
            }
        } finally {
            stats.close()
        }
        return out
    }

    /** Whole-device total on one network — cheap, used for live counters. */
    fun deviceTotal(net: Int, from: Long, to: Long): Long {
        val type = if (net == Net.MOBILE) ConnectivityManager.TYPE_MOBILE else ConnectivityManager.TYPE_WIFI
        return runCatching {
            val b = nsm.querySummaryForDevice(type, if (net == Net.MOBILE) subscriberId() else null, from, to)
            b.rxBytes + b.txBytes
        }.getOrDefault(0L)
    }
}
