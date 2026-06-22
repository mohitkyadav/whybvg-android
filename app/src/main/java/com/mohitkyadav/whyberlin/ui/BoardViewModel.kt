package com.mohitkyadav.whyberlin.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.Departure
import com.mohitkyadav.whyberlin.core.Stop
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant

/** Per-stop board state (mirrors StopPoller.swift). */
data class StopState(
    val stop: Stop,
    val departures: List<Departure> = emptyList(),
    val isFetching: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: String? = null,
    val lastUpdated: Instant? = null,
)

/**
 * Owns one polling loop per stop, keeping them in sync with the favourites list
 * and the refresh interval (mirrors BoardModel + StopPoller). Keeps stale data
 * on error and exposes an observable map the UI reads by stop id.
 */
class BoardViewModel : ViewModel() {
    private val api = ApiClient()

    val states = mutableStateMapOf<String, StopState>()
    var order by mutableStateOf<List<Stop>>(emptyList())
        private set

    private val jobs = mutableMapOf<String, Job>()
    private var refreshMs = 30_000L
    private var active = false

    val isLoading: Boolean get() = states.values.any { it.isFetching }

    fun sync(stops: List<Stop>, refreshMs: Int) {
        this.refreshMs = refreshMs.toLong()
        order = stops
        val ids = stops.map { it.id }.toSet()

        // Drop pollers for removed stops.
        jobs.keys.filter { it !in ids }.forEach { id ->
            jobs.remove(id)?.cancel()
            states.remove(id)
        }
        // Add/refresh for current stops.
        for (stop in stops) {
            if (states[stop.id] == null) states[stop.id] = StopState(stop)
            if (active && jobs[stop.id]?.isActive != true) startPolling(stop)
        }
    }

    fun activate() {
        active = true
        order.forEach { if (jobs[it.id]?.isActive != true) startPolling(it) }
    }

    fun deactivate() {
        active = false
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    fun refreshAll() {
        order.forEach { startPolling(it) }
    }

    fun refreshStop(id: String) {
        order.firstOrNull { it.id == id }?.let { startPolling(it) }
    }

    private fun startPolling(stop: Stop) {
        jobs[stop.id]?.cancel()
        jobs[stop.id] = viewModelScope.launch {
            while (isActive) {
                fetch(stop)
                delay(refreshMs)
            }
        }
    }

    private suspend fun fetch(stop: Stop) {
        update(stop.id) { it.copy(isFetching = true) }
        try {
            val deps = api.fetchDepartures(stop.id)
            update(stop.id) {
                it.copy(
                    departures = deps,
                    isFetching = false,
                    hasLoaded = true,
                    error = null,
                    lastUpdated = Instant.now(),
                )
            }
        } catch (e: Exception) {
            update(stop.id) { it.copy(isFetching = false, error = e.message ?: "error") }
        }
    }

    private inline fun update(id: String, transform: (StopState) -> StopState) {
        val cur = states[id] ?: return
        states[id] = transform(cur)
    }

    override fun onCleared() {
        deactivate()
    }
}
