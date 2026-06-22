package com.mohitkyadav.whyberlin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.SettingsStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun BoardScreen(settings: SettingsStore, board: BoardViewModel, onAddStop: () -> Unit) {
    val palette = LocalPalette.current
    val hazeState = remember { HazeState() }

    LaunchedEffect(settings.favourites, settings.refreshMs) {
        board.sync(settings.favourites, settings.refreshMs)
        board.activate()
    }

    Box(Modifier.fillMaxSize()) {
        if (settings.favourites.isEmpty()) {
            EmptyState(onAddStop)
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 330.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalItemSpacing = 16.dp,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().hazeSource(hazeState),
            ) {
                itemsIndexed(board.order, key = { _, s -> s.id }) { _, stop ->
                    val st = board.states[stop.id]
                    if (st != null) {
                        StopCard(
                            state = st,
                            maxRows = settings.maxRows,
                            modes = settings.modeFilter,
                            language = settings.language,
                            onRetry = { board.refreshStop(stop.id) },
                        )
                    }
                }
                item(span = StaggeredGridItemSpan.FullLine) { Footer() }
            }
        }

        // Centered floating filter pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            ModeFilterBar(
                selected = settings.modeFilter,
                onToggle = { settings.toggleMode(it) },
                onClear = { settings.clearModes() },
                hazeState = hazeState,
            )
        }
    }
}

@Composable
private fun EmptyState(onAddStop: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Tram, null, tint = palette.inkFaint, modifier = Modifier.size(40.dp))
        Spacer(Modifier.size(14.dp))
        Text(tr(L.Key.NO_FAVOURITES), color = palette.inkMuted, fontFamily = FiraSans, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.size(14.dp))
        Button(
            onClick = onAddStop,
            colors = ButtonDefaults.buttonColors(containerColor = palette.bvg, contentColor = palette.bvgInk),
        ) {
            Text(tr(L.Key.ADD_STOP), fontFamily = FiraSans, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Footer() {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${tr(L.Key.DATA_VIA)} transport.rest",
            color = palette.inkMuted, fontFamily = FiraMono, fontSize = 11.sp,
        )
    }
}
