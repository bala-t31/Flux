package app.flux.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import app.flux.data.db.WifiDao
import app.flux.data.db.WifiUsage
import app.flux.util.Time

/**
 * Splits Wi-Fi usage by network name (Home, Office, a friend's hotspot…).
 * Android only reveals Wi-Fi names to apps with location permission.
 */
class WifiTracker(private val context: Context, private val dao: WifiDao) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun currentSsid(): String? {
        if (!hasPermission()) return null
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        val raw = runCatching { wm.connectionInfo?.ssid }.getOrNull() ?: return null
        val name = raw.trim().removePrefix("\"").removeSuffix("\"")
        return if (name.isBlank() || name == "<unknown ssid>" || name == "0x") null else name
    }

    suspend fun record(bytes: Long) {
        if (bytes <= 0) return
        val ssid = currentSsid() ?: return
        val day = Time.startOfDay(Time.now())
        val old = dao.get(day, ssid)
        dao.put(WifiUsage(day, ssid, (old?.bytes ?: 0L) + bytes))
    }
}
