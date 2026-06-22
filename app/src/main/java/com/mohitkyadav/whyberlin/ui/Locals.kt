package com.mohitkyadav.whyberlin.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import com.mohitkyadav.whyberlin.core.AppLanguage
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.Palette

val LocalPalette = compositionLocalOf { Palette.Dark }
val LocalLang = compositionLocalOf { AppLanguage.EN }

/** Localize a key against the current language from the environment. */
@Composable
@ReadOnlyComposable
fun tr(key: L.Key, args: Map<String, String> = emptyMap()): String =
    L.t(key, args, LocalLang.current)
