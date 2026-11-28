package com.gostupid.launcher.maps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MapsLogicTest {

    @Test
    fun polylineEncodeRoundTripsReadmeExample() {
        val encoded = "BFoz5xJ67i1B1B7PzIhaxL7Y"
        assertEquals(encoded, FlexiblePolyline.encode(FlexiblePolyline.decode(encoded)))
    }

    @Test
    fun parsesAutosuggestPlacesAndCategoryQueries() {
        val json = JSONObject(
            """{"items":[
                {"title":"Coffee","resultType":"categoryQuery","href":"https://autosuggest..."},
                {"title":"Blue Door Café","id":"here:pds:place:1","resultType":"place","position":{"lat":-33.89,"lng":151.18},
                 "address":{"label":"12 King St, Newtown"},"distance":650,"categories":[{"id":"100-1000-0000","name":"Café"}]},
                {"title":"King St","resultType":"street","address":{"label":"King St, Newtown"}}
            ]}"""
        )
        val s = HereClient.parseSuggestions(json)
        assertEquals(2, s.size)
        assertEquals(Suggestion.Query("Coffee"), s[0])
        val place = (s[1] as Suggestion.Result).place
        assertEquals("Blue Door Café", place.title)
        assertEquals("Café", place.category)
        assertEquals(650, place.distanceMeters)
        assertEquals("here:pds:place:1", place.id)
    }

    @Test
    fun parsesPlaceDetails() {
        val json = JSONObject(
            """{"title":"Blue Door Café","contacts":[{"phone":[{"value":"+61295550000"}],"www":[{"value":"https://bluedoor.example"}]}],
                "openingHours":[{"text":["Mon-Fri: 07:00 - 15:00","Sat: 08:00 - 14:00"],"isOpen":true}],
                "categories":[{"name":"Coffee Shop","primary":true}]}"""
        )
        val d = HereClient.parseDetails(json)
        assertEquals("+61295550000", d.phone)
        assertEquals("https://bluedoor.example", d.website)
        assertEquals(true, d.openNow)
        assertEquals(listOf("Mon-Fri: 07:00 - 15:00", "Sat: 08:00 - 14:00"), d.hours)
        assertEquals(listOf("Coffee Shop"), d.categories)
    }

    @Test
    fun parsesAlternativesSpeedLimitsAndMainRoad() {
        val section = """{"summary":{"duration":120,"length":400},"polyline":"BFoz5xJ67i1B1B7PzIhaxL7Y",
            "spans":[{"offset":0,"names":[{"value":"Short St"}],"speedLimit":13.89},
                     {"offset":1,"names":[{"value":"Long Rd"}],"speedLimit":16.67}],
            "turnByTurnActions":[{"action":"roundaboutEnter","exit":2,"direction":"right","offset":1,
                                  "nextRoad":{"name":[{"value":"Long Rd"}]},"instruction":"Take the 2nd exit."},
                                 {"action":"roundaboutExit","offset":2,"instruction":"Exit the roundabout."},
                                 {"action":"arrive","offset":3,"instruction":"Arrive."}]}"""
        val json = JSONObject("""{"routes":[{"sections":[$section]},{"sections":[$section]}]}""")
        val routes = HereClient.parseRoutes(json)
        assertEquals(2, routes.size)
        val r = routes[0]
        assertEquals("Long Rd", r.via)
        assertEquals(listOf(0, 1), r.speedLimits.map { it.pathIndex })
        assertEquals(listOf(Turn.Roundabout, Turn.Arrive), r.maneuvers.map { it.turn })
        assertEquals("At the roundabout, take exit 2 onto Long Rd", r.maneuvers[0].headline("Café"))
        assertEquals("Arrive at Café", r.maneuvers[1].headline("Café"))
    }

    @Test
    fun headlinesReadNaturally() {
        assertEquals("Turn right onto Grand St", Maneuver(0, Turn.Right, "Grand St", "").headline("x"))
        assertEquals("Bear left", Maneuver(0, Turn.SlightLeft, null, "").headline("x"))
        assertEquals("Continue on M1", Maneuver(0, Turn.Straight, "M1", "").headline("x"))
        assertEquals("Keep straight", Maneuver(0, Turn.Straight, null, "Keep straight. Go for 2 km.").headline("x"))
    }

    private val straightRoute = Route(
        durationSeconds = 600,
        lengthMeters = 2000,
        steps = emptyList(),
        // ~111 m per point heading north.
        path = (0..20).map { LatLng(it * 0.001, 0.0) },
        maneuvers = listOf(Maneuver(10, Turn.Right, "Grand St", ""), Maneuver(20, Turn.Arrive, null, "")),
        speedLimits = listOf(SpeedLimit(0, 13.89)),
    )

    @Test
    fun voicePromptsOncePerStage() {
        val tracker = RouteTracker(straightRoute)
        val guide = VoiceGuide(Mode.Drive)
        fun at(lat: Double) = guide.prompt(tracker.locate(LatLng(lat, 0.0))!!, straightRoute, "Café")

        assertNull(at(0.0)) // 1.1 km before the turn: nothing yet
        assertEquals("In 700 metres, turn right onto Grand St", at(0.0035))
        assertNull(at(0.0036)) // same stage again
        assertEquals("In 300 metres, turn right onto Grand St", at(0.0075))
        assertEquals("Turn right onto Grand St", at(0.0097))
        assertEquals("You have arrived at Café", at(0.01999))
        assertNull(at(0.01999))
    }

    @Test
    fun navUiShowsNextTurnSpeedAndLimit() {
        val session = NavigationSession(Place("Café", "", LatLng(0.02, 0.0)), emptyList(), straightRoute, Mode.Drive)
        val (progress, reroute) = session.update(LatLng(0.005, 0.0))
        val ui = navUi(session, progress, Fix(LatLng(0.005, 0.0), 0f, 13.9f), rerouting = false, voiceOn = true,
            following = true, tilted = true, now = 0L)
        assertEquals(false, reroute)
        assertEquals(Turn.Right, ui.turn)
        assertEquals("Turn right onto Grand St", ui.headline)
        assertEquals("Then Arrive at Café", ui.thenLine)
        assertEquals(50, ui.speedKmh)
        assertEquals(50, ui.limitKmh)
        assertEquals("Next: Grand St", ui.nextCue)
        assertTrue(ui.metersToNext in 550..560)
        assertTrue(ui.tripFraction in 0.24f..0.26f)
    }

    @Test
    fun reroutesAfterThreeFixesOffRoute() {
        val session = NavigationSession(Place("Café", "", LatLng(0.02, 0.0)), emptyList(), straightRoute, Mode.Drive)
        val far = LatLng(0.005, 0.001) // ~111 m east of the route
        assertEquals(false, session.update(far).second)
        assertEquals(false, session.update(far).second)
        assertEquals(true, session.update(far).second)
        assertEquals(false, session.update(LatLng(0.005, 0.0)).second)
    }

    @Test
    fun splitsHudStats() {
        assertEquals("12" to "MIN", splitDuration(12 * 60))
        assertEquals("1:05" to "HR", splitDuration(65 * 60))
        assertEquals("800" to "M", splitDistance(805))
        assertEquals("3.2" to "KM", splitDistance(3210))
        assertEquals("N 0°", compassLabel(0f))
        assertEquals("N 342°", compassLabel(342f))
        assertEquals("NW 315°", compassLabel(315f))
    }
}
