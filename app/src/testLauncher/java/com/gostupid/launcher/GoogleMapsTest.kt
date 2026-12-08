package com.gostupid.launcher

import android.content.Intent
import com.gostupid.launcher.maps.GoogleClient
import com.gostupid.launcher.maps.LatLng
import com.gostupid.launcher.maps.MapsProvider
import com.gostupid.launcher.maps.Mode
import com.gostupid.launcher.maps.Place
import com.gostupid.launcher.maps.Suggestion
import com.gostupid.launcher.maps.TransitKind
import com.gostupid.launcher.maps.Turn
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Google's places and routes read into the maps screen's own shapes. The samples follow Google's
 * published response formats; no request to Google is made here, so this checks the reading, not the
 * service.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleMapsTest {
    @Test
    fun linesAreDecoded() {
        // Google's own documented example.
        val line = GoogleClient.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, line.size)
        assertEquals(38.5, line[0].lat, 1e-5); assertEquals(-120.2, line[0].lng, 1e-5)
        assertEquals(40.7, line[1].lat, 1e-5); assertEquals(-120.95, line[1].lng, 1e-5)
        assertEquals(43.252, line[2].lat, 1e-5); assertEquals(-126.453, line[2].lng, 1e-5)
        assertTrue(GoogleClient.decodePolyline("").isEmpty())
    }

    @Test
    fun suggestions() {
        val json = JSONObject("""{"suggestions":[
          {"placePrediction":{"placeId":"ChIJabc","text":{"text":"Blue Door Café, Market St, Sydney NSW"},
            "structuredFormat":{"mainText":{"text":"Blue Door Café"},"secondaryText":{"text":"Market St, Sydney NSW"}},"distanceMeters":650}},
          {"queryPrediction":{"text":{"text":"blue door cafes"}}},
          {"placePrediction":{"text":{"text":"no id, so it can't be opened"}}}]}""")
        val found = GoogleClient.parseAutocomplete(json)
        assertEquals(2, found.size)
        val place = (found[0] as Suggestion.Result).place
        assertEquals("Blue Door Café", place.title); assertEquals("Market St, Sydney NSW", place.address)
        assertEquals(650, place.distanceMeters); assertEquals("g:ChIJabc", place.id)
        // Google's suggestions don't say where the place is; it's asked for when one is picked.
        assertEquals(GoogleClient.UNPLACED, place.position)
        assertEquals(Suggestion.Query("blue door cafes"), found[1])
        assertTrue(GoogleClient.parseAutocomplete(JSONObject("{}")).isEmpty())
    }

    @Test
    fun placesNearestFirst() {
        val here = LatLng(-33.8700, 151.2070)
        val json = JSONObject("""{"places":[
          {"id":"far","displayName":{"text":"Far Coffee"},"formattedAddress":"1 Far St","location":{"latitude":-33.9000,"longitude":151.2070}},
          {"id":"near","displayName":{"text":"Near Coffee"},"formattedAddress":"2 Near St","location":{"latitude":-33.8710,"longitude":151.2070},"primaryTypeDisplayName":{"text":"Coffee shop"}},
          {"id":"nowhere","displayName":{"text":"No location"}}]}""")
        val places = GoogleClient.parsePlaces(json, here)
        assertEquals(listOf("Near Coffee", "Far Coffee"), places.map { it.title })
        assertEquals("Coffee shop", places[0].category); assertEquals("g:near", places[0].id)
        assertTrue(places[0].distanceMeters!! in 100..125)
        val details = GoogleClient.parseDetails(JSONObject("""{"nationalPhoneNumber":"(02) 9555 0000","websiteUri":"https://example.com",
          "regularOpeningHours":{"openNow":true,"weekdayDescriptions":["Monday: 7 am – 3 pm","Tuesday: 7 am – 3 pm"]},"primaryTypeDisplayName":{"text":"Coffee shop"}}"""))
        assertEquals("(02) 9555 0000", details.phone); assertEquals(true, details.openNow); assertEquals(2, details.hours.size)
        assertNull(GoogleClient.parseDetails(JSONObject("{}")).openNow)
    }

    @Test
    fun routes() {
        // Two steps, each a short line; the second starts where the first ends.
        val json = JSONObject("""{"routes":[{"duration":"754s","distanceMeters":6200,"description":"M1",
          "polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC_mqNvxq`@"},
          "legs":[{"steps":[
            {"distanceMeters":300,"polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC"},"navigationInstruction":{"maneuver":"DEPART","instructions":"Head north on George St"}},
            {"distanceMeters":5900,"polyline":{"encodedPolyline":"_flwFn`faV_mqNvxq`@"},"navigationInstruction":{"maneuver":"TURN_LEFT","instructions":"Turn left onto Market St"}}]}]},
          {"duration":"900s","distanceMeters":7000,"polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC"}}]}""")
        val routes = GoogleClient.parseRoutes(json)
        assertEquals(2, routes.size)
        val r = routes[0]
        assertEquals(754, r.durationSeconds); assertEquals(6200, r.lengthMeters); assertEquals("M1", r.via)
        assertEquals(listOf("Head north on George St", "Turn left onto Market St"), r.steps.map { it.instruction })
        assertEquals(3, r.path.size)   // the shared point isn't repeated
        assertEquals(listOf(Turn.Straight, Turn.Left, Turn.Arrive), r.maneuvers.map { it.turn })
        assertEquals(listOf(0, 1, 2), r.maneuvers.map { it.pathIndex })
        // A route with no steps still has its line.
        assertEquals(2, routes[1].path.size); assertTrue(routes[1].maneuvers.isEmpty())
        assertTrue(GoogleClient.parseRoutes(JSONObject("{}")).isEmpty())
    }

    @Test
    fun publicTransport() {
        val json = JSONObject("""{"routes":[{"legs":[{"steps":[
          {"travelMode":"WALK","distanceMeters":200,"staticDuration":"180s","polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC"}},
          {"travelMode":"WALK","distanceMeters":100,"staticDuration":"120s","polyline":{"encodedPolyline":"_flwFn`faV_mqNvxq`@"}},
          {"travelMode":"TRANSIT","distanceMeters":9000,"staticDuration":"900s","polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC"},
            "transitDetails":{"stopDetails":{"departureStop":{"name":"Town Hall"},"departureTime":"2026-12-08T07:00:00Z","arrivalStop":{"name":"Bondi Junction"},"arrivalTime":"2026-12-08T07:15:00Z"},
              "headsign":"Bondi Junction","stopCount":4,"transitLine":{"name":"Eastern Suburbs Line","nameShort":"T4","vehicle":{"type":"HEAVY_RAIL"}}}},
          {"travelMode":"WALK","distanceMeters":400,"staticDuration":"300s","polyline":{"encodedPolyline":"_p~iF~ps|U_ulLnnqC"}}]}]}]}""")
        val route = GoogleClient.parseTransit(json, now = 0).single()
        assertEquals(listOf(TransitKind.Walk, TransitKind.Train, TransitKind.Walk), route.legs.map { it.kind })
        val (walk, train, last) = route.legs
        // The two walking steps are one walk of five minutes, timed to end as the train leaves.
        assertEquals(300, walk.lengthMeters); assertEquals(train.depart - 300_000, walk.depart); assertEquals(train.depart, walk.arrive)
        assertEquals("Town Hall", walk.to)
        assertEquals("T4", train.line); assertEquals("Bondi Junction", train.headsign); assertEquals(4, train.stops)
        assertEquals("Town Hall", train.from); assertEquals("Bondi Junction", train.to)
        assertEquals(15 * 60_000L, train.arrive - train.depart)
        assertEquals(train.arrive, last.depart); assertEquals(train.arrive + 300_000, last.arrive)
        assertEquals(1500, route.durationSeconds); assertEquals(700, route.walkMeters); assertEquals(0, route.transfers)
    }

    @Test
    fun theDriveIsHandedToGoogleMapsWithOnlyWhereAndHow() {
        val to = Place("Bondi Beach", "Bondi NSW", LatLng(-33.8915, 151.2767))
        val drive = MapsProvider.navigation(to, Mode.Drive)
        assertEquals(Intent.ACTION_VIEW, drive.action)
        assertEquals("google.navigation:q=-33.8915,151.2767&mode=d", drive.dataString)
        assertEquals("google.navigation:q=-33.8915,151.2767&mode=w", MapsProvider.navigation(to, Mode.Walk).dataString)
        assertTrue(MapsProvider.navigation(to, Mode.Transit).dataString!!.contains("travelmode=transit"))
        assertTrue(drive.extras == null || drive.extras!!.isEmpty)
    }

    @Test
    fun withoutAKeyItIsTheSameMapAsTheOs() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // Whatever this build was made with, take the key away: Google's map is never started without one.
        builtWith(context, null)
        assertFalse(MapsProvider.usesGoogle(context))
        assertTrue(MapsProvider.client(context, "here-key") is com.gostupid.launcher.maps.HereClient)
        assertFalse(MapsProvider.handsOffNavigation(context))
        assertEquals("Start", MapsProvider.startLabel(context))
        assertTrue(MapsProvider.attribution(context).contains("HERE"))
        // And the key never goes in the repo: it comes from a file git ignores.
        assertTrue(File("../.gitignore").readText().contains("app/signing/*.properties"))
        assertEquals("That Google service isn't switched on for your key yet",
            GoogleClient.explain(403, """{"error":{"message":"Routes API has not been used in project 1 before or it is disabled."}}"""))
        assertTrue(GoogleClient.explain(403, "{}").contains("restricted to this app"))
        assertEquals(JSONArray("[1]").length(), 1)
    }

    /** Sets the Google key the app appears to have been built with, so both kinds of build are tested whichever this one is. */
    private fun builtWith(context: android.content.Context, key: String?) {
        val info = org.robolectric.Shadows.shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
        info.applicationInfo!!.metaData = android.os.Bundle().apply { if (key != null) putString("com.google.android.geo.API_KEY", key) }
    }

    @Test
    fun withAKeyEverythingIsGoogles() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        builtWith(context, "a-key")
        assertTrue(MapsProvider.usesGoogle(context))
        assertEquals("a-key", MapsProvider.googleKey(context))
        // Google's places and routes go with Google's map, never HERE's, even if a HERE key is around.
        assertTrue(MapsProvider.client(context, "here-key") is GoogleClient)
        // The drive is handed to Google Maps, the button says so, and Google's own mark is the attribution.
        assertTrue(MapsProvider.handsOffNavigation(context))
        assertTrue(MapsProvider.startLabel(context).contains("Google Maps", ignoreCase = true))
        assertEquals("", MapsProvider.attribution(context))
    }
}
