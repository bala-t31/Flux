package app.flux.data

import android.content.Context
import androidx.room.withTransaction
import app.flux.data.db.FluxDatabase
import app.flux.data.db.Net
import app.flux.data.db.UsageRow
import app.flux.util.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Copies Android's usage counters into Flux's own database, hour by hour, so history
 * survives after Android trims its records (usually after a few weeks).
 *
 * - First run: backfills up to 90 days (daily slots for older days, hourly for the last 2 days).
 * - Then: re-syncs from the last synced hour to now. The current hour is refreshed every time.
 * - Hourly slots older than 90 days are rolled into daily slots to keep the database small.
 */
class Archiver(
    context: Context,
    private val stats: StatsAccess,
    private val db: FluxDatabase,
    private val catalog: AppCatalog,
) {
    private val prefs = context.getSharedPreferences("archiver", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _lastSync = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC_AT, 0L))
    val lastSync: StateFlow<Long> = _lastSync.asStateFlow()

    val backfilled: Boolean get() = prefs.getBoolean(KEY_BACKFILLED, false)

    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        if (!stats.hasUsageAccess()) return@withContext false
        if (!mutex.tryLock()) return@withContext false
        _syncing.value = true
        try {
            val now = Time.now()
            val nowHour = Time.floorHour(now)
            val seen = HashSet<Int>()

            if (!backfilled) {
                backfill(now, seen)
                prefs.edit().putBoolean(KEY_BACKFILLED, true)
                    .putLong(KEY_LAST_HOUR, Time.startOfDay(Time.today().minusDays(2)) + Time.HOUR).apply()
            }

            // Re-sync from one hour before the last synced hour (late data lands there), up to now.
            var hour = Time.floorHour(prefs.getLong(KEY_LAST_HOUR, nowHour) - Time.HOUR)
                .coerceAtLeast(Time.floorHour(nowHour - 7 * Time.DAY))
            val batch = ArrayList<UsageRow>()
            while (hour <= nowHour) {
                val end = minOf(hour + Time.HOUR, now)
                batch += window(hour, end, 1, seen)
                hour += Time.HOUR
                if (batch.size > 2000) { db.usage().upsert(batch); batch.clear() }
            }
            if (batch.isNotEmpty()) db.usage().upsert(batch)
            prefs.edit().putLong(KEY_LAST_HOUR, nowHour).putLong(KEY_LAST_SYNC_AT, now).apply()
            _lastSync.value = now

            catalog.ensure(seen)
            maybeRollUp(now)
            true
        } catch (t: Throwable) {
            false
        } finally {
            _syncing.value = false
            mutex.unlock()
        }
    }

    private suspend fun backfill(@Suppress("UNUSED_PARAMETER") now: Long, seen: MutableSet<Int>) {
        val today = Time.today()
        val batch = ArrayList<UsageRow>()
        // Older days as whole-day slots.
        for (back in BACKFILL_DAYS downTo 3) {
            val date = today.minusDays(back.toLong())
            val from = Time.startOfDay(date)
            val to = Time.startOfDay(date.plusDays(1))
            batch += window(from, to, 24, seen)
        }
        if (batch.isNotEmpty()) db.usage().upsert(batch)
    }

    /** Both networks for one slot, as rows. */
    private fun window(from: Long, to: Long, spanHours: Int, seen: MutableSet<Int>): List<UsageRow> {
        if (to <= from) return emptyList()
        val rows = ArrayList<UsageRow>()
        for (net in intArrayOf(Net.MOBILE, Net.WIFI)) {
            for ((uid, b) in stats.perUid(net, from, to)) {
                if (b.rx + b.tx <= 0) continue
                seen += uid
                rows += UsageRow(from, uid, net, spanHours, b.rx, b.tx, b.fg.coerceAtMost(b.rx + b.tx))
            }
        }
        return rows
    }

    /** Once a day: fold hourly slots older than 90 days into daily slots. */
    private suspend fun maybeRollUp(now: Long) {
        if (now - prefs.getLong(KEY_LAST_ROLLUP, 0L) < Time.DAY) return
        prefs.edit().putLong(KEY_LAST_ROLLUP, now).apply()
        val cutoff = Time.startOfDay(Time.today().minusDays(HOURLY_KEEP_DAYS.toLong()))
        val old = db.usage().hourlyBefore(cutoff)
        if (old.isEmpty()) return
        val merged = old
            .groupBy { Triple(Time.startOfDay(it.start), it.uid, it.net) }
            .map { (key, rows) ->
                UsageRow(
                    start = key.first, uid = key.second, net = key.third, spanHours = 24,
                    rx = rows.sumOf { it.rx }, tx = rows.sumOf { it.tx }, fg = rows.sumOf { it.fg },
                )
            }
        db.withTransaction {
            db.usage().deleteHourlyBefore(cutoff)
            // A daily slot for the same day may exist from the backfill; add to it.
            val existing = db.usage().rows(merged.minOf { it.start }, cutoff + 1)
                .filter { it.spanHours == 24 }
                .associateBy { Triple(it.start, it.uid, it.net) }
            db.usage().upsert(merged.map { m ->
                val e = existing[Triple(m.start, m.uid, m.net)]
                if (e == null) m else m.copy(rx = m.rx + e.rx, tx = m.tx + e.tx, fg = m.fg + e.fg)
            })
        }
    }

    companion object {
        private const val BACKFILL_DAYS = 90
        private const val HOURLY_KEEP_DAYS = 90
        private const val KEY_BACKFILLED = "backfilled"
        private const val KEY_LAST_HOUR = "lastHour"
        private const val KEY_LAST_SYNC_AT = "lastSyncAt"
        private const val KEY_LAST_ROLLUP = "lastRollup"
    }
}
