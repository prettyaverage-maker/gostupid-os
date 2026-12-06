package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Screen
import com.gostupid.launcher.Status
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val NOW = 1_765_000_000_000L
private val people = listOf(Person("Maya Chen", "+61400000001"), Person("Dad", "+61400000002"), Person("Marcus Lee", "+61400000005"))

private fun sample(now: Long = System.currentTimeMillis()) = HomeData(
    recents = listOf(
        RecentCall("+61400000001", "Maya Chen", CallKind.Missed, now - 3_600_000, 0),
        RecentCall("+61400000002", "Dad", CallKind.Outgoing, now - 86_400_000, 300),
        RecentCall("+61400000003", null, CallKind.Incoming, now - 2 * 86_400_000, 40),
    ),
    threads = listOf(
        Thread("+61400000001", "Maya Chen", "see you at 7?", "21:40", now - 1_000_000, true),
        Thread("+61400000002", "Dad", "You: on my way", "Sat", now - 90_000_000, false),
        Thread("+61400000004", "Sam", "ha, classic", "Thu", now - 300_000_000, false),
    ),
    note = "Groceries\nmilk\neggs\nsourdough\ncoffee beans",
    places = listOf("Home", "Work", "Bondi Beach"),
    homeAddress = "12 Ocean St, Bondi",
    people = people,
)

class TogetherLogicTest {
    @Test
    fun sayItFindsWords() {
        // "ca" could be the camera or a call.
        // Words come first, then other screens.
        assertEquals(listOf("phone", "camera", "calculator"), matches("ca", people).map { it.label })
        assertEquals(Word.Notes, matches("no", people).first().word)
        assertEquals(Word.Maps, matches("where", people).first().word)
        assertEquals(Word.Messages, matches("text", people).first().word)
    }

    @Test
    fun sayItFindsOtherScreens() {
        assertEquals(Screen.Settings, matches("sett", people).first().screen)
        assertEquals(Screen.Clock, matches("alarm", people).first().screen)
        assertTrue(matches("xyz", people).isEmpty())
        assertTrue(matches("   ", people).isEmpty())
    }

    @Test
    fun sayItCallsAndTextsPeople() {
        val call = matches("call m", people)
        assertEquals(listOf("call maya", "call marcus"), call.map { it.label })
        assertEquals("+61400000001", call.first().person?.number)
        assertEquals("call", call.first().verb)
        val text = matches("text dad", people).single()
        assertEquals(Word.Messages, text.word)
        assertEquals("text", text.verb)
        // A bare name offers to call them.
        assertEquals("call maya", matches("maya", people).first().label)
    }

    @Test
    fun nowOrdersWhatNeedsYou() {
        val items = nowItems(sample(NOW), NOW)
        assertEquals(listOf(Now.Missed::class, Now.Unread::class, Now.Note::class, Now.Home::class), items.map { it::class })
        assertEquals("Maya called", items[0].headline)
        assertEquals("see you at 7?", items[1].headline)
        assertEquals("Groceries", items[2].headline)
        // An old missed call or an answered last call isn't news.
        val old = sample(NOW).let { it.copy(recents = it.recents.map { r -> r.copy(date = NOW - 3 * 86_400_000) }) }
        assertTrue(nowItems(old, NOW).none { it is Now.Missed })
        assertTrue(nowItems(HomeData(), NOW).isEmpty())
    }

    @Test
    fun dotsMeanSomethingIsWaiting() {
        val d = sample(NOW)
        assertTrue(waiting(Word.Phone, d, NOW))       // a missed call in the last day
        assertTrue(waiting(Word.Messages, d, NOW))    // an unread text
        assertTrue(!waiting(Word.Notes, d, NOW) && !waiting(Word.Camera, d, NOW) && !waiting(Word.Maps, d, NOW))
        assertTrue(Word.entries.none { waiting(it, HomeData(), NOW) })
        assertEquals(listOf("milk", "eggs"), noteLines("\nGroceries\nmilk\n\neggs"))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TogetherScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Sunday, December 6", "5G · Wi-Fi", "84%")

    private fun show(startWith: Word? = null, data: HomeData = sample()) {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("notes", Context.MODE_PRIVATE)
            .edit().putString("text", data.note).commit()
        compose.setContent { GoTheme { TogetherScreen(status = status, data = data, startWith = startWith) } }
        compose.mainClock.advanceTimeBy(800)
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/together/$name.png")

    @Test
    fun home() {
        show()
        compose.onNodeWithText("Maya called").assertExists()
        compose.onNodeWithText("CALL").assertExists()
        shot("01-home")
    }

    @Test
    fun allClear() { show(data = HomeData()); compose.onNodeWithText("Nothing new").assertExists(); shot("02-all-clear") }

    @Test
    fun typing() {
        show()
        compose.onNodeWithTag("say-it").performTextInput("call m")
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("call maya").assertExists()
        compose.onNodeWithText("call marcus").assertExists()
        shot("03-typing")
    }

    @Test
    fun tapAWordOpensItInPlace() {
        show()
        compose.onNodeWithText("messages").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("+ NEW MESSAGE").assertExists()
        compose.onNodeWithText("Sam").assertExists()
        shot("04-messages")
        // The open tool has the screen to itself, and the back / home gestures bring the home screen back.
        compose.onNodeWithText("phone").assertIsNotDisplayed()
        compose.runOnIdle { assertTrue(TogetherLayout.collapse?.invoke() == true) }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Maya called").assertExists()
        compose.onNodeWithText("phone").assertIsDisplayed()
        compose.runOnIdle { assertTrue("nothing left to undo at home", TogetherLayout.collapse?.invoke() == false) }
        compose.onNodeWithText("messages").performClick()
        compose.mainClock.advanceTimeBy(800)
        // Tapping the word again puts everything back.
        compose.onNode(hasText("messages") and !hasSetTextAction()).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Maya called").assertExists()
    }

    @Test fun phone() { show(Word.Phone); compose.onNodeWithText("+ NEW CALL").assertExists(); shot("05-phone") }
    @Test fun notes() { show(Word.Notes); compose.onNodeWithText("NEW LINE +").assertExists(); shot("06-notes") }
    @Test fun camera() { show(Word.Camera); compose.onNodeWithText("FULL →").assertExists(); shot("08-camera") }
    @Test fun maps() { show(Word.Maps); compose.onNodeWithText("Where to?").assertExists(); shot("07-maps") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HaloScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun frame(event: HaloEvent, at: Long, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.size(120.dp).background(Color.Black)) { HaloOverlay(breathing = false) } }
        compose.mainClock.advanceTimeBy(100)
        Halo.emit(event)
        compose.mainClock.advanceTimeBy(at)
        compose.onRoot().captureRoboImage("screenshots/together/halo-$name.png")
    }

    @Test fun incoming() = frame(HaloEvent.Incoming, 300, "incoming")
    @Test fun typing() = frame(HaloEvent.Type, 120, "type")
    @Test fun open() = frame(HaloEvent.Open, 150, "open")
    @Test fun call() = frame(HaloEvent.Call, 500, "call")
    @Test fun sent() = frame(HaloEvent.Sent, 300, "sent")
    @Test fun shutter() = frame(HaloEvent.Shutter, 90, "shutter")
}
