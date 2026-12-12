package app.flux.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flux.R
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.rememberHaptics

/** Standard tab page: large title, optional trailing buttons, room for the floating tab bar. */
@Composable
fun TabPage(
    title: String,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val insets = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 14.dp,
            bottom = insets.calculateBottomPadding() + 110.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (subtitle != null) Text(subtitle.uppercase(), style = FluxType.label, color = Flux.colors.textSecondary)
                    Text(title, style = FluxType.largeTitle, color = Flux.colors.textPrimary)
                }
                trailing()
            }
        }
        content()
    }
}

/** Full-screen sheet that slides over the tabs (day details, app details, settings pages). */
@Composable
fun SheetPage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val c = Flux.colors
    val insets = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .clickable(remember { MutableInteractionSource() }, indication = null) { },
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 12.dp,
            bottom = insets.calculateBottomPadding() + 40.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "sheetTop") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                GlassIconButton(R.drawable.ic_chevron_left, "Back", onBack, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    if (subtitle != null) Text(subtitle, style = FluxType.caption, color = c.textSecondary, maxLines = 1)
                    Text(title, style = FluxType.title.copy(fontSize = 26.sp, lineHeight = 30.sp), color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        content()
    }
}

@Composable
fun CardTitle(title: String, modifier: Modifier = Modifier, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = FluxType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = FluxType.subhead,
                color = if (onTrailing != null) c.accent else c.textSecondary,
                modifier = if (onTrailing != null) Modifier.pressable(onPress = { haptics.click() }, onClick = onTrailing) else Modifier,
            )
        }
    }
}

@Composable
fun Label(text: String) {
    Text(text, style = FluxType.label, color = Flux.colors.textSecondary, modifier = Modifier.padding(start = 8.dp, top = 10.dp))
}

@Composable
fun RowDivider(start: androidx.compose.ui.unit.Dp = 18.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(1.dp).background(Flux.colors.separator))
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Flux.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = FluxType.body, color = c.textPrimary)
            if (subtitle != null) Text(subtitle, style = FluxType.caption, color = c.textSecondary)
        }
        FluxSwitch(checked, onChange)
    }
}

@Composable
fun ActionRow(title: String, subtitle: String? = null, value: String? = null, accent: Boolean = false, onClick: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = FluxType.body, color = if (accent) c.accent else c.textPrimary)
            if (subtitle != null) Text(subtitle, style = FluxType.caption, color = c.textSecondary)
        }
        if (value != null) Text(value, style = FluxType.subhead, color = c.textSecondary)
        Spacer(Modifier.width(6.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = c.textTertiary, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun SliderRow(title: String, value: Int, range: IntRange, step: Int, enabled: Boolean, suffix: String = "%", onChange: (Int) -> Unit) {
    val c = Flux.colors
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, label = "sliderRow")
    Column(Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }.padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row {
            Text(title, style = FluxType.body, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text("$value$suffix", style = FluxType.subhead, color = c.textSecondary)
        }
        FluxSlider(value, range, step, { if (enabled) onChange(it) })
    }
}

/** Big accent button. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = Flux.colors.accent, textColor: Color = Flux.colors.onAccent, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier
            .fillMaxWidth()
            .pressable(onPress = { haptics.confirm() }, onClick = onClick)
            .clip(CircleShape)
            .background(color)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FluxType.bodyStrong, color = textColor)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Box(
        modifier
            .fillMaxWidth()
            .pressable(onPress = { haptics.click() }, onClick = onClick)
            .clip(CircleShape)
            .background(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f))
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FluxType.bodyStrong, color = c.textPrimary)
    }
}

/** Small selectable chip. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Box(
        Modifier
            .pressable(pressedScale = 0.94f, onPress = { haptics.tick() }, onClick = onClick)
            .clip(CircleShape)
            .background(if (selected) c.accent else c.card)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, style = FluxType.subhead, color = if (selected) c.onAccent else c.textPrimary)
    }
}

/** Legend dot + label. */
@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = FluxType.caption, color = Flux.colors.textSecondary)
    }
}

/** Banner card with an icon, text and an action. */
@Composable
fun Banner(icon: Int, title: String, text: String, action: String, color: Color = Flux.colors.accent, onClick: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onClick)
            .clip(RoundedCornerShape(24.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = FluxType.bodyStrong, color = c.textPrimary)
            Text(text, style = FluxType.caption, color = c.textSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(action, style = FluxType.subhead, color = color)
    }
}

