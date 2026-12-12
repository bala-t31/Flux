package app.flux.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flux.AppContainer
import app.flux.data.Link
import app.flux.data.TestPhase
import app.flux.ui.components.CardTitle
import app.flux.ui.components.FluxCard
import app.flux.ui.components.Gauge
import app.flux.ui.components.LegendDot
import app.flux.ui.components.LiveGraph
import app.flux.ui.components.PrimaryButton
import app.flux.ui.components.RowDivider
import app.flux.ui.components.SecondaryButton
import app.flux.ui.components.SheetPage
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Live speed graph and a speed test with saved history. */
@Composable
fun LiveScreen(container: AppContainer, onBack: () -> Unit) {
    val c = Flux.colors
    val speed by container.meter.speed.collectAsStateWithLifecycle()
    val history by container.meter.history.collectAsStateWithLifecycle()
    val session by container.meter.sessionBytes.collectAsStateWithLifecycle()
    val test by container.speedTest.state.collectAsStateWithLifecycle()
    val pastFlow = remember { container.database.speedTests().observeRecent(20) }
    val past by pastFlow.collectAsStateWithLifecycle(emptyList())

    // Sample every second while this screen is open (the service also samples).
    LaunchedEffect(Unit) {
        while (isActive) {
            container.meter.sample()
            delay(1_000)
        }
    }

    SheetPage(title = "Live", subtitle = speed.link.label, onBack = onBack) {
        item(key = "now") {
            FluxCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                Row {
                    SpeedBlock("Download", speed.down, c.accent, Modifier.weight(1f))
                    SpeedBlock("Upload", speed.up, c.wifi, Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                LiveGraph(
                    down = history.map { it.down.toFloat() },
                    up = history.map { it.up.toFloat() },
                    colorDown = c.accent, colorUp = c.wifi,
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(c.accent, "Download")
                    LegendDot(c.wifi, "Upload")
                    Spacer(Modifier.weight(1f))
                    Text("last 90 s", style = FluxType.caption, color = c.textTertiary)
                }
            }
        }
        item(key = "session") {
            StatGrid(
                listOf(
                    "Mobile since opened" to Format.bytes(session.first),
                    "Other since opened" to Format.bytes(session.second),
                ),
            )
        }
        item(key = "test") {
            FluxCard(Modifier.fillMaxWidth(), padding = 20.dp) {
                CardTitle("Speed test", trailing = test.phase.label)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 40.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    val shown = when (test.phase) {
                        TestPhase.Download, TestPhase.Upload -> test.liveMbps
                        TestPhase.Done -> test.downMbps
                        else -> 0.0
                    }
                    Gauge(shown, if (test.phase == TestPhase.Upload) c.wifi else c.accent, Modifier.fillMaxWidth().aspectRatio(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Format.mbps(shown), style = FluxType.bigValue, color = c.textPrimary)
                        Text("Mbps", style = FluxType.subhead, color = c.textSecondary)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    ResultCell("Ping", if (test.pingMs > 0) "${test.pingMs} ms" else "—", Modifier.weight(1f))
                    ResultCell("Download", if (test.downMbps > 0) "${Format.mbps(test.downMbps)} Mbps" else "—", Modifier.weight(1f))
                    ResultCell("Upload", if (test.upMbps > 0) "${Format.mbps(test.upMbps)} Mbps" else "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                val running = test.phase == TestPhase.Ping || test.phase == TestPhase.Download || test.phase == TestPhase.Upload
                if (running) {
                    SecondaryButton("Stop") { container.speedTest.cancel() }
                } else {
                    PrimaryButton(if (test.phase == TestPhase.Done) "Test again" else "Start test") {
                        val label = when (speed.link) {
                            Link.Wifi -> "Wi-Fi" + (container.wifi.currentSsid()?.let { " · $it" } ?: "")
                            Link.Mobile -> "Mobile data"
                            Link.Other -> "Other"
                            Link.None -> "Offline"
                        }
                        container.speedTest.start(label)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (speed.link == Link.Mobile) "Uses about 20–80 MB of mobile data, depending on your speed." else "Uses about 20–80 MB, depending on your speed.",
                    style = FluxType.caption, color = c.textTertiary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (past.isNotEmpty()) {
            item(key = "pastTitle") { app.flux.ui.components.Label("PAST TESTS") }
            item(key = "past") {
                FluxCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                    past.forEachIndexed { i, r ->
                        if (i > 0) RowDivider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.network, style = FluxType.bodyStrong, color = c.textPrimary, maxLines = 1)
                                Text(Format.dateTime(r.time), style = FluxType.caption, color = c.textSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("↓ ${Format.mbps(r.downMbps)}  ↑ ${Format.mbps(r.upMbps)}", style = FluxType.subhead, color = c.textPrimary)
                                Text("${r.pingMs} ms ping", style = FluxType.caption, color = c.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedBlock(label: String, bps: Long, color: Color, modifier: Modifier) {
    val c = Flux.colors
    val (v, u) = Format.speedSplit(bps)
    Column(modifier) {
        Text(label.uppercase(), style = FluxType.label, color = color)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v, style = FluxType.bigValue, color = c.textPrimary)
            Spacer(Modifier.width(4.dp))
            Text(u, style = FluxType.subhead, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

@Composable
private fun ResultCell(label: String, value: String, modifier: Modifier) {
    val c = Flux.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = FluxType.caption, color = c.textSecondary)
        Text(value, style = FluxType.subhead, color = c.textPrimary, maxLines = 1)
    }
}
