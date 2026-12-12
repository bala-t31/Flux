package app.flux.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxMotion
import app.flux.ui.theme.FluxType
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One bar: bottom segment (mobile) and top segment (Wi-Fi). */
data class Bar(val a: Long, val b: Long = 0) {
    val total: Long get() = a + b
}

/**
 * Stacked bar chart with rounded caps. Bars grow in on first show; tap a bar to select it
 * (the others dim). Labels are shown under every [labelEvery]-th bar.
 */
@Composable
fun BarChart(
    bars: List<Bar>,
    labels: List<String>,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    labelEvery: Int = 1,
    height: Dp = 160.dp,
    highlight: Int? = null,
) {
    val c = Flux.colors
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, FluxMotion.smooth()) }
    val max = (bars.maxOfOrNull { it.total } ?: 0L).coerceAtLeast(1L)

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(bars.size, selected, onSelect != null) {
                    val select = onSelect ?: return@pointerInput
                    detectTapGestures { pos ->
                        if (bars.isEmpty()) return@detectTapGestures
                        val i = (pos.x / (size.width / bars.size.toFloat())).toInt().coerceIn(0, bars.lastIndex)
                        select(if (selected == i) null else i)
                    }
                },
        ) {
            if (bars.isEmpty()) return@Canvas
            // Guides at 50% and 100% of the max.
            for (g in listOf(0f, 0.5f, 1f)) {
                val y = size.height * (1f - g)
                drawLine(c.separator, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            val slot = size.width / bars.size
            val barW = (slot * 0.62f).coerceAtMost(26.dp.toPx())
            val r = CornerRadius(barW / 2f)
            bars.forEachIndexed { i, bar ->
                val dim = (selected != null && selected != i)
                val alpha = if (dim) 0.32f else 1f
                val left = i * slot + (slot - barW) / 2f
                val total = bar.total.toFloat() / max * size.height * grow.value
                if (bar.total <= 0) {
                    drawRoundRect(c.fillMuted.copy(alpha = 0.6f), Offset(left, size.height - 3.dp.toPx()), Size(barW, 3.dp.toPx()), r)
                    return@forEachIndexed
                }
                val h = total.coerceAtLeast(barW.coerceAtMost(6.dp.toPx()))
                val aH = h * (bar.a.toFloat() / bar.total)
                val top = size.height - h
                // Draw full bar in B, then A on the bottom, clipped by a rounded shape.
                val path = Path().apply {
                    addRoundRect(RoundRect(left, top, left + barW, size.height, r))
                }
                val ca = if (highlight == i) colorA else colorA.copy(alpha = alpha)
                val cb = if (highlight == i) colorB else colorB.copy(alpha = alpha)
                clipPath(path) {
                    drawRect(cb, Offset(left, top), Size(barW, h - aH + 0.5f))
                    drawRect(
                        Brush.verticalGradient(listOf(ca, ca.copy(alpha = ca.alpha * 0.78f)), startY = size.height - aH, endY = size.height),
                        Offset(left, size.height - aH), Size(barW, aH),
                    )
                }
            }
        }
        if (labels.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, label ->
                    Text(
                        if (i % labelEvery == 0) label else "",
                        style = FluxType.tabLabel,
                        color = if (selected == i) c.textPrimary else c.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * GitHub-style calendar: one square per day, columns are weeks (Mon→Sun top to bottom),
 * the newest week on the right. Tap a square to open that day.
 */
@Composable
fun HeatmapCalendar(
    values: Map<LocalDate, Long>,
    end: LocalDate,
    weeks: Int,
    color: Color,
    modifier: Modifier = Modifier,
    onTap: (LocalDate) -> Unit,
) {
    val c = Flux.colors
    val max = (values.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    // Align so the last column holds the week containing `end`.
    val endCol = end.plusDays((7 - end.dayOfWeek.value).toLong()) // Sunday of that week
    val first = endCol.minusDays(weeks * 7L - 1)
    Canvas(
        modifier.pointerInput(weeks, end) {
            detectTapGestures { pos ->
                val cell = size.width / weeks.toFloat()
                val col = (pos.x / cell).toInt().coerceIn(0, weeks - 1)
                val row = (pos.y / cell).toInt().coerceIn(0, 6)
                val d = first.plusDays(col * 7L + row)
                if (!d.isAfter(end)) onTap(d)
            }
        },
    ) {
        val cell = size.width / weeks
        val gap = cell * 0.16f
        val r = CornerRadius(cell * 0.24f)
        for (col in 0 until weeks) for (row in 0 until 7) {
            val d = first.plusDays(col * 7L + row)
            if (d.isAfter(end)) continue
            val v = values[d] ?: 0L
            val f = v.toFloat() / max
            val fill = if (v <= 0) c.fillMuted.copy(alpha = if (c.isDark) 0.55f else 0.9f)
            else color.copy(alpha = 0.22f + 0.78f * f)
            drawRoundRect(fill, Offset(col * cell + gap / 2, row * cell + gap / 2), Size(cell - gap, cell - gap), r)
        }
    }
}

/** Two smooth lines (download / upload) for the live screen. */
@Composable
fun LiveGraph(down: List<Float>, up: List<Float>, colorDown: Color, colorUp: Color, modifier: Modifier = Modifier) {
    val c = Flux.colors
    Canvas(modifier) {
        drawLine(c.separator, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        val top = ((down + up).maxOrNull() ?: 0f).coerceAtLeast(1f) * 1.15f
        fun line(values: List<Float>, color: Color, fill: Boolean) {
            if (values.size < 2) return
            val step = size.width / (90 - 1)
            val offset = size.width - step * (values.size - 1)
            val pts = values.mapIndexed { i, v -> Offset(offset + i * step, size.height - v / top * size.height) }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) {
                    val p0 = pts[i - 1]; val p1 = pts[i]; val mid = (p0.x + p1.x) / 2f
                    cubicTo(mid, p0.y, mid, p1.y, p1.x, p1.y)
                }
            }
            if (fill) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(pts.last().x, size.height)
                    lineTo(pts.first().x, size.height)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f))))
            }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(color, 4.dp.toPx(), pts.last())
        }
        line(up, colorUp, false)
        line(down, colorDown, true)
    }
}

/** Ring made of up to two segments. */
@Composable
fun SplitRing(
    a: Float,
    b: Float,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier,
    width: Dp = 14.dp,
) {
    val c = Flux.colors
    val fa by animateFloatAsState(a.coerceIn(0f, 1f), FluxMotion.smooth(), label = "ringA")
    val fb by animateFloatAsState(b.coerceIn(0f, 1f), FluxMotion.smooth(), label = "ringB")
    Canvas(modifier) {
        val stroke = width.toPx()
        val inset = stroke / 2f
        val arc = Size(size.width - stroke, size.height - stroke)
        drawArc(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
        if (fb > 0.004f) drawArc(colorB, -90f + 360f * fa, 360f * fb, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        if (fa > 0.004f) drawArc(colorA, -90f, 360f * fa, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** Speedometer arc for the speed test (log scale up to 1 Gbps). */
@Composable
fun Gauge(mbps: Double, color: Color, modifier: Modifier = Modifier) {
    val c = Flux.colors
    val target = (kotlin.math.log10(mbps.coerceAtLeast(0.0) + 1.0) / 3.0).toFloat().coerceIn(0f, 1f)
    val f by animateFloatAsState(target, FluxMotion.lively(), label = "gauge")
    Canvas(modifier) {
        val stroke = 16.dp.toPx()
        val inset = stroke / 2f
        val arc = Size(size.width - stroke, size.width - stroke)
        val start = 135f
        val sweep = 270f
        drawArc(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f), start, sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(
            Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f))),
            start, sweep * f, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round),
        )
        // Ticks for 1, 10, 100, 1000 Mbps.
        val center = Offset(size.width / 2f, size.width / 2f)
        val rOuter = size.width / 2f - stroke * 1.6f
        for (t in 0..3) {
            val angle = (start + sweep * t / 3f) * PI.toFloat() / 180f
            val p1 = Offset(center.x + cos(angle) * rOuter, center.y + sin(angle) * rOuter)
            val p2 = Offset(center.x + cos(angle) * (rOuter - 8.dp.toPx()), center.y + sin(angle) * (rOuter - 8.dp.toPx()))
            drawLine(c.textTertiary, p1, p2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Thin horizontal share bar used in app lists. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val c = Flux.colors
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), FluxMotion.smooth(), label = "share")
    Canvas(modifier.height(5.dp).padding(0.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f), cornerRadius = r)
        if (f > 0f) drawRoundRect(color, size = Size((size.width * f).coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}
