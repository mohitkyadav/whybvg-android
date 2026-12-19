package com.mohitkyadav.whybvg.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.map.MapScreen
import com.mohitkyadav.whybvg.update.UpdateDialog
import com.mohitkyadav.whybvg.update.UpdateModel

enum class Tab(val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    NEARBY(R.string.tab_nearby, Icons.Outlined.NearMe, Icons.Filled.NearMe),
    MAP(R.string.tab_map, Icons.Outlined.Map, Icons.Filled.Map),
    FAVOURITES(R.string.tab_favourites, Icons.Outlined.StarOutline, Icons.Filled.Star),
}

/**
 * App shell: a Material navigation bar over three screens that share their
 * models, so the map shows the same stops and departures as the lists
 * without extra API calls.
 */
@Composable
fun App(deepLinkStop: String?, onDeepLinkHandled: () -> Unit) {
    val context = LocalContext.current
    val nearby: NearbyModel = viewModel()
    val favourites: FavouritesModel = viewModel()
    val map: MapModel = viewModel()
    val update: UpdateModel = viewModel()
    var tab by rememberSaveable { mutableStateOf(Tab.NEARBY) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) nearby.locateAndLoad() else nearby.permissionDenied()
    }
    val requestPermission = {
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // Load on launch; ask for location first if needed.
    LaunchedEffect(Unit) {
        if (LocationProvider.hasPermission(context)) nearby.locateAndLoad() else requestPermission()
    }

    // Reload only after a real trip to the background (you may have moved).
    // No polling: countdowns tick on the device; pull to refresh for new data.
    var wasInBackground by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        wasInBackground = true
        favourites.needsReload = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        update.check() // GitHub releases, at most every ten minutes
        favourites.refreshTimetables()
        if (wasInBackground) {
            wasInBackground = false
            if (LocationProvider.hasPermission(context)) nearby.locateAndLoad()
            if (tab == Tab.FAVOURITES) favourites.reloadIfNeeded()
        }
    }
    // Back from "Install unknown apps": continue a pending update.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { update.onResume() }
    LaunchedEffect(tab) { if (tab == Tab.FAVOURITES) favourites.reloadIfNeeded() }

    // Which list already holds a stop's board (so the map sheet reuses its data).
    fun boardsFor(id: String): DepartureBoards = when {
        nearby.boards.board(id) != null -> nearby.boards
        favourites.boards.board(id) != null -> favourites.boards
        else -> map.boards
    }
    fun openStop(stop: Stop) {
        if (nearby.boards.board(stop.id) == null && favourites.boards.board(stop.id) == null) map.boards.ensureListed(stop)
        map.openStop(stop)
    }
    val openTrip: (TripRef) -> Unit = { ref ->
        map.openTrip(ref)
        tab = Tab.MAP
    }

    // whybvg://stop/{id} (the widget) → that stop's board on the map.
    LaunchedEffect(deepLinkStop) {
        val id = deepLinkStop ?: return@LaunchedEffect
        val stop = StopCatalog.get(context).entry(id)?.stop
            ?: favourites.stops.firstOrNull { it.id == id }
            ?: Stop(id = id, name = id)
        openStop(stop)
        tab = Tab.MAP
        onDeepLinkHandled()
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(if (tab == t) t.selectedIcon else t.icon, contentDescription = null) },
                        label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(WindowInsets.navigationBars)) {
            when (tab) {
                Tab.NEARBY -> NearbyScreen(nearby, openTrip, requestPermission)
                Tab.MAP -> MapScreen(map, nearby, favourites, ::boardsFor, ::openStop)
                Tab.FAVOURITES -> FavouritesScreen(favourites, nearby.here, openTrip)
            }
        }
    }

    // "Where to?" covers everything, the tabs included.
    map.searching?.let { field ->
        // a Box, as a Surface would force its height onto the search field
        Box(Modifier.fillMaxSize()) {
            PlaceSearch(
                field = field,
                here = nearby.here,
                saved = map.savedPlaces,
                onPick = { map.pick(field, it) },
                onClose = { map.searching = null },
            )
        }
    }

    UpdateDialog(update)
}
