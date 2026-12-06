package com.gostupid.launcher.maps

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.Status
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real overlays over map backgrounds rendered from the app's own style (see app/src/test/resources/maps). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "84%")
    private val cafe = Place("Blue Door Café", "12 Market St, Sydney NSW 2000", LatLng(-33.8703, 151.2094), 650, "here:1", "Café")

    private fun render(name: String, background: String?, content: @Composable () -> Unit) {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Ink.surface)) {
                background?.let { bg ->
                    val bitmap = javaClass.classLoader!!.getResourceAsStream("maps/bg-$bg.png").use(BitmapFactory::decodeStream)
                    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                content()
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun explore() = render("10-maps-explore", "explore") {
        ExploreOverlay(listOf(PlaceChip("Home", "12 min"), PlaceChip("Work", "31 min")), bearing = 0f, following = true, {}, {}, {}, {})
    }

    @Test
    fun search() = render("11-maps-search", null) {
        SearchOverlay(
            query = "blue d",
            onQuery = {}, onSubmit = {}, onBack = {},
            suggestions = listOf(
                Suggestion.Result(cafe),
                Suggestion.Query("Blue Door Cafés"),
                Suggestion.Result(Place("Blue Dog Records", "301 George St, Sydney NSW 2000", LatLng(0.0, 0.0), 1200)),
            ),
            recents = emptyList(), home = null, work = null, message = null,
            distanceTo = { null }, onPick = {}, onQueryPick = {},
        )
    }

    @Test
    fun place() = render("12-maps-place", "explore") {
        PlaceSheetOverlay(
            place = cafe,
            details = PlaceDetails("+61295550000", null, true, listOf("Mon-Fri: 07:00 - 15:00"), listOf("Coffee Shop")),
            distance = 650, isHome = false, isWork = false,
            onDirections = {}, onCall = {}, onSaveHome = {}, onSaveWork = {}, onClose = {},
        )
    }

    @Test
    fun preview() = render("13-maps-route-preview", "preview") {
        RoutePreviewOverlay(
            status = status,
            destination = cafe,
            stops = emptyList(),
            mode = Mode.Drive,
            routes = Loadable.Ready(
                listOf(
                    Route(7 * 60, 1450, emptyList(), emptyList(), via = "George St"),
                    Route(9 * 60, 1720, emptyList(), emptyList(), via = "Clarence St"),
                )
            ),
            selected = 0,
            onMode = {}, onSelect = {}, onSteps = {}, onStart = {}, onBack = {},
        )
    }

    @Test
    fun navigation() = render("14-maps-navigation", "nav") {
        NavHud(
            ui = NavUi(
                turn = Turn.Right, metersToNext = 290, headline = "Turn right onto Market St",
                thenLine = "Then Arrive at Blue Door Café", legFraction = 0.72f, tripFraction = 0.2f,
                heading = 8f, speedKmh = 34, limitKmh = 40, remainingSeconds = 6 * 60, remainingMeters = 1180,
                eta = "22:20", nextCue = "Next: Market St", note = null, arrived = false,
                destination = cafe.title, voiceOn = true, following = true, tilted = true,
            ),
            status = status,
            onBack = {}, onVoice = {}, onSearchAlong = {}, onOverview = {}, onRecenter = {},
            onTilt = {}, onSteps = {}, onReroute = {}, onExit = {},
        )
    }

    @Test
    fun steps() = render("15-maps-steps", "nav") {
        val route = Route(
            420, 1180, emptyList(),
            path = (0..30).map { LatLng(-33.876 + it * 0.0002, 151.206) },
            maneuvers = listOf(
                Maneuver(8, Turn.Straight, "George St", ""),
                Maneuver(20, Turn.Right, "Market St", ""),
                Maneuver(26, Turn.SlightLeft, "Market St", ""),
                Maneuver(30, Turn.Arrive, null, ""),
            ),
        )
        val tracker = RouteTracker(route)
        StepsSheet(cafe.title, route, tracker.maneuverDistances, 600.0, 1) {}
    }

    @Test
    fun arrived() = render("16-maps-arrived", "nav") {
        NavHud(
            ui = NavUi(
                turn = Turn.Arrive, metersToNext = 0, headline = "Arrive at Blue Door Café", thenLine = null,
                legFraction = 1f, tripFraction = 1f, heading = 90f, speedKmh = 0, limitKmh = null,
                remainingSeconds = 0, remainingMeters = 0, eta = "22:20", nextCue = null, note = null, arrived = true,
                destination = cafe.title, voiceOn = true, following = true, tilted = true,
            ),
            status = status,
            onBack = {}, onVoice = {}, onSearchAlong = {}, onOverview = {}, onRecenter = {},
            onTilt = {}, onSteps = {}, onReroute = {}, onExit = {},
        )
    }

    private val transitOptions = listOf(
        TransitRoute(listOf(
            TransitLeg(TransitKind.Walk, null, null, "your location", "Town Hall", 1_000_000_000_000, 1_000_000_300_000, 0, 350, emptyList()),
            TransitLeg(TransitKind.Bus, "373", "Coogee", "Town Hall", "Coogee Beach", 1_000_000_420_000, 1_000_001_260_000, 9, 5200, emptyList()),
            TransitLeg(TransitKind.Walk, null, null, "Coogee Beach", "destination", 1_000_001_260_000, 1_000_001_440_000, 0, 200, emptyList()),
        )),
        TransitRoute(listOf(
            TransitLeg(TransitKind.Walk, null, null, "your location", "Town Hall", 1_000_000_000_000, 1_000_000_240_000, 0, 300, emptyList()),
            TransitLeg(TransitKind.Train, "T1", "Hornsby", "Town Hall", "Central", 1_000_000_480_000, 1_000_000_660_000, 1, 1100, emptyList()),
            TransitLeg(TransitKind.Tram, "L2", "Randwick", "Central", "Randwick", 1_000_000_900_000, 1_000_001_800_000, 8, 4800, emptyList()),
        )),
    )

    @Test
    fun transitOptions() = render("17-maps-transit", "preview") {
        RoutePreviewOverlay(
            status = status, destination = cafe, stops = emptyList(), mode = Mode.Transit,
            routes = Loadable.Loading, selected = 0, onMode = {}, transit = Loadable.Ready(transitOptions),
            onSelect = {}, onSteps = {}, onStart = {}, onBack = {},
        )
    }

    @Test
    fun transitItinerary() = render("18-maps-itinerary", "preview") {
        TransitItinerary(cafe.title, transitOptions[0]) {}
    }
}
