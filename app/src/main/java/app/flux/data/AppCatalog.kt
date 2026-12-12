package app.flux.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.app.usage.NetworkStats
import android.os.Process
import android.util.LruCache
import app.flux.data.db.AppLabel
import app.flux.data.db.AppLabelDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** What a uid is, for display. */
data class AppInfo(
    val uid: Int,
    val label: String,
    val packageName: String?,
    val kind: Kind,
) {
    enum class Kind { App, System, Removed, Tethering }
}

/**
 * Turns uids into names and icons. Names are also saved to the database, so apps you
 * uninstall keep their names in old history.
 */
class AppCatalog(private val context: Context, private val dao: AppLabelDao) {

    private val pm = context.packageManager
    private val _known = MutableStateFlow<Map<Int, AppInfo>>(emptyMap())
    val known: StateFlow<Map<Int, AppInfo>> = _known.asStateFlow()

    private val icons = object : LruCache<String, Bitmap>(120) {}

    suspend fun load() = withContext(Dispatchers.IO) {
        val saved = runCatching { dao.all() }.getOrDefault(emptyList())
        val map = HashMap<Int, AppInfo>()
        saved.forEach { map[it.uid] = AppInfo(it.uid, it.label, it.packageName, AppInfo.Kind.App) }
        _known.value = map
    }

    /** Make sure every uid has a name; new ones are resolved and persisted. */
    suspend fun ensure(uids: Collection<Int>) = withContext(Dispatchers.IO) {
        val current = _known.value
        val missing = uids.filter { it !in current || current[it]?.kind == AppInfo.Kind.App && current[it]?.packageName == null }
        if (missing.isEmpty()) return@withContext
        val map = HashMap(current)
        val toSave = ArrayList<AppLabel>()
        for (uid in missing) {
            val info = resolve(uid)
            map[uid] = info
            if (info.kind == AppInfo.Kind.App && info.packageName != null) {
                toSave += AppLabel(uid, info.packageName, info.label)
            }
        }
        _known.value = map
        if (toSave.isNotEmpty()) runCatching { dao.upsert(toSave) }
    }

    fun info(uid: Int): AppInfo = _known.value[uid] ?: resolve(uid)

    fun resolve(uid: Int): AppInfo {
        when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> return AppInfo(uid, "Removed apps", null, AppInfo.Kind.Removed)
            NetworkStats.Bucket.UID_TETHERING -> return AppInfo(uid, "Hotspot & tethering", null, AppInfo.Kind.Tethering)
            Process.SYSTEM_UID, 0 -> return AppInfo(uid, "Android system", "android", AppInfo.Kind.System)
        }
        val packages = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
        if (packages.isNullOrEmpty()) {
            // Not installed any more — use the remembered name if we have one.
            _known.value[uid]?.let { return it }
            return AppInfo(uid, if (uid < Process.FIRST_APPLICATION_UID) "System services" else "Uninstalled app", null, AppInfo.Kind.Removed)
        }
        if (packages.size > 1) {
            // Shared uid (e.g. several system packages). Prefer one with a launcher icon.
            val launchable = packages.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
            val pkg = launchable ?: packages.first()
            val label = if (launchable != null) labelOf(pkg) else "System services"
            return AppInfo(uid, label, pkg, if (launchable != null) AppInfo.Kind.App else AppInfo.Kind.System)
        }
        val pkg = packages.first()
        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        val system = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            pm.getLaunchIntentForPackage(pkg) == null
        return AppInfo(uid, labelOf(pkg), pkg, if (system) AppInfo.Kind.System else AppInfo.Kind.App)
    }

    private fun labelOf(pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** App icon as a bitmap, or null for system/removed entries. Cached. */
    fun icon(packageName: String?, sizePx: Int): Bitmap? {
        if (packageName == null) return null
        icons.get(packageName)?.let { return it }
        val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull() ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        icons.put(packageName, bmp)
        return bmp
    }

    /** Installed launchable apps, for the "exclude apps" picker. */
    fun installedApps(): List<AppInfo> {
        val apps = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
        return apps
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != context.packageName }
            .map { AppInfo(it.uid, pm.getApplicationLabel(it).toString(), it.packageName, AppInfo.Kind.App) }
            .distinctBy { it.uid }
            .sortedBy { it.label.lowercase() }
    }
}
