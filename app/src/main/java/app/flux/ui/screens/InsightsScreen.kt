package app.flux.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.R
import app.flux.data.AppSettings
import app.flux.data.Plan
import app.flux.ui.byDay
import app.flux.ui.components.Banner
import app.flux.ui.components.BarChart
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.LegendDot
import app.flux.ui.components.ShareBar
import app.flux.ui.components.TabPage
import app.flux.ui.hourOfDayProfile
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import app.flux.util.Time
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
fun InsightsScreen(
    container: AppContainer,
    settings: AppSettings,
    today: LocalDate,
    onApp: (Int) -> Unit,
    onEnableWifiNames: () -> Unit,
) {
    val c = Flux.colors
    val db = container.database.usage()
    val excluded = remember(settings.excludedUids) { container.excludedList() }
    val known by container.catalog.known.collectAsStateWithLifecycle()

    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val lastWeekStart = weekStart.minusWeeks(1)
    val monthAgo = today.minusDays(29)

    val slotsFlow = remember(today, excluded) { db.observeSlots(Time.startOfDay(minOf(monthAgo, lastWeekStart)), Long.MAX_VALUE, excluded) }
    val slots by slotsFlow.collectAsStateWithLifecycle(emptyList())
    val weekAppsFlow = remember(weekStart) { db.observeApps(Time.startOfDay(weekStart), Long.MAX_VALUE, -1) }
    val weekApps = weekAppsFlow.collectAsStateWithLifecycle(emptyList()).value.filter { it.uid !in settings.excludedUids }
    val bgFlow = remember(today) { db.observeApps(Time.startOfDay(today.minusDays(6)), Long.MAX_VALUE, -1) }
    val bgApps = bgFlow.collectAsStateWithLifecycle(emptyList()).value
        .filter { it.uid !in settings.excludedUids && it.background > 0 }
        .sortedByDescending { it.background }
        .take(5)
    val wifiFlow = remember(today) { container.database.wifi().observeNetworks(Time.startOfDay(today.minusDays(29))) }
    val networks by wifiFlow.collectAsStateWithLifecycle(emptyList())

    val daily = slots.byDay()
    val thisWeek = (0..6).map { weekStart.plusDays(it.toLong()) }.filter { !it.isAfter(today) }
    val thisWeekTotal = thisWeek.sumOf { daily[it]?.total ?: 0L }
    val lastWeekSameDays = thisWeek.map { it.minusWeeks(1) }.sumOf { daily[it]?.total ?: 0L }
    val busiest = thisWeek.maxByOrNull { daily[it]?.total ?: 0L }
    val monthSlots = slots.filter { it.start >= Time.startOfDay(monthAgo) }
    val rhythm = monthSlots.hourOfDayProfile()
    val rhythmTotal = rhythm.sumOf { it.total }.coerceAtLeast(1)
    val peakHour = rhythm.indices.maxByOrNull { rhythm[it].total }
    val night = (0..5).sumOf { rhythm[it].total } + rhythm[23].total
    val monthDays = (0 until 30).map { monthAgo.plusDays(it.toLong()) }
    val monthTotal = monthDays.sumOf { daily[it]?.total ?: 0L }
    val monthMobile = monthDays.sumOf { daily[it]?.a ?: 0L }

    TabPage(title = "Insights", subtitle = "Patterns in your data") {
        item(key = "recap") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.32f), c.wifi.copy(alpha = 0.16f))))
                        .padding(20.dp),
                ) {
                    Text("THIS WEEK", style = FluxType.label, color = c.textSecondary)
                    Text(Format.bytes(thisWeekTotal), style = FluxType.bigValue, color = c.textPrimary)
                    val change = if (lastWeekSameDays > 0) (thisWeekTotal - lastWeekSameDays) * 100 / lastWeekSameDays else null
                    Text(
                        when {
                            change == null -> "Your first week with Flux — keep going."
                            change >= 0 -> "$change% more than the same days last week"
                            else -> "${-change}% less than the same days last week"
                        },
                        style = FluxType.caption, color = c.textSecondary,
                    )
                    Spacer(Modifier.height(16.dp))
                    val top = weekApps.firstOrNull()
                    RecapLine("Top app", top?.let { "${(known[it.uid] ?: container.catalog.info(it.uid)).label} · ${Format.bytes(it.total)}" } ?: "—")
                    RecapLine("Busiest day", busiest?.takeIf { (daily[it]?.total ?: 0L) > 0 }?.let { "${Format.dayShort(it)} · ${Format.bytes(daily[it]?.total ?: 0L)}" } ?: "—")
                    RecapLine("Daily average", Format.bytes(thisWeekTotal / thisWeek.size.coerceAtLeast(1)))
                    RecapLine("Late night (11 PM – 6 AM)", "${night * 100 / rhythmTotal}% of the last 30 days")
                }
            }
        }

        item(key = "rhythm") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Your daily rhythm", trailing = "30 days")
                Text(
                    peakHour?.takeIf { rhythm[it].total > 0 }?.let { "You use the most data around ${Format.hourLabel(it)}." } ?: "Not enough data yet.",
                    style = FluxType.caption, color = c.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                BarChart(
                    bars = rhythm, labels = (0 until 24).map { Format.hourLabel(it) },
                    colorA = c.accent, colorB = c.wifi, labelEvery = 6, height = 120.dp,
                    highlight = peakHour,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(c.accent, "Mobile")
                    LegendDot(c.wifi, "Wi-Fi")
                }
            }
        }

        item(key = "background") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Background data", trailing = "7 days")
                Text("Apps using data while you're not looking at them.", style = FluxType.caption, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                val max = bgApps.firstOrNull()?.background ?: 1L
                bgApps.forEach { a ->
                    AppRow(
                        info = known[a.uid] ?: container.catalog.info(a.uid),
                        total = a.background,
                        share = a.background.toFloat() / max,
                        detail = "${a.background * 100 / a.total.coerceAtLeast(1)}% of its ${Format.bytes(a.total)} was in the background",
                        onClick = { onApp(a.uid) },
                        barColor = c.warning,
                    )
                }
                if (bgApps.isEmpty()) Text("Nothing notable yet.", style = FluxType.caption, color = c.textSecondary)
            }
        }

        item(key = "wifi") {
            if (!settings.wifiNames || !container.wifi.hasPermission()) {
                Banner(R.drawable.ic_wifi, "Wi-Fi by network", "See how much you use at home, work or on a hotspot. Needs location permission.", "Turn on", color = c.wifi, onClick = onEnableWifiNames)
            } else {
                FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                    CardTitle("Wi-Fi networks", trailing = "30 days")
                    Spacer(Modifier.height(8.dp))
                    val max = networks.firstOrNull()?.bytes ?: 1L
                    networks.take(8).forEach { n ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Row {
                                Text(n.ssid, style = FluxType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(Format.bytes(n.bytes), style = FluxType.subhead, color = c.textPrimary)
                            }
                            Spacer(Modifier.height(5.dp))
                            ShareBar(n.bytes.toFloat() / max, c.wifi, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(3.dp))
                            Text("Used on ${n.days} day${if (n.days == 1) "" else "s"}", style = FluxType.caption, color = c.textSecondary)
                        }
                    }
                    if (networks.isEmpty()) Text("Connect to Wi-Fi and Flux will start splitting usage by network.", style = FluxType.caption, color = c.textSecondary)
                }
            }
        }

        item(key = "month") {
            val cost = Plan.costPerGb(settings)
            StatGrid(
                listOf(
                    "Last 30 days" to Format.bytes(monthTotal),
                    "Per day" to Format.bytes(monthTotal / 30),
                    "On mobile data" to "${monthMobile * 100 / monthTotal.coerceAtLeast(1)}%",
                    "On Wi-Fi" to "${(monthTotal - monthMobile) * 100 / monthTotal.coerceAtLeast(1)}%",
                    "Plan cost per GB" to (cost?.let { "${settings.currency}${String.format(java.util.Locale.US, "%.1f", it)}" } ?: "Add price"),
                    "Apps seen" to "${known.size}",
                ),
            )
        }
    }
}

@Composable
private fun RecapLine(label: String, value: String) {
    val c = Flux.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = FluxType.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, style = FluxType.subhead, color = c.textPrimary, maxLines = 1)
    }
}

