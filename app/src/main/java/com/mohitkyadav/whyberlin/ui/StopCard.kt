package com.mohitkyadav.whyberlin.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whyberlin.core.AppLanguage
import com.mohitkyadav.whyberlin.core.DeparturePipeline
import com.mohitkyadav.whyberlin.core.Format
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.TransitProduct
import com.mohitkyadav.whyberlin.core.Warnings

@Composable
fun StopCard(
    state: StopState,
    maxRows: Int,
    modes: List<TransitProduct>,
    language: AppLanguage,
    onRetry: () -> Unit,
) {
    val palette = LocalPalette.current
    val minute = LocalMinute.current
    // Memoized so scrolling/per-second ticks don't re-run the pipeline.
    val rows = remember(state.departures, modes, maxRows, minute) {
        DeparturePipeline.boardRows(state.departures, minute, modes, maxRows)
    }
    val warnings = remember(state.departures) { Warnings.extract(state.departures) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.panel)
            .border(1.dp, palette.line, RoundedCornerShape(12.dp)),
    ) {
        // Yellow top bar + header
        Box(Modifier.fillMaxWidth().height(4.dp).background(palette.bvg))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.stop.name.uppercase(),
                color = palette.ink,
                fontFamily = FiraSans,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Format.distance(state.stop.distance)?.let { dist ->
                Spacer(Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.bvg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Place, null, tint = palette.bvgInk, modifier = Modifier.size(10.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(dist, color = palette.bvgInk, fontFamily = FiraMono, fontWeight = FontWeight.Medium, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            Freshness(state)
        }

        if (warnings.isNotEmpty()) WarningsStrip(warnings)
        if (state.error != null) ErrorBanner(onRetry)

        // Card body
        when {
            !state.hasLoaded -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(6) { SkeletonRow() }
            }
            rows.isEmpty() -> Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.NightsStay, null, tint = palette.inkFaint, modifier = Modifier.size(26.dp))
                Text(
                    tr(L.Key.NO_DEPARTURES, mapOf("min" to "30")),
                    color = palette.inkMuted, fontFamily = FiraSans, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
            }
            else -> Column(Modifier.padding(vertical = 4.dp)) {
                rows.forEachIndexed { i, row ->
                    Box(Modifier.padding(horizontal = 12.dp)) { DepartureRow(row, language) }
                    if (i < rows.size - 1) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line))
                    }
                }
            }
        }
    }
}

@Composable
private fun Freshness(state: StopState) {
    val palette = LocalPalette.current
    val now = LocalClock.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (state.isFetching) {
            CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = palette.bvg)
        }
        state.lastUpdated?.let { updated ->
            BlinkingDot(palette.bvg)
            val secs = (now.epochSecond - updated.epochSecond).coerceAtLeast(0)
            Text(
                tr(L.Key.UPDATED_AGO, mapOf("s" to "$secs")),
                color = palette.inkMuted, fontFamily = FiraMono, fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun WarningsStrip(warnings: List<String>) {
    val palette = LocalPalette.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.warningBg)
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = palette.warningText, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                tr(L.Key.SERVICE_INFO, mapOf("n" to "${warnings.size}")),
                color = palette.warningText, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                null, tint = palette.warningText, modifier = Modifier.size(16.dp),
            )
        }
        AnimatedVisibility(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                warnings.forEach { w ->
                    Row {
                        Text("•  ", color = palette.warningText, fontFamily = FiraSans, fontSize = 12.sp)
                        Text(w, color = palette.warningText, fontFamily = FiraSans, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(onRetry: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(top = 10.dp, bottom = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.errorBg)
            .border(1.dp, palette.errorText.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr(L.Key.LOAD_ERROR), color = palette.errorText, fontFamily = FiraSans, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            tr(L.Key.RETRY),
            color = palette.errorText, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.clickable(onClick = onRetry).padding(start = 8.dp),
        )
    }
}

@Composable
private fun SkeletonRow() {
    val palette = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(width = 34.dp, height = 18.dp).clip(RoundedCornerShape(5.dp)).background(palette.skeleton))
        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(palette.skeleton))
        Box(Modifier.size(width = 28.dp, height = 18.dp).clip(RoundedCornerShape(4.dp)).background(palette.skeleton))
    }
}
