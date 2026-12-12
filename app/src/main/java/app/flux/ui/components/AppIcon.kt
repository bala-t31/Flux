package app.flux.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flux.data.AppInfo
import app.flux.flux
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Palette = listOf(
    Color(0xFF0A84FF), Color(0xFF30D158), Color(0xFFFF9F0A), Color(0xFFBF5AF2),
    Color(0xFFFF375F), Color(0xFF64D2FF), Color(0xFFFFD60A), Color(0xFF8E8E93),
)

/** The app's real icon, or a soft lettered tile for system/removed entries. */
@Composable
fun AppIcon(info: AppInfo, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, info.packageName, px) {
        value = withContext(Dispatchers.IO) {
            context.flux.catalog.icon(info.packageName, px)?.asImageBitmap()
        }
    }
    val bmp = bitmap
    if (bmp != null && info.kind == AppInfo.Kind.App) {
        Image(bmp, contentDescription = info.label, modifier = modifier.size(size))
    } else {
        val color = when (info.kind) {
            AppInfo.Kind.System -> Color(0xFF8E8E93)
            AppInfo.Kind.Tethering -> Color(0xFFFF9F0A)
            AppInfo.Kind.Removed -> Color(0xFF636366)
            AppInfo.Kind.App -> Palette[(info.label.hashCode() and 0x7fffffff) % Palette.size]
        }
        Box(
            modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when (info.kind) {
                    AppInfo.Kind.System -> "⚙"
                    AppInfo.Kind.Tethering -> "⇄"
                    else -> info.label.take(1).uppercase()
                },
                color = color,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
