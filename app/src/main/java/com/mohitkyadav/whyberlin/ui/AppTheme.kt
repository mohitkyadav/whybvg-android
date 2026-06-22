package com.mohitkyadav.whyberlin.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.mohitkyadav.whyberlin.core.Palette

/** A Material 3 color scheme derived from our board palette, so native
 *  components (segmented buttons, sliders, list items, text fields) match the
 *  app's look instead of the default purple. */
@Composable
fun WhyberlinMaterialTheme(palette: Palette, dark: Boolean, content: @Composable () -> Unit) {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = palette.bvg,
        onPrimary = palette.bvgInk,
        primaryContainer = palette.bvg,
        onPrimaryContainer = palette.bvgInk,
        secondary = palette.bvg,
        onSecondary = palette.bvgInk,
        secondaryContainer = palette.bvg,
        onSecondaryContainer = palette.bvgInk,
        background = palette.board,
        onBackground = palette.ink,
        surface = palette.panel,
        onSurface = palette.ink,
        surfaceVariant = palette.panel,
        onSurfaceVariant = palette.inkMuted,
        outline = palette.lineStrong,
        outlineVariant = palette.line,
        error = palette.lateHard,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
