package com.mohitkyadav.whybvg.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Offline timetables for favourite stops: the next 10 days of planned
 * departures, saved on the device and shown (as scheduled times) when the
 * live API doesn't answer. Mirrors whybvg-ios TimetableStore.
 *
 * Gentle on the API: one download queue, one request at a time (one day of
 * one stop per request) with a pause in between, and it stops at the first
 * failure (the next app open retries). A stop is downloaded again only once
 * its timetable is 7 days old, which leaves 3 days of slack if the API is
 * down that day.
 *
 * Used from the main thread; reading and writing happen off it.
 */
class Timetables internal constructor(
    private val dir: File,
    private val scope: CoroutineScope,
    private val pauseMs: Long = PAUSE_MS,
    private val clock: () -> Instant = Instant::now,
    private val day: suspend (stopId: String, from: Instant) -> List<Departure> = BvgClient::timetable,
) {
    /** A saved timetable's next hours; [until]: how far they reach. */
    class Saved(val departures: List<Departure>, val fetchedAt: Instant, val until: Instant)

    /** When each stop's timetable was downloaded (its file's date). */
    var fetchedAt by mutableStateOf(
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .associate { it.nameWithoutExtension to Instant.ofEpochMilli(it.lastModified()) },
    )
        private set
    /** The stop being downloaded right now. */
    var downloading by mutableStateOf<String?>(null)
        private set
    var queue by mutableStateOf<List<String>>(emptyList())
        private set

    private var running = false
    private var current: Job? = null

    /** The last day a stop's timetable reaches. */
    fun until(id: String): Instant? = fetchedAt[id]?.plus(SPAN)

    /** Queue the stops whose timetable is missing or 7+ days old. */
    fun refreshStale(ids: List<String>) = enqueue(
        ids.filter { id -> fetchedAt[id].let { it == null || Duration.between(it, clock()) >= REFRESH_AFTER } },
    )

    fun enqueue(ids: List<String>) {
        queue = (queue + ids.filter { it != downloading }).distinct()
        if (running || queue.isEmpty()) return
        running = true
        scope.launch { runQueue() }
    }

    /** Forget a stop's timetable, stopping its download if it's the one running. */
    fun remove(id: String) {
        queue = queue - id
        fetchedAt = fetchedAt - id
        val job = current.takeIf { downloading == id }
        if (job != null) downloading = null // so adding it again queues a new download
        scope.launch {
            job?.cancelAndJoin() // it may be writing the file
            withContext(Dispatchers.IO) { file(id).delete() }
        }
    }

    /** Planned departures from just now to 3 hours ahead; null if none are saved (or they ran out). */
    suspend fun departures(id: String): Saved? {
        val from = fetchedAt[id] ?: return null
        val now = clock()
        val end = minOf(now.plus(AHEAD), from.plus(SPAN))
        if (!end.isAfter(now)) return null
        return withContext(Dispatchers.IO) {
            runCatching { BvgClient.json.decodeFromString(Timetable.serializer(), file(id).readText()) }.getOrNull()
                ?.let { Saved(it.departures(now.minusSeconds(120), end), from, end) }
        }
    }

    private suspend fun runQueue() {
        try {
            delay(pauseMs) // the live departures on screen go first
            while (true) {
                val id = queue.firstOrNull() ?: return
                queue = queue.drop(1)
                downloading = id
                // its own job, so removing that favourite stops only this one
                val job = scope.async { download(id) }
                current = job
                try {
                    job.await()
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                } catch (e: Exception) {
                    queue = emptyList() // API trouble: keep what's saved, try again next app open
                    return
                }
            }
        } finally {
            running = false
            downloading = null
            current = null
        }
    }

    private suspend fun download(id: String) {
        val start = clock()
        val builder = Timetable.Builder()
        for (d in 0 until DAYS) {
            if (d > 0) delay(pauseMs)
            val departures = day(id, start.plus(Duration.ofDays(d)))
            withContext(Dispatchers.Default) { builder.add(departures) }
        }
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val temp = File(dir, "$id.tmp")
            temp.writeText(BvgClient.json.encodeToString(Timetable.serializer(), builder.build()))
            temp.setLastModified(start.toEpochMilli())
            check(temp.renameTo(file(id))) { "Couldn't save the timetable" }
        }
        fetchedAt = fetchedAt + (id to start)
        delay(pauseMs)
    }

    private fun file(id: String) = File(dir, "$id.json")

    companion object {
        const val DAYS = 10L
        private val SPAN = Duration.ofDays(DAYS)
        private val REFRESH_AFTER = Duration.ofDays(7)
        private val AHEAD = Duration.ofHours(3)
        /** At most ~15 requests a minute, leaving room for live departures. */
        private const val PAUSE_MS = 4_000L

        @Volatile private var shared: Timetables? = null

        fun get(context: Context): Timetables = shared ?: synchronized(this) {
            shared ?: Timetables(
                // not worth backing up: it's downloaded again anyway
                File(context.applicationContext.noBackupFilesDir, "timetables"),
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            ).also { shared = it }
        }
    }
}

/**
 * A stop's planned departures, stored compactly: lines, directions and
 * platforms are listed once; each row is
 * [unix time, line, direction, platform (-1 = none)].
 */
@Serializable
internal class Timetable(
    val lines: List<Line>,
    val directions: List<String>,
    val platforms: List<String>,
    val rows: List<List<Long>>,
) {
    /** The departures between two times, as a board's. */
    fun departures(from: Instant, to: Instant): List<Departure> = rows
        .filter { it.size == 4 && it[0] in from.epochSecond..to.epochSecond }
        .mapNotNull { (time, line, direction, platform) ->
            Departure(
                tripId = "${Departure.TIMETABLE}$time-$line-$direction-$platform",
                plannedWhen = Instant.ofEpochSecond(time),
                platform = platforms.getOrNull(platform.toInt()),
                direction = directions.getOrNull(direction.toInt()) ?: return@mapNotNull null,
                line = lines.getOrNull(line.toInt()) ?: return@mapNotNull null,
            )
        }

    class Builder {
        private val lines = LinkedHashMap<Line, Long>()
        private val directions = LinkedHashMap<String, Long>()
        private val platforms = LinkedHashMap<String, Long>()
        private val rows = LinkedHashSet<List<Long>>()

        fun add(departures: List<Departure>) {
            for (d in departures) {
                // a cancellation days ahead is planned work: not in the timetable
                val time = d.plannedWhen
                if (d.cancelled || time == null) continue
                rows.add(
                    listOf(
                        time.epochSecond, lines.index(d.line), directions.index(d.direction.orEmpty()),
                        (d.plannedPlatform ?: d.platform)?.let { platforms.index(it) } ?: -1,
                    ),
                )
            }
        }

        fun build() = Timetable(
            lines.keys.toList(), directions.keys.toList(), platforms.keys.toList(), rows.sortedBy { it[0] },
        )

        private fun <T> LinkedHashMap<T, Long>.index(value: T) = getOrPut(value) { size.toLong() }
    }
}
