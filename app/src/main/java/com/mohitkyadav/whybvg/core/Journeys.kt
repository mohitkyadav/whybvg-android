package com.mohitkyadav.whybvg.core

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

// The trip planner's data: places from the search and connections from
// `/journeys`. Mirrors whybvg-ios Journeys.swift.

/**
 * A start or destination for the trip planner: a stop, a street address, a
 * place (shop, park, venue…), or where you are.
 */
@Serializable
data class Place(
    val kind: Kind,
    /** The stop's ID (stops are planned by ID; everything else by coordinate). */
    val stopId: String? = null,
    val name: String,
    val coordinate: Coordinate,
    /** Which modes serve a stop, for its icon. */
    val products: Products? = null,
) {
    @Serializable
    enum class Kind { HERE, STOP, ADDRESS, POI }

    val id: String get() = "$kind|${stopId ?: name}|${coordinate.latitude},${coordinate.longitude}"

    /** The first part of the name: "Torstraße 1" of "Torstraße 1, Berlin-Mitte". */
    val title: String
        get() = when (kind) {
            Kind.STOP -> displayName(name)
            Kind.HERE -> name
            Kind.ADDRESS, Kind.POI -> name.substringBefore(',').trim()
        }

    /** The rest of an address's or place's name ("Berlin-Mitte"), if any. */
    val subtitle: String?
        get() = if (kind == Kind.ADDRESS || kind == Kind.POI) {
            name.substringAfter(',', "").trim().ifEmpty { null }
        } else {
            null
        }

    /** How the planner API is told about this place, as `from…` or `to…`. */
    fun query(prefix: String): List<Pair<String, String>> =
        if (kind == Kind.STOP && stopId != null) {
            listOf(prefix to stopId)
        } else {
            listOf(
                "$prefix.latitude" to coordinate.latitude.toString(),
                "$prefix.longitude" to coordinate.longitude.toString(),
                "$prefix.address" to name,
            )
        }

    companion object {
        /** Where you are; the app shows its own translated name for it. */
        fun here(at: Coordinate) = Place(Kind.HERE, name = "My location", coordinate = at)

        fun of(stop: Stop): Place? = stop.location?.let {
            Place(Kind.STOP, stopId = stop.id, name = stop.name, coordinate = it, products = stop.products)
        }
    }
}

/**
 * A location as the API sends it: a stop (`location` nested) or an
 * address/place (coordinates at the top).
 */
@Serializable
data class ApiPlace(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val address: String? = null,
    val poi: Boolean? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val location: Coordinate? = null,
    val products: Products? = null,
) {
    val coordinate: Coordinate?
        get() = if (latitude != null && longitude != null) Coordinate(latitude, longitude) else location

    val isStop: Boolean get() = type == "stop" || type == "station"

    /** What to show for it: a stop's name, else the address. */
    val label: String get() = (if (isStop) name else address ?: name).orEmpty()

    val place: Place?
        get() {
            val at = coordinate ?: return null
            if (label.isEmpty()) return null
            if (isStop) return id?.let { Place(Place.Kind.STOP, stopId = it, name = label, coordinate = at, products = products) }
            return Place(if (poi == true) Place.Kind.POI else Place.Kind.ADDRESS, name = label, coordinate = at)
        }
}

/**
 * Berlin first, then its surroundings, then the rest, each in the API's
 * order: it searches all of Germany, so "kottb" also finds Cottbus.
 */
internal fun List<Place>.berlinFirst(): List<Place> = sortedBy {
    val metres = TripRoute.metres(BERLIN, it.coordinate)
    when {
        metres <= 20_000 -> 0
        metres <= 35_000 -> 1 // Potsdam, Oranienburg, Königs Wusterhausen
        else -> 2
    }
}

private val BERLIN = Coordinate(52.5200, 13.4050)

/** When to travel. */
sealed interface JourneyTime {
    val at: Instant?

    data object Now : JourneyTime {
        override val at: Instant? = null
    }
    data class Departure(override val at: Instant) : JourneyTime
    data class Arrival(override val at: Instant) : JourneyTime
}

@Serializable
data class JourneysResponse(val journeys: List<Journey> = emptyList(), val laterRef: String? = null)

/** One connection between two places: walks and rides, in order. */
@Serializable
data class Journey(val legs: List<Leg> = emptyList(), val refreshToken: String? = null) {
    val id: String
        get() = refreshToken ?: legs.joinToString(",") { "${it.tripId ?: "walk"}@${it.plannedDeparture?.epochSecond ?: 0}" }

    val rides: List<Leg> get() = legs.filter { !it.isWalk }
    val changes: Int get() = maxOf(0, rides.size - 1)

    /** Live (else planned) start and end. */
    val departure: Instant? get() = legs.firstOrNull()?.departureTime
    val arrival: Instant? get() = legs.lastOrNull()?.arrivalTime
    val startsWithWalk: Boolean get() = legs.firstOrNull()?.isWalk ?: false
    val minutes: Int? get() = minutesBetween(departure, arrival)?.coerceAtLeast(0)

    /** A ride is cancelled: this connection won't work as planned. */
    val isCancelled: Boolean get() = rides.any { it.cancelled }

    /** The planner thinks a change can't be made in time (delays). */
    val changeAtRisk: Boolean get() = rides.any { it.reachable == false }

    /** The rides' service notices, once each. */
    val notices: List<Disruption>
        get() = rides
            .flatMap { ride -> ride.warnings.map { Disruption(it, listOfNotNull(ride.line)) } }
            .distinctBy { it.remark.key }
}

/** One part of a connection: a walk, or a ride on one vehicle. */
@Serializable
data class Leg(
    val origin: ApiPlace = ApiPlace(),
    val destination: ApiPlace = ApiPlace(),
    @Serializable(with = IsoInstant::class) val departure: Instant? = null,
    @Serializable(with = IsoInstant::class) val plannedDeparture: Instant? = null,
    val departureDelay: Int? = null,
    @Serializable(with = IsoInstant::class) val arrival: Instant? = null,
    @Serializable(with = IsoInstant::class) val plannedArrival: Instant? = null,
    val arrivalDelay: Int? = null,
    val departurePlatform: String? = null,
    val plannedDeparturePlatform: String? = null,
    val arrivalPlatform: String? = null,
    val plannedArrivalPlatform: String? = null,
    val walking: Boolean = false,
    /** Walks: metres. */
    val distance: Int? = null,
    val line: Line? = null,
    val direction: String? = null,
    val tripId: String? = null,
    val cancelled: Boolean = false,
    /** false: the planner doubts this ride can be caught (a late arrival before it). */
    val reachable: Boolean? = null,
    val stopovers: List<Stopover> = emptyList(),
    val polyline: FeatureCollectionDto? = null,
    val remarks: List<Remark>? = null,
) {
    val isWalk: Boolean get() = walking || line == null
    /** A walk of 0 m (you're already at the stop) isn't worth showing. */
    val isWorthShowing: Boolean get() = !isWalk || distance != 0
    val warnings: List<Remark> get() = remarks.orEmpty().filter { it.isWarning }

    val departureTime: Instant? get() = departure ?: plannedDeparture
    val arrivalTime: Instant? get() = arrival ?: plannedArrival
    val departureDelayMinutes: Int get() = ((departureDelay ?: 0) / 60.0).roundToInt()
    val arrivalDelayMinutes: Int get() = ((arrivalDelay ?: 0) / 60.0).roundToInt()
    val platformOn: String? get() = departurePlatform ?: plannedDeparturePlatform
    val platformOff: String? get() = arrivalPlatform ?: plannedArrivalPlatform
    val minutes: Int get() = maxOf(1, minutesBetween(departureTime, arrivalTime) ?: 1)

    /** The stops between getting on and off. */
    val stopsBetween: List<Stopover> get() = stopovers.drop(1).dropLast(1)

    /** Its shape on the map: the route when sent, else straight between its stops. */
    val path: List<Coordinate>
        get() {
            val shape = polyline?.coordinates.orEmpty()
            if (shape.size > 1) return shape
            val stops = stopovers.mapNotNull { it.stop.location }
            if (stops.size > 1) return stops
            return listOfNotNull(origin.coordinate, destination.coordinate)
        }

    /** The vehicle's whole trip, for the live trip view. */
    val tripRef: TripRef?
        get() = if (tripId != null && line != null) TripRef(tripId, line, direction, stopId = origin.id) else null
}

/** Whole minutes from [start] to [end], rounded. */
fun minutesBetween(start: Instant?, end: Instant?): Int? =
    if (start == null || end == null) null else (Duration.between(start, end).seconds / 60.0).roundToInt()
