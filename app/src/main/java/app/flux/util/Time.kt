package app.flux.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Local-time helpers. All stored times are epoch millis; day boundaries follow the phone's time zone. */
object Time {
    const val HOUR = 3_600_000L
    const val DAY = 24 * HOUR

    val zone: ZoneId get() = ZoneId.systemDefault()

    fun now(): Long = System.currentTimeMillis()

    fun floorHour(ms: Long): Long {
        val dt = Instant.ofEpochMilli(ms).atZone(zone).withMinute(0).withSecond(0).withNano(0)
        return dt.toInstant().toEpochMilli()
    }

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfDay(ms: Long): Long = startOfDay(toDate(ms))

    fun toDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun toDateTime(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()

    fun hourOfDay(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).hour

    fun today(): LocalDate = LocalDate.now(zone)

    fun at(date: LocalDate, minuteOfDay: Int): Long =
        date.atStartOfDay(zone).plusMinutes(minuteOfDay.toLong()).toInstant().toEpochMilli()
}
