package com.gostupid.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.maps.ExploreOverlay
import com.gostupid.launcher.maps.GoogleSurface
import com.gostupid.launcher.maps.LatLng
import com.gostupid.launcher.maps.Loadable
import com.gostupid.launcher.maps.MapLens
import com.gostupid.launcher.maps.MapTop
import com.gostupid.launcher.maps.MapsProvider
import com.gostupid.launcher.maps.Mode
import com.gostupid.launcher.maps.Place
import com.gostupid.launcher.maps.PlaceChip
import com.gostupid.launcher.maps.PlaceDetails
import com.gostupid.launcher.maps.PlaceSheetOverlay
import com.gostupid.launcher.maps.Route
import com.gostupid.launcher.maps.RoutePreviewOverlay
import com.gostupid.launcher.maps.SearchOverlay
import com.gostupid.launcher.maps.Suggestion
import com.gostupid.launcher.maps.mapTitle
import com.gostupid.launcher.paper.Paper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The launcher's map with Google under it: the same panels, title block and lens as GoStupidOS, round a
 * map that stays Google's. Google's map view does not draw under Robolectric, so a plain ground stands
 * where it would be.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class GoogleMapLookTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val status = Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "84%")
    private val cafe = Place("Blue Door Café", "12 Market St, Sydney NSW 2000", LatLng(-33.8703, 151.2094), 650, "g:1", "Café")
    // Google's camera at its zoom 13 over Sydney.
    private val title = mapTitle(null, null, GoogleSurface.ourZoom(13f), -33.87)

    private fun builtWith(key: String?) {
        val info = org.robolectric.Shadows.shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
        info.applicationInfo!!.metaData = android.os.Bundle().apply { if (key != null) putString("com.google.android.geo.API_KEY", key) }
    }

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme {
                CompositionLocalProvider(LocalAppBar provides true) {
                    Column(Modifier.fillMaxSize().background(Color.Black)) {
                        TopLine("maps", {}, status)
                        Box(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF151515))) {
                            Text("Google's map is drawn here", style = Paper.Label, modifier = Modifier.align(Alignment.Center))
                            content()
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/$name.png")
    }

    @Test
    fun theTitleBlocksScaleComesFromGooglesOwnCamera() {
        // Google's zoom is on 256 tiles, a step ahead of ours: its 13 is our 12, 1 : 100 000 over Sydney.
        assertEquals(12.0, GoogleSurface.ourZoom(13f), 0.0)
        assertEquals(13f, GoogleSurface.googlesZoom(GoogleSurface.ourZoom(13f)))
        assertEquals("Map · 1 : 100 000", title.line)
        assertEquals("Driving map · 1 : 25 000", mapTitle(null, Mode.Drive, GoogleSurface.ourZoom(15f), -33.87).line)
        // Google's map cannot be asked what names it is showing, so the block names no place.
        assertEquals(null, title.name)
    }

    @Test
    fun googlesMapDoesNotFoldAndOurOwnDoes() {
        builtWith("a-key")
        assertFalse(MapsProvider.folds(context))
        assertEquals("", MapsProvider.attribution(context))
        builtWith(null)
        assertTrue(MapsProvider.folds(context))
        assertTrue(MapsProvider.attribution(context).contains("OpenStreetMap"))
    }

    @Test
    fun googlesBluePositionLayerIsOffAndNothingNewIsAskedOfGoogle() {
        val surface = File("src/launcher/java/com/gostupid/launcher/maps/GoogleMap.kt").readText()
        assertTrue(surface.contains("map.isMyLocationEnabled = false"))
        assertFalse(surface.contains("isMyLocationEnabled = true"))
        // Our own mark is a marker drawn by the app, white with a black edge.
        assertTrue(surface.contains("youIcon = dot(5f, 0xFFFFFFFF.toInt(), ring = 0xFF000000.toInt()"))
        // Google's map keeps Google's own style file and nothing hides its mark.
        assertTrue(surface.contains("map/google-mono.json"))
        assertFalse(surface.contains("isLogoEnabled") || surface.contains("setLogo"))
        // The same Google services as before this slice, and no new permission for them.
        val manifest = File("src/launcher/AndroidManifest.xml").takeIf { it.exists() }?.readText().orEmpty()
        assertFalse(manifest.contains("ACCESS_BACKGROUND_LOCATION"))
    }

    @Test
    fun theMapWithItsTitleBlockAndTheLensButNoFold() {
        shoot("06-maps-explore") {
            ExploreOverlay(listOf(PlaceChip("Home", "12 min"), PlaceChip("Work", "set")), bearing = 0f, following = true, {}, {}, {}, title = title, onFold = null, attribution = "")
            MapLens("", {}, searching = false, onSearching = {}, onSubmit = {})
        }
        compose.onNodeWithTag("map-line").assertTextEquals("Map · 1 : 100 000")
        compose.onAllNodesWithTag("fold").assertCountEquals(0)
        compose.onAllNodesWithTag("map-name").assertCountEquals(0)
        // No credit of ours over Google's map: Google's own mark is its credit.
        compose.onAllNodesWithTag("map-credit").assertCountEquals(0)
        compose.onNodeWithTag("seek-lens").assertExists()
    }

    @Test
    fun thePlaceCard() {
        var went = false
        shoot("07-maps-place") {
            MapTop(title, 0f, {}, null)
            PlaceSheetOverlay(
                cafe, PlaceDetails("(02) 9555 0000", null, true, listOf("Monday: 7 am – 3 pm"), listOf("Coffee shop")), 650, false, false,
                onDirections = { went = true }, onCall = {}, onSaveHome = {}, onSaveWork = {}, onClose = {},
            )
        }
        compose.onNodeWithText("DIRECTIONS").performClick()
        assertTrue(went)
    }

    @Test
    fun theRoutePreviewHandsTheDriveToGoogleMaps() {
        builtWith("a-key")
        var started = false
        shoot("08-maps-route-preview") {
            MapTop(mapTitle(null, Mode.Drive, GoogleSurface.ourZoom(15f), -33.87), 0f, {}, null)
            RoutePreviewOverlay(
                destination = cafe, stops = emptyList(), mode = Mode.Drive,
                routes = Loadable.Ready(listOf(Route(7 * 60, 1450, emptyList(), emptyList(), via = "George St"), Route(9 * 60, 1720, emptyList(), emptyList(), via = "Clarence St"))),
                selected = 0, onMode = {}, onSelect = {}, onSteps = {}, onStart = { started = true }, startLabel = MapsProvider.startLabel(context), onBack = {},
                now = 1_000_000_000_000L,
            )
        }
        compose.onNodeWithText("START IN GOOGLE MAPS").performClick()
        assertTrue(started)
    }

    @Test
    fun searchGrownFromTheLens() {
        shoot("09-maps-search") {
            SearchOverlay("blue d", listOf(Suggestion.Result(cafe), Suggestion.Query("blue door cafes")), emptyList(), null, null, null, { null }, {}, {})
            MapLens("blue d", {}, searching = true, onSearching = {}, onSubmit = {})
        }
        compose.onNodeWithTag("seek-field").assertExists()
    }
}
