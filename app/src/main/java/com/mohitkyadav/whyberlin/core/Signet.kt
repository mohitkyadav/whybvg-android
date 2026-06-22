package com.mohitkyadav.whyberlin.core

import androidx.compose.ui.graphics.Color

// Line-pill color resolution (mirrors Signet.swift §8): API color, else product
// fallback, else neutral grey.

data class PillColor(val bg: Color, val fg: Color)

fun Line.pillColor(): PillColor {
    val (fbBg, fbFg) = fallbackColors(product)
    val bg = color?.bg?.let { colorFromHex(it) } ?: fbBg
    val fg = color?.fg?.let { colorFromHex(it) } ?: fbFg
    return PillColor(bg, fg)
}

private fun fallbackColors(product: String?): Pair<Color, Color> {
    val white = Color(0xFFFFFFFF)
    return when (product) {
        "suburban" -> colorFromHex("#007734") to white
        "subway" -> colorFromHex("#115d91") to white
        "tram" -> colorFromHex("#be1414") to white
        "bus" -> colorFromHex("#a5037b") to white
        "ferry" -> colorFromHex("#0080ba") to white
        "express" -> colorFromHex("#5f6062") to white
        "regional" -> colorFromHex("#e3000f") to white
        else -> colorFromHex("#3f3f46") to white
    }
}

/** Signet asset name (in assets/logos/) for a departure's product, applying the
 *  §8 sub-type rules by line-name prefix. Null when there's no product. */
fun signetAsset(product: String?, lineName: String?): String? {
    if (product == null) return null
    val name = lineName ?: ""
    return when (product) {
        "subway" -> "subway"
        "suburban" -> "suburban"
        "tram" -> if (name.startsWith("M")) "metro-tram" else "tram"
        "bus" -> when {
            name.startsWith("X") -> "express-bus"
            name.startsWith("M") -> "metro-bus"
            else -> "bus"
        }
        "ferry" -> "ferry"
        "express" -> "express"
        "regional" -> "regional"
        else -> null
    }
}

/** Base signet asset for a mode-filter product chip. */
fun TransitProduct.signetAsset(): String = when (this) {
    TransitProduct.SUBURBAN -> "suburban"
    TransitProduct.SUBWAY -> "subway"
    TransitProduct.TRAM -> "tram"
    TransitProduct.BUS -> "bus"
    TransitProduct.FERRY -> "ferry"
    TransitProduct.EXPRESS -> "express"
    TransitProduct.REGIONAL -> "regional"
}

/** Brand color for a product chip (its signet background). */
fun TransitProduct.chipColor(): Color = fallbackColors(raw).first

fun TransitProduct.labelKey(): L.Key = when (this) {
    TransitProduct.SUBURBAN -> L.Key.MODE_SUBURBAN
    TransitProduct.SUBWAY -> L.Key.MODE_SUBWAY
    TransitProduct.TRAM -> L.Key.MODE_TRAM
    TransitProduct.BUS -> L.Key.MODE_BUS
    TransitProduct.FERRY -> L.Key.MODE_FERRY
    TransitProduct.EXPRESS -> L.Key.MODE_EXPRESS
    TransitProduct.REGIONAL -> L.Key.MODE_REGIONAL
}
