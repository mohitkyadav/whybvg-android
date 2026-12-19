package com.mohitkyadav.whybvg.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mohitkyadav.whybvg.core.BvgClient
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.MapStops
import com.mohitkyadav.whybvg.core.Movement
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.StopLookup
import com.mohitkyadav.whybvg.core.Store
import com.mohitkyadav.whybvg.core.Timetables
import com.mohitkyadav.whybvg.core.Trip
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.hasArrived
import com.mohitkyadav.whybvg.core.toCoordinate
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Finds the nearest stops. The closest one's board opens (and loads); the
 * others are listed collapsed and load when tapped. Mirrors whybvg-ios NearbyModel.
 */
class NearbyModel(app: Application) : AndroidViewModel(app) {
    sealed interface Phase {
        data object Idle : Phase
        data object Locating : Phase
        data object Loaded : Phase
        data object NeedsPermission : Phase
        data object LocationOff : Phase
        data object NoStops : Phase
        data class Failed(val error: Throwable) : Phase
    }

    var phase by mutableStateOf<Phase>(Phase.Idle)
        private set
    var here by mutableStateOf<Coordinate?>(null)
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    val boards = DepartureBoards(Timetables.get(app)::departures)

    private val store = Store(app)
    private var job: Job? = null

    /** Full cycle: location fix → nearest stops (reused within 50 m) → open boards. */
    fun locateAndLoad(): Job {
        job?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch {
            if (boards.items.isEmpty()) phase = Phase.Locating
            try {
                val fix = LocationProvider.current(getApplication()).toCoordinate()
                here = fix
                val stops = nearestStops(fix)
                if (stops.isEmpty()) {
                    boards.setStops(emptyList()) { _, _ -> false }
                    phase = Phase.NoStops
                    return@launch
                }
                boards.setStops(stops) { i, _ -> i == 0 }
                phase = Phase.Loaded
                boards.refreshExpanded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: LocationProvider.Denied) {
                phase = Phase.NeedsPermission
            } catch (e: LocationProvider.Disabled) {
                if (boards.items.isEmpty()) phase = Phase.LocationOff
            } catch (e: Exception) {
                if (boards.items.isEmpty()) phase = Phase.Failed(e)
            }
        }.also { job = it }
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing = true
            locateAndLoad().join()
            isRefreshing = false
        }
    }

    fun permissionDenied() {
        if (boards.items.isEmpty()) phase = Phase.NeedsPermission
    }

    fun toggle(id: String) {
        val open = boards.board(id)?.isExpanded ?: return
        viewModelScope.launch { boards.setExpanded(id, !open) }
    }

    private suspend fun nearestStops(fix: Coordinate): List<Stop> {
        store.lookup?.let { if (TripRoute.metres(it.origin, fix) <= REUSE_RADIUS_M) return it.stops }
        val stops = BvgClient.nearbyStops(fix.latitude, fix.longitude, STOP_COUNT)
        if (stops.isNotEmpty()) store.lookup = StopLookup(fix, stops)
        return stops
    }

    companion object {
        const val STOP_COUNT = 4
        const val REUSE_RADIUS_M = 50.0
    }
}

/** Your saved stops and their boards; each remembers open/collapsed. */
class FavouritesModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    var stops by mutableStateOf<List<Stop>>(emptyList())
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    val timetables = Timetables.get(app)
    val boards = DepartureBoards(timetables::departures)

    private var collapsed = store.collapsed
    /** Set when the app goes to the background; open boards reload once next time. */
    var needsReload = true

    init {
        if (!store.hasFavouritesSaved) store.favourites = DEFAULT_STOPS
        stops = store.favourites
        syncBoards()
        // Fill in locations/modes from the bundled catalog (for distances and map icons).
        viewModelScope.launch {
            val catalog = StopCatalog.get(getApplication())
            val enriched = stops.map { s -> if (s.location == null || s.products == null) catalog.entry(s.id)?.stop ?: s else s }
            if (enriched != stops) {
                stops = enriched
                store.favourites = enriched
                syncBoards()
            }
        }
    }

    fun contains(id: String) = stops.any { it.id == id }

    fun add(stop: Stop) {
        if (contains(stop.id)) return
        stops = stops + stop.copy(distance = null)
        collapsed = collapsed - stop.id
        save()
        timetables.enqueue(listOf(stop.id))
        viewModelScope.launch { boards.setExpanded(stop.id, true) }
    }

    fun remove(id: String) {
        stops = stops.filterNot { it.id == id }
        collapsed = collapsed - id
        save()
        timetables.remove(id)
    }

    fun move(from: Int, to: Int) {
        if (from !in stops.indices || to !in stops.indices) return
        stops = stops.toMutableList().apply { add(to, removeAt(from)) }
        save()
    }

    fun toggle(id: String) {
        val open = boards.board(id)?.isExpanded ?: return
        collapsed = if (open) collapsed + id else collapsed - id
        store.collapsed = collapsed
        viewModelScope.launch { boards.setExpanded(id, !open) }
    }

    /** Download offline timetables that are missing or 7+ days old. */
    fun refreshTimetables() = timetables.refreshStale(stops.map { it.id })

    fun reloadIfNeeded() {
        if (!needsReload) return
        needsReload = false
        viewModelScope.launch { boards.refreshExpanded() }
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing = true
            boards.refreshExpanded()
            isRefreshing = false
        }
    }

    private fun save() {
        store.favourites = stops
        store.collapsed = collapsed
        syncBoards()
    }

    private fun syncBoards() {
        val c = collapsed
        boards.setStops(stops) { _, s -> s.id !in c }
    }

    companion object {
        /** The stops the earlier version of the app started with. */
        val DEFAULT_STOPS = listOf(
            Stop("900130511", "E.-Brändström-Str./Neumannstr. (Berlin)"),
            Stop("900130011", "U Vinetastr. (Berlin)"),
            Stop("900100011", "U Stadtmitte (Berlin)"),
        )
    }
}

/** State of the map tab: the open sheet, the radar and the focused trip. */
class MapModel(app: Application) : AndroidViewModel(app) {
    sealed interface Sheet {
        data class StopBoard(val stop: Stop) : Sheet
        data class TripSheet(val ref: TripRef) : Sheet
        /** The trip planner's connections. */
        data object Plan : Sheet
    }

    data class Camera(val latitude: Double, val longitude: Double, val zoom: Double, val bearing: Double)
    data class Bounds(val north: Double, val west: Double, val south: Double, val east: Double) {
        val latSpan get() = north - south
    }

    var sheet by mutableStateOf<Sheet?>(null)
    /** Boards for stops that are on no other list. */
    val boards = DepartureBoards(Timetables.get(app)::departures)
    /** Temporary stops and current modes, from the live API. */
    val stops = MapStops()
    /** The plain map's camera (not a followed trip's or a plan's). */
    var camera: Camera? = null
    var hasCentred = false

    // Trip planner ("Where to?")
    val planner = TripPlanner()
    val savedPlaces = Store(app).let { store -> SavedPlaces(store.savedPlaces) { store.savedPlaces = it } }
    /** The search that's open, for either end of a trip. */
    var searching by mutableStateOf<PlaceField?>(null)
    /** The focused trip was opened from the plan: closing it goes back there. */
    private var returnToPlan = false

    // Radar
    var radarOn by mutableStateOf(false)
        private set
    var vehicles by mutableStateOf<List<Movement>>(emptyList())
        private set
    var radarError by mutableStateOf<Throwable?>(null)
        private set
    var radarLoading by mutableStateOf(false)
        private set
    var bounds by mutableStateOf<Bounds?>(null)
        private set
    private var lastRadarFetch = 0L

    val tooZoomedOut: Boolean get() = (bounds?.latSpan ?: Double.MAX_VALUE) > RADAR_MAX_SPAN

    // Focused trip
    var focus by mutableStateOf<FocusSession?>(null)
        private set

    fun openStop(stop: Stop) {
        endFocus()
        planner.clear()
        sheet = Sheet.StopBoard(stop)
    }

    /** Follow a trip; [fromPlan]: it's a ride of the planned connection. */
    fun openTrip(ref: TripRef, fromPlan: Boolean = false) {
        if (!fromPlan) planner.clear()
        if (focus?.ref?.id != ref.id) focus = FocusSession(ref)
        returnToPlan = fromPlan
        sheet = Sheet.TripSheet(ref)
    }

    /** A search result (null: "My location") for one end of the trip. */
    fun pick(field: PlaceField, place: Place?) {
        searching = null
        if (field == PlaceField.FROM) planner.startFrom(place) else planner.goTo(place ?: return)
        sheet = Sheet.Plan
    }

    /** Close the sheet and what it's about; a ride opened from the plan goes back to it. */
    fun closeSheet() {
        if (returnToPlan) {
            endFocus()
            sheet = Sheet.Plan
            return
        }
        sheet = null
        endFocus()
        planner.clear()
    }

    private fun endFocus() {
        focus = null
        returnToPlan = false
    }

    fun toggleRadar() {
        radarOn = !radarOn
        if (!radarOn) {
            vehicles = emptyList()
            radarError = null
        } else {
            lastRadarFetch = 0
        }
    }

    fun retryRadar() {
        radarError = null
        lastRadarFetch = 0
    }

    fun updateBounds(b: Bounds) {
        bounds = b
        if (vehicles.isEmpty()) return
        if (tooZoomedOut) { vehicles = emptyList(); return }
        val latPad = (b.north - b.south) * 0.1
        val lonPad = (b.east - b.west) * 0.1
        vehicles = vehicles.filter { v ->
            val l = v.location ?: return@filter false
            l.latitude in (b.south - latPad)..(b.north + latPad) && l.longitude in (b.west - lonPad)..(b.east + lonPad)
        }
    }

    /** The polling loop while the radar is on and the map is visible; ≤ 1 call per 13 s. */
    suspend fun runRadar() {
        while (radarOn) {
            val b = bounds
            if (b != null && !tooZoomedOut && System.currentTimeMillis() - lastRadarFetch >= RADAR_INTERVAL_MS) {
                lastRadarFetch = System.currentTimeMillis()
                radarLoading = true
                try {
                    val found = BvgClient.radar(b.north, b.west, b.south, b.east)
                    if (radarOn) { vehicles = found; radarError = null }
                } catch (e: CancellationException) {
                    radarLoading = false
                    throw e
                } catch (e: Exception) {
                    radarError = e
                }
                radarLoading = false
            }
            delay(1000)
        }
    }

    companion object {
        const val RADAR_INTERVAL_MS = 13_000L
        /** Larger areas aren't fetched (~13 km north–south). */
        const val RADAR_MAX_SPAN = 0.12
    }
}

/**
 * The trip the map is focused on (a vehicle or a tapped departure): loads it
 * (with its route once), reloads it each minute until it arrives, and ticks a
 * clock each second to move the vehicle.
 */
class FocusSession(val ref: TripRef) {
    var trip by mutableStateOf<Trip?>(null)
        private set
    var route by mutableStateOf<TripRoute?>(null)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var now by mutableStateOf(Instant.now())
        private set
    /** The camera follows the vehicle; touching the map turns it off. */
    var following by mutableStateOf(true)

    private var lastLoad = 0L

    suspend fun load() {
        isLoading = true
        lastLoad = System.currentTimeMillis()
        try {
            val withShape = route == null
            val t = BvgClient.trip(ref.id, polyline = withShape)
            if (withShape) route = TripRoute(t)
            trip = t
            error = null
        } catch (e: CancellationException) {
            isLoading = false
            throw e
        } catch (e: Exception) {
            error = e
        }
        isLoading = false
    }

    suspend fun run() {
        if (trip == null) load()
        while (true) {
            delay(1000)
            now = Instant.now()
            val t = trip
            val due = System.currentTimeMillis() - lastLoad >= REFRESH_MS
            if (due && (t == null || !t.hasArrived(now))) load()
        }
    }

    companion object {
        const val REFRESH_MS = 60_000L
    }
}
