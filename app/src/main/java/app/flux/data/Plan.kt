package app.flux.data

import app.flux.util.Time
import java.time.LocalDate
import java.time.YearMonth

/** The current plan period and how it's going. */
data class PlanStatus(
    val type: PlanType,
    val periodStart: Long,
    val periodEnd: Long,
    val quota: Long,
    val used: Long,
) {
    val remaining: Long get() = (quota - used).coerceAtLeast(0)
    val fraction: Float get() = if (quota <= 0) 0f else (used.toFloat() / quota).coerceIn(0f, 1.5f)
    val over: Boolean get() = quota > 0 && used >= quota
    val resetsInMs: Long get() = (periodEnd - Time.now()).coerceAtLeast(0)

    /** When the quota runs out at the current pace, or null if it won't this period. */
    fun forecastLimitAt(now: Long = Time.now()): Long? {
        if (quota <= 0 || over) return null
        val elapsed = (now - periodStart).coerceAtLeast(1)
        if (elapsed < 20 * 60_000L || used <= 0) return null
        val pace = used.toDouble() / elapsed
        val at = now + ((quota - used) / pace).toLong()
        return if (at < periodEnd) at else null
    }

    /** Projected usage by the end of the period at the current pace. */
    fun projected(now: Long = Time.now()): Long {
        val elapsed = (now - periodStart).coerceAtLeast(1)
        val total = (periodEnd - periodStart).coerceAtLeast(1)
        return (used.toDouble() * total / elapsed).toLong()
    }
}

object Plan {
    const val MB = 1024L * 1024L

    /** Start and end of the current period, or null if there's no plan. */
    fun period(s: AppSettings, now: Long = Time.now()): Pair<Long, Long>? = when (s.planType) {
        PlanType.None -> null
        PlanType.Daily -> {
            val today = Time.toDate(now)
            val todayReset = Time.at(today, s.planResetMinute)
            val start = if (now >= todayReset) todayReset else Time.at(today.minusDays(1), s.planResetMinute)
            start to (start + Time.DAY)
        }
        PlanType.Monthly -> {
            val today = Time.toDate(now)
            fun cycleStart(ym: YearMonth): LocalDate = ym.atDay(s.planCycleDay.coerceIn(1, ym.lengthOfMonth()))
            val thisMonth = cycleStart(YearMonth.from(today))
            val startDate = if (!today.isBefore(thisMonth)) thisMonth else cycleStart(YearMonth.from(today).minusMonths(1))
            val endDate = cycleStart(YearMonth.from(startDate).plusMonths(1))
            Time.startOfDay(startDate) to Time.startOfDay(endDate)
        }
    }

    fun quotaBytes(s: AppSettings): Long = s.planQuotaMb.toLong() * MB

    /** Days left on the recharge pack, or null if no pack start date is set. */
    fun rechargeDaysLeft(s: AppSettings, today: LocalDate = Time.today()): Long? {
        if (s.planStartEpochDay <= 0 || s.planValidityDays <= 0) return null
        val expiry = s.planStartEpochDay + s.planValidityDays
        return expiry - today.toEpochDay()
    }

    fun rechargeExpiry(s: AppSettings): LocalDate? {
        if (s.planStartEpochDay <= 0 || s.planValidityDays <= 0) return null
        return LocalDate.ofEpochDay(s.planStartEpochDay + s.planValidityDays)
    }

    /** What the pack costs per GB of allowance. */
    fun costPerGb(s: AppSettings): Double? {
        if (s.planPrice <= 0 || s.planType == PlanType.None) return null
        val gb = when (s.planType) {
            PlanType.Daily -> s.planQuotaMb / 1024.0 * s.planValidityDays.coerceAtLeast(1)
            PlanType.Monthly -> s.planQuotaMb / 1024.0 * (s.planValidityDays.coerceAtLeast(1) / 30.0).coerceAtLeast(1.0)
            PlanType.None -> 0.0
        }
        return if (gb <= 0) null else s.planPrice / gb
    }
}
