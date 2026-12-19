package com.mohitkyadav.whybvg.core

import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetablesTest {
    private val dir: File = Files.createTempDirectory("timetables").toFile()
    private var now = Instant.parse("2026-12-19T12:00:00Z")
    private val calls = ArrayList<Pair<String, Instant>>()

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun departure(at: Instant, line: String = "U2", platform: String? = "1", cancelled: Boolean = false) = Departure(
        tripId = "$line-$at", plannedWhen = at, realtime = at.plusSeconds(120), delay = 120,
        platform = platform, direction = "Pankow", line = Line(line, "subway"), cancelled = cancelled,
    )

    /** One departure an hour. */
    private suspend fun day(id: String, from: Instant): List<Departure> {
        calls.add(id to from)
        return (0L until 24).map { departure(from.plus(Duration.ofHours(it)).plusSeconds(600)) }
    }

    private fun CoroutineScope.store(day: suspend (String, Instant) -> List<Departure> = ::day) =
        Timetables(dir, CoroutineScope(coroutineContext + SupervisorJob()), pauseMs = 0, clock = { now }, day = day)

    private suspend fun Timetables.finish() = withTimeout(5_000) {
        while (downloading != null || queue.isNotEmpty()) delay(1)
        delay(5)
    }

    @Test fun `saves 10 days, one request each, and shows the next 3 hours`() = runBlocking {
        val t = store()
        assertNull(t.departures("a"))
        t.enqueue(listOf("a", "a"))
        yield()
        t.finish()
        assertEquals((0L until 10).map { "a" to now.plus(Duration.ofDays(it)) }, calls)
        val saved = t.departures("a")!!
        assertEquals(listOf(10L, 70L, 130L), saved.departures.map { Duration.between(now, it.plannedWhen).toMinutes() })
        assertEquals(now, saved.fetchedAt)
        assertEquals(now.plus(Duration.ofHours(3)), saved.until)
        val first = saved.departures.first()
        assertTrue(first.isTimetable)
        assertEquals(Line("U2", "subway"), first.line)
        assertEquals("Pankow", first.direction)
        assertEquals("1", first.platform)
        assertNull(first.delay) // planned times only
        assertNull(first.realtime)
    }

    @Test fun `downloads again only after 7 days, also after a restart`() = runBlocking {
        store().apply { refreshStale(listOf("a")); yield(); finish() }
        assertEquals(10, calls.size)
        now = now.plus(Duration.ofDays(6))
        val t = store() // a new app start
        t.refreshStale(listOf("a")); yield(); t.finish()
        assertEquals(10, calls.size)
        assertNotNull(t.departures("a"))
        now = now.plus(Duration.ofDays(1))
        t.refreshStale(listOf("a")); yield(); t.finish()
        assertEquals(20, calls.size)
        assertEquals(now, t.departures("a")!!.fetchedAt)
    }

    @Test fun `a timetable that ran out isn't shown`() = runBlocking {
        val t = store()
        t.enqueue(listOf("a")); yield(); t.finish()
        now = now.plus(Duration.ofDays(10)).minusSeconds(3600)
        assertEquals(now.plusSeconds(3600), t.departures("a")!!.until)
        now = now.plusSeconds(3600)
        assertNull(t.departures("a"))
    }

    @Test fun `stops at the first failure and keeps what's saved`() = runBlocking {
        var fails = false
        val t = store { id, from -> if (fails) throw ApiException(ApiException.Kind.OUTAGE) else day(id, from) }
        t.enqueue(listOf("a")); yield(); t.finish()
        fails = true
        t.enqueue(listOf("a", "b")); yield(); t.finish()
        assertNotNull(t.departures("a"))
        assertNull(t.departures("b"))
        fails = false
        t.refreshStale(listOf("a", "b")); yield(); t.finish() // next app open
        assertNotNull(t.departures("b"))
    }

    @Test fun `removing a favourite stops its download and goes on with the next`() = runBlocking {
        val hold = CompletableDeferred<Unit>()
        val t = store { id, from -> if (id == "a") hold.await(); day(id, from) }
        t.enqueue(listOf("a", "b"))
        withTimeout(5_000) { while (t.downloading != "a") delay(1) }
        t.remove("a")
        withTimeout(5_000) { while (t.until("b") == null) delay(1) }
        t.finish()
        assertNull(t.departures("a"))
        assertNotNull(t.departures("b"))
        t.remove("b")
        assertNull(t.departures("b"))
        withTimeout(5_000) { while (dir.listFiles()!!.isNotEmpty()) delay(1) }
    }

    @Test fun `rows are kept once, without cancelled departures`() {
        val b = Timetable.Builder()
        val one = departure(now)
        b.add(listOf(one, one.copy(tripId = "again"), departure(now, "U8", platform = null), departure(now, "U5", cancelled = true)))
        val saved = b.build().departures(now, now)
        assertEquals(listOf("U2", "U8"), saved.map { it.line.name })
        assertNull(saved[1].platform)
        assertEquals(2, saved.map { it.tripId }.toSet().size)
    }

    private val timetable = Timetables.Saved(listOf(departure(now, "U1").copy(tripId = "timetable-1")), now.minusSeconds(999), now.plusSeconds(999))

    @Test fun `a board shows the timetable until live data arrives`() = runBlocking {
        val live = CompletableDeferred<List<Departure>>()
        val boards = DepartureBoards({ timetable }, { live.await() })
        boards.ensureListed(Stop("a", "A"))
        val loading = async { boards.load("a") }
        withTimeout(5_000) { while (boards.board("a")!!.departures == null) delay(1) }
        assertTrue(boards.board("a")!!.let { it.isLoading && it.isScheduled && it.timetableFrom == timetable.fetchedAt })
        live.complete(listOf(departure(now, "U2")))
        loading.await()
        val b = boards.board("a")!!
        assertEquals("U2", b.departures!!.single().line.name)
        assertFalse(b.isLoading || b.isScheduled)
        assertNull(b.timetableFrom)
    }

    @Test fun `offline, a board shows the timetable, else the last data as planned times`() = runBlocking {
        var online = true
        var saved: Timetables.Saved? = null
        val boards = DepartureBoards({ saved }, { if (online) listOf(departure(now)) else throw ApiException(ApiException.Kind.NETWORK) })
        boards.ensureListed(Stop("a", "A"))
        boards.load("a")
        online = false
        boards.load("a")
        assertTrue(boards.board("a")!!.let { it.isScheduled && it.timetableFrom == null && it.departures!!.size == 1 && !it.isLoading })
        saved = timetable
        boards.load("a")
        assertTrue(boards.board("a")!!.let { it.isScheduled && it.departures!!.single().isTimetable && it.error != null && !it.isLoading })
        online = true
        boards.load("a")
        assertTrue(boards.board("a")!!.let { !it.isScheduled && it.error == null })
    }

    @Test fun `nothing saved and offline is an error`() = runBlocking {
        val boards = DepartureBoards({ null }, { throw ApiException(ApiException.Kind.NETWORK) })
        boards.ensureListed(Stop("a", "A"))
        boards.load("a")
        assertTrue(boards.board("a")!!.let { it.departures == null && !it.isScheduled && it.error != null })
    }

    @Test fun `Berlin comes first, then its surroundings, otherwise in the API's order`() {
        fun place(name: String, lat: Double, lon: Double) = Place(Place.Kind.ADDRESS, name = name, coordinate = Coordinate(lat, lon))
        val found = listOf(
            place("Cottbus", 51.7563, 14.3329), place("Potsdam", 52.3906, 13.0645), place("Torgau", 51.5603, 13.0056), place("Kottbusser Tor", 52.4990, 13.4180), place("Torstraße", 52.5277, 13.4157),
        )
        assertEquals(listOf("Kottbusser Tor", "Torstraße", "Potsdam", "Cottbus", "Torgau"), found.berlinFirst().map { it.name })
    }
}
