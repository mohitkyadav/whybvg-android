package com.mohitkyadav.whybvg.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whybvg.R

/**
 * Doto, the dot-matrix "LED" face the iOS and web apps use for directions
 * and countdowns. Bundled as static instances cut from the variable font
 * (wght 500 / 700, square dots, as iOS's "Doto-Black_Bold"): Android ignores
 * variation settings on some resource-font paths and falls back to hairline dots.
 */
val Doto = FontFamily(
    Font(R.font.doto_medium, FontWeight.Medium),
    Font(R.font.doto_bold, FontWeight.Bold),
)

/** A Doto style at [size] sp; sp keeps it scaling with the system font size. */
fun dot(size: Int, weight: FontWeight = FontWeight.Bold, tracking: Float = 0f) = TextStyle(
    fontFamily = Doto,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.2f).sp,
    letterSpacing = tracking.sp,
)
