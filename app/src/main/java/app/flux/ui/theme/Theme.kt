package app.flux.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ---------- Colors ----------

@Immutable
data class FluxColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val separator: Color,
    val fillMuted: Color,
    val glassFill: Color,
    val glassStroke: Color,
    val glassShadow: Color,
    val tabIndicator: Color,
    val accent: Color,
    val onAccent: Color,
    val warning: Color,
    val danger: Color,
    val calmGlow: Color,
    /** Second series colour (Wi-Fi), always distinct from the accent (mobile data). */
    val wifi: Color = Color(0xFF64D2FF),
)

val LightFlux = FluxColors(
    isDark = false,
    background = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF0B0B0F),
    textSecondary = Color(0xFF6E6E73),
    textTertiary = Color(0xFFAEAEB2),
    separator = Color(0x14000000),
    fillMuted = Color(0xFFE9E9EB),
    glassFill = Color(0xC7FFFFFF),
    glassStroke = Color(0xB3FFFFFF),
    glassShadow = Color(0x33000000),
    tabIndicator = Color(0x14000000),
    accent = Color(0xFF1FA347),
    onAccent = Color.White,
    warning = Color(0xFFFF9500),
    danger = Color(0xFFFF3B30),
    calmGlow = Color(0xFF7D8FB3),
)

val DarkFlux = FluxColors(
    isDark = true,
    background = Color(0xFF000000),
    card = Color(0xFF141416),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF8E8E93),
    textTertiary = Color(0xFF48484A),
    separator = Color(0x1FFFFFFF),
    fillMuted = Color(0xFF39393D),
    glassFill = Color(0xB82C2C2E),
    glassStroke = Color(0x40FFFFFF),
    glassShadow = Color(0x80000000),
    tabIndicator = Color(0x29FFFFFF),
    accent = Color(0xFF32D74B),
    onAccent = Color(0xFF03140A),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
    calmGlow = Color(0xFF4A5A7A),
)

val LocalFluxColors = staticCompositionLocalOf { LightFlux }

/** Accent choices. Each has a bright dark-mode tone and a deeper light-mode tone. */
data class AccentOption(val name: String, val dark: Color, val light: Color)

val AccentOptions = listOf(
    AccentOption("Flux", Color(0xFF0A84FF), Color(0xFF007AFF)),
    AccentOption("Mint", Color(0xFF32D74B), Color(0xFF1FA347)),
    AccentOption("Crimson", Color(0xFFFF3B47), Color(0xFFE0192B)),
    AccentOption("Solar", Color(0xFFFFC21A), Color(0xFFD99A00)),
    AccentOption("Violet", Color(0xFFBF5AF2), Color(0xFF9F44D3)),
    AccentOption("Ice", Color(0xFF64D2FF), Color(0xFF0A95C8)),
    AccentOption("Titanium", Color(0xFFE5E5EA), Color(0xFF3A3A3C)),
)

object Flux {
    val colors: FluxColors
        @Composable @ReadOnlyComposable get() = LocalFluxColors.current
}

// ---------- Type ----------
// System font (Google Sans / Roboto) with tight tracking and tabular numbers so
// digits never jitter as they change. Drop Inter into res/font later if wanted.

object FluxType {
    private const val TABULAR = "tnum"

    val heroThin = TextStyle(fontSize = 112.sp, lineHeight = 112.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-6).sp, fontFeatureSettings = TABULAR)
    val label = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
    val hero = TextStyle(fontSize = 80.sp, lineHeight = 84.sp, fontWeight = FontWeight.Bold, letterSpacing = (-3.5).sp, fontFeatureSettings = TABULAR)
    val clock = TextStyle(fontSize = 120.sp, lineHeight = 124.sp, fontWeight = FontWeight.Light, letterSpacing = (-5).sp, fontFeatureSettings = TABULAR)
    val largeTitle = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
    val title = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
    val statValue = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp, fontFeatureSettings = TABULAR)
    val bigValue = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.6).sp, fontFeatureSettings = TABULAR)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.3).sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val subhead = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, fontFeatureSettings = TABULAR)
    val caption = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.05).sp, fontFeatureSettings = TABULAR)
    val tabLabel = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
}

// ---------- Motion ----------
// Everything moves on springs: interruptible, velocity-aware, never "timed".

object FluxMotion {
    /** UI responses: taps, toggles, tab pill. Quick, barely any overshoot. */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 520f)

    /** Large, calm movements: levels filling, cards appearing. */
    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessLow)

    /** A touch of life: press release, selection bump. */
    fun <T> lively(): SpringSpec<T> = spring(dampingRatio = 0.68f, stiffness = 420f)

    /** Press-down: immediate and firm. */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1100f)
}

/** Wi-Fi colour that never clashes with the chosen accent. */
fun wifiFor(accentName: String, dark: Boolean): Color = when (accentName) {
    "Flux", "Ice", "Violet" -> if (dark) Color(0xFF30D158) else Color(0xFF1FA347)
    else -> if (dark) Color(0xFF64D2FF) else Color(0xFF0A95C8)
}

// ---------- Theme ----------

@Composable
fun FluxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentIndex: Int = 0,
    content: @Composable () -> Unit,
) {
    val option = AccentOptions.getOrElse(accentIndex) { AccentOptions[0] }
    val base = if (darkTheme) DarkFlux else LightFlux
    val accent = if (darkTheme) option.dark else option.light
    val colors = base.copy(
        accent = accent,
        onAccent = if (accent.luminance() > 0.55f) Color(0xFF0B0B0F) else Color.White,
        wifi = wifiFor(option.name, darkTheme),
    )
    val scheme = if (darkTheme) {
        darkColorScheme(primary = colors.accent, background = colors.background, surface = colors.card)
    } else {
        lightColorScheme(primary = colors.accent, background = colors.background, surface = colors.card)
    }
    CompositionLocalProvider(LocalFluxColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
