package com.gostupid.launcher.edge

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Status
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class EdgeLogicTest {
    @Test
    fun detents() {
        assertEquals(0, detentAt(0f, 500f, 5))
        assertEquals(0, detentAt(99f, 500f, 5))
        assertEquals(1, detentAt(100f, 500f, 5))
        assertEquals(4, detentAt(499f, 500f, 5))
        assertEquals(4, detentAt(900f, 500f, 5))
        assertEquals(0, detentAt(-40f, 500f, 5))
        assertEquals(0, detentAt(10f, 0f, 5))
    }

    @Test
    fun clues() {
        assertEquals("call", clue(EdgeTool.Phone, EdgeData()))
        assertEquals("maya", clue(EdgeTool.Phone, EdgeData(recents = listOf(RecentCall("1", "Maya Chen", CallKind.Incoming, 0, 0)))))
        assertEquals("1 new", clue(EdgeTool.Messages, EdgeData(threads = listOf(EdgeThread("1", "A", "hi", "now", true), EdgeThread("2", "B", "yo", "now", false)))))
        assertEquals("inbox", clue(EdgeTool.Messages, EdgeData()))
        assertEquals("4 lines", clue(EdgeTool.Notes, EdgeData(note = "Groceries\nmilk\n\neggs\nbread")))
        assertEquals("2 saved", clue(EdgeTool.Maps, EdgeData(places = listOf("Home", "Work"))))
    }

    @Test
    fun noteParts() {
        assertEquals("Groceries", noteTitle("\n Groceries \nmilk\n\neggs"))
        assertEquals(listOf("milk", "eggs"), noteLines("\n Groceries \nmilk\n\neggs"))
        assertEquals("Notes", noteTitle(""))
        assertEquals(emptyList<String>(), noteLines(""))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class EdgeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Sunday, December 6", "5G · Wi-Fi", "84%")
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val data = EdgeData(
        recents = listOf(
            RecentCall("+61400000001", "Maya Chen", CallKind.Incoming, now - 3_600_000, 120),
            RecentCall("+61400000002", "Dad", CallKind.Outgoing, now - day, 300),
            RecentCall("+61400000003", null, CallKind.Missed, now - 2 * day, 0),
        ),
        threads = listOf(
            EdgeThread("+61400000001", "Maya Chen", "see you at 7?", "21:40", true),
            EdgeThread("+61400000002", "Dad", "You: on my way", "Sat", false),
            EdgeThread("+61400000004", "Sam", "ha, classic", "Thu", false),
        ),
        note = "Groceries\nmilk\neggs\nsourdough\ncoffee beans",
        places = listOf("Home", "Work", "Bondi Beach"),
    )

    private fun shoot(tool: EdgeTool, rightHand: Boolean, name: String, previous: EdgeTool? = null) {
        compose.setContent {
            GoTheme { EdgeStage(status = status, tool = tool, rightHand = rightHand, data = data, previous = previous) }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().captureRoboImage("screenshots/edge/$name.png")
    }

    @Test fun phone() = shoot(EdgeTool.Phone, true, "01-phone")
    @Test fun messages() = shoot(EdgeTool.Messages, true, "02-messages")
    @Test fun maps() = shoot(EdgeTool.Maps, true, "05-maps")
    @Test fun leftHand() = shoot(EdgeTool.Messages, false, "06-messages-left")

    @Test
    fun notes() {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("notes", Context.MODE_PRIVATE)
            .edit().putString("text", data.note).commit()
        shoot(EdgeTool.Notes, true, "04-notes", previous = EdgeTool.Messages)
        compose.onNodeWithText("Groceries").assertExists()
        compose.onNodeWithText("NEW LINE +").assertExists()
    }

    @Test
    fun scrubbingTheRailPicksTools() {
        var tool by mutableStateOf(EdgeTool.Phone)
        var scrubbing by mutableStateOf(false)
        compose.setContent {
            GoTheme {
                EdgeStage(status = status, tool = tool, rightHand = true, data = data, scrubbing = scrubbing,
                    onSelect = { tool = it }, onScrub = { scrubbing = it })
            }
        }
        compose.onNodeWithText("+ NEW CALL").assertExists()
        // Hold on the rail and drag from the Phone detent down to Maps, stopping on Messages first.
        compose.onRoot().performTouchInput {
            down(Offset(width - 20f, height * 0.25f))
            moveTo(Offset(width - 20f, height * 0.36f))
        }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(EdgeTool.Messages, tool)
        compose.onRoot().captureRoboImage("screenshots/edge/07-scrubbing.png")
        compose.onRoot().performTouchInput {
            moveTo(Offset(width - 20f, height * 0.8f))
            up()
        }
        assertEquals(EdgeTool.Maps, tool)
        // A sideways swipe through the middle of the screen leaves the tool alone.
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.3f, height / 2f), Offset(width * 0.6f, height / 2f)) }
        assertEquals(EdgeTool.Maps, tool)
    }
}
