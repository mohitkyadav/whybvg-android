package com.mohitkyadav.whybvg.core

import com.mohitkyadav.whybvg.ui.StopLogo
import com.mohitkyadav.whybvg.ui.isRailStation
import com.mohitkyadav.whybvg.ui.logos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MapStopsTest {
    private val friedrichstr = Coordinate(52.5203, 13.3880)
    private val start = 1_800_000_000_000L

    private fun stop(id: String, products: Products?, distance: Int? = null) =
        Stop(id, "Stop $id", location = friedrichstr, distance = distance, products = products)

    /** Counts the calls and answers with [stops], or fails. */
    private class Server(val stops: List<Stop>?) {
        var calls = 0
        val map = MapStops { _, _ -> calls++; stops ?: throw IOException("timeout") }
    }

    @Test fun `every mode of a stop has its logo, in order`() {
        assertEquals(listOf(StopLogo.SUBURBAN, StopLogo.SUBWAY), stop("1", Products(subway = true, suburban = true, regional = true)).logos)
        assertEquals(listOf(StopLogo.TRAM, StopLogo.BUS), stop("1", Products(subway = false, tram = true, bus = true)).logos)
        assertEquals(listOf(StopLogo.REGIONAL, StopLogo.BUS), stop("1", Products(regional = true, bus = true)).logos)
        assertTrue(stop("1", null).logos.isEmpty())
        assertTrue(stop("1", Products(express = true)).isRailStation)
        assertFalse(stop("1", Products(tram = true, ferry = true)).isRailStation)
    }

    /** Temporary stops are added; live modes beat the bundled ones, nearby stops beat both. */
    @Test fun `the live answer wins`() {
        val network = TransitNetwork(stations = listOf(
            TransitNetwork.Station("10", "S Potsdam", 52.39, 13.07, listOf("S7")),
            TransitNetwork.Station("11", "U Test", 52.5, 13.4, listOf("U6")),
        ))
        val all = MapStops.merge(
            network,
            bundled = listOf(stop("11", Products(subway = true, tram = true, bus = true)), stop("12", Products(bus = true))),
            live = mapOf("11" to stop("11", Products(subway = true)), "99" to stop("99", Products(tram = true))),
            nearby = listOf(stop("12", Products(tram = true))),
        )
        assertEquals(setOf("10", "11", "12", "99"), all.keys)
        assertEquals(listOf(StopLogo.SUBURBAN), all.getValue("10").logos)
        assertEquals(listOf(StopLogo.SUBWAY), all.getValue("11").logos)
        assertEquals(listOf(StopLogo.TRAM), all.getValue("12").logos)
        assertEquals(listOf(StopLogo.TRAM), all.getValue("99").logos)
    }

    @Test fun `an area is asked once`() = runBlocking {
        val server = Server(listOf(stop("99", Products(tram = true), distance = 120)))
        val near = Coordinate(52.5225, 13.3900) // ~280 m away
        val far = Coordinate(52.5303, 13.3880) // ~1.1 km away
        server.map.topUp(friedrichstr, start)
        assertNull(server.map.live.getValue("99").distance) // it was measured from the map's centre
        server.map.topUp(near, start)
        assertEquals(1, server.calls)
        server.map.topUp(far, start)
        assertEquals(2, server.calls)
        server.map.topUp(near, start + 13 * 3_600_000L)
        assertEquals(3, server.calls)
    }

    @Test fun `after a failure it waits`() = runBlocking {
        val server = Server(null)
        server.map.topUp(friedrichstr, start)
        server.map.topUp(friedrichstr, start + 5_000)
        assertEquals(1, server.calls)
        server.map.topUp(friedrichstr, start + 31_000)
        assertEquals(2, server.calls)
        assertTrue(server.map.live.isEmpty())
    }
}
