package app.flux.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.R
import app.flux.data.AppSettings
import app.flux.ui.byDay
import app.flux.ui.components.Bar
import app.flux.ui.components.BarChart
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.GlassIconButton
import app.flux.ui.components.HeatmapCalendar
import app.flux.ui.components.LegendDot
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.TabPage
import app.flux.ui.streakDays
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.ui.toSplit
import app.flux.util.Format
import app.flux.util.Time
import app.flux.util.rememberHaptics
import java.time.LocalDate
import java.time.YearMonth

private data class Range(val from: LocalDate, val toExclusive: LocalDate, val title: String)

private fun rangeFor(mode: Int, offset: Int, today: LocalDate): Range = when (mode) {
    0 -> {
        val end = today.plusDays(offset * 7L)
        val start = end.minusDays(6)
        Range(start, end.plusDays(1), if (offset == 0) "Last 7 days" else "${Format.date(start)} – ${Format.date(end)}")
    }
    1 -> {
        val ym = YearMonth.from(today).plusMonths(offset.toLong())
        Range(ym.atDay(1), ym.plusMonths(1).atDay(1), Format.monthYear(ym.atDay(1)))
    }
    else -> {
        val y = today.year + offset
        Range(LocalDate.of(y, 1, 1), LocalDate.of(y + 1, 1, 1), "$y")
    }
}

@Composable
fun HistoryScreen(container: AppContainer, settings: AppSettings, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val db = container.database.usage()
    val excluded = remember(settings.excludedUids) { container.excludedList() }

    var mode by rememberSaveable { mutableIntStateOf(0) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember(mode, offset) { mutableStateOf<Int?>(null) }
    val range = rangeFor(mode, offset, today)
    val prev = rangeFor(mode, offset - 1, today)

    val slotsFlow = remember(range, excluded) { db.observeSlots(Time.startOfDay(range.from), Time.startOfDay(range.toExclusive), excluded) }
    val slots by slotsFlow.collectAsStateWithLifecycle(emptyList())
    val prevFlow = remember(prev, excluded) { db.observeTotals(Time.startOfDay(prev.from), Time.startOfDay(prev.toExclusive), excluded) }
    val prevTotal = prevFlow.collectAsStateWithLifecycle(emptyList()).value.toSplit().total

    val heatFrom = today.minusWeeks(26)
    val heatFlow = remember(today, excluded) { db.observeSlots(Time.startOfDay(heatFrom), Long.MAX_VALUE, excluded) }
    val heatSlots by heatFlow.collectAsStateWithLifecycle(emptyList())
    val allFlow = remember(excluded) { db.observeSlots(0L, Long.MAX_VALUE, excluded) }
    val allSlots by allFlow.collectAsStateWithLifecycle(emptyList())

    val daily = slots.byDay()
    val bars: List<Bar>
    val labels: List<String>
    val dates: List<LocalDate>
    when (mode) {
        2 -> {
            val year = range.from.year
            dates = (1..12).map { LocalDate.of(year, it, 1) }
            bars = dates.map { m ->
                val days = daily.filterKeys { it.year == year && it.monthValue == m.monthValue }.values
                Bar(days.sumOf { it.a }, days.sumOf { it.b })
            }
            labels = dates.map { Format.monthShort(it).take(1) }
        }
        else -> {
            val n = (range.toExclusive.toEpochDay() - range.from.toEpochDay()).toInt()
            dates = (0 until n).map { range.from.plusDays(it.toLong()) }
            bars = dates.map { daily[it] ?: Bar(0, 0) }
            labels = if (mode == 0) dates.map { Format.dayShort(it).take(2) } else dates.map { "${it.dayOfMonth}" }
        }
    }
    val total = bars.sumOf { it.total }
    val mobile = bars.sumOf { it.a }
    val wifi = bars.sumOf { it.b }

    TabPage(title = "History", subtitle = "Every byte, kept") {
        item(key = "mode") {
            SegmentedControl(listOf("Week", "Month", "Year"), mode, { mode = it; offset = 0 })
        }

        item(key = "chart") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(R.drawable.ic_chevron_left, "Previous", { offset -= 1 }, size = 36.dp)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(range.title, style = FluxType.subhead, color = c.textSecondary)
                    }
                    GlassIconButton(
                        R.drawable.ic_chevron_right, "Next",
                        { if (offset < 0) offset += 1 else haptics.reject() },
                        size = 36.dp,
                        tint = if (offset < 0) c.textPrimary else c.textTertiary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                val sel = selected
                AnimatedContent(sel, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "histHeader") { s ->
                    Column {
                        if (s == null) {
                            Text(Format.bytes(total), style = FluxType.bigValue, color = c.textPrimary)
                            val change = if (prevTotal > 0) (total - prevTotal) * 100 / prevTotal else null
                            Text(
                                buildString {
                                    append("Mobile ${Format.bytes(mobile)} · Wi-Fi ${Format.bytes(wifi)}")
                                    if (change != null) append(if (change >= 0) "  ·  ▲ $change%" else "  ·  ▼ ${-change}%")
                                },
                                style = FluxType.caption, color = c.textSecondary,
                            )
                        } else {
                            val b = bars[s]
                            val d = dates[s]
                            CardTitle(
                                if (mode == 2) Format.monthYear(d) else Format.date(d),
                                trailing = if (mode == 2) "Open month" else "Open day",
                                onTrailing = {
                                    if (mode == 2) {
                                        mode = 1
                                        offset = ((d.year - today.year) * 12 + (d.monthValue - today.monthValue))
                                    } else onDay(d)
                                },
                            )
                            Text(Format.bytes(b.total), style = FluxType.bigValue, color = c.textPrimary)
                            Text("Mobile ${Format.bytes(b.a)} · Wi-Fi ${Format.bytes(b.b)}", style = FluxType.caption, color = c.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                BarChart(
                    bars = bars, labels = labels, colorA = c.accent, colorB = c.wifi,
                    selected = selected, onSelect = { selected = it },
                    labelEvery = if (mode == 1) 5 else 1, height = 170.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(c.accent, "Mobile")
                    LegendDot(c.wifi, "Wi-Fi")
                }
            }
        }

        item(key = "heat") {
            val heat = heatSlots.byDay().mapValues { it.value.total }
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Last 6 months", trailing = "Tap a day")
                Spacer(Modifier.height(12.dp))
                HeatmapCalendar(
                    values = heat, end = today, weeks = 26, color = c.accent,
                    modifier = Modifier.fillMaxWidth().aspectRatio(26f / 7f),
                    onTap = { haptics.tick(); onDay(it) },
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(Format.monthShort(heatFrom), style = FluxType.tabLabel, color = c.textSecondary, modifier = Modifier.weight(1f))
                    Text("Less", style = FluxType.tabLabel, color = c.textSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("More", style = FluxType.tabLabel, color = c.accent)
                }
            }
        }

        item(key = "records") {
            val days = allSlots.byDay()
            val all = days.values.sumOf { it.total }
            val first = days.keys.minOrNull()
            val busiest = days.maxByOrNull { it.value.total }
            val spanDays = first?.let { (today.toEpochDay() - it.toEpochDay() + 1).coerceAtLeast(1) } ?: 1
            StatGrid(
                listOf(
                    "All-time total" to Format.bytes(all),
                    "Daily average" to Format.bytes(all / spanDays),
                    "Busiest day" to (busiest?.let { Format.bytes(it.value.total) } ?: "—"),
                    "On" to (busiest?.let { Format.date(it.key) } ?: "—"),
                    "History since" to (first?.let { Format.date(it) } ?: "—"),
                    "Active streak" to "${days.streakDays(today)} days",
                ),
            )
        }

        item(key = "note") {
            Text(
                "Flux saves your usage every hour on this phone, so history keeps growing even after Android forgets it.",
                style = FluxType.caption, color = c.textTertiary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
