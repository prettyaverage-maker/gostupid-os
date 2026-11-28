package com.gostupid.launcher.directions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.Colors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DirectionsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val cafe = Place("Blue Door Café", "12 King St, Newtown", LatLng(-33.89, 151.18), 650)

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Colors.background).padding(24.dp)) { content() }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun search() = render("6-directions-search") {
        SearchView(
            query = "cafe",
            onQuery = {},
            results = listOf(
                cafe,
                Place("Little Bean", "88 Enmore Rd, Enmore", LatLng(0.0, 0.0), 1200),
                Place("Corner Coffee", "3 Station St, Newtown", LatLng(0.0, 0.0), 1900),
            ),
            status = Status.Idle,
            onPick = {},
        )
    }

    @Test
    fun route() = render("7-directions-route") {
        RouteView(
            place = cafe,
            mode = Mode.Walk,
            onMode = {},
            route = Route(
                durationSeconds = 8 * 60,
                lengthMeters = 650,
                steps = listOf(
                    Step("Head south on Wilson St.", 120),
                    Step("Turn left onto King St.", 480),
                    Step("Your destination is on the right.", 0),
                ),
                path = emptyList(),
            ),
            status = Status.Idle,
            showMap = false,
            onShowMap = {},
            map = {},
        )
    }
}
