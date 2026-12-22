package app.flux

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import app.flux.data.AppCatalog
import app.flux.data.Archiver
import app.flux.data.Backup
import app.flux.data.LiveMeter
import app.flux.data.SettingsStore
import app.flux.data.SpeedTest
import app.flux.data.StatsAccess
import app.flux.data.WifiTracker
import app.flux.data.db.FluxDatabase
import app.flux.service.Notifications
import app.flux.sync.SyncManager
import app.flux.sync.SyncMessages
import app.flux.sync.SyncStore
import app.flux.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FluxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        container = AppContainer(this)
        container.scope.launch { container.catalog.load() }
    }
}

/** Simple manual dependency container. */
class AppContainer(val appContext: Context) {
    private val context = appContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(context)
    val database: FluxDatabase = FluxDatabase.build(context)
    val stats = StatsAccess(context)
    val catalog = AppCatalog(context, database.apps())
    val archiver = Archiver(context, stats, database, catalog)
    val meter = LiveMeter(context.getSystemService(ConnectivityManager::class.java))
    val wifi = WifiTracker(context, database.wifi())
    val speedTest = SpeedTest(database.speedTests(), scope)
    val backup = Backup(context, database, settings)
    val updater = Updater(context)
    val syncStore = SyncStore(context)
    val sync = SyncManager(context, syncStore, SyncMessages(database, catalog) { settings.settings.value }) { meter.link() }

    /** Excluded uids for SQL "NOT IN" (never empty). */
    fun excludedList(): List<Int> = settings.settings.value.excludedUids.toList() + Int.MIN_VALUE

    /** Rewrites the chosen backup file once a day when auto-backup is on. */
    suspend fun autoBackupIfDue() {
        val s = settings.settings.value
        if (!s.autoBackup || s.backupUri.isEmpty()) return
        if (System.currentTimeMillis() - s.lastBackupAt < 20 * 3_600_000L) return
        backup.write(Uri.parse(s.backupUri))
    }
}

val Context.flux: AppContainer
    get() = (applicationContext as FluxApp).container
