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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flux.data.AppInfo
import app.flux.ui.components.AppIcon
import app.flux.ui.components.FluxCard
import app.flux.ui.components.ShareBar
import app.flux.ui.components.pressable
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.Format
import app.flux.util.rememberHaptics

/** One app in a list: icon, name, share bar, total and a detail line. */
@Composable
fun AppRow(
    info: AppInfo,
    total: Long,
    share: Float,
    detail: String,
    onClick: () -> Unit,
    barColor: Color = Flux.colors.accent,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(info, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.label, style = FluxType.bodyStrong, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(Format.bytes(total), style = FluxType.subhead, color = c.textPrimary)
            }
            Spacer(Modifier.height(5.dp))
            ShareBar(share, barColor, Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Text(detail, style = FluxType.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Two-column grid of small labelled values inside a card. */
@Composable
fun StatGrid(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val c = Flux.colors
    FluxCard(modifier.fillMaxWidth(), padding = 18.dp) {
        items.chunked(2).forEachIndexed { i, row ->
            if (i > 0) Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = FluxType.caption, color = c.textSecondary)
                        Spacer(Modifier.height(2.dp))
                        Text(value, style = FluxType.statValue.copy(fontSize = FluxType.title.fontSize), color = c.textPrimary, maxLines = 1)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
