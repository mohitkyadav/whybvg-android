package com.mohitkyadav.whybvg.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohitkyadav.whybvg.core.BvgClient
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Journey
import com.mohitkyadav.whybvg.core.JourneyTime
import com.mohitkyadav.whybvg.core.JourneysResponse
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.TripRoute
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

/**
 * The trip planner behind the map's "Where to?": where from and where to,
 * when, and the connections found. 1 call per plan and 1 per "Later", no
 * polling. A destination within 2 km also gets a walk (an estimate, no call).
 * Mirrors whybvg-ios TripPlanner.
 */
class TripPlanner(
    private val search: suspend (Place, Place, JourneyTime, String?) -> JourneysResponse = BvgClient::journeys,
) {
    enum class Phase { LOADING, LOADED, FAILED }

    /** What a plan is for; any change plans again. [from] null: where you are. */
    data class Query(val from: Place?, val to: Place, val time: JourneyTime)

    /** Walking to the destination: streets ≈ 1.3 × the straight line, at 4.8 km/h. */
    data class Walk(val metres: Double, val path: List<Coordinate>) {
        val minutes: Int get() = maxOf(1, (metres / WALKING_SPEED / 60).roundToInt())
    }

    /** What the map draws. */
    sealed interface Shown {
        data class Connection(val journey: Journey) : Shown
        data class OnFoot(val walk: Walk) : Shown
    }

    /** null: not planning. */
    var query by mutableStateOf<Query?>(null)
        private set
    var phase by mutableStateOf(Phase.LOADING)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    var journeys by mutableStateOf<List<Journey>>(emptyList())
        private set
    var walk by mutableStateOf<Walk?>(null)
        private set
    /** The start the last plan used ("My location" as it was then). */
    var origin by mutableStateOf<Place?>(null)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set
    var moreError by mutableStateOf<Throwable?>(null)
        private set
    private var laterRef by mutableStateOf<String?>(null)

    /** The connection whose steps are open (its ID, or [WALK]); null shows the list. */
    var open by mutableStateOf<String?>(null)

    val isActive: Boolean get() = query != null
    val canLoadLater: Boolean get() = laterRef != null

    /** The open connection (or walk), else the first one found. */
    val shown: Shown? by derivedStateOf {
        val journey = journeys.firstOrNull { it.id == open }
        when {
            journey != null -> Shown.Connection(journey)
            open == WALK && walk != null -> Shown.OnFoot(walk!!)
            journeys.isNotEmpty() -> Shown.Connection(journeys.first())
            else -> walk?.let(Shown::OnFoot)
        }
    }

    /** The query the results are for, so coming back to the map doesn't plan again. */
    private var planned: Query? = null
    /** Counts the plans; an answer to an older one is dropped. */
    private var run = 0

    /** Start planning a trip to [place], or change where it goes. */
    fun goTo(place: Place) {
        query = query?.copy(to = place) ?: Query(from = null, to = place, time = JourneyTime.Now)
    }

    /** Change the start; null = where you are. */
    fun startFrom(place: Place?) {
        query = query?.copy(from = place)
    }

    fun setTime(time: JourneyTime) {
        query = query?.copy(time = time)
    }

    /** Start becomes destination and the other way round. */
    fun swap(here: Coordinate?) {
        val q = query ?: return
        val start = q.from ?: here?.let(Place::here) ?: return
        query = q.copy(from = q.to.takeIf { it.kind != Place.Kind.HERE }, to = start)
    }

    /** Back to the plain map. */
    fun clear() {
        run++
        query = null
        planned = null
        reset()
        origin = null
    }

    private fun reset() {
        phase = Phase.LOADING
        error = null
        journeys = emptyList()
        walk = null
        laterRef = null
        moreError = null
        open = null
    }

    /** Find connections for the current query, unless they're already there (1 call). */
    suspend fun planIfNeeded(locate: suspend () -> Coordinate?) {
        if (query != null && query != planned) plan(locate)
    }

    /** Find connections for the current query (1 call). [locate]: where you are. */
    suspend fun plan(locate: suspend () -> Coordinate?) {
        val q = query ?: return
        val id = ++run
        planned = null
        reset()
        try {
            val start = q.from ?: locate()?.let(Place::here)
            if (id != run) return
            if (start == null) {
                fail(q, LocationProvider.Unavailable())
                return
            }
            origin = start
            val onFoot = walk(start, q.to)
            val answer = try {
                search(start, q.to, q.time, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (id != run) return
                walk = onFoot
                fail(q, e)
                return
            }
            if (id != run) return
            walk = onFoot
            journeys = answer.journeys.usable(onFoot)
            laterRef = answer.laterRef
            phase = Phase.LOADED
            planned = q
        } catch (e: CancellationException) {
            throw e // left the map: plans again on the way back
        }
    }

    private fun fail(q: Query, e: Throwable) {
        error = e
        phase = Phase.FAILED
        planned = q
    }

    /** The next connections after the ones listed (1 call). */
    suspend fun loadLater() {
        val q = query ?: return
        val start = origin ?: return
        val ref = laterRef ?: return
        if (isLoadingMore) return
        val id = run
        isLoadingMore = true
        moreError = null
        try {
            val answer = search(start, q.to, q.time, ref)
            if (id != run) return
            journeys = (journeys + answer.journeys.usable(walk)).distinctBy { it.id }
            laterRef = answer.laterRef
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (id == run) moreError = e
        } finally {
            isLoadingMore = false
        }
    }

    /** With our own walk row, the planner's walk-only answer is a duplicate. */
    private fun List<Journey>.usable(walk: Walk?) =
        filter { it.legs.isNotEmpty() && (walk == null || it.rides.isNotEmpty()) }.distinctBy { it.id }

    companion object {
        const val WALK = "walk"
        /** Destinations closer than this (straight line) also get a walk. */
        const val WALKING_LIMIT_M = 2_000.0
        private const val WALKING_SPEED = 1.33

        fun walk(from: Place, to: Place): Walk? {
            val straight = TripRoute.metres(from.coordinate, to.coordinate)
            return if (straight > WALKING_LIMIT_M) null else Walk(straight * 1.3, listOf(from.coordinate, to.coordinate))
        }
    }
}

/**
 * Places starred in the trip planner's search, listed under the empty search
 * field. Separate from the favourite stops, whose departures the Favourites
 * tab shows. Kept on the device.
 */
class SavedPlaces(initial: List<Place>, private val save: (List<Place>) -> Unit) {
    var places by mutableStateOf(initial)
        private set

    fun contains(place: Place) = places.any { it.id == place.id }

    /** Save it, or forget it if it's saved. */
    fun toggle(place: Place) {
        places = if (contains(place)) places.filterNot { it.id == place.id } else places + place
        save(places)
    }
}
