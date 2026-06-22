package com.mohitkyadav.whyberlin.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.SettingsStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private sealed interface NearbyState {
    data object Idle : NearbyState
    data object Locating : NearbyState
    data object Ready : NearbyState
    data object Empty : NearbyState
    data class Error(val key: L.Key) : NearbyState
}

@Composable
fun NearbyScreen(settings: SettingsStore, board: BoardViewModel) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }
    var state by remember { mutableStateOf<NearbyState>(NearbyState.Idle) }

    fun locate() {
        state = NearbyState.Locating
        scope.launch {
            val loc = currentLocation(context)
            if (loc == null) { state = NearbyState.Error(L.Key.LOCATION_UNAVAILABLE); return@launch }
            val stops = try {
                ApiClient().fetchNearbyStops(loc.latitude, loc.longitude)
            } catch (e: Exception) {
                state = NearbyState.Error(L.Key.LOCATION_UNAVAILABLE); return@launch
            }
            if (stops.isEmpty()) { state = NearbyState.Empty; return@launch }
            board.sync(stops, settings.refreshMs)
            board.activate()
            state = NearbyState.Ready
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) locate() else state = NearbyState.Error(L.Key.LOCATION_DENIED)
    }

    fun requestLocate() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) locate() else permLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    Box(Modifier.fillMaxSize()) {
        when (state) {
            is NearbyState.Ready -> {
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
                            StopCard(st, settings.maxRows, settings.modeFilter, settings.language, onRetry = { board.refreshStop(stop.id) })
                        }
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp)) {
                    ModeFilterBar(settings.modeFilter, { settings.toggleMode(it) }, { settings.clearModes() }, hazeState)
                }
            }
            is NearbyState.Locating -> StateMessage(Icons.Filled.MyLocation, tr(L.Key.LOCATING), loading = true)
            is NearbyState.Idle -> StateMessage(Icons.Filled.MyLocation, tr(L.Key.LOCATION_PROMPT)) {
                LocateButton(::requestLocate)
            }
            is NearbyState.Empty -> StateMessage(Icons.Filled.LocationOff, tr(L.Key.NO_NEARBY_STOPS)) { LocateButton(::requestLocate) }
            is NearbyState.Error -> StateMessage(Icons.Filled.LocationOff, tr((state as NearbyState.Error).key)) { LocateButton(::requestLocate) }
        }
    }
}

@Composable
private fun StateMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    loading: Boolean = false,
    action: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = palette.bvg)
        } else {
            Icon(icon, null, tint = palette.inkFaint, modifier = Modifier.size(40.dp))
        }
        androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp))
        Text(title, color = palette.inkMuted, fontFamily = FiraSans, fontSize = 15.sp, textAlign = TextAlign.Center)
        androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp))
        action()
    }
}

@Composable
private fun LocateButton(onClick: () -> Unit) {
    val palette = LocalPalette.current
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = palette.bvg, contentColor = palette.bvgInk),
    ) {
        Text(tr(L.Key.USE_MY_LOCATION), fontFamily = FiraSans, fontWeight = FontWeight.Bold)
    }
}
