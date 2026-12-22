package app.flux.ui.screens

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.data.AppInfo
import app.flux.ui.components.AppIcon
import app.flux.ui.components.Bar
import app.flux.ui.components.BarChart
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.ShareBar
import app.flux.ui.components.SheetPage
import app.flux.ui.components.pressable
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import app.flux.util.Time
import app.flux.util.rememberHaptics
import kotlinx.coroutines.launch
import java.time.LocalDate

fun macNetLabel(net: String): String = when (net) {
    "wifi" -> "Wi-Fi"
    "wired" -> "Wired"
    "mobile" -> "Mobile"
    else -> "Other"
}

/** The paired Mac's usage, from NetPeek: today, history and top apps. Kept apart from the phone's numbers. */
@Composable
fun MacScreen(container: AppContainer, today: LocalDate, onBack: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val status by container.sync.status.collectAsStateWithLifecycle()
    val dao = container.database.mac()

    LaunchedEffect(Unit) { container.sync.syncNow() } // read straight away (at most once a minute via the mailbox)

    val todayStart = Time.startOfDay(today)
    val todayTotals = remember(todayStart) { dao.observeTotals(todayStart, Long.MAX_VALUE) }
        .collectAsStateWithLifecycle(emptyList()).value
    val histStart = Time.startOfDay(today.minusDays(13))
    val slots by remember(histStart) { dao.observeSlots(histStart, Long.MAX_VALUE) }.collectAsStateWithLifecycle(emptyList())
    var range by remember { mutableStateOf(1) }
    val appsFrom = if (range == 0) todayStart else Time.startOfDay(today.minusDays(6))
    val apps by remember(appsFrom) { dao.observeApps(appsFrom, Long.MAX_VALUE, 15) }.collectAsStateWithLifecycle(emptyList())
    var selected by remember { mutableStateOf<Int?>(null) }

    val days = (0 until 14).map { today.minusDays((13 - it).toLong()) }
    val byDay = slots.groupBy { Time.toDate(it.start) }.mapValues { e -> e.value.sumOf { it.bytes } }
    val bars = days.map { Bar(byDay[it] ?: 0L, 0) }
    val todayTotal = todayTotals.sumOf { it.total }

    SheetPage(
        title = status.macName.ifBlank { "Your Mac" },
        subtitle = when {
            status.running -> "Syncing…"
            status.lastError != null && status.lastSyncAt == 0L -> status.lastError
            status.lastSyncAt > 0 -> "Last synced ${Format.dateTime(status.lastSyncAt)}" + (status.lastError?.let { " · $it" } ?: "")
            else -> "Not synced yet"
        },
        onBack = onBack,
    ) {
        item(key = "today") {
            FluxCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                Text("MAC TODAY", style = FluxType.label, color = c.textSecondary)
                val (v, u) = Format.split(todayTotal)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(v, style = FluxType.bigValue, color = c.textPrimary)
                    Text(" $u", style = FluxType.title, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    todayTotals.sortedByDescending { it.total }.forEach { t ->
                        Column {
                            Text(macNetLabel(t.net), style = FluxType.caption, color = c.textSecondary)
                            Text(Format.bytes(t.total), style = FluxType.subhead, color = c.textPrimary)
                            Text("↓ ${Format.short(t.rx)} ↑ ${Format.short(t.tx)}", style = FluxType.caption, color = c.textTertiary)
                        }
                    }
                }
                if (todayTotals.isEmpty()) {
                    Text("Nothing from your Mac yet today.", style = FluxType.caption, color = c.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Mac usage is shown separately and never added to your phone's data plan.",
                    style = FluxType.caption, color = c.textTertiary,
                )
            }
        }
        item(key = "history") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                val sel = selected
                if (sel == null) CardTitle("Last 14 days", trailing = Format.bytes(bars.sumOf { it.total }))
                else CardTitle(Format.date(days[sel]), trailing = Format.bytes(bars[sel].total))
                Spacer(Modifier.height(12.dp))
                BarChart(
                    bars = bars,
                    labels = days.map { Format.dayLetter(it) },
                    colorA = c.wifi, colorB = c.wifi,
                    selected = selected, onSelect = { selected = it },
                    height = 130.dp,
                )
            }
        }
        item(key = "appsRange") { SegmentedControl(listOf("Today", "7 days"), range, { range = it }) }
        item(key = "apps") {
            FluxCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                CardTitle("Top Mac apps")
                Spacer(Modifier.height(8.dp))
                val max = apps.firstOrNull()?.total ?: 1L
                apps.forEach { a ->
                    val name = a.name ?: a.appId.removePrefix("mac:")
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(AppInfo(0, name, null, AppInfo.Kind.App), size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(name, style = FluxType.bodyStrong, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(Format.bytes(a.total), style = FluxType.subhead, color = c.textPrimary)
                            }
                            Spacer(Modifier.height(5.dp))
                            ShareBar(a.total.toFloat() / max, c.wifi, Modifier.fillMaxWidth())
                        }
                    }
                }
                if (apps.isEmpty()) Text("No Mac app data for this range yet.", style = FluxType.caption, color = c.textSecondary)
            }
        }
        item(key = "sync") {
            FluxCard(
                Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onPress = { haptics.click() }) {
                    scope.launch { container.sync.syncNow() }
                },
                padding = 18.dp,
            ) {
                Text(if (status.running) "Syncing…" else "Sync now", style = FluxType.bodyStrong, color = c.accent)
                Text(
                    "On the same Wi-Fi Flux talks to your Mac directly. Elsewhere it uses the encrypted mailbox" +
                        if (status.away && status.macAway && status.hasMailbox) "." else " (off).",
                    style = FluxType.caption, color = c.textSecondary,
                )
            }
        }
    }
}
