package com.mohitkyadav.whybvg.map

import android.graphics.RectF
import android.view.Gravity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.LineColor
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.MapStops
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.TransitNetwork
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.progress
import com.mohitkyadav.whybvg.ui.FavouritesModel
import com.mohitkyadav.whybvg.ui.MapModel
import com.mohitkyadav.whybvg.ui.NearbyModel
import com.mohitkyadav.whybvg.ui.PlaceField
import com.mohitkyadav.whybvg.ui.TripPlanner
import com.mohitkyadav.whybvg.ui.WhereToBar
import com.mohitkyadav.whybvg.ui.placeTitle
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** OpenFreeMap: free vector tiles from OpenStreetMap data, no key or account. */
private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/positron"
/** The same map in dark greys, see scripts/build-dark-map.py. */
private const val STYLE_DARK = "asset://map_dark.json"

private val BERLIN = LatLng(52.515, 13.395)

private class MapHandle(val map: MapLibreMap, val style: Style, val network: TransitNetwork, val bundled: List<Stop>) {
    /** Every stop on the map, by id. */
    var stops: Map<String, Stop> = emptyMap()
}

/**
 * MapLibre with OpenFreeMap tiles (open source, no API key) and the U-/S-Bahn
 * network and every Berlin stop drawn from bundled data, plus temporary stops
 * from the live API. Any stop can be tapped for its live board in a bottom sheet; the radar button shows live vehicles; tapping a vehicle
 * (or a departure in a list) focuses the map on that trip. "Where to?" plans a
 * trip: the map then shows only the chosen connection.
 */
@Composable
fun MapScreen(
    model: MapModel,
    nearby: NearbyModel,
    favourites: FavouritesModel,
    boardsFor: (String) -> DepartureBoards,
    onOpenStop: (Stop) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val halfSheetPx = with(density) { 360.dp.toPx() }
    val smallSheetPx = with(density) { SMALL_SHEET.toPx() }
    val sheetState = rememberMapSheetState()
    var lastSheet by remember { mutableStateOf(model.sheet) }
    val sheet = model.sheet
    /** How much of the map the sheet covers when it isn't fully open. */
    val isSmallSheet by remember { derivedStateOf { sheetState.target == SheetSize.SMALL } }
    val coveredPx by rememberUpdatedState(if (isSmallSheet) smallSheetPx else halfSheetPx)
    /** The map shows a whole route, framed by the app and not moved since. */
    var isFramed by remember { mutableStateOf(false) }
    val edgePx = with(density) { 48.dp.toPx() }.toDouble()

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply { onCreate(null) }
    }
    MapViewLifecycle(mapView)
    var handle by remember { mutableStateOf<MapHandle?>(null) }

    val openStop by rememberUpdatedState(onOpenStop)
    var cameraBeforeFocus by remember { mutableStateOf<CameraPosition?>(null) }
    val planner = model.planner
    val planning = planner.isActive
    /** The map's centre while tram and bus stops show, else null. */
    var topUpCentre by remember { mutableStateOf<Coordinate?>(null) }

    LaunchedEffect(mapView) {
        val map = mapView.awaitMap()
        map.uiSettings.apply {
            isTiltGesturesEnabled = false
            compassGravity = Gravity.TOP or Gravity.START
            setCompassMargins(edgePx.toInt() / 3, statusBarPx + edgePx.toInt() / 3, 0, 0)
            // the map's credits stay visible above "Where to?"
            val bar = with(density) { 76.dp.roundToPx() }
            setLogoMargins(logoMarginLeft, logoMarginTop, logoMarginRight, logoMarginBottom + bar)
            setAttributionMargins(attributionMarginLeft, attributionMarginTop, attributionMarginRight, attributionMarginBottom + bar)
        }
        val saved = model.camera
        map.cameraPosition = if (saved != null) {
            CameraPosition.Builder().target(LatLng(saved.latitude, saved.longitude)).zoom(saved.zoom).bearing(saved.bearing).build()
        } else {
            CameraPosition.Builder().target(BERLIN).zoom(10.5).build()
        }
        val style = map.awaitStyle(if (dark) STYLE_DARK else STYLE_LIGHT)
        val network = TransitNetwork.get(context)
        val catalog = StopCatalog.get(context)
        val bundled = withContext(Dispatchers.Default) { catalog.entries.map { it.stop } }
        MapLayers.install(context, style, network, dark)

        map.addOnCameraIdleListener {
            val b = map.projection.visibleRegion.latLngBounds
            model.updateBounds(MapModel.Bounds(b.latitudeNorth, b.longitudeWest, b.latitudeSouth, b.longitudeEast))
            if (model.focus == null && !model.planner.isActive) {
                val c = map.cameraPosition
                c.target?.let {
                    model.camera = MapModel.Camera(it.latitude, it.longitude, c.zoom, c.bearing)
                    topUpCentre = if (c.zoom >= MapLayers.LOCAL_PINS_ZOOM) Coordinate(it.latitude, it.longitude) else null
                }
            }
        }
        // Touching the map stops following the vehicle.
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                model.focus?.following = false
                isFramed = false
            }
        }
        map.addOnMapClickListener { latLng ->
            val h = handle ?: return@addOnMapClickListener false
            // a followed vehicle's sheet and the plan stay while you look around
            if (model.focus != null || model.planner.isActive) return@addOnMapClickListener true
            val p = map.projection.toScreenLocation(latLng)
            val r = with(density) { 22.dp.toPx() }
            val box = RectF(p.x - r, p.y - r, p.x + r, p.y + r)
            // What's right under the finger wins, else what's close to it.
            val onStop = map.queryRenderedFeatures(p, *MapLayers.STOP_LAYERS)
            val vehicle = map.queryRenderedFeatures(p, MapLayers.RADAR_SIGNS, MapLayers.RADAR).firstOrNull()
                ?: if (onStop.isEmpty()) map.queryRenderedFeatures(box, MapLayers.RADAR_SIGNS, MapLayers.RADAR).firstOrNull() else null
            // A vehicle → its trip.
            vehicle?.let { f ->
                val line = Line(
                    name = f.getStringProperty("name"),
                    product = f.getStringProperty("product"),
                    color = LineColor(fg = f.getStringProperty("fg"), bg = f.getStringProperty("bg")),
                )
                model.openTrip(TripRef(f.getStringProperty("trip"), line, f.getStringProperty("direction")))
                return@addOnMapClickListener true
            }
            // A stop → its board; the nearest one if there are several.
            val hits = onStop.ifEmpty { map.queryRenderedFeatures(box, *MapLayers.STOP_LAYERS) }
            val stop = hits.mapNotNull { h.stops[it.getStringProperty("id")] }.minByOrNull { s ->
                val at = s.location ?: return@minByOrNull Float.MAX_VALUE
                val q = map.projection.toScreenLocation(LatLng(at.latitude, at.longitude))
                hypot(q.x - p.x, q.y - p.y)
            }
            if (stop != null) {
                openStop(stop)
                return@addOnMapClickListener true
            }
            // The empty map closes the sheet.
            if (model.sheet != null) {
                model.closeSheet()
                true
            } else {
                false
            }
        }
        handle = MapHandle(map, style, network, bundled)
    }

    // Your location: the blue dot, once location is allowed.
    LaunchedEffect(handle, nearby.here) {
        val h = handle ?: return@LaunchedEffect
        if (!LocationProvider.hasPermission(context)) return@LaunchedEffect
        val lc = h.map.locationComponent
        if (!lc.isLocationComponentActivated) {
            @Suppress("MissingPermission")
            lc.activateLocationComponent(
                LocationComponentActivationOptions.builder(context, h.style).useDefaultLocationEngine(true).build(),
            )
            @Suppress("MissingPermission")
            lc.isLocationComponentEnabled = true
            lc.renderMode = RenderMode.COMPASS
            lc.cameraMode = CameraMode.NONE
        }
    }

    // Start around you (once), at walking scale.
    LaunchedEffect(handle, nearby.here) {
        val h = handle ?: return@LaunchedEffect
        val here = nearby.here ?: return@LaunchedEffect
        if (model.hasCentred || model.focus != null || model.planner.isActive) return@LaunchedEffect
        model.hasCentred = true
        h.map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(here.latitude, here.longitude), 15.0), 800)
    }

    // Every stop as a pin.
    val nearbyStops = nearby.boards.items.map { it.stop }
    LaunchedEffect(handle, nearbyStops, model.stops.live) {
        val h = handle ?: return@LaunchedEffect
        val live = model.stops.live
        val all = withContext(Dispatchers.Default) { MapStops.merge(h.network, h.bundled, live, nearbyStops) }
        MapLayers.addPinImages(context, h.style, all.values, dark)
        val (near, others) = withContext(Dispatchers.Default) {
            val ids = nearbyStops.mapTo(HashSet()) { it.id }
            val (a, b) = all.values.partition { it.id in ids }
            MapLayers.stopFeatures(a) to MapLayers.stopFeatures(b)
        }
        h.stops = all
        MapLayers.setStops(h.style, near, others)
    }

    // Zoomed in: ask for the temporary stops the bundled list can't know (at
    // most one call per area, once the map has been still for a moment).
    LaunchedEffect(topUpCentre, model.focus == null, planning) {
        val centre = topUpCentre ?: return@LaunchedEffect
        if (model.focus != null || planning) return@LaunchedEffect
        delay(700)
        model.stops.topUp(centre)
    }

    // The open stop's pin grows.
    LaunchedEffect(handle, model.sheet) {
        val h = handle ?: return@LaunchedEffect
        val stop = (model.sheet as? MapModel.Sheet.StopBoard)?.stop
        if (stop != null) MapLayers.addPinImages(context, h.style, listOf(stop), dark)
        MapLayers.setSelected(h.style, stop)
    }

    // Live vehicles.
    LaunchedEffect(handle, model.vehicles) {
        val h = handle ?: return@LaunchedEffect
        MapLayers.setVehicles(h.style, model.vehicles)
    }
    LaunchedEffect(model.radarOn, planning) {
        if (model.radarOn && !planning) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { model.runRadar() }
    }

    // The focused trip: keep it loaded and its clock ticking while on screen.
    val focus = model.focus
    LaunchedEffect(focus) {
        if (focus != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { focus.run() }
    }
    fun frameRoute(h: MapHandle, route: TripRoute) {
        val pts = route.points.map { LatLng(it.latitude, it.longitude) }
        if (pts.size < 2) return
        val bounds = LatLngBounds.Builder().includes(pts).build()
        h.map.easeCamera(
            CameraUpdateFactory.newLatLngBounds(bounds, edgePx.toInt(), statusBarPx + edgePx.toInt(), edgePx.toInt(), coveredPx.toInt() + edgePx.toInt() / 2),
            700,
        )
        isFramed = true
    }
    fun follow(h: MapHandle, at: Coordinate, duration: Int) {
        isFramed = false
        val zoom = maxOf(h.map.cameraPosition.zoom, 14.5)
        h.map.easeCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(at.latitude, at.longitude)).zoom(zoom).bearing(0.0)
                    .padding(0.0, statusBarPx.toDouble(), 0.0, coveredPx.toDouble()).build(),
            ),
            duration,
        )
    }
    // The sheet got smaller or bigger: fit a framed route to the new room (a
    // followed vehicle re-centres itself every second).
    LaunchedEffect(isSmallSheet) {
        val h = handle ?: return@LaunchedEffect
        val route = focus?.route ?: return@LaunchedEffect
        if (isFramed) frameRoute(h, route)
    }
    LaunchedEffect(handle, focus) {
        val h = handle ?: return@LaunchedEffect
        if (focus == null) {
            // Only after a trip was focused: clear it and put the camera back.
            val before = cameraBeforeFocus ?: return@LaunchedEffect
            MapLayers.clearTrip(h.style)
            if (model.planner.isActive) {
                cameraBeforeFocus = null // back to the plan, which frames itself
                return@LaunchedEffect
            }
            h.map.moveCamera(CameraUpdateFactory.paddingTo(0.0, 0.0, 0.0, 0.0))
            h.map.easeCamera(CameraUpdateFactory.newCameraPosition(before), 600)
            cameraBeforeFocus = null
            return@LaunchedEffect
        }
        if (cameraBeforeFocus == null) cameraBeforeFocus = h.map.cameraPosition
        model.hasCentred = true
        var framed = false
        snapshotFlow { Triple(focus.trip, focus.route, focus.now) }.collect { (trip, route, now) ->
            if (trip == null || route == null) return@collect
            MapLayers.setTrip(h.style, trip, route, focus.ref.stopId, now)
            val at = route.locate(trip.stopovers.progress(now), trip.stopovers)
            MapLayers.setVehicle(h.style, at, trip)
            if (!framed) {
                framed = true
                if (focus.following && at != null) follow(h, at, 700) else frameRoute(h, route)
            } else if (focus.following && at != null) {
                follow(h, at, 900)
            }
        }
    }

    // The trip planner: plan whenever start, destination or time change (1 call).
    val locate: suspend () -> Coordinate? = {
        if (nearby.here == null) nearby.locateAndLoad().join()
        nearby.here
    }
    LaunchedEffect(planner.query) { planner.planIfNeeded(locate) }
    LaunchedEffect(handle, focus != null, planning) {
        val h = handle ?: return@LaunchedEffect
        MapLayers.setMode(
            h.style,
            when {
                focus != null -> MapLayers.Mode.TRIP
                planning -> MapLayers.Mode.PLAN
                else -> MapLayers.Mode.NETWORK
            },
        )
    }
    // Draw the shown connection and frame it above the sheet; afterwards the
    // map goes back to where it was.
    val shown = planner.shown
    val destination = planner.query?.to
    fun framePlan(h: MapHandle) {
        val to = destination ?: return
        val route = when (shown) {
            is TripPlanner.Shown.Connection -> shown.journey.legs.flatMap { it.path }
            is TripPlanner.Shown.OnFoot -> shown.walk.path
            null -> emptyList()
        }
        val start = (planner.origin ?: planner.query?.from)?.coordinate ?: nearby.here
        val bounds = (route + listOfNotNull(start, to.coordinate)).bounds(marginM = 150.0) // never closer than a few streets
        val edge = edgePx.toInt()
        h.map.easeCamera(
            CameraUpdateFactory.newLatLngBounds(bounds, edge, statusBarPx + edge, edge, coveredPx.toInt() + edge / 2),
            700,
        )
        isFramed = true
    }
    LaunchedEffect(isSmallSheet) {
        val h = handle ?: return@LaunchedEffect
        if (isFramed && focus == null) framePlan(h)
    }
    val destinationName = if (destination == null) "" else placeTitle(destination)
    var wasPlanning by remember { mutableStateOf(false) }
    LaunchedEffect(handle, shown, planner.origin, destination, focus == null) {
        val h = handle ?: return@LaunchedEffect
        if (destination == null && !wasPlanning) return@LaunchedEffect
        val start = planner.origin ?: planner.query?.from
        MapLayers.setPlan(h.style, shown, start?.takeIf { it.kind != Place.Kind.HERE }?.coordinate, destination, destinationName)
        if (focus != null) return@LaunchedEffect
        if (destination == null) {
            wasPlanning = false
            h.map.moveCamera(CameraUpdateFactory.paddingTo(0.0, 0.0, 0.0, 0.0))
            model.camera?.let {
                val before = CameraPosition.Builder().target(LatLng(it.latitude, it.longitude)).zoom(it.zoom).bearing(it.bearing).build()
                h.map.easeCamera(CameraUpdateFactory.newCameraPosition(before), 600)
            }
            return@LaunchedEffect
        }
        wasPlanning = true
        model.hasCentred = true
        framePlan(h)
    }

    // Bottom sheet: a stop's board, the focused trip or the plan.
    LaunchedEffect(sheet) {
        val wasPlan = lastSheet == MapModel.Sheet.Plan
        lastSheet = sheet
        when {
            sheet == null -> sheetState.animateTo(SheetSize.HIDDEN)
            // a ride opened from the plan: it's on the map
            wasPlan && sheet is MapModel.Sheet.TripSheet -> sheetState.animateTo(SheetSize.HALF)
            sheetState.target == SheetSize.HIDDEN || sheetState.target == SheetSize.SMALL -> sheetState.animateTo(SheetSize.HALF)
        }
    }
    // A stop's board closes when dragged down; a trip and the plan only get small.
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.size }.drop(1).collect {
            if (it == SheetSize.HIDDEN && model.sheet != null) model.closeSheet()
        }
    }
    BackHandler(enabled = sheet != null) {
        // from a connection's steps back to the list first
        if (sheet == MapModel.Sheet.Plan && planner.open != null) planner.open = null else model.closeSheet()
    }

    MapSheet(
        state = sheetState,
        sizes = when (sheet) {
            null -> setOf(SheetSize.HIDDEN, SheetSize.SMALL, SheetSize.HALF, SheetSize.FULL)
            is MapModel.Sheet.StopBoard -> setOf(SheetSize.HIDDEN, SheetSize.HALF, SheetSize.FULL)
            else -> setOf(SheetSize.SMALL, SheetSize.HALF, SheetSize.FULL)
        },
        smallPx = smallSheetPx,
        halfPx = halfSheetPx,
        sheetContent = {
            when (sheet) {
                is MapModel.Sheet.StopBoard -> StopSheetContent(
                    boards = boardsFor(sheet.stop.id),
                    stop = sheet.stop,
                    here = nearby.here,
                    isFavourite = favourites.contains(sheet.stop.id),
                    onToggleFavourite = {
                        if (favourites.contains(sheet.stop.id)) favourites.remove(sheet.stop.id) else favourites.add(sheet.stop)
                    },
                    onOpenTrip = { model.openTrip(it) },
                )
                is MapModel.Sheet.TripSheet -> focus?.let { session ->
                    TripSheetContent(
                        session = session,
                        sheet = sheetState,
                        onClose = { model.closeSheet() },
                        onToggleFollow = {
                            session.following = !session.following
                            val h = handle ?: return@TripSheetContent
                            val trip = session.trip
                            val route = session.route ?: return@TripSheetContent
                            if (session.following && trip != null) {
                                route.locate(trip.stopovers.progress(session.now), trip.stopovers)?.let { follow(h, it, 700) }
                            } else {
                                frameRoute(h, route)
                            }
                        },
                    )
                }
                MapModel.Sheet.Plan -> PlanSheetContent(
                    planner = planner,
                    here = nearby.here,
                    locate = locate,
                    sheet = sheetState,
                    onEdit = { model.searching = it },
                    onOpenRide = { model.openTrip(it, fromPlan = true) },
                    onClose = model::closeSheet,
                )
                null -> Spacer(Modifier.height(1.dp))
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            val isPlainMap = focus == null && !planning
            if (model.radarOn && isPlainMap) {
                RadarStatus(
                    count = model.vehicles.size,
                    loading = model.radarLoading,
                    tooZoomedOut = model.tooZoomedOut,
                    error = model.radarError,
                    onRetry = model::retryRadar,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp, start = 64.dp, end = 64.dp),
                )
            }

            if (isPlainMap) {
                WhereToBar(
                    onClick = { model.searching = PlaceField.TO },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
                Column(
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SmallFloatingActionButton(
                        onClick = model::toggleRadar,
                        containerColor = if (model.radarOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        elevation = FloatingActionButtonDefaults.elevation(3.dp),
                    ) {
                        Icon(
                            if (model.radarOn) Icons.Filled.DirectionsBus else Icons.Outlined.DirectionsBus,
                            stringResource(if (model.radarOn) R.string.radar_hide else R.string.radar_show),
                        )
                    }
                    SmallFloatingActionButton(
                        onClick = {
                            val h = handle
                            val here = nearby.here
                            if (h != null && here != null) {
                                h.map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(here.latitude, here.longitude), 15.5), 600)
                            }
                            nearby.locateAndLoad()
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        elevation = FloatingActionButtonDefaults.elevation(3.dp),
                    ) {
                        Icon(Icons.Filled.MyLocation, stringResource(R.string.my_location))
                    }
                }
            }
        }
    }
}

/** The box around some points, with [marginM] metres to spare on every side. */
private fun List<Coordinate>.bounds(marginM: Double): LatLngBounds {
    val lat = marginM / 111_320
    val lon = lat / cos(Math.toRadians(first().latitude))
    return LatLngBounds.from(maxOf { it.latitude } + lat, maxOf { it.longitude } + lon, minOf { it.latitude } - lat, minOf { it.longitude } - lon)
}

/** Forward the screen's lifecycle to the MapView (start/resume/pause/stop/destroy). */
@Composable
private fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val state = lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
}

private suspend fun MapView.awaitMap(): MapLibreMap =
    suspendCancellableCoroutine { c -> getMapAsync { if (c.isActive) c.resume(it) } }

private suspend fun MapLibreMap.awaitStyle(uri: String): Style =
    suspendCancellableCoroutine { c -> setStyle(Style.Builder().fromUri(uri)) { if (c.isActive) c.resume(it) } }
