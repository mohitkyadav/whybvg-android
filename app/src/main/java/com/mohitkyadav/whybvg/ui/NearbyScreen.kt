package com.mohitkyadav.whybvg.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material.icons.outlined.WrongLocation
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.TripRef

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyScreen(model: NearbyModel, onOpenTrip: (TripRef) -> Unit, onRequestPermission: () -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val context = LocalContext.current
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.nearby_title)) }, scrollBehavior = scroll)
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (val phase = model.phase) {
            NearbyModel.Phase.Idle, NearbyModel.Phase.Locating -> Column(
                modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.locating), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }

            NearbyModel.Phase.NeedsPermission -> EmptyState(
                icon = Icons.Outlined.LocationSearching,
                title = stringResource(R.string.location_needed_title),
                message = stringResource(R.string.location_needed_body),
                modifier = modifier,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRequestPermission) { Text(stringResource(R.string.allow_location)) }
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }) { Text(stringResource(R.string.open_settings)) }
                }
            }

            NearbyModel.Phase.LocationOff -> EmptyState(
                icon = Icons.Outlined.LocationOff,
                title = stringResource(R.string.location_off_title),
                message = stringResource(R.string.location_off_body),
                modifier = modifier,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) {
                        Text(stringResource(R.string.turn_on_location))
                    }
                    OutlinedButton(onClick = { model.locateAndLoad() }) { Text(stringResource(R.string.try_again)) }
                }
            }

            NearbyModel.Phase.NoStops -> EmptyState(
                icon = Icons.Outlined.WrongLocation,
                title = stringResource(R.string.no_stops_title),
                message = stringResource(R.string.no_stops_body),
                modifier = modifier,
            ) {
                Button(onClick = { model.locateAndLoad() }) { Text(stringResource(R.string.try_again)) }
            }

            is NearbyModel.Phase.Failed -> EmptyState(
                icon = Icons.Outlined.WifiOff,
                title = stringResource(R.string.nearby_failed_title),
                message = errorMessage(phase.error),
                modifier = modifier,
            ) {
                Button(onClick = { model.locateAndLoad() }) { Text(stringResource(R.string.try_again)) }
            }

            NearbyModel.Phase.Loaded -> BoardList(
                boards = model.boards.items,
                here = model.here,
                lastUpdated = model.boards.lastUpdated,
                isRefreshing = model.isRefreshing,
                onRefresh = model::refresh,
                onToggle = model::toggle,
                onOpenTrip = onOpenTrip,
                modifier = modifier,
            )
        }
    }
}
