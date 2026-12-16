package com.mohitkyadav.whybvg.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.mohitkyadav.whybvg.core.Line

/** Colours Material doesn't have: the board's LED countdown, delays and the disruption card. */
@Immutable
data class TransitColors(
    val led: Color,
    val early: Color,
    val late: Color,
    val veryLate: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

private val LightTransit = TransitColors(
    led = Color(0xFFB45309),
    early = Color(0xFF16A34A),
    late = Color(0xFFB45309),
    veryLate = Color(0xFFDC2626),
    warningContainer = Color(0xFFFDF3DC),
    onWarningContainer = Color(0xFF7C4A03),
)

private val DarkTransit = TransitColors(
    led = Color(0xFFFFB000),
    early = Color(0xFF4ADE80),
    late = Color(0xFFFBBF24),
    veryLate = Color(0xFFF87171),
    warningContainer = Color(0xFF2A2112),
    onWarningContainer = Color(0xFFFCD34D),
)

val LocalTransitColors = staticCompositionLocalOf { LightTransit }

/** BVG yellow, for phones without dynamic colour (before Android 12). */
private val LightFallback = lightColorScheme(
    primary = Color(0xFF6A5F00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0D722),
    onPrimaryContainer = Color(0xFF201C00),
    secondary = Color(0xFF645F41),
    secondaryContainer = Color(0xFFEBE3BD),
    onSecondaryContainer = Color(0xFF1F1C05),
    tertiary = Color(0xFF406652),
    background = Color(0xFFFFF9EB),
    surface = Color(0xFFFFF9EB),
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFFF0D722),
    onPrimary = Color(0xFF373100),
    primaryContainer = Color(0xFF504700),
    onPrimaryContainer = Color(0xFFFFE94A),
    secondary = Color(0xFFCFC7A2),
    secondaryContainer = Color(0xFF4C472B),
    onSecondaryContainer = Color(0xFFEBE3BD),
    tertiary = Color(0xFFA7D0B7),
    background = Color(0xFF15130B),
    surface = Color(0xFF15130B),
)

@Composable
fun WhyBvgTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkFallback
        else -> LightFallback
    }
    CompositionLocalProvider(LocalTransitColors provides if (dark) DarkTransit else LightTransit) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** BVG/VBB product colours; all dark enough for white text on top. */
fun productColor(product: String?): Color = when (product) {
    "suburban" -> Color(0xFF007734)
    "subway" -> Color(0xFF115D91)
    "tram" -> Color(0xFFBE1414)
    "bus" -> Color(0xFFA5037B)
    "ferry" -> Color(0xFF0080BA)
    "express" -> Color(0xFF5F6062)
    "regional" -> Color(0xFFE3000F)
    else -> Color(0xFF3F3F46)
}

fun productHex(product: String?): String = when (product) {
    "suburban" -> "#007734"
    "subway" -> "#115D91"
    "tram" -> "#BE1414"
    "bus" -> "#A5037B"
    "ferry" -> "#0080BA"
    "express" -> "#5F6062"
    "regional" -> "#E3000F"
    else -> "#3F3F46"
}

fun hexColor(hex: String?): Color? {
    val s = hex?.trim()?.removePrefix("#") ?: return null
    val full = if (s.length == 3) s.map { "$it$it" }.joinToString("") else s
    if (full.length != 6) return null
    val v = full.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or v)
}

/**
 * Badge colours (text, background): the official ones for S- and U-Bahn lines,
 * so they always match the icons; else the line's colour from the API, else
 * its product colour.
 */
val Line.badgeColors: Pair<Color, Color>
    get() {
        LineIcon.of(this)?.let { icon ->
            val bg = hexColor(icon.background)
            val fg = hexColor(icon.foreground)
            if (bg != null && fg != null) return fg to bg
        }
        val bg = hexColor(color?.bg)
        val fg = hexColor(color?.fg)
        return if (bg != null && fg != null) fg to bg else Color.White to productColor(product)
    }

/** Hex strings for the map (MapLibre expressions take colour strings). */
val Line.badgeHex: Pair<String, String>
    get() {
        LineIcon.of(this)?.let { return it.foreground to it.background }
        val bg = color?.bg?.takeIf { hexColor(it) != null }
        val fg = color?.fg?.takeIf { hexColor(it) != null }
        return if (bg != null && fg != null) fg to bg else "#FFFFFF" to productHex(product)
    }

val transit: TransitColors
    @Composable get() = LocalTransitColors.current
