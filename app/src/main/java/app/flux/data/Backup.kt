package app.flux.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.flux.MainActivity
import app.flux.data.db.FluxDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.system.exitProcess

/**
 * Backups are a small .zip (the history database + settings) written to a file the user
 * picks — usually in Google Drive via the system file picker, so it survives a reset or
 * a new phone. Auto-backup rewrites the same file once a day.
 */
class Backup(private val context: Context, private val db: FluxDatabase, private val settings: SettingsStore) {

    suspend fun write(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val dbFile = context.getDatabasePath(FluxDatabase.NAME)
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Can't open the backup file")
            var size = 0L
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                dbFile.inputStream().use { size = it.copyTo(zip) }
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(SETTINGS_ENTRY))
                zip.write(settingsJson().toString().toByteArray())
                zip.closeEntry()
            }
            settings.update { it.copy(lastBackupAt = System.currentTimeMillis()) }
            size
        }
    }

    /** Replaces the history with the backup's, then restarts Flux. */
    suspend fun restore(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(context.cacheDir, "restore.db")
            var settingsText: String? = null
            val input = context.contentResolver.openInputStream(uri) ?: error("Can't open the file")
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when (entry.name) {
                        DB_ENTRY -> tmp.outputStream().use { zip.copyTo(it) }
                        SETTINGS_ENTRY -> settingsText = zip.readBytes().decodeToString()
                    }
                }
            }
            val header = tmp.takeIf { it.exists() }?.inputStream()?.use { s -> ByteArray(16).also { s.read(it) } }
            if (header == null || !String(header).startsWith("SQLite format 3")) {
                tmp.delete()
                error("That isn't a Flux backup")
            }
            db.close()
            val target = context.getDatabasePath(FluxDatabase.NAME)
            File(target.path + "-wal").delete()
            File(target.path + "-shm").delete()
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
            settingsText?.let { applySettingsJson(JSONObject(it)) }
            Unit
        }
    }

    fun restart() {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        exitProcess(0)
    }

    private fun settingsJson(): JSONObject {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val json = JSONObject()
        for ((k, v) in prefs.all) {
            if (k in SKIP_KEYS) continue
            when (v) {
                is Boolean -> json.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> json.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> json.put(k, JSONObject().put("t", "l").put("v", v))
                is String -> json.put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> json.put(k, JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() })))
            }
        }
        return json
    }

    private fun applySettingsJson(json: JSONObject) {
        val edit = context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
        for (k in json.keys()) {
            if (k in SKIP_KEYS) continue
            val o = json.optJSONObject(k) ?: continue
            when (o.optString("t")) {
                "b" -> edit.putBoolean(k, o.optBoolean("v"))
                "i" -> edit.putInt(k, o.optInt("v"))
                "l" -> edit.putLong(k, o.optLong("v"))
                "s" -> edit.putString(k, o.optString("v"))
                "set" -> {
                    val arr = o.optJSONArray("v") ?: JSONArray()
                    edit.putStringSet(k, (0 until arr.length()).map { arr.optString(it) }.toSet())
                }
            }
        }
        edit.putBoolean("onboarded", true)
        edit.commit()
    }

    companion object {
        const val MIME = "application/zip"
        const val SUGGESTED_NAME = "Flux backup.zip"
        private const val DB_ENTRY = "flux.db"
        private const val SETTINGS_ENTRY = "settings.json"
        // Device-specific: the backup file link and its timestamp.
        private val SKIP_KEYS = setOf("backupUri", "lastBackupAt", "autoBackup", "lastSeenVersion")
    }
}
