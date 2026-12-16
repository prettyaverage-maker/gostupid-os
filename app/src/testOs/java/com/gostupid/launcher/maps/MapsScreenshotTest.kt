package com.gostupid.launcher.maps

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.LocalAppBar
import com.gostupid.launcher.TopLine
import com.gostupid.launcher.paper.Fold
import org.junit.Assert.assertEquals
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

/**
 * The real screens around the map, in the frame the map has in the app: the top line, and the map's place
 * under it with its round corners. The map view itself does not draw under Robolectric, so a picture stands
 * in for it: the dot style drawn by the map engine's own core for sketch 005 (Sydney Harbour at zoom 12).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "84%")
    private val cafe = Place("Blue Door Café", "12 Market St, Sydney NSW 2000", LatLng(-33.8703, 151.2094), 650, "here:1", "Café")
    private val harbour = mapTitle("Sydney", null, 12.0, -33.86)
    private val noon = 1_000_000_000_000L

    @Composable
    private fun Dots() {
        val bitmap = remember { javaClass.classLoader!!.getResourceAsStream("maps/bg-dots.png").use(BitmapFactory::decodeStream) }
        Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        GoTheme {
            CompositionLocalProvider(LocalAppBar provides true) {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    TopLine("maps", {}, status)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp).clip(RoundedCornerShape(26.dp))) { content() }
                }
            }
        }
    }

    private fun render(name: String, map: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent { Frame { if (map) Dots(); content() } }
        shoot(name)
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    @Composable
    private fun Explore(onFold: (() -> Unit)?) {
        ExploreOverlay(listOf(PlaceChip("Home", "12 min"), PlaceChip("Work", "31 min")), bearing = 0f, following = true, {}, {}, {}, title = harbour, onFold = onFold)
        MapLens("", {}, searching = false, onSearching = {}, onSubmit = {})
    }

    @Test
    fun theMapUnfoldedWithItsTitleBlockAndTheLensByTheThumb() = render("10-maps-explore") { Explore {} }

    @Test
    fun theMapFoldedToItsCardAndUnfolding() {
        var open by mutableStateOf(false)
        compose.setContent {
            Frame {
                Fold(open, harbour.heading, harbour.under, { open = true }, Modifier.fillMaxSize(), label = "Unfold the map of Sydney", hint = "Tap the map to unfold it", under = { Dots() }) { Explore { open = false } }
            }
        }
        compose.onNodeWithText("Tap the map to unfold it").assertExists()
        shoot("10a-maps-folded")
        // Part of the way open: the window's edges and corners are on their way out together.
        compose.mainClock.autoAdvance = false
        open = true
        compose.mainClock.advanceTimeBy(96)
        shoot("10b-maps-unfolding")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("fold").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Tap the map to unfold it").fetchSemanticsNodes().size)
    }

    @Test
    fun searchGrownFromTheLens() {
        compose.setContent {
            Frame {
                SearchOverlay(
                    query = "blue d",
                    suggestions = listOf(
                        Suggestion.Result(cafe),
                        Suggestion.Query("Blue Door Cafés"),
                        Suggestion.Result(Place("Blue Dog Records", "301 George St, Sydney NSW 2000", LatLng(0.0, 0.0), 1200)),
                    ),
                    recents = emptyList(), home = null, work = null, message = null,
                    distanceTo = { null }, onPick = {}, onQueryPick = {},
                )
                MapLens("blue d", {}, searching = true, onSearching = {}, onSubmit = {})
            }
        }
        compose.onNodeWithTag("seek-field").assertExists()
        shoot("11-maps-search")
    }

    @Test
    fun searchJustOpenedOffersSavedPlacesAndWhatIsNearby() {
        compose.setContent {
            Frame {
                SearchOverlay(
                    query = "", suggestions = emptyList(), recents = listOf(cafe), home = Place("Home", "4 Wharf Rd, Balmain", LatLng(-33.86, 151.18)), work = null,
                    message = null, distanceTo = { 2400 }, onPick = {}, onQueryPick = {}, nearby = exploreChips.filter { it.query != null },
                )
                MapLens("", {}, searching = true, onSearching = {}, onSubmit = {})
            }
        }
        compose.onNodeWithTag("seek-field").assertExists()
        shoot("11a-maps-search-empty")
    }

    @Test
    fun thePlaceCard() = render("12-maps-place") {
        MapTop(harbour.copy(name = "Sydney"), 0f, {}, {})
        PlaceSheetOverlay(
            place = cafe,
            details = PlaceDetails("+61295550000", null, true, listOf("Mon-Fri: 07:00 - 15:00"), listOf("Coffee Shop")),
            distance = 650, isHome = false, isWork = false,
            onDirections = {}, onCall = {}, onSaveHome = {}, onSaveWork = {}, onClose = {},
        )
    }

    @Test
    fun whatASearchFound() = render("12a-maps-results") {
        MapTop(harbour, 0f, {}, {})
        ResultsOverlay(
            "coffee", listOf(cafe, Place("Single O", "60-64 Reservoir St, Surry Hills", LatLng(0.0, 0.0), 1900), Place("Gumption", "The Strand Arcade, Sydney", LatLng(0.0, 0.0), 420)),
            null, { null }, {}, {}, {},
        )
    }

    @Test
    fun theRoutePreview() = render("13-maps-route-preview") {
        MapTop(mapTitle("Sydney", Mode.Drive, 14.0, -33.87), 0f, {}, {})
        RoutePreviewOverlay(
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
            onMode = {}, onSelect = {}, onSteps = {}, onStart = {}, onBack = {}, now = noon,
        )
    }

    @Test
    fun navigation() = render("14-maps-navigation") {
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
    fun steps() = render("15-maps-steps") {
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
    fun arrived() = render("16-maps-arrived") {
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
    fun transitOptions() = render("17-maps-transit") {
        MapTop(mapTitle("Sydney", Mode.Transit, 13.0, -33.87), 0f, {}, {})
        RoutePreviewOverlay(
            destination = cafe, stops = emptyList(), mode = Mode.Transit,
            routes = Loadable.Loading, selected = 0, onMode = {}, transit = Loadable.Ready(transitOptions),
            onSelect = {}, onSteps = {}, onStart = {}, onBack = {},
        )
    }

    @Test
    fun transitItinerary() = render("18-maps-itinerary") {
        TransitItinerary(cafe.title, transitOptions[0]) {}
    }
}
