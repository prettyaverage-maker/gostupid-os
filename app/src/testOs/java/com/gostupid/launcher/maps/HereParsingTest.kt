package com.gostupid.launcher.maps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HereParsingTest {

    @Test
    fun decodesReadmeExample() {
        val points = FlexiblePolyline.decode("BFoz5xJ67i1B1B7PzIhaxL7Y")
        val expected = listOf(
            LatLng(50.10228, 8.69821),
            LatLng(50.10201, 8.69567),
            LatLng(50.10063, 8.69150),
            LatLng(50.09878, 8.68752),
        )
        assertEquals(expected.size, points.size)
        expected.zip(points).forEach { (e, p) ->
            assertEquals(e.lat, p.lat, 1e-9)
            assertEquals(e.lng, p.lng, 1e-9)
        }
    }

    @Test
    fun parsesDiscoverResponse() {
        val json = JSONObject(
            """{"items":[
                {"title":"Central Station","id":"here:pds:place:1","resultType":"place",
                 "address":{"label":"Central Station, 1 Main St"},"position":{"lat":-33.88,"lng":151.2},"distance":420},
                {"title":"Main St","resultType":"street","address":{"label":"Main St"}}
            ]}"""
        )
        val places = HereClient.parsePlaces(json)
        assertEquals(1, places.size)
        assertEquals(Place("Central Station", "Central Station, 1 Main St", LatLng(-33.88, 151.2), 420, "here:pds:place:1"), places[0])
    }

    @Test
    fun parsesMultiSectionRoute() {
        val json = JSONObject(
            """{"routes":[{"id":"r","sections":[
                {"type":"pedestrian","summary":{"duration":300,"length":400},"polyline":"BFoz5xJ67i1B1B7PzIhaxL7Y",
                 "actions":[{"action":"depart","instruction":"Head north on Main St.","length":250},
                            {"action":"arrive","instruction":"Arrive at the ferry.","length":0}]},
                {"type":"vehicle","summary":{"duration":600,"length":3000},
                 "actions":[{"action":"depart","instruction":"Take the ferry.","length":3000}]}
            ]}]}"""
        )
        val route = HereClient.parseRoute(json)
        assertEquals(900, route.durationSeconds)
        assertEquals(3400, route.lengthMeters)
        assertEquals(listOf("Head north on Main St.", "Arrive at the ferry.", "Take the ferry."), route.steps.map { it.instruction })
        assertEquals(4, route.path.size)
    }

    @Test
    fun parsesTurnByTurnManeuversAcrossSections() {
        val json = JSONObject(
            """{"routes":[{"sections":[
                {"summary":{"duration":60,"length":100},"polyline":"BFoz5xJ67i1B1B7PzIhaxL7Y",
                 "turnByTurnActions":[
                   {"action":"depart","offset":0},
                   {"action":"turn","direction":"left","severity":"quite","offset":1,
                    "nextRoad":{"name":[{"value":"King St","language":"en"}]},"instruction":"Turn left onto King St."},
                   {"action":"turn","direction":"right","severity":"light","offset":2,"instruction":"Bear right."}
                 ]},
                {"summary":{"duration":30,"length":50},"polyline":"BFoz5xJ67i1B1B7PzIhaxL7Y",
                 "turnByTurnActions":[{"action":"arrive","offset":3,"instruction":"Arrive."}]}
            ]}]}"""
        )
        val m = HereClient.parseRoute(json).maneuvers
        assertEquals(listOf(Turn.Left, Turn.SlightRight, Turn.Arrive), m.map { it.turn })
        assertEquals(listOf(1, 2, 7), m.map { it.pathIndex })
        assertEquals("King St", m[0].road)
        assertEquals(null, m[1].road)
    }

    @Test
    fun tracksProgressAlongRoute() {
        val route = Route(
            durationSeconds = 300,
            lengthMeters = 222,
            steps = emptyList(),
            path = listOf(LatLng(0.0, 0.0), LatLng(0.001, 0.0), LatLng(0.002, 0.0)),
            maneuvers = listOf(Maneuver(1, Turn.Left, "King St", ""), Maneuver(2, Turn.Arrive, null, "")),
        )
        val p = RouteTracker(route).locate(LatLng(0.0005, 0.0001))!!
        assertEquals(0.0005, p.snapped.lat, 1e-9)
        assertEquals(11.1, p.offRouteMeters, 0.5)
        assertEquals(Turn.Left, p.next(route)?.turn)
        assertEquals(55, p.metersToNext)
        assertEquals(166, p.remainingMeters)
        assertEquals(0f, p.bearing, 0.01f)
        assertEquals(false, p.arrived)

        val nearEnd = RouteTracker(route).locate(LatLng(0.0019, 0.0))!!
        assertEquals(Turn.Arrive, nearEnd.next(route)?.turn)
        assertEquals(true, nearEnd.arrived)
    }

    @Test
    fun formatsDistanceAndDuration() {
        assertEquals("350 m", formatDistance(350))
        assertEquals("1.4 km", formatDistance(1400))
        assertEquals("1 min", formatDuration(10))
        assertEquals("18 min", formatDuration(18 * 60))
        assertEquals("1 h 05 min", formatDuration(65 * 60))
    }
}
