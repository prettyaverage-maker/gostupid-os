package com.gostupid.launcher.maps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransitTest {

    private val json = JSONObject(
        """{"routes":[{"id":"R1","sections":[
            {"type":"pedestrian","departure":{"time":"2026-11-28T14:00:00+11:00","place":{"type":"place","location":{"lat":-33.87,"lng":151.2}}},
             "arrival":{"time":"2026-11-28T14:05:00+11:00","place":{"name":"Town Hall Station, Stand D","type":"station"}},
             "travelSummary":{"duration":300,"length":350},"transport":{"mode":"pedestrian"},"polyline":"BFoz5xJ67i1B1B7PzIhaxL7Y"},
            {"type":"transit","departure":{"time":"2026-11-28T14:07:00+11:00","place":{"name":"Town Hall Station, Stand D","type":"station"}},
             "arrival":{"time":"2026-11-28T14:21:00+11:00","place":{"name":"Coogee Beach","type":"station"}},
             "travelSummary":{"duration":840,"length":5200},"transport":{"mode":"bus","name":"373","headsign":"Coogee"},
             "intermediateStops":[{"departure":{"place":{"name":"A"}}},{"departure":{"place":{"name":"B"}}}]},
            {"type":"pedestrian","departure":{"time":"2026-11-28T14:21:00+11:00","place":{"name":"Coogee Beach","type":"station"}},
             "arrival":{"time":"2026-11-28T14:24:00+11:00","place":{"type":"place"}},
             "travelSummary":{"duration":180,"length":200},"transport":{"mode":"pedestrian"}},
            {"type":"transit","departure":{"time":"2026-11-28T14:30:00+11:00","place":{"name":"Central","type":"station"}},
             "arrival":{"time":"2026-11-28T14:40:00+11:00","place":{"name":"Redfern","type":"station"}},
             "transport":{"mode":"cityTrain","name":"T1"}}
        ]}]}"""
    )

    @Test
    fun parsesLegsTimesAndModes() {
        val route = parseTransit(json).single()
        assertEquals(listOf(TransitKind.Walk, TransitKind.Bus, TransitKind.Walk, TransitKind.Train), route.legs.map { it.kind })
        val bus = route.legs[1]
        assertEquals("BUS 373", bus.label)
        assertEquals("Coogee", bus.headsign)
        assertEquals(3, bus.stops)
        assertEquals("Town Hall Station, Stand D", bus.from)
        assertEquals("your location", route.legs[0].from)
        assertEquals("destination", route.legs[2].to)
        assertEquals(40 * 60, route.durationSeconds)
        assertEquals(550, route.walkMeters)
        assertEquals(1, route.transfers)
        assertEquals(4, route.legs[0].path.size)
    }

    @Test
    fun emptyResponseGivesNoRoutes() {
        assertEquals(emptyList<TransitRoute>(), parseTransit(JSONObject("""{"routes":[]}""")))
        assertEquals(emptyList<TransitRoute>(), parseTransit(JSONObject("""{"notices":[{"code":"noCoverage"}]}""")))
    }
}
