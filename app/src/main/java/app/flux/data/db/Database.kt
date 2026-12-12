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

@Database(
    entities = [UsageRow::class, AppLabel::class, WifiUsage::class, SpeedTestResult::class],
    version = 1,
    exportSchema = true,
)
abstract class FluxDatabase : RoomDatabase() {
    abstract fun usage(): UsageDao
    abstract fun apps(): AppLabelDao
    abstract fun wifi(): WifiDao
    abstract fun speedTests(): SpeedTestDao

    companion object {
        const val NAME = "flux.db"

        fun build(context: Context): FluxDatabase =
            Room.databaseBuilder(context, FluxDatabase::class.java, NAME)
                .build()
    }
}
