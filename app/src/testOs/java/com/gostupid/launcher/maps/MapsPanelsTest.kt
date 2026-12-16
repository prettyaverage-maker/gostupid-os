package com.gostupid.launcher.maps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.gostupid.launcher.GoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map's panels in their new look still do what they did, and the title block says what is true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapsPanelsTest {
    @get:Rule
    val compose = createComposeRule()

    private val cafe = Place("Blue Door Café", "12 Market St, Sydney NSW 2000", LatLng(-33.8703, 151.2094), 650, "here:1", "Café")
    private val called = ArrayList<String>()

    @Test
    fun theTitleBlockShowsTheScaleForTheZoomAndLatitude() {
        var title by mutableStateOf(mapTitle("Sydney", Mode.Drive, 14.0, -33.87))
        compose.setContent { GoTheme { MapTop(title, 0f, { called += "north" }, { called += "fold" }) } }
        compose.onNodeWithTag("map-name").assertTextEquals("Sydney")
        compose.onNodeWithTag("map-line").assertTextEquals("Driving map · 1 : 25 000")
        compose.onNodeWithTag("map-bar").assertTextEquals("200 M")
        // Two levels out, the same place: a quarter of the scale, and a longer round distance.
        title = mapTitle("Sydney", null, 12.0, -33.87)
        compose.onNodeWithTag("map-line").assertTextEquals("Map · 1 : 100 000")
        compose.onNodeWithTag("map-bar").assertTextEquals("1 KM")
        // The same zoom far to the north covers less ground.
        title = mapTitle("Tromsø", Mode.Walk, 12.0, 69.65)
        compose.onNodeWithTag("map-line").assertTextEquals("Walking map · 1 : 42 000")
        compose.onNodeWithTag("north").performClick()
        compose.onNodeWithTag("fold").performClick()
        assertEquals(listOf("north", "fold"), called)
    }

    @Test
    fun withNoNameOnTheMapTheTitleBlockSaysNoneRatherThanGuess() {
        compose.setContent { GoTheme { MapTop(mapTitle(null, null, 5.0, 0.0), 0f, {}, null) } }
        compose.onAllNodesWithTag("map-name").assertCountEquals(0)
        compose.onNodeWithTag("map-line").assertTextEquals("Map · 1 : 15 000 000")
        // Where the map does not fold, there is no FOLD.
        compose.onAllNodesWithTag("fold").assertCountEquals(0)
    }

    @Test
    fun exploreKeepsHomeWorkMyLocationAndTheCredit() {
        compose.setContent {
            GoTheme {
                ExploreOverlay(
                    listOf(PlaceChip("Home", "12 min"), PlaceChip("Work", "set")), bearing = 40f, following = false,
                    onPlace = { called += it }, onCompass = { called += "north" }, onMyLocation = { called += "me" },
                    title = mapTitle("Sydney", null, 12.0, -33.87), onFold = { called += "fold" },
                )
            }
        }
        compose.onNodeWithText("HOME · 12 MIN").assertExists()
        compose.onNodeWithTag("chip-Home").performClick()
        compose.onNodeWithTag("chip-Work").performClick()
        compose.onNodeWithTag("my-location").performClick()
        compose.onNodeWithTag("north").performClick()
        compose.onNodeWithTag("fold").performClick()
        assertEquals(listOf("Home", "Work", "me", "north", "fold"), called)
        // The map's data is credited on the map.
        compose.onNodeWithTag("map-credit").assertTextEquals("© OPENSTREETMAP · OPENFREEMAP · HERE")
    }

    @Test
    fun theLensOpensIntoSearchAndSendsWhatIsTyped() {
        var query by mutableStateOf("")
        var searching by mutableStateOf(false)
        compose.setContent {
            GoTheme { Box(Modifier.fillMaxSize()) { MapLens(query, { query = it }, searching, { searching = it; called += "searching $it" }, { called += "submit $query" }) } }
        }
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        compose.onNodeWithTag("seek-lens").performClick()
        compose.waitForIdle()
        assertTrue(searching)
        compose.onNodeWithTag("seek-field").performTextInput("coffee")
        assertEquals("coffee", query)
        compose.onNodeWithTag("seek-field").performImeAction()
        assertEquals(listOf("searching true", "submit coffee"), called)
        // Sent back to the map from elsewhere (the back gesture), it closes.
        searching = false
        compose.waitForIdle()
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        compose.onNodeWithTag("seek-lens").assertExists()
    }

    @Test
    fun theLensOpensWhenSearchIsAskedForFromElsewhere() {
        var searching by mutableStateOf(false)
        compose.setContent { GoTheme { Box(Modifier.fillMaxSize()) { MapLens("", {}, searching, { called += "searching $it" }, {}) } } }
        searching = true
        compose.waitForIdle()
        compose.onNodeWithTag("seek-field").assertExists()
    }

    @Test
    fun searchStillPicksPlacesAndSearchesNearby() {
        compose.setContent {
            GoTheme {
                SearchOverlay(
                    query = "blue", suggestions = listOf(Suggestion.Result(cafe), Suggestion.Query("Blue Door Cafés")),
                    recents = emptyList(), home = null, work = null, message = "Still looking", distanceTo = { null },
                    onPick = { called += "pick ${it.title}" }, onQueryPick = { called += "query $it" },
                )
            }
        }
        compose.onNodeWithText("Blue Door Café").performClick()
        compose.onNodeWithText("Blue Door Cafés").performClick()
        compose.onNodeWithText("STILL LOOKING").assertExists()
        assertEquals(listOf("pick Blue Door Café", "query Blue Door Cafés"), called)
    }

    @Test
    fun thePlaceCardKeepsDirectionsCallHomeWorkAndClose() {
        compose.setContent {
            GoTheme {
                PlaceSheetOverlay(
                    place = cafe, details = PlaceDetails("+61295550000", null, true, listOf("Mon-Fri: 07:00 - 15:00"), listOf("Coffee Shop")),
                    distance = 650, isHome = true, isWork = false,
                    onDirections = { called += "directions" }, onCall = { called += "call $it" }, onSaveHome = { called += "home" },
                    onSaveWork = { called += "work" }, onClose = { called += "close" },
                )
            }
        }
        compose.onNodeWithText("Blue Door Café").assertExists()
        compose.onNodeWithText("650 m from you").assertExists()
        compose.onNodeWithText("COFFEE SHOP").assertExists()
        // Only what is known of the place is in its table.
        compose.onNodeWithText("12 MARKET ST, SYDNEY NSW 2000").assertExists()
        compose.onNodeWithText("OPEN NOW · MON-FRI: 07:00 - 15:00").assertExists()
        compose.onNodeWithText("+61295550000").assertExists()
        listOf("DIRECTIONS", "CALL", "HOME ✓", "WORK", "CLOSE").forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(listOf("directions", "call +61295550000", "home", "work", "close"), called)
    }

    @Test
    fun aPlaceTheAppKnowsLittleOfHasNoEmptyFields() {
        val bare = Place("Dropped pin", "", LatLng(-33.87, 151.2))
        assertTrue(placeFields(bare, null).isEmpty())
        assertEquals(listOf("Address"), placeFields(cafe, null).map { it.key })
        assertEquals(listOf("Address", "Hours"), placeFields(cafe, PlaceDetails(null, null, false, emptyList(), emptyList())).map { it.key })
        assertEquals("Closed", placeFields(cafe, PlaceDetails(null, null, false, emptyList(), emptyList()))[1].value)
        compose.setContent { GoTheme { PlaceSheetOverlay(bare, null, null, false, false, {}, {}, {}, {}, {}) } }
        compose.onAllNodesWithText("CALL").assertCountEquals(0)
        compose.onAllNodesWithText("ADDRESS").assertCountEquals(0)
        compose.onNodeWithText("DIRECTIONS").assertExists()
    }

    @Test
    fun resultsStillOpenAPlaceSearchAgainAndClose() {
        compose.setContent {
            GoTheme { ResultsOverlay("coffee", listOf(cafe), null, { 650 }, { called += "pick ${it.title}" }, { called += "search" }, { called += "close" }) }
        }
        compose.onNodeWithText("1 FOUND").assertExists()
        compose.onNodeWithText("Blue Door Café").performClick()
        compose.onNodeWithText("SEARCH AGAIN").performClick()
        compose.onNodeWithText("CLOSE").performClick()
        assertEquals(listOf("pick Blue Door Café", "search", "close"), called)
    }

    @Test
    fun theRoutePreviewKeepsModesAlternativesStepsStartAndBack() {
        compose.setContent {
            GoTheme {
                RoutePreviewOverlay(
                    destination = cafe, stops = emptyList(), mode = Mode.Drive,
                    routes = Loadable.Ready(listOf(Route(7 * 60, 1450, emptyList(), emptyList(), via = "George St"), Route(9 * 60, 1720, emptyList(), emptyList(), via = "Clarence St"))),
                    selected = 0, onMode = { called += "mode $it" }, onSelect = { called += "route $it" }, onSteps = { called += "steps" },
                    onStart = { called += "start" }, onBack = { called += "back" },
                )
            }
        }
        compose.onNodeWithText("FASTEST").assertExists()
        compose.onNodeWithText("9 min").performClick()
        listOf("WALK", "BIKE", "TRANSIT", "STEPS", "START", "BACK").forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(listOf("route 1", "mode Walk", "mode Bike", "mode Transit", "steps", "start", "back"), called)
    }

    @Test
    fun aRouteStillBeingFoundCannotBeStarted() {
        compose.setContent {
            GoTheme { RoutePreviewOverlay(cafe, emptyList(), Mode.Walk, Loadable.Loading, 0, {}, onSelect = {}, onSteps = {}, onStart = { called += "start" }, onBack = { called += "back" }) }
        }
        compose.onNodeWithText("Finding the best routes…").assertExists()
        compose.onAllNodesWithText("START").assertCountEquals(0)
        compose.onNodeWithText("BACK").performClick()
        assertEquals(listOf("back"), called)
    }

    @Test
    fun theStepsAndTheItineraryCloseFromTheirWordAndFromOutside() {
        val route = Route(420, 1180, emptyList(), path = (0..30).map { LatLng(-33.876 + it * 0.0002, 151.206) },
            maneuvers = listOf(Maneuver(8, Turn.Straight, "George St", ""), Maneuver(30, Turn.Arrive, null, "")))
        compose.setContent { GoTheme { StepsSheet(cafe.title, route, RouteTracker(route).maneuverDistances, 0.0, 0) { called += "close" } } }
        compose.onNodeWithText("ROUTE STEPS").assertExists()
        compose.onNodeWithText("CLOSE").performClick()
        assertEquals(listOf("close"), called)
    }
}
