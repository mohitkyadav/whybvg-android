package com.mohitkyadav.whybvg.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.time.Instant

/**
 * A list of stop boards whose departures load on demand: only *expanded*
 * boards are fetched, one request at a time in list order. No polling —
 * data loads when the app opens or returns, on pull to refresh, and when a
 * board is opened. Mirrors whybvg-ios DepartureBoards.
 */
class DepartureBoards {
    data class Board(
        val stop: Stop,
        /** Null until the first load. */
        val departures: List<Departure>? = null,
        val error: Throwable? = null,
        val isLoading: Boolean = false,
        val isExpanded: Boolean = false,
        val loadedAt: Instant? = null,
        /** Shown as scheduled times (last data after a failed refresh). */
        val isScheduled: Boolean = false,
        /** How far ahead the data reaches (30 min after it was fetched). */
        val coveredUntil: Instant? = null,
    ) {
        val id: String get() = stop.id

        fun isOutdated(now: Instant): Boolean {
            if (isScheduled) return false
            val at = loadedAt ?: return false
            return now.epochSecond - at.epochSecond >= STALE_AFTER_S
        }
    }

    var items by mutableStateOf<List<Board>>(emptyList())
        private set
    var lastUpdated by mutableStateOf<Instant?>(null)
        private set

    private val inFlight = HashMap<String, CompletableDeferred<Unit>>()

    /** Replace the list, keeping data (and open state) for stops that stay. */
    fun setStops(stops: List<Stop>, expand: (Int, Stop) -> Boolean) {
        val previous = items.associateBy { it.id }
        items = stops.mapIndexed { i, stop ->
            previous[stop.id]?.copy(stop = mergeStop(previous[stop.id]!!.stop, stop))
                ?: Board(stop = stop, isExpanded = expand(i, stop))
        }
    }

    /** Keep the richer copy of a stop (one may lack location/products). */
    private fun mergeStop(old: Stop, new: Stop) = new.copy(
        location = new.location ?: old.location,
        products = new.products ?: old.products,
        distance = new.distance ?: old.distance,
    )

    fun board(id: String): Board? = items.firstOrNull { it.id == id }

    /** Make sure a single stop is listed (map sheets for stops on no other list). */
    fun ensureListed(stop: Stop) {
        if (board(stop.id) == null) items = items + Board(stop = stop, isExpanded = true)
    }

    fun setExpandedFlag(id: String, expanded: Boolean) = update(id) { it.copy(isExpanded = expanded) }

    /** Open or close a board; opening loads it unless its data is fresh. */
    suspend fun setExpanded(id: String, expanded: Boolean) {
        setExpandedFlag(id, expanded)
        if (expanded) ensureLoaded(id)
    }

    /** Load a board unless its data is fresh (re-opening within a minute costs nothing). */
    suspend fun ensureLoaded(id: String) {
        val b = board(id) ?: return
        if (b.isLoading) return
        val at = b.loadedAt
        if (!b.isScheduled && at != null && Instant.now().epochSecond - at.epochSecond < FRESH_FOR_S) return
        load(id)
    }

    /** Re-fetch every expanded board, one at a time in list order. */
    suspend fun refreshExpanded() {
        for (id in items.filter { it.isExpanded }.map { it.id }) load(id)
    }

    /** Fetch one board; a second call while it's loading waits for the first. */
    suspend fun load(id: String) {
        inFlight[id]?.let { it.await(); return }
        val done = CompletableDeferred<Unit>()
        inFlight[id] = done
        try {
            fetch(id)
        } finally {
            inFlight.remove(id)
            done.complete(Unit)
        }
    }

    private suspend fun fetch(id: String) {
        if (board(id) == null) return
        update(id) { it.copy(isLoading = true) }
        try {
            val deps = BvgClient.departures(id, WINDOW_MINUTES)
            val now = Instant.now()
            update(id) {
                it.copy(
                    departures = deps, error = null, isLoading = false, isScheduled = false,
                    loadedAt = now, coveredUntil = now.plusSeconds(WINDOW_MINUTES * 60L),
                )
            }
            lastUpdated = now
        } catch (e: CancellationException) {
            update(id) { it.copy(isLoading = false) }
            throw e
        } catch (e: Exception) {
            // Keep what we had, shown as scheduled times.
            update(id) { it.copy(isLoading = false, error = e, isScheduled = it.departures != null) }
        }
    }

    private inline fun update(id: String, transform: (Board) -> Board) {
        items = items.map { if (it.id == id) transform(it) else it }
    }

    companion object {
        const val WINDOW_MINUTES = 30
        const val FRESH_FOR_S = 60L
        const val STALE_AFTER_S = 5 * 60L

        /**
         * A board's rows: departures in the next 30 minutes (no further than
         * the data reaches), dropping ones that left over a minute ago,
         * collapsed to one row per line + direction with the following
         * departure as `next`.
         */
        fun upcoming(departures: List<Departure>, now: Instant, until: Instant?, scheduled: Boolean): List<DepartureGroup> {
            var end = now.plusSeconds(WINDOW_MINUTES * 60L)
            if (until != null && until.isBefore(end)) end = until
            val live = departures
                .filter { d ->
                    val t = d.time(scheduled) ?: return@filter d.cancelled
                    t.epochSecond - now.epochSecond > -60 && !t.isAfter(end)
                }
                .sortedWith(compareBy(nullsLast()) { it.time(scheduled) })
            val order = ArrayList<String>()
            val byKey = HashMap<String, MutableList<Departure>>()
            for (d in live) {
                val key = "${d.line.name.orEmpty()}|${d.direction.orEmpty()}"
                if (key !in byKey) order.add(key)
                byKey.getOrPut(key) { ArrayList() }.add(d)
            }
            return order.mapNotNull { key ->
                val deps = byKey[key] ?: return@mapNotNull null
                val lead = deps.first()
                val next = deps.drop(1).firstOrNull { !it.cancelled && it.time(scheduled) != null }
                DepartureGroup(lead, next)
            }
        }
    }
}

/** One disruption notice and the lines it was attached to. */
data class Disruption(val remark: Remark, val lines: List<Line>) {
    companion object {
        /** The warnings on a board's departures, once each, still valid at [now]. */
        fun collect(departures: List<Departure>, now: Instant): List<Disruption> {
            val order = ArrayList<String>()
            val remarks = HashMap<String, Remark>()
            val lines = HashMap<String, MutableList<Line>>()
            for (dep in departures) {
                for (r in dep.warnings) {
                    val until = r.validUntilInstant
                    if (until != null && until.isBefore(now)) continue
                    if (r.key !in remarks) { order.add(r.key); remarks[r.key] = r }
                    val list = lines.getOrPut(r.key) { ArrayList() }
                    if (list.none { it.name == dep.line.name }) list.add(dep.line)
                }
            }
            return order.mapNotNull { k -> remarks[k]?.let { Disruption(it, lines[k].orEmpty()) } }
        }
    }
}
