package app.flux.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.data.AppInfo
import app.flux.data.AppSettings
import app.flux.ui.byDay
import app.flux.ui.components.ActionRow
import app.flux.ui.components.AppIcon
import app.flux.ui.components.Bar
import app.flux.ui.components.BarChart
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.LegendDot
import app.flux.ui.components.RowDivider
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.SheetPage
import app.flux.ui.components.SwitchRow
import app.flux.ui.hourOfDayProfile
import app.flux.ui.hoursOf
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.ui.toSplit
import app.flux.util.Format
import app.flux.util.Time
import java.time.LocalDate

/** Everything about one app: daily bars, foreground/background, networks, rhythm. */
@Composable
fun AppSheet(
    container: AppContainer,
    uid: Int,
    settings: AppSettings,
    today: LocalDate,
    onBack: () -> Unit,
    onExclude: (Boolean) -> Unit,
) {
    val c = Flux.colors
    val context = LocalContext.current
    val known by container.catalog.known.collectAsStateWithLifecycle()
    val info = known[uid] ?: container.catalog.info(uid)
    var days by remember { mutableIntStateOf(1) } // 0 = 7d, 1 = 30d, 2 = 90d
    val span = when (days) { 0 -> 7; 1 -> 30; else -> 90 }
    val from = Time.startOfDay(today.minusDays(span - 1L))
    val flow = remember(uid, from) { container.database.usage().observeAppSlots(uid, from, Long.MAX_VALUE) }
    val slots by flow.collectAsStateWithLifecycle(emptyList())
    val appsFlow = remember(uid, from) { container.database.usage().observeApps(from, Long.MAX_VALUE, -1) }
    val appTotal = appsFlow.collectAsStateWithLifecycle(emptyList()).value.firstOrNull { it.uid == uid }
    val allFlow = remember(uid) { container.database.usage().observeApps(0L, Long.MAX_VALUE, -1) }
    val lifetime = allFlow.collectAsStateWithLifecycle(emptyList()).value.firstOrNull { it.uid == uid }

    val daily = slots.byDay()
    val dates = (0 until span).map { today.minusDays((span - 1 - it).toLong()) }
    val bars = dates.map { daily[it] ?: Bar(0, 0) }
    var selected by remember(days) { mutableStateOf<Int?>(null) }
    val peak = daily.maxByOrNull { it.value.total }
    val rhythm = slots.hourOfDayProfile()
    val peakHour = rhythm.indices.maxByOrNull { rhythm[it].total }?.takeIf { rhythm[it].total > 0 }

    SheetPage(
        title = info.label,
        subtitle = info.packageName ?: "System",
        onBack = onBack,
        leading = { AppIcon(info, size = 44.dp) },
    ) {
        item(key = "range") { SegmentedControl(listOf("7 days", "30 days", "90 days"), days, { days = it }) }
        item(key = "chart") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                val sel = selected
                if (sel == null) {
                    Text(Format.bytes(bars.sumOf { it.total }), style = FluxType.bigValue, color = c.textPrimary)
                    Text("in the last $span days", style = FluxType.caption, color = c.textSecondary)
                } else {
                    Text(Format.bytes(bars[sel].total), style = FluxType.bigValue, color = c.textPrimary)
                    Text("${Format.date(dates[sel])} · Mobile ${Format.bytes(bars[sel].a)} · Wi-Fi ${Format.bytes(bars[sel].b)}", style = FluxType.caption, color = c.textSecondary)
                }
                Spacer(Modifier.height(14.dp))
                BarChart(
                    bars = bars,
                    labels = if (span == 7) dates.map { Format.dayShort(it).take(2) } else emptyList(),
                    colorA = c.accent, colorB = c.wifi,
                    selected = selected, onSelect = { selected = it }, height = 140.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(c.accent, "Mobile")
                    LegendDot(c.wifi, "Wi-Fi")
                }
            }
        }
        item(key = "stats") {
            val t = appTotal
            StatGrid(
                listOf(
                    "Downloaded" to Format.bytes(t?.rx ?: 0L),
                    "Uploaded" to Format.bytes(t?.tx ?: 0L),
                    "In foreground" to Format.bytes(t?.fg ?: 0L),
                    "In background" to Format.bytes(t?.background ?: 0L),
                    "Mobile data" to Format.bytes(t?.mobile ?: 0L),
                    "Wi-Fi" to Format.bytes(t?.wifi ?: 0L),
                    "Peak day" to (peak?.let { Format.bytes(it.value.total) } ?: "—"),
                    "Most active" to (peakHour?.let { "${Format.hourLabel(it)} – ${Format.hourLabel((it + 1) % 24)}" } ?: "—"),
                    "All time" to Format.bytes(lifetime?.total ?: 0L),
                    "Daily average" to Format.bytes((t?.total ?: 0L) / span),
                ),
            )
        }
        item(key = "rhythm") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Time of day", trailing = "last $span days")
                Spacer(Modifier.height(12.dp))
                BarChart(
                    bars = rhythm,
                    labels = (0 until 24).map { Format.hourLabel(it) },
                    colorA = c.accent, colorB = c.wifi, labelEvery = 6, height = 110.dp,
                )
            }
        }
        item(key = "actions") {
            FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Leave out of totals",
                    "Hide this app from Today, History, widgets and alerts",
                    uid in settings.excludedUids,
                    onExclude,
                )
                if (info.kind == AppInfo.Kind.App && info.packageName != null) {
                    RowDivider()
                    ActionRow("App info", "Restrict background data in Android settings") {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${info.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One day: hour-by-hour chart and every app that used data. */
@Composable
fun DaySheet(
    container: AppContainer,
    date: LocalDate,
    settings: AppSettings,
    onBack: () -> Unit,
    onApp: (Int) -> Unit,
) {
    val c = Flux.colors
    val from = Time.startOfDay(date)
    val to = Time.startOfDay(date.plusDays(1))
    val excluded = remember(settings.excludedUids) { container.excludedList() }
    val totalsFlow = remember(from, excluded) { container.database.usage().observeTotals(from, to, excluded) }
    val split = totalsFlow.collectAsStateWithLifecycle(emptyList()).value.toSplit()
    val slotsFlow = remember(from, excluded) { container.database.usage().observeSlots(from, to, excluded) }
    val slots by slotsFlow.collectAsStateWithLifecycle(emptyList())
    val appsFlow = remember(from) { container.database.usage().observeApps(from, to, -1) }
    val apps = appsFlow.collectAsStateWithLifecycle(emptyList()).value.filter { it.uid !in settings.excludedUids }
    val known by container.catalog.known.collectAsStateWithLifecycle()
    val hours = slots.hoursOf(date)
    val hasHours = hours.any { it.total > 0 }
    var selected by remember { mutableStateOf<Int?>(null) }

    SheetPage(title = Format.date(date), subtitle = Format.dateLong(date), onBack = onBack) {
        item(key = "totals") {
            StatGrid(
                listOf(
                    "Total" to Format.bytes(split.total),
                    "Background" to Format.bytes(split.background),
                    "Mobile data" to Format.bytes(split.mobile),
                    "Wi-Fi" to Format.bytes(split.wifi),
                    "Downloaded" to Format.bytes(split.mobileRx + split.wifiRx),
                    "Uploaded" to Format.bytes(split.mobileTx + split.wifiTx),
                ),
            )
        }
        item(key = "hours") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                val sel = selected
                if (sel != null) CardTitle("${Format.hourLabel(sel)} – ${Format.hourLabel((sel + 1) % 24)}", trailing = Format.bytes(hours[sel].total))
                else CardTitle("Hour by hour")
                Spacer(Modifier.height(12.dp))
                if (hasHours) {
                    BarChart(
                        bars = hours, labels = (0 until 24).map { Format.hourLabel(it) },
                        colorA = c.accent, colorB = c.wifi, selected = selected, onSelect = { selected = it },
                        labelEvery = 6, height = 130.dp,
                    )
                } else {
                    Text(
                        "Hourly detail isn't available for this day — it was saved as a daily total (from before Flux was installed, or older than 90 days).",
                        style = FluxType.caption, color = c.textSecondary,
                    )
                }
            }
        }
        item(key = "apps") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Apps", trailing = "${apps.size}")
                Spacer(Modifier.height(6.dp))
                val max = apps.firstOrNull()?.total ?: 1L
                apps.forEach { a ->
                    AppRow(
                        info = known[a.uid] ?: container.catalog.info(a.uid),
                        total = a.total, share = a.total.toFloat() / max,
                        detail = "Mobile ${Format.bytes(a.mobile)} · Wi-Fi ${Format.bytes(a.wifi)}",
                        onClick = { onApp(a.uid) },
                    )
                }
                if (apps.isEmpty()) Text("No data used on this day.", style = FluxType.caption, color = c.textSecondary)
            }
        }
    }
}
