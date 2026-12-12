package app.flux.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxMotion
import app.flux.ui.theme.FluxType
import app.flux.util.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

/** iOS-style switch with a springy thumb and a toggle haptic. */
@Composable
fun FluxSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Flux.colors.accent,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val progress by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "switch",
    )
    Box(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(lerp(c.fillMuted, accent, progress.coerceIn(0f, 1f)))
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                haptics.toggle(!checked)
                onCheckedChange(!checked)
            }
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset((20.dp.toPx() * progress).roundToInt(), 0) }
                .size(27.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

/** Stepped slider: a crisp tick on every step. */
@Composable
fun FluxSlider(
    value: Int,
    range: IntRange,
    step: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Flux.colors.accent,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    var widthPx by remember { mutableFloatStateOf(1f) }
    val currentValue by rememberUpdatedState(value)
    val onChange by rememberUpdatedState(onValueChange)

    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction by animateFloatAsState(
        (value - range.first) / span.toFloat(),
        spring(dampingRatio = 0.9f, stiffness = 900f),
        label = "slider",
    )

    fun valueAt(x: Float): Int {
        val f = (x / widthPx).coerceIn(0f, 1f)
        val raw = range.first + f * span
        return ((raw / step).roundToInt() * step).coerceIn(range.first, range.last)
    }

    fun emit(x: Float) {
        val v = valueAt(x)
        if (v != currentValue) {
            haptics.segment()
            onChange(v)
        }
    }

    val thumb = 28.dp
    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(range, step) { detectTapGestures { emit(it.x) } }
            .pointerInput(range, step) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    emit(change.position.x)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.fillMuted))
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(accent))
        Box(
            Modifier
                .offset { IntOffset(((widthPx - thumb.toPx()) * fraction).roundToInt(), 0) }
                .size(thumb)
                .shadow(4.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

data class TabItem(val label: String, val icon: Int)

/**
 * Floating Liquid Glass–style tab bar. The selection pill glides between tabs on a
 * spring and stretches slightly while travelling, then settles.
 */
@Composable
fun GlassTabBar(
    tabs: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    sideIcon: Int,
    onSide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val position by animateFloatAsState(
        selected.toFloat(),
        spring(dampingRatio = 0.78f, stiffness = 380f),
        label = "tabPosition",
    )

    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(64.dp)
                .glassSurface(CircleShape),
        ) {
            val tabWidth = maxWidth / tabs.size
            val travel = abs(position - selected).coerceAtMost(1f)
            val stretch = 1f + 0.22f * travel

            Box(
                Modifier
                    .offset { IntOffset((tabWidth * position).roundToPx(), 0) }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .padding(5.dp)
                    .graphicsLayer {
                        scaleX = stretch
                        scaleY = 1f - 0.08f * travel
                    }
                    .clip(CircleShape)
                    .background(c.tabIndicator),
            )

            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, tab ->
                    TabButton(
                        tab = tab,
                        selected = index == selected,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        if (index != selected) {
                            haptics.tick()
                            onSelect(index)
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .size(64.dp)
                .glassSurface(CircleShape)
                .pressable(pressedScale = 0.9f, onPress = { haptics.click() }, onClick = onSide),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(sideIcon), contentDescription = "Live speed", tint = c.textPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun TabButton(tab: TabItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Flux.colors
    val tint by animateColorAsState(if (selected) c.accent else c.textPrimary, label = "tabTint")
    val bump by animateFloatAsState(if (selected) 1f else 0.92f, FluxMotion.lively(), label = "tabBump")
    Column(
        modifier
            .clip(CircleShape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(tab.icon),
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = bump; scaleY = bump },
        )
        Spacer(Modifier.height(3.dp))
        Text(tab.label, style = FluxType.tabLabel, color = tint)
    }
}

/** Round glass button with an icon — used for the quick controls and top bar. */
@Composable
fun GlassIconButton(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    tint: Color = Flux.colors.textPrimary,
    active: Boolean = false,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val bg by animateColorAsState(if (active) c.accent else Color.Transparent, label = "glassBtn")
    val fg by animateColorAsState(if (active) c.onAccent else tint, label = "glassBtnFg")
    Box(
        modifier
            .size(size)
            .glassSurface(CircleShape)
            .background(bg, CircleShape)
            .pressable(pressedScale = 0.9f, onPress = { haptics.click() }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription, tint = fg, modifier = Modifier.size(size * 0.42f))
    }
}

/** iOS-style segmented control with a sliding glass thumb. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    val position by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "seg")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(CircleShape)
            .background(c.fillMuted.copy(alpha = if (c.isDark) 0.7f else 1f))
            .padding(3.dp),
    ) {
        val w = maxWidth / options.size
        Box(
            Modifier
                .offset { IntOffset((w * position).roundToPx(), 0) }
                .width(w)
                .fillMaxHeight()
                .shadow(3.dp, CircleShape)
                .background(if (c.isDark) Color(0xFF636366) else Color.White, CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (i != selected) { haptics.tick(); onSelect(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = FluxType.subhead, color = c.textPrimary)
                }
            }
        }
    }
}
