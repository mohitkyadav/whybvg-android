package com.mohitkyadav.whyberlin.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.Line
import com.mohitkyadav.whyberlin.core.TransitProduct
import com.mohitkyadav.whyberlin.core.pillColor
import com.mohitkyadav.whyberlin.core.signetAsset

/** "why" (yellow) + "berlin" (ink) wordmark. */
@Composable
fun Wordmark(fontSize: Int = 20) {
    val palette = LocalPalette.current
    Text(
        buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = palette.bvg)) { append("why") }
            withStyle(androidx.compose.ui.text.SpanStyle(color = palette.ink)) { append("berlin") }
        },
        fontFamily = FiraSans,
        fontWeight = FontWeight.Black,
        fontSize = fontSize.sp,
    )
}

/** Colored line badge in a fixed-width column so destinations line up across
 *  rows. Bus lines get a true circle; everything else a rounded rect (§8). */
@Composable
fun LineBadge(line: Line) {
    val pc = line.pillColor()
    Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.CenterStart) {
        if (line.product == "bus") {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape).background(pc.bg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = line.name ?: "—",
                    color = pc.fg, fontFamily = FiraSans, fontWeight = FontWeight.Bold,
                    fontSize = 11.sp, maxLines = 1,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(pc.bg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = line.name ?: "—",
                    color = pc.fg, fontFamily = FiraSans, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, maxLines = 1,
                )
            }
        }
    }
}

/** A small blinking dot (freshness indicator). */
@Composable
fun BlinkingDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "dot")
    val a by transition.animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dotAlpha",
    )
    Box(
        Modifier
            .size(6.dp)
            .alpha(a)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * Centered floating filter pill (mirrors ModeFilterBar.swift §9). "All" is a
 * grid icon (reset); each product is a brand-colored chip. Active chips get a
 * yellow selection bubble.
 */
@Composable
fun ModeFilterBar(
    selected: List<TransitProduct>,
    onToggle: (TransitProduct) -> Unit,
    onClear: () -> Unit,
    hazeState: HazeState? = null,
) {
    val palette = LocalPalette.current
    val order = listOf(
        TransitProduct.SUBURBAN, TransitProduct.SUBWAY, TransitProduct.TRAM,
        TransitProduct.BUS, TransitProduct.REGIONAL, TransitProduct.EXPRESS, TransitProduct.FERRY,
    )
    val base = Modifier.clip(CircleShape)
    val frosted = if (hazeState != null) {
        base.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = palette.board,
                tint = HazeTint(palette.panel.copy(alpha = 0.35f)),
                blurRadius = 24.dp,
            ),
        )
    } else {
        base.background(palette.panel.copy(alpha = 0.92f))
    }
    Row(
        modifier = frosted
            .border(1.dp, palette.lineStrong, CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // "All" / reset chip
        Chip(active = selected.isEmpty(), bg = palette.bvg, activeFg = palette.bvgInk, onClick = onClear) {
            Icon(
                Icons.Filled.GridView,
                contentDescription = tr(L.Key.FILTER_ALL),
                tint = if (selected.isEmpty()) palette.bvgInk else palette.inkSoft,
                modifier = Modifier.size(18.dp),
            )
        }
        for (product in order) {
            val active = selected.contains(product)
            Chip(active = active, bg = palette.bvg, activeFg = palette.bvgInk, onClick = { onToggle(product) }) {
                SignetImage(product.signetAsset(), Modifier.size(22.dp))
            }
        }
    }
}

/** Renders a VBB signet SVG from assets/logos via Coil. */
@Composable
fun SignetImage(asset: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data("file:///android_asset/logos/$asset.svg")
            .build(),
        contentDescription = null,
        modifier = modifier,
    )
}

@Composable
private fun Chip(
    active: Boolean,
    bg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .background(if (active) bg else Color.Transparent)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
