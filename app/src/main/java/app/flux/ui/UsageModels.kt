package app.flux.ui

import app.flux.data.db.Net
import app.flux.data.db.NetTotal
import app.flux.data.db.SlotTotal
import app.flux.ui.components.Bar
import app.flux.util.Time
import java.time.LocalDate

/** Mobile/Wi-Fi totals with sent/received split. */
data class Split(
    val mobileRx: Long = 0, val mobileTx: Long = 0,
    val wifiRx: Long = 0, val wifiTx: Long = 0,
    val fg: Long = 0,
) {
    val mobile: Long get() = mobileRx + mobileTx
    val wifi: Long get() = wifiRx + wifiTx
    val total: Long get() = mobile + wifi
    val background: Long get() = (total - fg).coerceAtLeast(0)
}

fun List<NetTotal>.toSplit(): Split {
    val m = firstOrNull { it.net == Net.MOBILE }
    val w = firstOrNull { it.net == Net.WIFI }
    return Split(m?.rx ?: 0L, m?.tx ?: 0L, w?.rx ?: 0L, w?.tx ?: 0L, sumOf { it.fg })
}

/** Per local day: mobile in `a`, Wi-Fi in `b`. */
fun List<SlotTotal>.byDay(): Map<LocalDate, Bar> {
    val out = HashMap<LocalDate, Bar>()
    for (s in this) {
        val d = Time.toDate(s.start)
        val old = out[d] ?: Bar(0, 0)
        out[d] = if (s.net == Net.MOBILE) old.copy(a = old.a + s.bytes) else old.copy(b = old.b + s.bytes)
    }
    return out
}

/** 24 bars for one day (hourly slots only). */
fun List<SlotTotal>.hoursOf(date: LocalDate): List<Bar> {
    val bars = MutableList(24) { Bar(0, 0) }
    for (s in this) {
        if (s.spanHours != 1 || Time.toDate(s.start) != date) continue
        val h = Time.hourOfDay(s.start)
        val old = bars[h]
        bars[h] = if (s.net == Net.MOBILE) old.copy(a = old.a + s.bytes) else old.copy(b = old.b + s.bytes)
    }
    return bars
}

/** Total traffic by hour of day across many days (hourly slots only). */
fun List<SlotTotal>.hourOfDayProfile(): List<Bar> {
    val bars = MutableList(24) { Bar(0, 0) }
    for (s in this) {
        if (s.spanHours != 1) continue
        val h = Time.hourOfDay(s.start)
        val old = bars[h]
        bars[h] = if (s.net == Net.MOBILE) old.copy(a = old.a + s.bytes) else old.copy(b = old.b + s.bytes)
    }
    return bars
}

/** Consecutive days with any usage, ending today or yesterday. */
fun Map<LocalDate, Bar>.streakDays(today: LocalDate): Int {
    var d = if ((this[today]?.total ?: 0L) > 0) today else today.minusDays(1)
    var n = 0
    while ((this[d]?.total ?: 0L) > 0) { n++; d = d.minusDays(1) }
    return n
}
