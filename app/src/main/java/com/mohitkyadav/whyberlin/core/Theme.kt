package com.mohitkyadav.whyberlin.core

import androidx.compose.ui.graphics.Color

// Retro station-board palette (mirrors Theme.swift §10.2 + accents §15.4).

/** Parse "#rgb"/"#rrggbb"; neutral grey on a malformed string. */
fun colorFromHex(hex: String): Color {
    var s = hex.trim().removePrefix("#")
    if (s.length == 3) s = s.map { "$it$it" }.joinToString("")
    val v = s.toLongOrNull(16) ?: return Color(0xFF3F3F46)
    return Color(
        red = ((v shr 16) and 0xFF) / 255f,
        green = ((v shr 8) and 0xFF) / 255f,
        blue = (v and 0xFF) / 255f,
        alpha = 1f,
    )
}

data class Palette(
    val bvg: Color,
    val bvgInk: Color,
    val board: Color,
    val panel: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkMuted: Color,
    val inkFaint: Color,
    val line: Color,
    val lineStrong: Color,
    val skeleton: Color,
    val led: Color,
    val scanline: Color,
    val early: Color,
    val lateSoft: Color,
    val lateHard: Color,
    val errorText: Color,
    val errorBg: Color,
    val offlineText: Color,
    val warningText: Color,
    val warningBg: Color,
    val warningBorder: Color,
) {
    companion object {
        val Dark = Palette(
            bvg = Color(0xFFF0D722),
            bvgInk = Color(0xFF18181B),
            board = Color(0xFF0B0B0E),
            panel = Color(0xFF131318),
            ink = Color(0xFFF4F4F5),
            inkSoft = Color(0xFFD4D4D8),
            inkMuted = Color(0xFFA1A1AA),
            inkFaint = Color(0xFF71717A),
            line = Color(0x12FFFFFF),
            lineStrong = Color(0x2EFFFFFF),
            skeleton = Color(0xFF27272A),
            led = Color(0xFFFFB000),
            scanline = Color(0x04FFFFFF),
            early = Color(0xFF4ADE80),
            lateSoft = Color(0xFFFBBF24),
            lateHard = Color(0xFFF87171),
            errorText = Color(0xFFFECACA),
            errorBg = Color(0x66450A0A),
            offlineText = Color(0xFFFCA5A5),
            warningText = Color(0xFFFDE68A),
            warningBg = Color(0x1AF59E0B),
            warningBorder = Color(0x66F59E0B),
        )

        val Light = Palette(
            bvg = Color(0xFFF0D722),
            bvgInk = Color(0xFF18181B),
            board = Color(0xFFE9E5DD),
            panel = Color(0xFFF8F5EF),
            ink = Color(0xFF18181B),
            inkSoft = Color(0xFF3F3F46),
            inkMuted = Color(0xFF52525B),
            inkFaint = Color(0xFF71717A),
            line = Color(0x1A000000),
            lineStrong = Color(0x33000000),
            skeleton = Color(0xFFE4E4E7),
            led = Color(0xFFB45309),
            scanline = Color(0x05000000),
            early = Color(0xFF16A34A),
            lateSoft = Color(0xFFD97706),
            lateHard = Color(0xFFDC2626),
            errorText = Color(0xFFB91C1C),
            errorBg = Color(0x1AEF4444),
            offlineText = Color(0xFFB91C1C),
            warningText = Color(0xFFB45309),
            warningBg = Color(0x1AF59E0B),
            warningBorder = Color(0x66F59E0B),
        )
    }
}

fun Theme.palette(systemDark: Boolean): Palette = when (this) {
    Theme.SYSTEM -> if (systemDark) Palette.Dark else Palette.Light
    Theme.LIGHT -> Palette.Light
    Theme.DARK -> Palette.Dark
}

/** Whether this theme forces dark; null = follow system (for status-bar icons). */
fun Theme.forcedDark(): Boolean? = when (this) {
    Theme.SYSTEM -> null
    Theme.LIGHT -> false
    Theme.DARK -> true
}
