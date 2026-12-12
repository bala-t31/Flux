package app.flux.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import app.flux.BuildConfig
import app.flux.service.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(
    val version: String,
    val notes: String,
    val apkUrl: String,
)

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate) : UpdateState
    data class Ready(val update: AppUpdate, val file: File) : UpdateState
}

/**
 * Sideload updater used until Flux is on the Play Store.
 *
 * Checks GitHub Releases of [BuildConfig.UPDATE_REPO] (at most every 6 hours), notifies
 * once per new version, downloads the .apk with DownloadManager and hands it to the
 * system installer. Android only installs it if it's signed with the same key.
 */
class Updater(private val context: Context) {

    private val prefs = context.getSharedPreferences("updater", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val isConfigured: Boolean
        get() = BuildConfig.UPDATE_REPO.contains('/') && !BuildConfig.UPDATE_REPO.startsWith("YOUR_")

    init {
        restore()
    }

    suspend fun checkIfDue(force: Boolean = false) {
        if (!isConfigured) return
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0) < CHECK_INTERVAL_MS) return
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()

        val latest = withContext(Dispatchers.IO) { runCatching { fetchLatest() }.getOrNull() } ?: return
        if (compareVersions(latest.version, BuildConfig.VERSION_NAME) <= 0) {
            clear()
            return
        }
        val current = _state.value
        val sameVersionInFlight = when (current) {
            is UpdateState.Downloading -> current.update.version == latest.version
            is UpdateState.Ready -> current.update.version == latest.version
            else -> false
        }
        if (!sameVersionInFlight) {
            save(latest)
            _state.value = UpdateState.Available(latest)
        }
        if (prefs.getString(KEY_NOTIFIED, null) != latest.version) {
            prefs.edit().putString(KEY_NOTIFIED, latest.version).apply()
            Notifications.updateAvailable(context, latest)
        }
    }

    /** Hides the in-app pop-up for this version (the banner and notification remain). */
    fun dismissPopup(version: String) {
        prefs.edit().putString(KEY_POPUP_DISMISSED, version).apply()
    }

    fun popupDismissed(version: String): Boolean = prefs.getString(KEY_POPUP_DISMISSED, null) == version

    /** Starts the download; DownloadManager shows its own progress notification. */
    fun download() {
        val update = when (val s = _state.value) {
            is UpdateState.Available -> s.update
            is UpdateState.Ready -> { install(); return }
            else -> return
        }
        val file = apkFile(update.version)
        if (file.exists()) file.delete()

        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("Flux ${update.version}")
            .setDescription("Downloading update")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, file.name)
        val id = context.getSystemService(DownloadManager::class.java).enqueue(request)
        prefs.edit().putLong(KEY_DOWNLOAD_ID, id).apply()
        _state.value = UpdateState.Downloading(update)
    }

    /** Called by [DownloadCompleteReceiver]. */
    fun onDownloadComplete(id: Long) {
        if (id != prefs.getLong(KEY_DOWNLOAD_ID, -1)) return
        val update = loadSaved() ?: return
        val dm = context.getSystemService(DownloadManager::class.java)
        val ok = dm.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            cursor.moveToFirst() &&
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) ==
                DownloadManager.STATUS_SUCCESSFUL
        }
        val file = apkFile(update.version)
        if (ok && file.exists()) {
            prefs.edit().putBoolean(KEY_READY, true).apply()
            _state.value = UpdateState.Ready(update, file)
            Notifications.updateReady(context, update, installIntent(file))
        } else {
            _state.value = UpdateState.Available(update)
        }
    }

    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        context.startActivity(installIntent(ready.file))
    }

    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // ---- internals ----

    private fun fetchLatest(): AppUpdate? {
        val url = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Flux-Android")
        }
        try {
            if (conn.responseCode != 200) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
            val assets = json.optJSONArray("assets") ?: return null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    apk = a.optString("browser_download_url")
                    break
                }
            }
            return AppUpdate(
                version = json.optString("tag_name").removePrefix("v"),
                notes = json.optString("body"),
                apkUrl = apk ?: return null,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun apkFile(version: String): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "flux-$version.apk")

    private fun save(u: AppUpdate) {
        prefs.edit()
            .putString(KEY_VERSION, u.version)
            .putString(KEY_NOTES, u.notes)
            .putString(KEY_URL, u.apkUrl)
            .putBoolean(KEY_READY, false)
            .apply()
    }

    private fun loadSaved(): AppUpdate? {
        val v = prefs.getString(KEY_VERSION, null) ?: return null
        val url = prefs.getString(KEY_URL, null) ?: return null
        return AppUpdate(v, prefs.getString(KEY_NOTES, "") ?: "", url)
    }

    private fun restore() {
        val saved = loadSaved() ?: return
        if (compareVersions(saved.version, BuildConfig.VERSION_NAME) <= 0) {
            clear() // already installed
            return
        }
        val file = apkFile(saved.version)
        _state.value = if (prefs.getBoolean(KEY_READY, false) && file.exists()) {
            UpdateState.Ready(saved, file)
        } else {
            UpdateState.Available(saved)
        }
    }

    private fun clear() {
        loadSaved()?.let { apkFile(it.version).delete() }
        prefs.edit().remove(KEY_VERSION).remove(KEY_NOTES).remove(KEY_URL).remove(KEY_READY).apply()
        _state.value = UpdateState.None
    }

    companion object {
        private const val APK_MIME = "application/vnd.android.package-archive"
        private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L
        private const val KEY_LAST_CHECK = "lastCheck"
        private const val KEY_NOTIFIED = "notifiedVersion"
        private const val KEY_DOWNLOAD_ID = "downloadId"
        private const val KEY_VERSION = "version"
        private const val KEY_NOTES = "notes"
        private const val KEY_URL = "url"
        private const val KEY_READY = "ready"
        private const val KEY_POPUP_DISMISSED = "popupDismissed"

        /** "0.10.2" > "0.9.9". Non-numeric parts are ignored. */
        fun compareVersions(a: String, b: String): Int {
            val pa = a.split('.', '-').mapNotNull { it.toIntOrNull() }
            val pb = b.split('.', '-').mapNotNull { it.toIntOrNull() }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
                if (diff != 0) return diff
            }
            return 0
        }
    }
}
