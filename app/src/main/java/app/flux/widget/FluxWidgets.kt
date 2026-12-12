package app.flux.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColor
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.flux.MainActivity
import app.flux.data.Plan
import app.flux.data.db.Net
import app.flux.flux
import app.flux.ui.theme.AccentOptions
import app.flux.ui.theme.wifiFor
import app.flux.util.Format
import app.flux.util.Time

object FluxWidgets {
    suspend fun refreshAll(context: Context) {
        UsageWidget().updateAll(context)
        SpeedWidget().updateAll(context)
    }

    /** Only redraws if a speed widget is actually on the home screen. */
    suspend fun refreshSpeed(context: Context) {
        val ids = GlanceAppWidgetManager(context).getGlanceIds(SpeedWidget::class.java)
        if (ids.isNotEmpty()) SpeedWidget().updateAll(context)
    }
}

private val Primary = ColorProvider(day = Color(0xFF0B0B0F), night = Color(0xFFF5F5F7))
private val Secondary = ColorProvider(day = Color(0xFF6E6E73), night = Color(0xFF98989F))
private val Surface = ColorProvider(day = Color(0xEBFFFFFF), night = Color(0xE01C1C1E))

private data class WidgetData(
    val todayMobile: Long,
    val todayWifi: Long,
    val planUsed: Long,
    val planQuota: Long,
    val planLabel: String,
    val week: List<Pair<String, Long>>,
    val topApps: List<Triple<String, Long, Bitmap?>>,
)

/** Today's usage. Small: ring + total. Medium: + mobile/Wi-Fi and plan. Large: + 7 days and top apps. */
class UsageWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.flux
        val s = c.settings.settings.value
        val option = AccentOptions.getOrElse(s.accent) { AccentOptions[0] }
        val excluded = c.excludedList()
        val today = Time.today()
        val todayStart = Time.startOfDay(today)
        val totals = runCatching { c.database.usage().totals(todayStart, Long.MAX_VALUE, excluded) }.getOrDefault(emptyList())
        val mobile = totals.filter { it.net == Net.MOBILE }.sumOf { it.total }
        val wifi = totals.filter { it.net == Net.WIFI }.sumOf { it.total }

        val period = Plan.period(s)
        val quota = if (period != null) Plan.quotaBytes(s) else 0L
        val planUsed = if (period != null) {
            runCatching { c.database.usage().totals(period.first, period.second, excluded) }.getOrDefault(emptyList())
                .filter { it.net == Net.MOBILE }.sumOf { it.total }
        } else 0L

        val weekStart = Time.startOfDay(today.minusDays(6))
        val slots = runCatching { c.database.usage().slots(weekStart, Long.MAX_VALUE, excluded) }.getOrDefault(emptyList())
        val byDay = slots.groupBy { Time.toDate(it.start) }.mapValues { e -> e.value.sumOf { it.bytes } }
        val week = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            Format.dayLetter(d) to (byDay[d] ?: 0L)
        }
        val apps = runCatching { c.database.usage().apps(todayStart, Long.MAX_VALUE, -1) }.getOrDefault(emptyList())
            .filter { it.uid !in s.excludedUids }
            .take(3)
            .map { a ->
                val info = c.catalog.info(a.uid)
                Triple(info.label, a.total, c.catalog.icon(info.packageName, 72))
            }

        val data = WidgetData(
            todayMobile = mobile, todayWifi = wifi,
            planUsed = planUsed, planQuota = quota,
            planLabel = if (quota > 0) "${Format.bytes((quota - planUsed).coerceAtLeast(0))} left" else "No plan set",
            week = week, topApps = apps,
        )
        val accent = option.dark
        val wifiColor = wifiFor(option.name, true)
        val ring = if (quota > 0) {
            ringBitmap(listOf((planUsed.toFloat() / quota).coerceIn(0f, 1f) to accent.toArgb()))
        } else {
            val total = (mobile + wifi).coerceAtLeast(1)
            ringBitmap(listOf(mobile.toFloat() / total to accent.toArgb(), wifi.toFloat() / total to wifiColor.toArgb()))
        }
        val bars = barsBitmap(week.map { it.second }, accent.toArgb())
        provideContent {
            UsageBody(data, ColorProvider(day = option.light, night = option.dark), ColorProvider(day = wifiFor(option.name, false), night = wifiColor), ring, bars)
        }
    }

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 250.dp)
    }
}

class UsageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UsageWidget()
}

@Composable
private fun UsageBody(d: WidgetData, accent: GlanceColor, wifi: GlanceColor, ring: Bitmap, bars: Bitmap) {
    val size = LocalSize.current
    val wide = size.width >= 250.dp
    val tall = size.height >= 250.dp
    val (value, unit) = Format.split(d.todayMobile + d.todayWifi)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(26.dp)
            .background(Surface)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
    ) {
        if (!wide) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(40.dp))
                Spacer(GlanceModifier.defaultWeight())
                Text("TODAY", style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = TextStyle(color = Primary, fontSize = 30.sp, fontWeight = FontWeight.Bold))
                    Text(" $unit", style = TextStyle(color = Secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                }
                Text(d.planLabel, style = TextStyle(color = Secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(82.dp))
                    }
                    Spacer(GlanceModifier.width(14.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text("FLUX · TODAY", style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(value, style = TextStyle(color = Primary, fontSize = 28.sp, fontWeight = FontWeight.Bold))
                            Text(" $unit", style = TextStyle(color = Secondary, fontSize = 13.sp))
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Row {
                            Stat("Mobile", Format.bytes(d.todayMobile), accent)
                            Spacer(GlanceModifier.width(14.dp))
                            Stat("Wi-Fi", Format.bytes(d.todayWifi), wifi)
                        }
                        Text(d.planLabel, style = TextStyle(color = Secondary, fontSize = 11.sp), maxLines = 1)
                    }
                }
                if (tall) {
                    Spacer(GlanceModifier.height(12.dp))
                    Text("LAST 7 DAYS", style = TextStyle(color = Secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.height(4.dp))
                    Image(ImageProvider(bars), contentDescription = null, modifier = GlanceModifier.fillMaxWidth().height(54.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        d.week.forEach { (letter, _) ->
                            Text(letter, style = TextStyle(color = Secondary, fontSize = 10.sp), modifier = GlanceModifier.defaultWeight())
                        }
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    d.topApps.forEach { (label, bytes, icon) ->
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (icon != null) Image(ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                            Spacer(GlanceModifier.width(8.dp))
                            Text(label, style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(Format.bytes(bytes), style = TextStyle(color = Secondary, fontSize = 12.sp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: GlanceColor) {
    Column {
        Text(label, style = TextStyle(color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold))
        Text(value, style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    }
}

/** Live download/upload speed. Refreshed every few seconds while the screen is on. */
class SpeedWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.flux
        val sp = c.meter.speed.value
        val option = AccentOptions.getOrElse(c.settings.settings.value.accent) { AccentOptions[0] }
        val accent = ColorProvider(day = option.light, night = option.dark)
        val wifi = ColorProvider(day = wifiFor(option.name, false), night = wifiFor(option.name, true))
        val link = c.meter.link().label
        provideContent {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .appWidgetBackground()
                    .cornerRadius(26.dp)
                    .background(Surface)
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(14.dp),
            ) {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Text(link.uppercase(), style = TextStyle(color = Secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.defaultWeight())
                    SpeedLine("↓", sp.down, accent)
                    Spacer(GlanceModifier.height(4.dp))
                    SpeedLine("↑", sp.up, wifi)
                }
            }
        }
    }
}

class SpeedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpeedWidget()
}

@Composable
private fun SpeedLine(arrow: String, bps: Long, color: GlanceColor) {
    val (v, u) = Format.speedSplit(bps)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(arrow, style = TextStyle(color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(4.dp))
        Text(v, style = TextStyle(color = Primary, fontSize = 24.sp, fontWeight = FontWeight.Bold))
        Text(" $u", style = TextStyle(color = Secondary, fontSize = 11.sp))
    }
}

private fun ringBitmap(parts: List<Pair<Float, Int>>): Bitmap {
    val size = 240
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val stroke = 26f
    val rect = RectF(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2)
    canvas.drawArc(rect, 0f, 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; color = 0x33888888
    })
    var start = -90f
    for ((fraction, color) in parts) {
        val sweep = 360f * fraction.coerceIn(0f, 1f)
        if (sweep <= 0.5f) continue
        canvas.drawArc(rect, start, sweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; this.color = color
        })
        start += sweep
    }
    return bmp
}

private fun barsBitmap(values: List<Long>, color: Int): Bitmap {
    val w = 700
    val h = 150
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val slot = w / values.size.coerceAtLeast(1).toFloat()
    val barW = slot * 0.5f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    values.forEachIndexed { i, v ->
        val bh = (v.toFloat() / max * (h - 8)).coerceAtLeast(8f)
        val left = i * slot + (slot - barW) / 4f
        paint.color = if (i == values.lastIndex) color else (color and 0x00FFFFFF) or (0x88 shl 24)
        canvas.drawRoundRect(RectF(left, h - bh, left + barW, h.toFloat()), barW / 2, barW / 2, paint)
    }
    return bmp
}
