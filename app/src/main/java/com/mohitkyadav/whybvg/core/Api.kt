package com.mohitkyadav.whybvg.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Why a request failed; the UI turns this into a sentence. */
class ApiException(val kind: Kind, val status: Int? = null, cause: Throwable? = null) :
    Exception("${kind.name}${status?.let { " $it" } ?: ""}", cause) {
    enum class Kind {
        /** 429, or holding off after one: nothing was sent. */
        RATE_LIMITED,
        /** 5xx: the live data service itself is down. */
        OUTAGE,
        /** Another HTTP error. */
        HTTP,
        /** No connection, timeout. */
        NETWORK,
        /** An answer we couldn't read. */
        BAD_DATA,
    }
}

/**
 * The one door every API request goes through: at most [LIMIT] requests per
 * minute (well under transport.rest's ~100), and after a 429 nothing goes
 * out for a minute (or as long as Retry-After asks).
 */
object ApiGate {
    private const val LIMIT = 60
    private const val WINDOW_MS = 60_000L
    private val mutex = Mutex()
    private val sent = ArrayDeque<Long>()
    @Volatile private var blockedUntil = 0L

    suspend fun enter() {
        while (true) {
            val wait = mutex.withLock {
                val now = System.currentTimeMillis()
                if (blockedUntil > now) throw ApiException(ApiException.Kind.RATE_LIMITED)
                while (sent.isNotEmpty() && now - sent.first() >= WINDOW_MS) sent.removeFirst()
                if (sent.size < LIMIT) {
                    sent.addLast(now)
                    return
                }
                WINDOW_MS - (now - sent.first())
            }
            delay(wait.coerceAtLeast(50))
        }
    }

    fun backOff(seconds: Long) {
        val until = System.currentTimeMillis() + seconds * 1000
        if (until > blockedUntil) blockedUntil = until
    }
}

/**
 * Thin client for the unofficial `v6.bvg.transport.rest` API (VBB HAFAS),
 * the same service the iOS and web apps use. No key.
 */
object BvgClient {
    private const val BASE = "https://v6.bvg.transport.rest"

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** Stops near a coordinate, closest first; addresses and POIs dropped. */
    suspend fun nearbyStops(latitude: Double, longitude: Double, count: Int = 4): List<Stop> {
        val url = "$BASE/locations/nearby?latitude=$latitude&longitude=$longitude&results=12&poi=false&addresses=false"
        return get(url, ListSerializer(Stop.serializer())).filter { it.isStop }.take(count)
    }

    /** Every stop within [radius] metres of a point. */
    suspend fun stops(latitude: Double, longitude: Double, radius: Int): List<Stop> {
        val url = "$BASE/locations/nearby?latitude=$latitude&longitude=$longitude&distance=$radius&results=150&poi=false&addresses=false"
        return get(url, ListSerializer(Stop.serializer())).filter { it.isStop }
    }

    /** Departures in the next [minutes], de-duplicated by trip and sorted by (live) time. */
    suspend fun departures(stopId: String, minutes: Int = 30): List<Departure> {
        val url = "$BASE/stops/${enc(stopId)}/departures?duration=$minutes&remarks=true"
        val seen = HashSet<String>()
        return get(url, DeparturesResponse.serializer()).departures.map { it.copy(line = it.line.withFullName()) }
            .filter { seen.add(it.tripId) }
            .sortedWith(compareBy(nullsLast()) { it.time })
    }

    /** A stop's planned departures for the 24 hours from [from], for [Timetables]. */
    suspend fun timetable(stopId: String, from: Instant): List<Departure> {
        val start = from.truncatedTo(ChronoUnit.SECONDS)
        // without `results` the API stops at 50
        val url = "$BASE/stops/${enc(stopId)}/departures?when=${enc(start.toString())}&duration=1440&results=10000&remarks=false"
        return get(url, DeparturesResponse.serializer(), timeoutMs = 45_000).departures.map { it.copy(line = it.line.withFullName()) }
    }

    /** A vehicle's trip with all stops; [polyline] adds the route shape (the bulk of the answer). */
    suspend fun trip(id: String, polyline: Boolean = true): Trip {
        val url = "$BASE/trips/${enc(id)}?stopovers=true&remarks=true&polyline=$polyline"
        return get(url, TripResponse.serializer(), timeoutMs = 20_000).trip.let { it.copy(line = it.line.withFullName()) }
    }

    /** Vehicles inside a map area. */
    suspend fun radar(north: Double, west: Double, south: Double, east: Double): List<Movement> {
        val url = "$BASE/radar?north=$north&west=$west&south=$south&east=$east" +
            "&results=256&duration=30&frames=1&polylines=false"
        return get(url, RadarResponse.serializer(), timeoutMs = 20_000).movements.filter { it.location != null }
            .map { it.copy(line = it.line.withFullName()) }
    }

    /** Stops, addresses and places matching what you typed, best first, those in and around Berlin before others. */
    suspend fun places(query: String, count: Int = 10): List<Place> {
        val url = "$BASE/locations?query=${enc(query)}&results=$count&stops=true&addresses=true&poi=true&linesOfStops=false"
        return get(url, ListSerializer(ApiPlace.serializer())).mapNotNull { it.place }.berlinFirst()
    }

    /**
     * Connections from one place to another (1 call), with each ride's stops
     * and route shape. [laterThan]: a previous answer's `laterRef`, for the
     * connections after it.
     */
    suspend fun journeys(from: Place, to: Place, time: JourneyTime, laterThan: String? = null): JourneysResponse {
        val response = get(journeysUrl(from, to, time, laterThan), JourneysResponse.serializer(), timeoutMs = 25_000)
        return response.copy(journeys = response.journeys.map { it.withFullLineNames() })
    }

    internal fun journeysUrl(from: Place, to: Place, time: JourneyTime, laterThan: String? = null): String {
        val query = from.query("from") + to.query("to") + listOf(
            "results" to "4", "stopovers" to "true", "polylines" to "true", "remarks" to "true",
        ) + when {
            laterThan != null -> listOf("laterThan" to laterThan)
            time is JourneyTime.Departure -> listOf("departure" to time.at.truncatedTo(ChronoUnit.SECONDS).toString())
            time is JourneyTime.Arrival -> listOf("arrival" to time.at.truncatedTo(ChronoUnit.SECONDS).toString())
            else -> emptyList()
        }
        return "$BASE/journeys?" + query.joinToString("&") { (key, value) -> "$key=${enc(value)}" }
    }

    internal fun Journey.withFullLineNames() = copy(legs = legs.map { it.copy(line = it.line?.withFullName()) })

    /**
     * GET + decode through [ApiGate]. A transient failure (5xx, timeout,
     * dropped connection) gets one retry after a short pause; a 429 makes the
     * gate hold every request for a while.
     */
    private suspend fun <T> get(
        url: String,
        strategy: DeserializationStrategy<T>,
        timeoutMs: Int = 12_000,
        attempts: Int = 2,
    ): T {
        var attempt = 1
        while (true) {
            try {
                ApiGate.enter()
                return fetch(url, strategy, timeoutMs)
            } catch (e: ApiException) {
                val transient = e.kind == ApiException.Kind.OUTAGE || e.kind == ApiException.Kind.NETWORK
                if (!transient || attempt >= attempts) throw e
                delay(600L * attempt)
                attempt++
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun <T> fetch(url: String, strategy: DeserializationStrategy<T>, timeoutMs: Int): T = withContext(Dispatchers.IO) {
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "whybvg-android/2.0")
            }
        } catch (e: IOException) {
            throw ApiException(ApiException.Kind.NETWORK, cause = e)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                if (code == 429) {
                    val retryAfter = conn.getHeaderField("Retry-After")?.toLongOrNull()
                    ApiGate.backOff(maxOf(retryAfter ?: 60, 30))
                    throw ApiException(ApiException.Kind.RATE_LIMITED, code)
                }
                throw ApiException(if (code >= 500) ApiException.Kind.OUTAGE else ApiException.Kind.HTTP, code)
            }
            // decoded as it arrives: a day's timetable is several MB
            conn.inputStream.use { json.decodeFromStream(strategy, it) }
        } catch (e: SocketTimeoutException) {
            throw ApiException(ApiException.Kind.NETWORK, cause = e)
        } catch (e: IOException) {
            throw ApiException(ApiException.Kind.NETWORK, cause = e)
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException(ApiException.Kind.BAD_DATA, cause = e)
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
