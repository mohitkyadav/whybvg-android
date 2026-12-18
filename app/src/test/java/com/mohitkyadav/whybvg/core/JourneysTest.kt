package com.mohitkyadav.whybvg.core

import com.mohitkyadav.whybvg.core.BvgClient.withFullLineNames
import com.mohitkyadav.whybvg.ui.StopLogo
import com.mohitkyadav.whybvg.ui.logos
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Places from the search and connections from `/journeys`, shaped like the API's real answers. */
class JourneysTest {
    /** Walk → M6 → U2 (same stop, no walk between) → walk. */
    private val response = """
    {"earlierRef":"e1","laterRef":"l1","realtimeDataUpdatedAt":1,"journeys":[{"type":"journey","refreshToken":"tok-1","legs":[
      {"origin":{"type":"location","id":null,"latitude":52.5219,"longitude":13.4132,"address":"My location"},
       "destination":{"type":"stop","id":"900100005","name":"U Alexanderplatz (Berlin) [Tram]","location":{"type":"location","latitude":52.5225,"longitude":13.4140}},
       "departure":"2026-12-17T17:24:00+01:00","plannedDeparture":"2026-12-17T17:24:00+01:00","departureDelay":null,
       "arrival":"2026-12-17T17:27:00+01:00","plannedArrival":"2026-12-17T17:27:00+01:00","arrivalDelay":null,
       "public":true,"walking":true,"distance":248},
      {"origin":{"type":"stop","id":"900100005","name":"U Alexanderplatz (Berlin) [Tram]","location":{"type":"location","latitude":52.5225,"longitude":13.4140}},
       "destination":{"type":"stop","id":"900100040","name":"Mollstr./Otto-Braun-Str. (Berlin)","location":{"type":"location","latitude":52.5260,"longitude":13.4180}},
       "departure":"2026-12-17T17:29:00+01:00","plannedDeparture":"2026-12-17T17:27:00+01:00","departureDelay":120,
       "arrival":"2026-12-17T17:32:00+01:00","plannedArrival":"2026-12-17T17:30:00+01:00","arrivalDelay":120,
       "departurePlatform":"Pos. 12","plannedDeparturePlatform":"Pos. 12",
       "tripId":"1|62443|26|86|17122026","direction":"Hellersdorf, Riesaer Str.",
       "line":{"name":"M6","mode":"train","product":"tram"},
       "stopovers":[
         {"stop":{"type":"stop","id":"900100005","name":"U Alexanderplatz (Berlin) [Tram]","location":{"type":"location","latitude":52.5225,"longitude":13.4140}},"departure":"2026-12-17T17:29:00+01:00","plannedDeparture":"2026-12-17T17:27:00+01:00"},
         {"stop":{"type":"stop","id":"900100026","name":"Memhardstr. (Berlin)","location":{"type":"location","latitude":52.5240,"longitude":13.4160}},"arrival":"2026-12-17T17:30:00+01:00","plannedArrival":"2026-12-17T17:28:00+01:00"},
         {"stop":{"type":"stop","id":"900100040","name":"Mollstr./Otto-Braun-Str. (Berlin)","location":{"type":"location","latitude":52.5260,"longitude":13.4180}},"arrival":"2026-12-17T17:32:00+01:00","plannedArrival":"2026-12-17T17:30:00+01:00"}
       ],
       "remarks":[{"type":"hint","code":"FK","summary":"Bicycle conveyance"},
                  {"type":"warning","id":"w1","summary":"Construction work","text":"Tram stop moved."}]},
      {"origin":{"type":"stop","id":"900100040","name":"Mollstr./Otto-Braun-Str. (Berlin)","location":{"type":"location","latitude":52.5260,"longitude":13.4180}},
       "destination":{"type":"stop","id":"900110001","name":"U Senefelderplatz (Berlin)","location":{"type":"location","latitude":52.5320,"longitude":13.4120}},
       "departure":"2026-12-17T17:36:00+01:00","plannedDeparture":"2026-12-17T17:36:00+01:00",
       "arrival":"2026-12-17T17:40:00+01:00","plannedArrival":"2026-12-17T17:40:00+01:00",
       "tripId":"1|99|2","direction":"Pankow","reachable":false,
       "line":{"name":"2","product":"subway"},
       "polyline":{"type":"FeatureCollection","features":[
         {"type":"Feature","geometry":{"type":"Point","coordinates":[13.4180,52.5260]}},
         {"type":"Feature","geometry":{"type":"Point","coordinates":[13.4150,52.5290]}},
         {"type":"Feature","geometry":{"type":"Point","coordinates":[13.4120,52.5320]}}]},
       "remarks":[{"type":"warning","id":"w1","summary":"Construction work","text":"Tram stop moved."}]},
      {"origin":{"type":"stop","id":"900110001","name":"U Senefelderplatz (Berlin)","location":{"type":"location","latitude":52.5320,"longitude":13.4120}},
       "destination":{"type":"location","id":"991121075","latitude":52.527729,"longitude":13.41569,"address":"Torstraße 1, Berlin-Prenzlauer Berg"},
       "departure":"2026-12-17T17:40:00+01:00","plannedDeparture":"2026-12-17T17:40:00+01:00",
       "arrival":"2026-12-17T17:46:00+01:00","plannedArrival":"2026-12-17T17:46:00+01:00",
       "walking":true,"distance":427}
    ]}]}
    """
    private val journey = BvgClient.json.decodeFromString(JourneysResponse.serializer(), response).journeys.single().withFullLineNames()

    @Test fun `connections decode`() {
        assertEquals("l1", BvgClient.json.decodeFromString(JourneysResponse.serializer(), response).laterRef)
        assertEquals("tok-1", journey.id)
        assertEquals(listOf(true, false, false, true), journey.legs.map { it.isWalk })
        assertEquals(listOf("M6", "U2"), journey.rides.map { it.line?.name }) // "2" gets its U back
        assertEquals(1, journey.changes)
        assertTrue(journey.startsWithWalk)
        assertEquals(22, journey.minutes) // 17:24 → 17:46
    }

    @Test fun `rides keep live times, delays and stops`() {
        val tram = journey.legs[1]
        assertEquals(2, tram.departureDelayMinutes)
        assertEquals(Instant.parse("2026-12-17T16:29:00Z"), tram.departureTime) // live, not planned
        assertEquals(3, tram.minutes)
        assertEquals("Pos. 12", tram.platformOn)
        assertEquals(listOf("900100026"), tram.stopsBetween.map { it.stop.id })
        assertEquals(TripRef("1|62443|26|86|17122026", tram.line!!, "Hellersdorf, Riesaer Str.", "900100005"), tram.tripRef)
        assertEquals(1, tram.warnings.size) // the hint isn't a notice
    }

    @Test fun `paths use the shape, else the stops, else a straight line`() {
        assertEquals(3, journey.legs[2].path.size) // shape
        assertEquals(3, journey.legs[1].path.size) // no shape: its three stops
        assertEquals(2, journey.legs[0].path.size) // a walk: start → stop
        assertEquals(Coordinate(52.527729, 13.41569), journey.legs[3].path.last())
    }

    @Test fun `problems show on the connection`() {
        assertTrue(journey.changeAtRisk) // the U2 may not be reached
        assertFalse(journey.isCancelled)
        assertEquals(listOf("w1"), journey.notices.map { it.remark.key }) // on both rides, shown once
    }

    @Test fun `search results become places`() {
        val json = """
        [{"type":"stop","id":"900100003","name":"S+U Alexanderplatz Bhf (Berlin)","location":{"type":"location","latitude":52.52,"longitude":13.41},"products":{"subway":true,"suburban":true}},
         {"type":"location","id":"991121075","latitude":52.527729,"longitude":13.41569,"address":"Torstraße 1, Berlin-Prenzlauer Berg"},
         {"type":"location","id":"980153565","poi":true,"name":"The Store, Torstraße 1, 10119 Berlin","latitude":52.5274,"longitude":13.4154},
         {"type":"location","id":"x","address":"No coordinates"}]
        """
        val places = BvgClient.json.decodeFromString(ListSerializer(ApiPlace.serializer()), json).mapNotNull { it.place }
        assertEquals(listOf(Place.Kind.STOP, Place.Kind.ADDRESS, Place.Kind.POI), places.map { it.kind })
        assertEquals("S+U Alexanderplatz Bhf", places[0].title)
        assertEquals(listOf(StopLogo.SUBURBAN, StopLogo.SUBWAY), Stop("", products = places[0].products).logos)
        assertEquals("Torstraße 1" to "Berlin-Prenzlauer Berg", places[1].title to places[1].subtitle)
        assertEquals("The Store" to "Torstraße 1, 10119 Berlin", places[2].title to places[2].subtitle)
    }

    @Test fun `stops are planned by ID, everything else by coordinate`() {
        val stop = Place(Place.Kind.STOP, "900100003", "S+U Alexanderplatz Bhf (Berlin)", Coordinate(52.52, 13.41))
        val address = Place(Place.Kind.ADDRESS, null, "Torstraße 1 + 2, Berlin", Coordinate(52.5277, 13.4157))
        val url = BvgClient.journeysUrl(address, stop, JourneyTime.Arrival(Instant.parse("2026-12-18T17:00:00.5Z")))
        assertTrue(url, "journeys?from.latitude=52.5277&from.longitude=13.4157&from.address=Torstra%C3%9Fe%201%20%2B%202%2C%20Berlin&to=900100003&" in url)
        assertTrue(url, url.endsWith("&arrival=2026-12-18T17%3A00%3A00Z"))
        // "Later" is relative to the last answer, not to the chosen time
        val later = BvgClient.journeysUrl(address, stop, JourneyTime.Arrival(Instant.EPOCH), laterThan = "ref|1")
        assertTrue(later, later.endsWith("&laterThan=ref%7C1") && "arrival" !in later)
    }
}
