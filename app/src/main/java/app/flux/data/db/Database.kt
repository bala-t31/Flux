package app.flux.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Network: 0 = mobile, 1 = Wi-Fi. */
object Net {
    const val MOBILE = 0
    const val WIFI = 1
}

/**
 * One app's traffic on one network in one time slot. Recent slots are 1 hour long;
 * slots older than 90 days are rolled up into 24-hour slots starting at local midnight.
 */
@Entity(tableName = "usage", primaryKeys = ["start", "uid", "net"])
data class UsageRow(
    val start: Long,
    val uid: Int,
    val net: Int,
    val spanHours: Int,
    val rx: Long,
    val tx: Long,
    /** Bytes moved while the app was in the foreground. The rest is background. */
    val fg: Long,
)

/** Remembered names so uninstalled apps still show properly in old history. */
@Entity(tableName = "apps")
data class AppLabel(
    @PrimaryKey val uid: Int,
    val packageName: String,
    val label: String,
)

/** Wi-Fi bytes per network name per day. */
@Entity(tableName = "wifi_networks", primaryKeys = ["day", "ssid"])
data class WifiUsage(
    val day: Long,
    val ssid: String,
    val bytes: Long,
)

@Entity(tableName = "speed_tests")
data class SpeedTestResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val network: String,
    val downMbps: Double,
    val upMbps: Double,
    val pingMs: Int,
    val jitterMs: Int,
    val bytesUsed: Long,
)

// ---- The paired Mac's data (from NetPeek). Kept apart from the phone's own usage. ----

/** A Mac app or program: bundle ID, or "mac:<program name>". */
@Entity(tableName = "mac_apps")
data class MacApp(
    @PrimaryKey val id: String,
    val name: String,
)

/** One Mac app's traffic in one time range. `net` is "mobile", "wifi", "wired" or "any". */
@Entity(tableName = "mac_usage", primaryKeys = ["start", "appId", "net"])
data class MacUsageRow(
    val start: Long,
    val endAt: Long,
    val appId: String,
    val net: String,
    val rx: Long,
    val tx: Long,
    val fg: Long?,
)

/** The Mac's whole-device totals per range and network (not the sum of app rows). */
@Entity(tableName = "mac_totals", primaryKeys = ["start", "net"])
data class MacTotalRow(
    val start: Long,
    val endAt: Long,
    val net: String,
    val rx: Long,
    val tx: Long,
)

data class MacNetTotal(val net: String, val rx: Long, val tx: Long) {
    val total: Long get() = rx + tx
}

data class MacSlot(val start: Long, val endAt: Long, val bytes: Long)

data class MacAppTotal(val appId: String, val name: String?, val rx: Long, val tx: Long) {
    val total: Long get() = rx + tx
}

// ---- Query results ----

data class NetTotal(val net: Int, val rx: Long, val tx: Long, val fg: Long) {
    val total: Long get() = rx + tx
}

data class SlotTotal(val start: Long, val spanHours: Int, val net: Int, val bytes: Long)

data class AppTotal(val uid: Int, val rx: Long, val tx: Long, val fg: Long, val mobile: Long, val wifi: Long) {
    val total: Long get() = rx + tx
    val background: Long get() = (total - fg).coerceAtLeast(0)
}

data class SsidTotal(val ssid: String, val bytes: Long, val days: Int)

@Dao
interface UsageDao {
    @Upsert
    suspend fun upsert(rows: List<UsageRow>)

    @Query(
        "SELECT net, SUM(rx) AS rx, SUM(tx) AS tx, SUM(fg) AS fg FROM usage " +
            "WHERE start >= :from AND start < :to AND uid NOT IN (:excluded) GROUP BY net"
    )
    fun observeTotals(from: Long, to: Long, excluded: List<Int>): Flow<List<NetTotal>>

    @Query(
        "SELECT net, SUM(rx) AS rx, SUM(tx) AS tx, SUM(fg) AS fg FROM usage " +
            "WHERE start >= :from AND start < :to AND uid NOT IN (:excluded) GROUP BY net"
    )
    suspend fun totals(from: Long, to: Long, excluded: List<Int>): List<NetTotal>

    @Query(
        "SELECT start, spanHours, net, SUM(rx + tx) AS bytes FROM usage " +
            "WHERE start >= :from AND start < :to AND uid NOT IN (:excluded) GROUP BY start, spanHours, net ORDER BY start"
    )
    fun observeSlots(from: Long, to: Long, excluded: List<Int>): Flow<List<SlotTotal>>

    @Query(
        "SELECT start, spanHours, net, SUM(rx + tx) AS bytes FROM usage " +
            "WHERE start >= :from AND start < :to AND uid NOT IN (:excluded) GROUP BY start, spanHours, net ORDER BY start"
    )
    suspend fun slots(from: Long, to: Long, excluded: List<Int>): List<SlotTotal>

    @Query(
        "SELECT uid, SUM(rx) AS rx, SUM(tx) AS tx, SUM(fg) AS fg, " +
            "SUM(CASE WHEN net = 0 THEN rx + tx ELSE 0 END) AS mobile, " +
            "SUM(CASE WHEN net = 1 THEN rx + tx ELSE 0 END) AS wifi " +
            "FROM usage WHERE start >= :from AND start < :to AND (:net < 0 OR net = :net) " +
            "GROUP BY uid HAVING SUM(rx + tx) > 0 ORDER BY SUM(rx + tx) DESC"
    )
    fun observeApps(from: Long, to: Long, net: Int): Flow<List<AppTotal>>

    @Query(
        "SELECT uid, SUM(rx) AS rx, SUM(tx) AS tx, SUM(fg) AS fg, " +
            "SUM(CASE WHEN net = 0 THEN rx + tx ELSE 0 END) AS mobile, " +
            "SUM(CASE WHEN net = 1 THEN rx + tx ELSE 0 END) AS wifi " +
            "FROM usage WHERE start >= :from AND start < :to AND (:net < 0 OR net = :net) " +
            "GROUP BY uid HAVING SUM(rx + tx) > 0 ORDER BY SUM(rx + tx) DESC"
    )
    suspend fun apps(from: Long, to: Long, net: Int): List<AppTotal>

    @Query(
        "SELECT start, spanHours, net, SUM(rx + tx) AS bytes FROM usage " +
            "WHERE uid = :uid AND start >= :from AND start < :to GROUP BY start, spanHours, net ORDER BY start"
    )
    fun observeAppSlots(uid: Int, from: Long, to: Long): Flow<List<SlotTotal>>

    @Query("SELECT MIN(start) FROM usage")
    fun observeEarliest(): Flow<Long?>

    @Query("SELECT MIN(start) FROM usage")
    suspend fun earliest(): Long?

    @Query("SELECT * FROM usage WHERE spanHours = 1 AND start < :before")
    suspend fun hourlyBefore(before: Long): List<UsageRow>

    @Query("DELETE FROM usage WHERE spanHours = 1 AND start < :before")
    suspend fun deleteHourlyBefore(before: Long)

    @Query("SELECT * FROM usage WHERE start >= :from AND start < :to ORDER BY start")
    suspend fun rows(from: Long, to: Long): List<UsageRow>

}

@Dao
interface AppLabelDao {
    @Upsert
    suspend fun upsert(labels: List<AppLabel>)

    @Query("SELECT * FROM apps")
    suspend fun all(): List<AppLabel>

    @Query("SELECT * FROM apps")
    fun observeAll(): Flow<List<AppLabel>>
}

@Dao
interface WifiDao {
    @Query("SELECT * FROM wifi_networks WHERE day = :day AND ssid = :ssid")
    suspend fun get(day: Long, ssid: String): WifiUsage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: WifiUsage)

    @Query(
        "SELECT ssid, SUM(bytes) AS bytes, COUNT(DISTINCT day) AS days FROM wifi_networks " +
            "WHERE day >= :from GROUP BY ssid ORDER BY SUM(bytes) DESC"
    )
    fun observeNetworks(from: Long): Flow<List<SsidTotal>>
}

@Dao
interface SpeedTestDao {
    @Insert
    suspend fun insert(result: SpeedTestResult)

    @Query("SELECT * FROM speed_tests ORDER BY time DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SpeedTestResult>>

    @Query("DELETE FROM speed_tests")
    suspend fun clear()
}

@Dao
interface MacDao {
    @Query("DELETE FROM mac_usage WHERE start >= :from AND start < :to")
    suspend fun deleteUsage(from: Long, to: Long)

    @Query("DELETE FROM mac_totals WHERE start >= :from AND start < :to")
    suspend fun deleteTotals(from: Long, to: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsage(rows: List<MacUsageRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTotals(rows: List<MacTotalRow>)

    @Upsert
    suspend fun upsertApps(apps: List<MacApp>)

    @Query("DELETE FROM mac_usage")
    suspend fun clearUsage()

    @Query("DELETE FROM mac_totals")
    suspend fun clearTotals()

    @Query("DELETE FROM mac_apps")
    suspend fun clearApps()

    @Query("SELECT net, SUM(rx) AS rx, SUM(tx) AS tx FROM mac_totals WHERE start >= :from AND start < :to GROUP BY net")
    fun observeTotals(from: Long, to: Long): Flow<List<MacNetTotal>>

    @Query("SELECT start, endAt, SUM(rx + tx) AS bytes FROM mac_totals WHERE start >= :from AND start < :to GROUP BY start, endAt ORDER BY start")
    fun observeSlots(from: Long, to: Long): Flow<List<MacSlot>>

    @Query(
        "SELECT u.appId AS appId, a.name AS name, SUM(u.rx) AS rx, SUM(u.tx) AS tx FROM mac_usage u " +
            "LEFT JOIN mac_apps a ON a.id = u.appId WHERE u.start >= :from AND u.start < :to " +
            "GROUP BY u.appId ORDER BY SUM(u.rx + u.tx) DESC LIMIT :limit"
    )
    fun observeApps(from: Long, to: Long, limit: Int): Flow<List<MacAppTotal>>

    @Query("SELECT MAX(endAt) FROM mac_totals")
    suspend fun newestTotalEnd(): Long?
}

/** Adds the paired Mac's tables (Flux 0.2.0). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `mac_apps` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `mac_usage` (`start` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `appId` TEXT NOT NULL, " +
                "`net` TEXT NOT NULL, `rx` INTEGER NOT NULL, `tx` INTEGER NOT NULL, `fg` INTEGER, PRIMARY KEY(`start`, `appId`, `net`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `mac_totals` (`start` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `net` TEXT NOT NULL, " +
                "`rx` INTEGER NOT NULL, `tx` INTEGER NOT NULL, PRIMARY KEY(`start`, `net`))"
        )
    }
}

@Database(
    entities = [
        UsageRow::class, AppLabel::class, WifiUsage::class, SpeedTestResult::class,
        MacApp::class, MacUsageRow::class, MacTotalRow::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class FluxDatabase : RoomDatabase() {
    abstract fun usage(): UsageDao
    abstract fun apps(): AppLabelDao
    abstract fun wifi(): WifiDao
    abstract fun speedTests(): SpeedTestDao
    abstract fun mac(): MacDao

    companion object {
        const val NAME = "flux.db"

        fun build(context: Context): FluxDatabase =
            Room.databaseBuilder(context, FluxDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
