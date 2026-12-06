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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
    fun musicKnowsWhatItNeeds() {
        assertEquals(MusicReady.NeedsKey, musicReady(null, false))
        assertEquals(MusicReady.NeedsSignIn, musicReady("id", false))
        assertEquals(MusicReady.Ready, musicReady("id", true))
        assertEquals(listOf("Liked Songs", "Recently played"), quickSources(emptyList()).map { it.name })
        assertEquals(Word.Music, matches("mus", people).first().word)
        assertEquals(Word.Music, matches("play", people).first().word)
        assertEquals(null, mapCardNotice(hasKey = true, hasLocation = true))
        assertTrue(mapCardNotice(hasKey = false, hasLocation = true)!!.contains("key"))
        assertTrue(mapCardNotice(hasKey = true, hasLocation = false)!!.contains("location"))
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
        assertEquals(BlockType.Bullet to "milk", shortcut("- milk"))
        assertEquals(BlockType.Todo to "call the vet", shortcut("[] call the vet"))
        assertEquals(BlockType.Heading to "Trip", shortcut("# Trip"))
        assertEquals(null, shortcut("plain"))
        // Return in a to-do carries on as a to-do; in a heading it drops to plain text.
        val todo = Block(1, BlockType.Todo, "milk", done = true)
        assertEquals(listOf(BlockType.Todo, BlockType.Todo), afterReturn(todo, "milk", "", 2).map { it.type })
        assertTrue(!afterReturn(todo, "milk", "", 2)[1].done)
        assertEquals(BlockType.Text, afterReturn(Block(1, BlockType.Heading, "Trip"), "Trip", "", 2)[1].type)
        // Return on an empty list line steps out of the list instead of adding another.
        assertEquals(listOf(Block(1, BlockType.Text, "")), afterReturn(Block(1, BlockType.Bullet, ""), "", "", 2))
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
    }

    @Test fun phone() { show(Word.Phone); compose.onNodeWithText("+ NEW CALL").assertExists(); shot("05-phone") }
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
        compose.onNodeWithText("sourdough").assertExists()
        // Turn the first line into a to-do and tick it.
        compose.onNodeWithTag("block-0").performClick()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("TO-DO").performClick()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag("tick-0").performClick()
        compose.mainClock.advanceTimeBy(200)
        shot("06b-note")
        val saved = NotesStore(ApplicationProvider.getApplicationContext()).all().single()
        assertEquals(BlockType.Todo, saved.blocks[0].type)
        assertTrue(saved.blocks[0].done)
        // Typing "- " at the start of a new plain line makes it a bullet.
        compose.onNodeWithTag("block-1").performTextReplacement("- oat milk")
        compose.mainClock.advanceTimeBy(200)
        val again = NotesStore(ApplicationProvider.getApplicationContext()).all().single()
        assertEquals(BlockType.Bullet to "oat milk", again.blocks[1].type to again.blocks[1].text)
    }
    @Test fun camera() { show(Word.Camera); compose.onNodeWithText("FULL →").assertExists(); shot("08-camera") }
    @Test
    fun mapsOpensInItsCard() {
        var opened: Screen? = null
        compose.setContent { GoTheme { TogetherScreen(status = status, data = sample(), open = { opened = it }) } }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("maps").performClick()
        compose.mainClock.advanceTimeBy(800)
        // The card: a map (a note in its place here, with no key or location), where to, and the way to the full map.
        compose.onNodeWithText("WHERE TO?").assertExists()
        assertEquals(null, opened)
        shot("07-maps")
        compose.onNodeWithText("FULL →").performClick()
        assertEquals(Screen.Maps, opened)
    }

    @Test
    fun musicCard() {
        compose.setContent {
            GoTheme {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).padding(24.dp)) {
                    MusicCardBody(
                        now = com.gostupid.launcher.music.NowPlaying("u", "Borderline", "Tame Impala", "The Slow Rush", 237_000, 84_000, paused = false),
                        art = null, position = 84_000, playing = "u",
                        sources = quickSources(listOf(
                            com.gostupid.launcher.music.Source(com.gostupid.launcher.music.SourceKind.Playlist, "p1", "spotify:playlist:p1", "Morning", "42 songs"),
                            com.gostupid.launcher.music.Source(com.gostupid.launcher.music.SourceKind.Playlist, "p2", "spotify:playlist:p2", "Running", "18 songs"),
                        )),
                    )
                }
            }
        }
        compose.onNodeWithText("Borderline").assertExists()
        compose.onNodeWithText("Liked Songs").assertExists()
        compose.onNodeWithText("Morning").assertExists()
        shot("09-music")
    }

    @Test
    fun musicOpensFromHome() {
        show()
        compose.onNodeWithText("music").performClick()
        compose.mainClock.advanceTimeBy(800)
        // Not set up in the test: the card says so and offers the way to finish.
        compose.onNodeWithText("SET UP →").assertExists()
        shot("09b-music-setup")
    }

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
