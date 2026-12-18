package com.mohitkyadav.whybvg.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** The two stops the small trip sheet shows. Stops are 10 minutes apart. */
class StopPairTest {
    private val start = Instant.parse("2026-12-18T20:00:00Z")
    private fun at(minutes: Int) = start.plusSeconds(minutes * 60L)
    private fun stop(i: Int, cancelled: Boolean = false) =
        Stopover(Stop("$i"), arrival = at(i * 10), departure = at(i * 10), cancelled = cancelled)

    private val stops = List(4) { stop(it) }
    private fun List<Stopover>.pairAt(minutes: Int) = around(progress(at(minutes)))

    @Test fun `on the way, the stop it left and the next`() {
        assertEquals(StopPair(1, 2, 0.5, topPassed = true), stops.pairAt(15))
    }

    @Test fun `at a stop or before the start, that stop and the one after`() {
        assertEquals(StopPair(1, 2, 0.0, topPassed = false), stops.pairAt(10))
        assertEquals(StopPair(0, 1, 0.0, topPassed = false), stops.pairAt(-5))
    }

    @Test fun `at the end, the last two stops with the vehicle on the last`() {
        assertEquals(StopPair(2, 3, 1.0, topPassed = true, arrived = true), stops.pairAt(30))
        assertEquals(StopPair(2, 3, 1.0, topPassed = true, arrived = true), stops.pairAt(99))
    }

    @Test fun `cancelled stops are skipped`() {
        val some = listOf(stop(0), stop(1, cancelled = true), stop(2), stop(3, cancelled = true))
        assertEquals(StopPair(0, 2, 0.5, topPassed = true), some.pairAt(10))
        assertEquals(StopPair(0, 2, 1.0, topPassed = true, arrived = true), some.pairAt(20))
        assertEquals(StopPair(0, 2, 0.0, topPassed = false), some.pairAt(0))
        assertNull(listOf(stop(0, cancelled = true)).pairAt(0))
    }
}
