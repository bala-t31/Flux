package app.flux.sync

import android.os.Process
import androidx.room.withTransaction
import app.flux.data.AppCatalog
import app.flux.data.AppInfo
import app.flux.data.AppSettings
import app.flux.data.Plan
import app.flux.data.PlanType
import app.flux.data.db.FluxDatabase
import app.flux.data.db.MacApp
import app.flux.data.db.MacTotalRow
import app.flux.data.db.MacUsageRow
import app.flux.data.db.Net
import app.flux.data.db.UsageRow
import app.flux.util.Time
import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds Flux's messages and applies the Mac's, following "Messages" in SYNC-PLAN.md.
 * Rules kept here: bytes only, exact start/end times, totals separate from app rows,
 * replace-not-add on receive, apps never merged across devices, no Wi-Fi names sent.
 */
class SyncMessages(
    private val db: FluxDatabase,
    private val catalog: AppCatalog,
    private val settings: () -> AppSettings,
) {

    // ---------- Sending ----------

    /** Where to start sending, from the other side's `have` (2 h earlier, local hour; local midnight on daily data). */
    suspend fun sendStart(otherHave: Long, now: Long = Time.now()): Long {
        val oldest = Time.startOfDay(Time.today().minusDays(FIRST_SYNC_DAYS - 1L))
        if (otherHave <= 0) return oldest
        var s = Time.floorHour(otherHave - 2 * Time.HOUR)
        val dayStart = Time.startOfDay(s)
        val hasDailyRow = db.usage().rows(dayStart, dayStart + 1).any { it.spanHours == 24 }
        if (hasDailyRow || s < hourlyCutoff()) s = dayStart
        return s.coerceIn(oldest, Time.floorHour(now))
    }

    /** Local midnight 6 days ago: the last 7 days go as hourly rows, older days as daily rows. */
    private fun hourlyCutoff(): Long = Time.startOfDay(Time.today().minusDays(HOURLY_DAYS - 1L))

    /** All `usage` messages from [start] to the end of the current hour, oldest first. */
    suspend fun usageMessages(start: Long, now: Long = Time.now()): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        val cutoff = hourlyCutoff()
        var day = Time.toDate(start)

        // Older than 7 days: daily rows, up to 30 days per message.
        while (Time.startOfDay(day) < cutoff) {
            val batchStart = Time.startOfDay(day)
            val days = ArrayList<Pair<Long, Long>>()
            while (days.size < 30 && Time.startOfDay(day) < cutoff) {
                days += Time.startOfDay(day) to Time.startOfDay(day.plusDays(1))
                day = day.plusDays(1)
            }
            val b = Batch()
            for ((from, to) in days) {
                val rows = db.usage().rows(from, to)
                for (r in rows) b.add(from, to, r)
            }
            out += b.toJson(batchStart, days.last().second)
        }

        // Last 7 days: one message per local day, rows as stored (hourly, or daily where only daily exists).
        val endOfCurrentHour = Time.floorHour(now) + Time.HOUR
        while (Time.startOfDay(day) < endOfCurrentHour) {
            val from = maxOf(Time.startOfDay(day), start)
            val nextDay = Time.startOfDay(day.plusDays(1))
            val to = minOf(nextDay, endOfCurrentHour)
            val b = Batch()
            for (r in db.usage().rows(from, to)) {
                val end = if (r.spanHours == 24) Time.startOfDay(Time.toDate(r.start).plusDays(1)) else r.start + Time.HOUR * r.spanHours
                b.add(r.start, minOf(end, to), r)
            }
            out += b.toJson(from, to)
            day = day.plusDays(1)
        }
        return out
    }

    /** Collects rows for one message, adding together uids that share an app id. */
    private inner class Batch {
        private val apps = LinkedHashMap<String, Int>()
        private val names = ArrayList<String>()
        private val rows = LinkedHashMap<String, LongArray>() // key -> [start,end,appIdx,net,rx,tx,fg]
        private val totals = LinkedHashMap<String, LongArray>() // key -> [start,end,net,rx,tx]

        fun add(start: Long, end: Long, r: UsageRow) {
            val (id, name) = appId(r.uid)
            val idx = apps.getOrPut(id) { names += name; names.size - 1 }
            val rk = "$start|$end|$idx|${r.net}"
            val row = rows.getOrPut(rk) { longArrayOf(start, end, idx.toLong(), r.net.toLong(), 0, 0, 0) }
            row[4] += r.rx; row[5] += r.tx; row[6] += r.fg
            val tk = "$start|$end|${r.net}"
            val t = totals.getOrPut(tk) { longArrayOf(start, end, r.net.toLong(), 0, 0) }
            t[3] += r.rx; t[4] += r.tx
        }

        fun toJson(from: Long, to: Long): JSONObject {
            val appsJson = JSONArray()
            apps.keys.forEachIndexed { i, id -> appsJson.put(JSONObject().put("id", id).put("name", names[i])) }
            val totalsJson = JSONArray()
            totals.values.sortedWith(compareBy({ it[0] }, { it[2] })).forEach { t ->
                totalsJson.put(JSONArray().put(t[0]).put(t[1]).put(netName(t[2].toInt())).put(t[3]).put(t[4]))
            }
            val rowsJson = JSONArray()
            rows.values.sortedWith(compareBy({ it[0] }, { it[2] }, { it[3] })).forEach { r ->
                rowsJson.put(JSONArray().put(r[0]).put(r[1]).put(r[2].toInt()).put(netName(r[3].toInt())).put(r[4]).put(r[5]).put(r[6]))
            }
            return JSONObject()
                .put("t", "usage").put("from", from).put("to", to)
                .put("apps", appsJson).put("totals", totalsJson).put("rows", rowsJson)
        }
    }

    /** Stable cross-device id for a uid (package name, or an android:* id). Never the uid itself. */
    fun appId(uid: Int): Pair<String, String> {
        when (uid) {
            REMOVED_UID -> return "android:removed" to "Removed apps"
            TETHER_UID -> return "android:hotspot" to "Hotspot & tethering"
            0, Process.SYSTEM_UID -> return "android:system" to "Android system"
        }
        val info = catalog.info(uid)
        val pkg = info.packageName
        if (pkg != null && pkg != "android") return pkg to info.label
        if (pkg == "android" || uid < Process.FIRST_APPLICATION_UID || info.kind == AppInfo.Kind.System) {
            return "android:system" to "Android system"
        }
        return "android:uid:$uid" to info.label
    }

    private fun netName(net: Int) = if (net == Net.MOBILE) "mobile" else "wifi"

    /** The phone's data plan, read-only for NetPeek. `used` leaves out excluded apps, like Flux does. */
    suspend fun planMessage(now: Long = Time.now()): JSONObject {
        val s = settings()
        val o = JSONObject().put("t", "plan").put("type", s.planType.name.lowercase()).put("asOf", now)
            .put("warnPercent", s.alertWarnPercent)
        val period = Plan.period(s, now)
        if (s.planType == PlanType.None || period == null) {
            o.put("quota", 0).put("used", 0).put("start", JSONObject.NULL).put("end", JSONObject.NULL)
        } else {
            val excluded = s.excludedUids.toList() + Int.MIN_VALUE
            val used = db.usage().totals(period.first, period.second, excluded).filter { it.net == Net.MOBILE }.sumOf { it.total }
            o.put("quota", Plan.quotaBytes(s)).put("used", used).put("start", period.first).put("end", period.second)
        }
        val packEnds = Plan.rechargeExpiry(s)?.let { Time.startOfDay(it) }
        o.put("packEnds", packEnds ?: JSONObject.NULL)
        return o
    }

    // ---------- Receiving ----------

    /**
     * Replaces the Mac's rows in [from, to) with this batch, in one transaction.
     * Returns the batch's `to` so the caller can move `have` forward. Throws on bad data.
     */
    suspend fun applyUsage(msg: JSONObject): Long {
        val from = msg.getLong("from")
        val to = msg.getLong("to")
        require(to > from) { "bad range" }
        val appsJson = msg.optJSONArray("apps") ?: JSONArray()
        val ids = ArrayList<String>()
        val apps = ArrayList<MacApp>()
        for (i in 0 until appsJson.length()) {
            val a = appsJson.getJSONObject(i)
            val id = a.getString("id")
            ids += id
            apps += MacApp(id, a.optString("name", id).ifBlank { id })
        }
        val rows = ArrayList<MacUsageRow>()
        val rowsJson = msg.optJSONArray("rows") ?: JSONArray()
        for (i in 0 until rowsJson.length()) {
            val r = rowsJson.getJSONArray(i)
            val start = r.getLong(0)
            val end = r.getLong(1)
            if (start < from || end > to || end <= start) continue
            val idx = r.getInt(2)
            if (idx !in ids.indices) continue
            rows += MacUsageRow(
                start = start, endAt = end, appId = ids[idx], net = r.getString(3),
                rx = r.getLong(4).coerceAtLeast(0), tx = r.getLong(5).coerceAtLeast(0),
                fg = if (r.isNull(6)) null else r.getLong(6),
            )
        }
        val totals = ArrayList<MacTotalRow>()
        val totalsJson = msg.optJSONArray("totals") ?: JSONArray()
        for (i in 0 until totalsJson.length()) {
            val t = totalsJson.getJSONArray(i)
            val start = t.getLong(0)
            val end = t.getLong(1)
            if (start < from || end > to || end <= start) continue
            totals += MacTotalRow(start, end, t.getString(2), t.getLong(3).coerceAtLeast(0), t.getLong(4).coerceAtLeast(0))
        }
        db.withTransaction {
            db.mac().deleteUsage(from, to)
            db.mac().deleteTotals(from, to)
            if (apps.isNotEmpty()) db.mac().upsertApps(apps)
            if (rows.isNotEmpty()) db.mac().insertUsage(rows)
            if (totals.isNotEmpty()) db.mac().insertTotals(totals)
        }
        return to
    }

    suspend fun clearMacData() {
        db.withTransaction {
            db.mac().clearUsage()
            db.mac().clearTotals()
            db.mac().clearApps()
        }
    }

    companion object {
        private const val FIRST_SYNC_DAYS = 90
        private const val HOURLY_DAYS = 7
        private const val REMOVED_UID = -4 // NetworkStats.Bucket.UID_REMOVED
        private const val TETHER_UID = -5 // NetworkStats.Bucket.UID_TETHERING
    }
}
