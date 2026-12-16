package com.mohitkyadav.whybvg.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

/**
 * BVG's live answer for the parts of the map you've zoomed into, on top of the
 * bundled stop list. During construction BVG sets up temporary stops with ids
 * of their own, often missing from the published timetable, and the modes at
 * the original stop change. Mirrors whybvg-ios MapStops.swift.
 */
class MapStops(
    private val fetch: suspend (centre: Coordinate, radius: Int) -> List<Stop> =
        { centre, radius -> BvgClient.stops(centre.latitude, centre.longitude, radius) },
) {
    var live by mutableStateOf<Map<String, Stop>>(emptyMap())
        private set

    private class Answer(val centre: Coordinate, val at: Long)
    private var answers = listOf<Answer>()
    private var retryAfter = 0L

    /**
     * Asks for the stops around [centre], unless that area is already known.
     * Failures stay silent (the bundled stops are on the map anyway) and pause
     * the next try.
     */
    suspend fun topUp(centre: Coordinate, now: Long = System.currentTimeMillis()) {
        answers = answers.filter { now - it.at in 0..MAX_AGE_MS }
        if (now < retryAfter || answers.any { TripRoute.metres(it.centre, centre) < REUSE_METRES }) return
        val found = try {
            fetch(centre, RADIUS_METRES)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            retryAfter = now + RETRY_MS
            return
        }
        answers = answers + Answer(centre, now)
        // without the API's distance: it's from the map's centre, not from you
        live = live + found.associate { it.id to it.copy(distance = null) }
    }

    companion object {
        /** One small call covers this much around the map's centre… */
        const val RADIUS_METRES = 1_200
        /** …and is reused until the centre is this far from every earlier one. */
        const val REUSE_METRES = 500.0
        private const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
        private const val RETRY_MS = 30_000L

        /**
         * Every stop the map shows, by id. The later source wins: stations
         * past the city limits come from the drawn [network], the rest from the
         * bundled list, then what's [live], then the [nearby] stops.
         */
        fun merge(network: TransitNetwork, bundled: List<Stop>, live: Map<String, Stop>, nearby: List<Stop>): Map<String, Stop> {
            val all = LinkedHashMap<String, Stop>(bundled.size + 100)
            network.stations.forEach { all[it.id] = it.stop }
            bundled.forEach { all[it.id] = it }
            all.putAll(live)
            nearby.forEach { if (it.location != null) all[it.id] = it }
            return all
        }
    }
}
