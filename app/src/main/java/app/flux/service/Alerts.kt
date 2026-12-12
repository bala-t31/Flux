package app.flux.service

import android.content.Context
import app.flux.AppContainer
import app.flux.data.Plan
import app.flux.data.PlanType
import app.flux.data.db.Net
import app.flux.util.Format
import app.flux.util.Time

/** Plan warnings (once per period) and the recharge reminder (once per pack). */
object Alerts {
    suspend fun check(context: Context, c: AppContainer) {
        val s = c.settings.settings.value
        val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        val period = Plan.period(s) ?: return
        val quota = Plan.quotaBytes(s)
        if (quota > 0) {
            val used = c.database.usage().totals(period.first, period.second, c.excludedList())
                .filter { it.net == Net.MOBILE }.sumOf { it.total }
            val pct = used * 100 / quota
            val periodKey = period.first
            val label = if (s.planType == PlanType.Daily) "today's" else "this month's"
            if (s.alertLimit && used >= quota && prefs.getLong("limitFor", 0) != periodKey) {
                prefs.edit().putLong("limitFor", periodKey).putLong("warnFor", periodKey).apply()
                Notifications.alert(
                    context,
                    "You've used all of $label data",
                    "${Format.bytes(used)} of ${Format.bytes(quota)} used. Resets ${resetText(period.second)}.",
                )
            } else if (s.alertWarn && pct >= s.alertWarnPercent && used < quota && prefs.getLong("warnFor", 0) != periodKey) {
                prefs.edit().putLong("warnFor", periodKey).apply()
                Notifications.alert(
                    context,
                    "$pct% of $label data used",
                    "${Format.bytes(quota - used)} left until it resets ${resetText(period.second)}.",
                )
            }
        }
        if (s.alertRecharge) {
            val left = Plan.rechargeDaysLeft(s)
            val expiry = Plan.rechargeExpiry(s)
            if (left != null && expiry != null && left in 0..1 && prefs.getLong("rechargeFor", 0) != expiry.toEpochDay()) {
                prefs.edit().putLong("rechargeFor", expiry.toEpochDay()).apply()
                Notifications.recharge(
                    context,
                    if (left == 0L) "Your pack ends today" else "Your pack ends tomorrow",
                    "Recharge before ${Format.date(expiry)} to keep your data going.",
                )
            }
        }
    }

    private fun resetText(at: Long): String {
        val today = Time.today()
        val d = Time.toDate(at)
        return when (d) {
            today -> "at ${Format.time(at)}"
            today.plusDays(1) -> "tomorrow at ${Format.time(at)}"
            else -> "on ${Format.date(d)}"
        }
    }
}
