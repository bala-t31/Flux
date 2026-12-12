package app.flux.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxMotion
import app.flux.ui.theme.FluxType

/** iOS-style press: scales down instantly, springs back with a little life. No ripple. */
fun Modifier.pressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onPress: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) FluxMotion.press() else FluxMotion.lively(),
        label = "pressScale",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            onPress?.invoke()
            onClick()
        }
}

/** Floating glass material for the tab bar and round buttons. */
fun Modifier.glassSurface(shape: Shape): Modifier = composed {
    val c = Flux.colors
    this
        .shadow(elevation = 14.dp, shape = shape, clip = false, ambientColor = c.glassShadow, spotColor = c.glassShadow)
        .clip(shape)
        .background(c.glassFill)
        .border(
            BorderStroke(
                1.dp,
                Brush.verticalGradient(listOf(c.glassStroke, c.glassStroke.copy(alpha = 0.04f))),
            ),
            shape,
        )
}

@Composable
fun FluxCard(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Flux.colors.card)
            .padding(padding),
        content = content,
    )
}

/** Digits roll up or down individually, like a mechanical counter. */
@Composable
fun RollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier) {
        text.forEachIndexed { index, char ->
            // Key from the right so "9" → "10" rolls the units digit, not the whole number.
            key(text.length - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)) { h -> if (up) h else -h } +
                            fadeIn(tween(160))) togetherWith
                            (slideOutVertically(spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)) { h -> if (up) -h else h } +
                                fadeOut(tween(120))) using SizeTransform(clip = true)
                    },
                    label = "digit",
                ) { c ->
                    Text(c.toString(), style = style, color = color)
                }
            }
        }
    }
}

/** Soft colored light behind the content — gives the glass something to refract. */
@Composable
fun AmbientBackground(
    glow: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Flux.colors
    val animated by animateColorAsState(glow, tween(900), label = "glow")
    val strength = if (c.isDark) 0.34f else 0.22f
    Box(
        modifier
            .background(c.background)
            .drawBehind {
                val main = Offset(size.width * 0.15f, size.height * 0.06f)
                val r1 = size.width * 1.0f
                drawCircle(
                    Brush.radialGradient(listOf(animated.copy(alpha = strength), Color.Transparent), main, r1),
                    radius = r1, center = main,
                )
                val second = Offset(size.width * 0.95f, size.height * 0.22f)
                val r2 = size.width * 0.7f
                drawCircle(
                    Brush.radialGradient(listOf(animated.copy(alpha = strength * 0.55f), Color.Transparent), second, r2),
                    radius = r2, center = second,
                )
            },
        content = content,
    )
}

@Composable
fun StatTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Flux.colors.textPrimary,
    footnote: String? = null,
) {
    val c = Flux.colors
    val color by animateColorAsState(valueColor, tween(400), label = "statColor")
    FluxCard(modifier, padding = 16.dp) {
        Text(label, style = FluxType.caption, color = c.textSecondary)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = FluxType.statValue, color = color)
            if (unit.isNotEmpty()) {
                Text(
                    " $unit",
                    style = FluxType.subhead,
                    color = c.textSecondary,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
        if (footnote != null) {
            Spacer(Modifier.height(4.dp))
            Text(footnote, style = FluxType.caption, color = c.textTertiary)
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: Int? = null) {
    Row(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.size(4.dp))
        }
        Text(text, style = FluxType.caption, color = color)
    }
}

@Composable
fun IconBadge(icon: Int, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = FluxType.caption,
        color = Flux.colors.textSecondary,
        modifier = modifier.padding(start = 6.dp, top = 8.dp),
    )
}
