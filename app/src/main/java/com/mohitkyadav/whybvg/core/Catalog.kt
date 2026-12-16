package com.mohitkyadav.whybvg.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

/**
 * Every Berlin (fare zones A+B) stop, bundled as assets/stops.json (built from
 * VBB GTFS, shared with whybvg-ios) and searched on the device: adding a
 * favourite costs no API calls.
 */
class StopCatalog private constructor(val entries: List<Entry>) {
    data class Entry(
        val id: String,
        val name: String,
        val latitude: Double,
        val longitude: Double,
        /** Lines serving the stop by mode letter: u s t b f r. */
        val lines: Map<String, List<String>>,
    ) {
        /** The lines as badges, in mode order (U, S, regional, tram, bus, ferry). */
        val badges: List<Line> by lazy {
            listOf("u", "s", "r", "t", "b", "f").flatMap { mode ->
                lines[mode].orEmpty().map { Line(name = it, product = PRODUCT[mode]) }
            }
        }

        val stop: Stop
            get() = Stop(
                id = id,
                name = name,
                type = "stop",
                location = Coordinate(latitude, longitude),
                products = Products(
                    subway = "u" in lines,
                    suburban = "s" in lines,
                    regional = "r" in lines,
                    express = false,
                    tram = "t" in lines,
                    bus = "b" in lines,
                    ferry = "f" in lines,
                ),
            )

        val coordinate: Coordinate get() = Coordinate(latitude, longitude)
    }

    private val keys: List<String> = entries.map { key(it.name) }
    private val byId: Map<String, Entry> = entries.associateBy { it.id }

    fun entry(id: String): Entry? = byId[id]

    /**
     * Name search: prefix matches first, then matches anywhere; bigger hubs
     * (more lines) and then closer stops break ties. An empty query lists the
     * stops nearest to [here].
     */
    fun search(query: String, here: Coordinate?, limit: Int = 40): List<Entry> {
        val q = key(query)
        if (q.isEmpty()) {
            here ?: return emptyList()
            return entries.sortedBy { TripRoute.metres(it.coordinate, here) }.take(limit)
        }
        val hits = ArrayList<Pair<Entry, Double>>()
        keys.forEachIndexed { i, k ->
            val at = k.indexOf(q)
            if (at < 0) return@forEachIndexed
            val entry = entries[i]
            val lineCount = entry.lines.values.sumOf { it.size }
            var rank = (if (at == 0) 0.0 else 10_000.0) - minOf(lineCount, 30) * 50.0
            if (here != null) rank += TripRoute.metres(entry.coordinate, here) / 1000.0
            hits.add(entry to rank)
        }
        return hits.sortedBy { it.second }.take(limit).map { it.first }
    }

    companion object {
        private val PRODUCT = mapOf(
            "u" to "subway", "s" to "suburban", "t" to "tram", "b" to "bus", "f" to "ferry", "r" to "regional",
        )
        private val prefix = Regex("^(S\\+U|U\\+S|S|U)\\s+", RegexOption.IGNORE_CASE)
        private val marks = Regex("\\p{Mn}+")

        @Volatile private var shared: StopCatalog? = null
        private val lock = Mutex()

        /** Loaded once, off the main thread. */
        suspend fun get(context: Context): StopCatalog {
            shared?.let { return it }
            return lock.withLock {
                shared ?: withContext(Dispatchers.Default) { load(context) }.also { shared = it }
            }
        }

        private fun load(context: Context): StopCatalog {
            val text = context.assets.open("stops.json").bufferedReader().use { it.readText() }
            val rows = BvgClient.json.parseToJsonElement(text).jsonArray
            val entries = rows.mapNotNull { row ->
                val r = row as? JsonArray ?: return@mapNotNull null
                runCatching {
                    Entry(
                        id = r[0].jsonPrimitive.content,
                        name = r[1].jsonPrimitive.content,
                        latitude = r[2].jsonPrimitive.double,
                        longitude = r[3].jsonPrimitive.double,
                        lines = (r[4] as JsonObject).mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } },
                    )
                }.getOrNull()
            }
            return StopCatalog(entries)
        }

        /** Lower-cased, accent-folded, without "(Berlin)" and the S/U/S+U prefix. */
        fun key(s: String): String {
            val base = displayName(s).replace(prefix, "")
            val folded = Normalizer.normalize(base, Normalizer.Form.NFD).replace(marks, "")
            return folded.lowercase().replace("ß", "ss").trim()
        }
    }
}

/**
 * The U-Bahn + S-Bahn network (assets/transit_network.json, from VBB GTFS):
 * each line's real track shape and the stations on it. No network calls.
 */
@Serializable
data class TransitNetwork(val lines: List<NetLine> = emptyList(), val stations: List<Station> = emptyList()) {
    @Serializable
    data class NetLine(
        val name: String,
        val color: String,
        val stops: List<String> = emptyList(),
        /** [lon, lat] per stop, in travel order. */
        val coords: List<List<Double>> = emptyList(),
        /** [lon, lat] track geometry, when known. */
        val shape: List<List<Double>>? = null,
    ) {
        val path: List<List<Double>> get() = shape ?: coords
    }

    @Serializable
    data class Station(val id: String, val name: String, val lat: Double, val lng: Double, val lines: List<String> = emptyList()) {
        val stop: Stop
            get() = Stop(
                id = id,
                name = name,
                type = "station",
                location = Coordinate(lat, lng),
                products = Products(
                    subway = lines.any { it.startsWith("U") },
                    suburban = lines.any { it.startsWith("S") },
                ),
            )
    }

    companion object {
        @Volatile private var shared: TransitNetwork? = null
        private val lock = Mutex()

        suspend fun get(context: Context): TransitNetwork {
            shared?.let { return it }
            return lock.withLock {
                shared ?: withContext(Dispatchers.Default) {
                    val text = context.assets.open("transit_network.json").bufferedReader().use { it.readText() }
                    BvgClient.json.decodeFromString(serializer(), text)
                }.also { shared = it }
            }
        }
    }
}
