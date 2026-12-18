package com.mohitkyadav.whybvg.ui

import com.mohitkyadav.whybvg.core.ApiException
import com.mohitkyadav.whybvg.core.ApiPlace
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Journey
import com.mohitkyadav.whybvg.core.JourneyTime
import com.mohitkyadav.whybvg.core.JourneysResponse
import com.mohitkyadav.whybvg.core.Leg
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.Place
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripPlannerTest {
    private val here = Coordinate(52.5219, 13.4132)
    private val far = Place(Place.Kind.STOP, "900023201", "S+U Zoologischer Garten", Coordinate(52.5072, 13.3325))
    private val near = Place(Place.Kind.ADDRESS, null, "Torstraße 1, Berlin", Coordinate(52.5277, 13.4157))

    private fun ride(id: String) = Journey(listOf(Leg(line = Line("U2", "subway"), tripId = id)), refreshToken = id)
    private val walkOnly = Journey(listOf(Leg(origin = ApiPlace(), walking = true, distance = 800)), refreshToken = "w")

    private class Api(val answers: (Place, Place, String?) -> JourneysResponse) {
        val calls = ArrayList<Pair<Place, Place>>()
        val planner = TripPlanner { from, to, _, later -> calls.add(from to to); answers(from, to, later) }
    }

    @Test fun `plans from where you are, once per change`() = runBlocking {
        val api = Api { _, _, _ -> JourneysResponse(listOf(ride("a"), ride("a"), ride("b")), "later") }
        val p = api.planner
        assertFalse(p.isActive)
        p.goTo(far)
        p.planIfNeeded { here }
        p.planIfNeeded { here } // coming back to the map
        assertEquals(listOf(Place.here(here) to far), api.calls)
        assertEquals(listOf("a", "b"), p.journeys.map { it.id }) // list keys must be unique
        assertNull(p.walk) // too far
        assertEquals(TripPlanner.Shown.Connection(ride("a")), p.shown)
        p.open = "b"
        assertEquals(TripPlanner.Shown.Connection(ride("b")), p.shown)
        p.setTime(JourneyTime.Arrival(java.time.Instant.EPOCH))
        p.planIfNeeded { here }
        assertEquals(2, api.calls.size)
        assertNull(p.open) // back to the list
    }

    @Test fun `a close destination gets a walk instead of the planner's own`() = runBlocking {
        val p = Api { _, _, _ -> JourneysResponse(listOf(walkOnly, ride("a"))) }.planner
        p.goTo(near)
        p.plan { here }
        assertEquals(listOf("a"), p.journeys.map { it.id })
        assertTrue(p.walk!!.metres in 800.0..900.0)
        assertEquals(11, p.walk!!.minutes)
        p.open = TripPlanner.WALK
        assertTrue(p.shown is TripPlanner.Shown.OnFoot)
    }

    @Test fun `later connections are added once, and stop when there are none`() = runBlocking {
        val api = Api { _, _, later ->
            if (later == null) JourneysResponse(listOf(ride("a")), "l1") else JourneysResponse(listOf(ride("a"), ride("b")), null)
        }
        val p = api.planner
        p.goTo(far)
        p.plan { here }
        assertTrue(p.canLoadLater)
        p.loadLater()
        assertEquals(listOf("a", "b"), p.journeys.map { it.id })
        assertFalse(p.canLoadLater)
        p.loadLater()
        assertEquals(2, api.calls.size)
    }

    @Test fun `swapping turns your location into the destination and back`() {
        val p = Api { _, _, _ -> JourneysResponse() }.planner
        p.goTo(far)
        p.swap(here)
        assertEquals(far to Place.here(here), p.query!!.from to p.query!!.to)
        p.swap(here)
        assertEquals(null to far, p.query!!.from to p.query!!.to)
        p.swap(null) // no location to swap with
        assertEquals(far, p.query!!.to)
    }

    @Test fun `failures keep the walk, and no location asks for a start`() = runBlocking {
        val api = Api { _, _, _ -> throw ApiException(ApiException.Kind.OUTAGE) }
        val p = api.planner
        p.goTo(near)
        p.plan { here }
        assertEquals(TripPlanner.Phase.FAILED, p.phase)
        assertNotNull(p.walk)
        p.planIfNeeded { here } // no retry by itself
        assertEquals(1, api.calls.size)
        p.plan { null }
        assertEquals(TripPlanner.Phase.FAILED, p.phase)
        assertEquals(1, api.calls.size)
    }

    @Test fun `an answer to an older plan is dropped`() = runBlocking {
        val slow = CompletableDeferred<Unit>()
        val p = TripPlanner { _, to, _, _ ->
            if (to == far) slow.await()
            JourneysResponse(listOf(ride(to.name)))
        }
        p.goTo(far)
        val first = launch { p.plan { here } }
        yield()
        p.goTo(near)
        p.plan { here }
        slow.complete(Unit)
        first.join()
        assertEquals(listOf(near.name), p.journeys.map { it.id })
        p.clear()
        assertFalse(p.isActive)
        assertNull(p.shown)
    }

    @Test fun `starring saves a place and starring again forgets it`() {
        var stored = emptyList<Place>()
        val saved = SavedPlaces(emptyList()) { stored = it }
        saved.toggle(near)
        saved.toggle(far)
        assertEquals(listOf(near, far), stored)
        assertTrue(SavedPlaces(stored) {}.contains(far))
        saved.toggle(near)
        assertEquals(listOf(far), stored)
    }
}
