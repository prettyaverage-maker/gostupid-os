package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

    @Test
    fun lookingClearsThem() {
        val d = sample(NOW)
        // Opened Phone after the missed call: its dot and card go. A later call would show again.
        val seenCalls = d.copy(seenCalls = NOW)
        assertTrue(!waiting(Word.Phone, seenCalls, NOW))
        assertTrue(nowItems(seenCalls, NOW).none { it is Now.Missed })
        assertTrue(waiting(Word.Messages, seenCalls, NOW))
        val seenBoth = seenCalls.copy(seenMessages = NOW)
        assertTrue(!waiting(Word.Messages, seenBoth, NOW))
        assertTrue(nowItems(seenBoth, NOW).none { it is Now.Unread })
        val newer = seenBoth.copy(threads = seenBoth.threads + Thread("+61400000009", "Priya", "you up?", "now", NOW + 5_000, true))
        assertTrue(waiting(Word.Messages, newer, NOW + 6_000))
    }

    @Test
    fun toolsThatOpenInPlace() {
        assertEquals(Word.Music, matches("mus", people).first().word)
        assertEquals(Word.Music, matches("play", people).first().word)
        // The rest of the app still calls these by their screen names; they resolve to tools on home.
        assertEquals(Word.Phone, wordFor(Screen.Phone))
        assertEquals(Word.Maps, wordFor(Screen.Maps))
        assertEquals(Word.Music, wordFor(Screen.Music))
        assertEquals(null, wordFor(Screen.Settings))
    }

    @Test
    fun sayItFindsOtherApps() {
        val apps = listOf(AppEntry("WhatsApp", "com.whatsapp"), AppEntry("Google Wallet", "com.google.android.apps.walletnfcrel"), AppEntry("Spotify", "com.spotify.music"))
        assertEquals("com.whatsapp", matches("wha", people, apps).first().app?.packageName)
        assertEquals("google wallet", matches("wallet", people, apps).first().label)
        assertTrue(matches("w", people, apps).none { it.app != null })   // one letter is too little to go on
        assertEquals(Word.Camera, matches("ca", people, apps).first { it.word == Word.Camera }.word)
    }

    @Test
    fun notesBehaveLikeBlocks() {
        // The old page moves over, and everything survives saving.
        val moved = migrateNote("Groceries\nmilk\n\neggs", 100)
        assertEquals("Groceries", moved.single().title)
        assertEquals(listOf("milk", "eggs"), moved.single().blocks.map { it.text })
        val notes = listOf(moved.single().copy(pinned = true), Note(7, "", listOf(Block(8, BlockType.Todo, "book flights", true)), 500))
        assertEquals("book flights", notes[1].name)
        assertEquals("1 line · 1 of 1 done", notes[1].summary)
        assertEquals(listOf(100L, 7L), sortNotes(notes).map { it.id })  // pinned first, though older
        assertEquals("Groceries\nmilk\neggs", moved.single().asText())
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
            .edit().remove("v2").putString("text", data.note).commit()
        compose.setContent { GoTheme { TogetherScreen(status = status, data = data, startWith = startWith) } }
        compose.mainClock.advanceTimeBy(800)
    }

    // The first root is the screen itself; a text cursor can add a small popup root of its own.
    private fun shot(name: String) = compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/together/$name.png")

    @Test
    fun notesSurviveSaving() {
        val notes = listOf(
            Note(100, "Groceries", listOf(Block(101, BlockType.Text, "milk"), Block(102, BlockType.Bullet, "eggs")), 100, pinned = true),
            Note(7, "", listOf(Block(8, BlockType.Todo, "book flights", true)), 500),
        )
        assertEquals(notes, notesFromJson(notesToJson(notes)))
        assertTrue(notesFromJson("not json").isEmpty())
    }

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
    fun aToolOpensInPlaceInOneMotion() {
        compose.mainClock.autoAdvance = false
        show()
        compose.onNodeWithText("messages").performClick()
        // Part-way: the card is folding, the other names are fading, the name is on its way up.
        compose.mainClock.advanceTimeBy(120)
        shot("04a-opening")
        compose.mainClock.advanceTimeBy(1200)
        // Open: the whole tool is here, the other names are gone, and the top line says where you are.
        compose.onNodeWithText("phone").assertIsNotDisplayed()
        compose.onNodeWithText("Maya called").assertIsNotDisplayed()
        shot("04-messages")
        // Back or home brings the home screen back the same way.
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertTrue(TogetherLayout.collapse?.invoke() == true) }
        compose.waitForIdle()
        compose.onNodeWithText("Maya called").assertIsDisplayed()
        compose.onNodeWithText("phone").assertIsDisplayed()
        compose.runOnIdle { assertTrue("nothing left to undo at home", TogetherLayout.collapse?.invoke() == false) }
    }

    @Test fun phone() { show(Word.Phone); compose.onNodeWithText("messages").assertIsNotDisplayed(); shot("05-phone") }
    @Test fun music() { show(Word.Music); compose.onNodeWithText("messages").assertIsNotDisplayed(); shot("09-music") }
    @Test fun maps() { show(Word.Maps); compose.onNodeWithText("messages").assertIsNotDisplayed(); shot("07-maps") }

    @Test
    fun askedForFromElsewhere() {
        show()
        // A notification or "call maya" asks for a tool: it opens here, not on another screen.
        compose.runOnIdle { TogetherLayout.wanted = Word.Notes }
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithTag("new-note").assertExists()
        compose.runOnIdle { assertEquals(null, TogetherLayout.wanted) }
    }

    @Test
    fun notes() {
        show(Word.Notes)
        // The old single page arrives as the first note.
        compose.onNodeWithText("+ NEW NOTE").assertExists()
        compose.onNodeWithText("Groceries").assertExists()
        shot("06-notes")
        compose.onNodeWithText("Groceries").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("‹ NOTES").assertExists()
        compose.onNodeWithText("sourdough", substring = true).assertExists()
        // Turn the first line into a to-do with the ring icon at the bottom, then tick it by tapping its ring.
        compose.onNodeWithTag("note-body").performTouchInput { down(androidx.compose.ui.geometry.Offset(120f, 40f)); up() }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag("kind-Todo").performClick()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag("note-body").performTouchInput { down(androidx.compose.ui.geometry.Offset(24f, 40f)); up() }
        compose.mainClock.advanceTimeBy(200)
        shot("06b-note")
        val saved = NotesStore(ApplicationProvider.getApplicationContext()).all().single()
        assertEquals(BlockType.Todo, saved.blocks[0].type)
        assertTrue(saved.blocks[0].done)
        // The whole note is one field: its text is every line, so select-all takes all of it.
        compose.onNodeWithTag("note-body").assertTextContains("sourdough", substring = true)
        // Typing "- " at the start of a line makes it a bullet.
        compose.onNodeWithTag("note-body").performTextReplacement("● milk\n- oat milk")
        compose.mainClock.advanceTimeBy(200)
        val again = NotesStore(ApplicationProvider.getApplicationContext()).all().single()
        assertEquals(BlockType.Bullet to "oat milk", again.blocks[1].type to again.blocks[1].text)
    }

    @Test
    fun anAppYouChoseSitsOnHomeWithTheTools() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.gostupid.launcher.apps.AppShelf.setAppOnHome(context, "com.whatsapp", true)
        com.gostupid.launcher.apps.AppShelf.setWordOnHome(context, Word.Music, false)
        show(data = sample().copy(apps = listOf(AppEntry("WhatsApp", "com.whatsapp"), AppEntry("Bank", "com.bank"))))
        compose.onNodeWithTag("home-app-com.whatsapp").assertExists()
        compose.onNodeWithText("whatsapp").assertExists()
        compose.onAllNodes(androidx.compose.ui.test.hasText("bank")).assertCountEquals(0)
        compose.onAllNodes(androidx.compose.ui.test.hasText("music")).assertCountEquals(0)
        compose.onNodeWithText("phone").assertExists()
    }
}
