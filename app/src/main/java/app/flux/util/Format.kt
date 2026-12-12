package app.flux.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** Bytes, speeds and dates the way people read them. Binary units (1 GB = 1024 MB), like carriers. */
object Format {
    private const val KB = 1024.0
    private const val MB = KB * 1024
    private const val GB = MB * 1024
    private const val TB = GB * 1024

    /** "7.44 GB", "589 MB", "12.4 KB". */
    fun bytes(b: Long): String {
        val (v, u) = split(b)
        return "$v $u"
    }

    /** Value and unit separately, for big hero numbers. */
    fun split(b: Long): Pair<String, String> {
        val a = abs(b).toDouble()
        return when {
            a >= TB -> fmt(a / TB, 2) to "TB"
            a >= GB -> fmt(a / GB, 2) to "GB"
            a >= MB -> (if (a / MB >= 100) fmt(a / MB, 0) else fmt(a / MB, 1)) to "MB"
            a >= KB -> fmt(a / KB, 0) to "KB"
            else -> fmt(a, 0) to "B"
        }
    }

    /** Short form for chart labels: "2.1G", "640M". */
    fun short(b: Long): String {
        val a = abs(b).toDouble()
        return when {
            a >= GB -> fmt(a / GB, if (a / GB >= 10) 0 else 1) + "G"
            a >= MB -> fmt(a / MB, 0) + "M"
            a >= KB -> fmt(a / KB, 0) + "K"
            else -> "0"
        }
    }

    /** Bytes per second → "2.4 MB/s". */
    fun speed(bps: Long): String {
        val (v, u) = speedSplit(bps)
        return "$v $u"
    }

    fun speedSplit(bps: Long): Pair<String, String> {
        val a = abs(bps).toDouble()
        return when {
            a >= MB -> fmt(a / MB, if (a / MB >= 10) 0 else 1) to "MB/s"
            a >= KB -> fmt(a / KB, 0) to "KB/s"
            else -> fmt(a, 0) to "B/s"
        }
    }

    /** Compact status-bar speed: two short lines like "2.4" / "MB/s". */
    fun speedCompact(bps: Long): Pair<String, String> {
        val a = abs(bps).toDouble()
        return when {
            a >= MB -> fmt(a / MB, if (a / MB >= 10) 0 else 1) to "MB/s"
            else -> fmt(a / KB, 0) to "KB/s"
        }
    }

    fun mbps(v: Double): String = if (v >= 100) fmt(v, 0) else fmt(v, 1)

    fun percent(f: Float): String = "${(f * 100).toInt()}%"

    fun duration(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0)
        val d = totalMin / (60 * 24)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun time(ms: Long): String =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(ms).atZone(zone))

    fun hourLabel(hour: Int): String = when {
        hour == 0 -> "12a"
        hour < 12 -> "${hour}a"
        hour == 12 -> "12p"
        else -> "${hour - 12}p"
    }

    fun dayShort(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

    fun dayLetter(date: LocalDate): String = dayShort(date).take(1)

    fun date(date: LocalDate): String =
        DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()).format(date)

    fun dateLong(date: LocalDate): String =
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault()).format(date)

    fun monthShort(date: LocalDate): String = date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())

    fun monthYear(date: LocalDate): String =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()).format(date)

    fun dateTime(ms: Long): String =
        DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(ms).atZone(zone))

    private fun fmt(v: Double, decimals: Int): String = when (decimals) {
        0 -> String.format(Locale.US, "%.0f", v)
        1 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.2f", v)
    }
}
