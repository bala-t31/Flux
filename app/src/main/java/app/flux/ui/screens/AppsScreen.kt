package app.flux.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.data.AppSettings
import app.flux.data.db.Net
import app.flux.ui.components.Chip
import app.flux.ui.components.SegmentedControl
import app.flux.ui.components.TabPage
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import app.flux.util.Time
import java.time.LocalDate

val AppRanges = listOf("Today", "7 days", "30 days", "All time")

fun appRangeStart(index: Int, today: LocalDate): Long = when (index) {
    0 -> Time.startOfDay(today)
    1 -> Time.startOfDay(today.minusDays(6))
    2 -> Time.startOfDay(today.minusDays(29))
    else -> 0L
}

@Composable
fun AppsScreen(container: AppContainer, settings: AppSettings, today: LocalDate, onApp: (Int) -> Unit) {
    val c = Flux.colors
    var range by rememberSaveable { mutableIntStateOf(0) }
    var net by rememberSaveable { mutableIntStateOf(-1) }
    val from = appRangeStart(range, today)
    val flow = remember(from, net) { container.database.usage().observeApps(from, Long.MAX_VALUE, net) }
    val all by flow.collectAsStateWithLifecycle(emptyList())
    val known by container.catalog.known.collectAsStateWithLifecycle()
    val apps = all.filter { it.uid !in settings.excludedUids }
    val total = apps.sumOf { it.total }
    val max = apps.firstOrNull()?.total ?: 1L

    TabPage(title = "Apps", subtitle = "Who used your data") {
        item(key = "range") { SegmentedControl(AppRanges, range, { range = it }) }
        item(key = "filter") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("All networks", net == -1) { net = -1 }
                Chip("Mobile data", net == Net.MOBILE) { net = Net.MOBILE }
                Chip("Wi-Fi", net == Net.WIFI) { net = Net.WIFI }
            }
        }
        item(key = "summary") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("${apps.size} apps", style = FluxType.caption, color = c.textSecondary)
                    Text(Format.bytes(total), style = FluxType.bigValue, color = c.textPrimary)
                }
                val bg = apps.sumOf { it.background }
                if (total > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Background", style = FluxType.caption, color = c.textSecondary)
                        Text("${bg * 100 / total}%", style = FluxType.statValue, color = c.textPrimary)
                    }
                }
            }
        }
        if (apps.isEmpty()) {
            item(key = "empty") {
                Text(
                    "No app has used data in this range yet.",
                    style = FluxType.body, color = c.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        items(apps, key = { it.uid }) { a ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.card)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                val bgPct = if (a.total > 0) a.background * 100 / a.total else 0
                AppRow(
                    info = known[a.uid] ?: container.catalog.info(a.uid),
                    total = a.total,
                    share = a.total.toFloat() / max,
                    detail = buildString {
                        append("↓ ${Format.bytes(a.rx)}  ↑ ${Format.bytes(a.tx)}")
                        if (net == -1 && a.mobile > 0 && a.wifi > 0) append("  ·  ${a.mobile * 100 / a.total}% mobile")
                        if (bgPct >= 1) append("  ·  $bgPct% background")
                    },
                    onClick = { onApp(a.uid) },
                    barColor = if (net == Net.WIFI) c.wifi else c.accent,
                )
            }
        }
        item(key = "bottomSpace") { Spacer(Modifier.height(4.dp).size(1.dp)) }
    }
}
