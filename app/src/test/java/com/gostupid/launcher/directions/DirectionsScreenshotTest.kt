package com.gostupid.launcher.directions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
            onStart = {},
            map = {},
        )
    }

    @Test
    fun navigation() {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF1E1E1E))) {
                FakeStreets()
                NavigationOverlay(
                    info = NavInfo(Turn.Left, 210, "Johnson Ave", 14 * 60, 3200, null),
                    time = "12:32",
                    battery = "96%",
                    following = false,
                    onExit = {},
                    onRecenter = {},
                )
            }
        }
        compose.onRoot().captureRoboImage("screenshots/8-navigation.png")
    }

    @Test
    fun turnArrows() {
        compose.setContent {
            Row(Modifier.background(Colors.background).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Turn.entries.forEach { TurnArrow(it, Modifier.size(32.dp)) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/9-turn-arrows.png")
    }

    @Composable
    private fun FakeStreets() = Canvas(Modifier.fillMaxSize()) {
        val grey = Color(0xFF3A3A3A)
        for (i in 0..8) {
            drawLine(grey, Offset(size.width * i / 6f, 0f), Offset(size.width * i / 6f - 300f, size.height), 6f)
            drawLine(grey, Offset(0f, size.height * i / 8f), Offset(size.width, size.height * i / 8f + 200f), 6f)
        }
        drawLine(Color.White, Offset(size.width / 2, size.height * 0.75f), Offset(size.width / 2, size.height * 0.35f), 14f)
        drawLine(Color.White, Offset(size.width / 2, size.height * 0.35f), Offset(size.width * 0.1f, size.height * 0.35f), 14f)
        drawCircle(Color.White, 22f, Offset(size.width / 2, size.height * 0.75f))
    }
}
