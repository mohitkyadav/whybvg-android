package com.mohitkyadav.whyberlin.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Base URL of the unofficial VBB transport.rest API (§2). */
const val API_BASE = "https://v6.vbb.transport.rest"

class ApiException(message: String) : Exception(message)

/**
 * Typed async networking against transport.rest (mirrors APIClient.swift).
 * Client-side processing (dedupe + time sort, nearby top-5) lives here so the
 * UI receives ready-to-render data.
 */
class ApiClient(private val baseUrl: String = API_BASE) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** GET /stops/{id}/departures?duration=30&remarks=true (§2.1). */
    suspend fun fetchDepartures(stopId: String): List<Departure> {
        val url = "$baseUrl/stops/${enc(stopId)}/departures?duration=30&remarks=true"
        val body = get(url)
        val res = json.decodeFromString(DeparturesResponse.serializer(), body)
        return process(res.departures)
    }

    /** GET /locations?query=…&results=8 — stops/stations only (§2.2). */
    suspend fun searchStops(query: String): List<Stop> {
        val url = "$baseUrl/locations?query=${enc(query)}&results=8&addresses=false&poi=false"
        val body = get(url)
        val list = json.decodeFromString(LocationListSerializer, body)
        return list.filter { it.isStop }.mapNotNull { it.toStop() }
    }

    /** GET /locations/nearby — distance-sorted; closest 5 stops (§2.3). */
    suspend fun fetchNearbyStops(latitude: Double, longitude: Double): List<Stop> {
        val url = "$baseUrl/locations/nearby?latitude=$latitude&longitude=$longitude&results=12"
        val body = get(url)
        val list = json.decodeFromString(LocationListSerializer, body)
        return list.filter { it.isStop }.take(5).mapNotNull { it.toStop() }
    }

    /** GET /stops/{id} — rehydrate a single stop (id → name) for the widget. */
    suspend fun fetchStop(id: String): Stop? {
        val body = get("$baseUrl/stops/${enc(id)}")
        val dto = json.decodeFromString(LocationDTO.serializer(), body)
        return dto.toStop() ?: Stop(id = id, name = dto.name ?: id)
    }

    // MARK: transport

    private suspend fun get(urlString: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "whyberlin-android/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw ApiException("HTTP $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val LocationListSerializer =
            kotlinx.serialization.builtins.ListSerializer(LocationDTO.serializer())

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        /** Dedupe by tripId (keep first), then sort ascending by effective time;
         *  timeless departures sort last (§2.1). */
        fun process(departures: List<Departure>): List<Departure> {
            val seen = HashSet<String>()
            val deduped = departures.filter { seen.add(it.tripId) }
            return deduped.sortedWith(compareBy(nullsLast()) { it.effectiveTime })
        }
    }
}
