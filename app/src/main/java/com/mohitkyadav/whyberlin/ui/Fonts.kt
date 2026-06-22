@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.mohitkyadav.whyberlin.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.mohitkyadav.whyberlin.R

// The three OFL families (mirrors Fonts.swift §10.1):
//  • Fira Sans — display/body   • Fira Mono — times/meta   • Doto — dot-matrix.

val FiraSans = FontFamily(
    Font(R.font.firasans_regular, FontWeight.Normal),
    Font(R.font.firasans_medium, FontWeight.Medium),
    Font(R.font.firasans_bold, FontWeight.Bold),
    Font(R.font.firasans_extrabold, FontWeight.ExtraBold),
    Font(R.font.firasans_black, FontWeight.Black),
)

val FiraMono = FontFamily(
    Font(R.font.firamono_regular, FontWeight.Normal),
    Font(R.font.firamono_medium, FontWeight.Medium),
    Font(R.font.firamono_bold, FontWeight.Bold),
)

// Doto is a single variable font; map weights to its `wght` axis.
val Doto = FontFamily(
    Font(
        R.font.doto,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.doto,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)
