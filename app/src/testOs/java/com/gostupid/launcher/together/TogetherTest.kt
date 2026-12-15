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
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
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
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Screen
import com.gostupid.launcher.Status
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val NOW = 1_765_000_000_000L
private val people = listOf(Person("Maya Chen", "+61400000001"), Person("Dad", "+61400000002"), Person("Marcus Lee", "+61400000005"))

private val sydney = java.util.TimeZone.getTimeZone("Australia/Sydney")
/** A moment in December 2026, in Sydney. */
private fun dec(day: Int, h: Int, m: Int = 0) = java.util.Calendar.getInstance(sydney).apply { clear(); set(2026, java.util.Calendar.DECEMBER, day, h, m) }.timeInMillis
/** A Monday afternoon. */
private val MONDAY = dec(14, 14, 10)

private fun sample(now: Long = MONDAY) = HomeData(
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
    at = now,
)

/** A week of pick-ups as a phone might have them: mornings, lunch and evenings, a quiet weekend, Friday night the busiest. */
private fun busyWeek(): com.gostupid.launcher.system.Week {
    val stamps = buildList {
        (8..14).forEach { day ->
            val weekend = day == 12 || day == 13
            (if (weekend) listOf(10, 16) else listOf(7, 8, 9, 12, 13, 17, 18, 19, 21)).forEach { h -> repeat(1 + (day + h) % 3) { add(dec(day, h, 5 + it * 7)) } }
        }
        repeat(6) { add(dec(11, 19, 20 + it)) }
    }.filter { it <= MONDAY }
    return com.gostupid.launcher.system.week(stamps, dec(1, 0), MONDAY, sydney, java.util.Locale.ENGLISH)
}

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
    fun aCardSaysOnlyWhatIsKnown() {
        val en = java.util.Locale.ENGLISH
        assertEquals("10:23 today", whenLabel(dec(14, 10, 23), MONDAY, sydney, en))
        assertEquals("22:05 yesterday", whenLabel(dec(13, 22, 5), MONDAY, sydney, en))
        assertEquals("Sat 21:40", whenLabel(dec(12, 21, 40), MONDAY, sydney, en))
        assertEquals("1 Dec", whenLabel(dec(1, 9), MONDAY, sydney, en))
        // A minute before midnight was yesterday, however few minutes ago it is.
        assertEquals("23:59 yesterday", whenLabel(dec(13, 23, 59), dec(14, 0, 1), sydney, en))
        assertEquals("today", agoLabel(dec(14, 0, 5), MONDAY, sydney))
        assertEquals("yesterday", agoLabel(dec(13, 23, 0), MONDAY, sydney))
        assertEquals("2 days ago", agoLabel(dec(12, 23, 0), MONDAY, sydney))

        // A missed call: when, the number behind the name, how often they tried, and when you last really spoke.
        val maya = "+61400000001"
        val calls = listOf(
            RecentCall(maya, "Maya Chen", CallKind.Missed, dec(14, 10, 23), 0),
            RecentCall(maya, "Maya Chen", CallKind.Missed, dec(14, 9, 50), 0),
            RecentCall("+61400000002", "Dad", CallKind.Outgoing, dec(13, 20), 300),
            RecentCall(maya, "Maya Chen", CallKind.Outgoing, dec(13, 12), 0),          // rang out: not speaking
            RecentCall(maya, "Maya Chen", CallKind.Incoming, dec(12, 18), 320),
        )
        val missed = nowItems(HomeData(recents = calls, at = MONDAY)).single()
        assertEquals("missed call", missed.kind)
        assertTrue(missed.waiting)
        assertEquals("2 times", missed.sub)
        assertEquals(
            listOf("when" to "10:23 today", "number" to maya, "last spoke" to "2 days ago"),
            missed.fields(MONDAY, sydney, en).map { it.key to it.value },
        )
        // Someone unknown who rang once: the title is already the number, and there is no last time to give.
        val stranger = nowItems(HomeData(recents = listOf(RecentCall("+61400000003", null, CallKind.Missed, dec(14, 13), 0)), at = MONDAY)).single()
        assertEquals("", stranger.sub)
        assertEquals(listOf("when"), stranger.fields(MONDAY, sydney, en).map { it.key })

        val text = Now.Unread(Thread(maya, "Maya Chen", "see you at 7?", "21:40", dec(13, 21, 40), true))
        assertEquals("new message", text.kind)
        assertEquals("from Maya Chen", text.sub)
        assertEquals(listOf("when" to "21:40 yesterday", "number" to maya), text.fields(MONDAY, sydney, en).map { it.key to it.value })
        // A conversation from another app has no number to show.
        val chat = Now.Unread(Thread("chat:org.telegram.messenger|7", "Sam", "ha, classic", "now", dec(14, 14), true))
        assertEquals(listOf("when"), chat.fields(MONDAY, sydney, en).map { it.key })

        // A note and the way home are there, not waiting: no red light.
        val note = Now.Note("Groceries\nmilk\neggs", edited = dec(14, 9))
        assertTrue(!note.waiting)
        assertEquals("milk · eggs", note.sub)
        assertEquals(listOf("lines" to "2", "edited" to "09:00 today"), note.fields(MONDAY, sydney, en).map { it.key to it.value })
        assertTrue(Now.Note("Groceries").fields(MONDAY, sydney, en).isEmpty())
        val home = Now.Home("12 Ocean St, Bondi")
        assertTrue(!home.waiting && home.fields(MONDAY, sydney, en).isEmpty())
        assertEquals("12 Ocean St, Bondi", home.sub)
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

    private fun turnTo(card: Int) { compose.onNodeWithTag("tab-$card").performClick(); compose.mainClock.advanceTimeBy(800) }

    /** Each thing that needs you is a card: what it is, what is known of it, what you can do. The numbers under it turn the page. */
    @Test
    fun whatNeedsYouIsACardForEachThing() {
        val data = sample().let { it.copy(recents = it.recents + RecentCall("+61400000001", "Maya Chen", CallKind.Incoming, MONDAY - 48 * 3_600_000, 320)) }
        show(data = data)
        compose.onNodeWithText("01 / 05").assertIsDisplayed()
        compose.onNodeWithText("MISSED CALL").assertIsDisplayed()
        listOf("WHEN", "NUMBER", "+61400000001", "LAST SPOKE").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithTag("tab-1").assertIsSelected()
        // Only the card in front is there to be read: the next one's words aren't, until you turn to it.
        compose.onAllNodes(hasText("see you at 7?")).assertCountEquals(0)
        turnTo(2)
        compose.onNodeWithTag("tab-2").assertIsSelected()
        compose.onNodeWithText("02 / 05").assertIsDisplayed()
        compose.onNodeWithText("NEW MESSAGE").assertIsDisplayed()
        compose.onNodeWithText("see you at 7?").assertIsDisplayed()
        compose.onNodeWithText("from Maya Chen").assertIsDisplayed()
        compose.onNodeWithText("REPLY").assertIsDisplayed()
        compose.onAllNodes(hasText("Maya called")).assertCountEquals(0)
        shot("01b-message-card")
        turnTo(3)
        compose.onNodeWithText("NOTE").assertIsDisplayed()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
        compose.onNodeWithText("milk · eggs · sourdough · coffee beans").assertIsDisplayed()
        compose.onNodeWithText("LINES").assertIsDisplayed()
        compose.onNodeWithText("NEW NOTE +").assertIsDisplayed()
        shot("01c-note-card")
        turnTo(4)
        compose.onNodeWithText("MAPS").assertIsDisplayed()
        compose.onNodeWithText("12 Ocean St, Bondi").assertIsDisplayed()
        compose.onNodeWithText("GO →").assertIsDisplayed()
        // Nothing is known about the way home but where it is, so there is no table.
        compose.onAllNodes(hasText("WHEN")).assertCountEquals(0)
        shot("01d-home-card")
    }

    @Test
    fun aSwipeStillTurnsThePage() {
        show()
        compose.onNodeWithText("Maya called").performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("see you at 7?").assertIsDisplayed()
        compose.onNodeWithTag("tab-2").assertIsSelected()
        compose.onNodeWithText("see you at 7?").performTouchInput { swipeRight() }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Maya called").assertIsDisplayed()
    }

    /** "This week" is always the last card: pick-ups hour by hour for seven days, in dots. */
    @Test
    fun thisWeekIsAlwaysTheLastCard() {
        val week = busyWeek()
        show(data = sample().copy(week = week))
        val words = compose.onNodeWithText("phone").fetchSemanticsNode().boundsInRoot
        // What you can do sits at the bottom edge of the card, the same place on every card.
        val call = compose.onNodeWithText("CALL").fetchSemanticsNode().boundsInRoot.bottom
        shot("10a-card-beside-this-week")
        turnTo(2)
        assertEquals(call, compose.onNodeWithText("REPLY").fetchSemanticsNode().boundsInRoot.bottom)
        turnTo(5)
        compose.onNodeWithText("05 / 05").assertIsDisplayed()
        compose.onNodeWithText("THIS PHONE").assertIsDisplayed()
        compose.onNodeWithText("This week").assertIsDisplayed()
        compose.onNodeWithTag("week-dots").assertIsDisplayed()
        compose.onNodeWithText("TOTAL").assertIsDisplayed()
        compose.onNodeWithText("${week.total}").assertIsDisplayed()
        compose.onNodeWithText("BUSIEST").assertIsDisplayed()
        compose.onNodeWithText("Friday").assertIsDisplayed()
        assertEquals("Friday", week.busiest)
        assertEquals(3 to 19, week.peak)
        // The cards are different lengths, but turning the page moves nothing under them.
        assertEquals(words, compose.onNodeWithText("phone").fetchSemanticsNode().boundsInRoot)
        shot("10-this-week")
    }

    @Test
    fun thisWeekSaysSoWhenNothingHasBeenCountedYet() {
        // Nothing needs you and nothing is counted: one card says so, and the week says so too, with no empty grid.
        show(data = HomeData())
        turnTo(2)
        compose.onNodeWithText("02 / 02").assertIsDisplayed()
        compose.onNodeWithTag("week-empty").assertIsDisplayed()
        compose.onAllNodes(hasTestTag("week-dots")).assertCountEquals(0)
        compose.onAllNodes(hasText("TOTAL")).assertCountEquals(0)
        shot("10b-this-week-empty")
    }

    /** Twelve names on home: the cards give up their tables so that every name keeps a row big enough to press. */
    @Test
    fun aFullHomeScreenKeepsEveryNamePressable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val apps = (1..6).map { AppEntry("App $it", "com.example.app$it") }
        apps.forEach { assertTrue(com.gostupid.launcher.apps.AppShelf.setAppOnHome(context, it.packageName, true)) }
        show(data = sample().copy(apps = apps, week = busyWeek()))
        compose.mainClock.advanceTimeBy(400)
        (listOf("phone", "messages", "camera", "notes", "maps", "music") + apps.map { it.label.lowercase() }).forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
            assertTrue("$it has room for a thumb", compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.height >= 44 * 3)
        }
        shot("10c-full-home")
        // The card still says what it is and what you can do; the week keeps its picture and one line.
        compose.onNodeWithText("Maya called").assertIsDisplayed()
        compose.onNodeWithText("CALL").assertIsDisplayed()
        compose.onAllNodes(hasText("WHEN")).assertCountEquals(0)
        turnTo(5)
        compose.onNodeWithTag("week-dots").assertIsDisplayed()
        compose.onAllNodes(hasText("TOTAL")).assertCountEquals(0)
        compose.onNode(hasText("MOST ON FRIDAY", substring = true)).assertIsDisplayed()
        shot("10d-full-home-week")
    }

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
        // Turn the first line into a to-do from the Add menu at the bottom, then tick it by tapping its box.
        compose.onNodeWithTag("note-body").performTouchInput { down(androidx.compose.ui.geometry.Offset(120f, 40f)); up() }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag("add").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("kind-Todo").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("note-body").performTouchInput { down(androidx.compose.ui.geometry.Offset(24f, 40f)); up() }
        compose.mainClock.advanceTimeBy(600)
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

    /** The board's note: a line of writing and four to-dos, the first already done. Its words are made up. */
    private val beforeSaturday = Note(
        200, "Before Saturday",
        listOf(
            Block(201, BlockType.Text, "Leave by nine. The ferry goes from wharf 3."),
            Block(202, BlockType.Todo, "Book the ferry tickets", done = true),
            Block(203, BlockType.Todo, "Charge the camera"),
            Block(204, BlockType.Todo, "Text Maya the plan"),
            Block(205, BlockType.Todo, "Pick up sourdough"),
        ),
        500,
    )

    /** Opens Notes on [note], the only note there is. */
    private fun showNote(note: Note) {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("notes", Context.MODE_PRIVATE)
            .edit().putString("v2", notesToJson(listOf(note))).commit()
        compose.setContent { GoTheme { TogetherScreen(status = status, data = sample(), startWith = Word.Notes) } }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText(note.name).performClick()
        compose.mainClock.advanceTimeBy(600)
    }

    private val body get() = compose.onNodeWithTag("note-body")
    private fun bodyText() = body.fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun cursor() = body.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange].start
    private fun saved() = NotesStore(ApplicationProvider.getApplicationContext()).all().single()

    /** Taps the box of the to-do whose line starts at [start], where the note draws it: 20dp across at the line's start, its middle 0.37 of the 18sp type over the baseline. Three pixels a dp. */
    private fun tapBox(start: Int) {
        val l = mutableListOf<TextLayoutResult>().also { body.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        val at = Offset(l.getHorizontalPosition(start, true) + 30f, l.getLineBaseline(l.getLineForOffset(start)) - .37f * 54f)
        body.performTouchInput { down(at); up() }
    }

    @Test
    fun aToDoTicksAndUnticksWithOneTapOnItsBox() {
        showNote(beforeSaturday)
        compose.onNodeWithText("1 / 4 DONE").assertExists()
        val open = bodyText()
        val camera = open.indexOf("${NoteText.TODO}Charge")
        tapBox(camera)
        compose.mainClock.advanceTimeBy(600)
        // The note's text changes exactly as it always has: the to-do's marker, and nothing else.
        assertEquals(NoteText.toggle(open, camera), bodyText())
        assertTrue(saved().blocks.single { it.text == "Charge the camera" }.done)
        compose.onNodeWithText("2 / 4 DONE").assertExists()
        tapBox(camera)
        compose.mainClock.advanceTimeBy(600)
        assertEquals(open, bodyText())
        assertFalse(saved().blocks.single { it.text == "Charge the camera" }.done)
        // A screen reader ticks it by name.
        val tick = body.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Tick Pick up sourdough" }
        compose.runOnIdle { tick.action() }
        assertTrue(saved().blocks.single { it.text == "Pick up sourdough" }.done)
    }

    /** A note with open and ticked to-dos: the ticked ones filled and ticked, their words crossed through and faded. */
    @Test
    fun aNoteWithToDosOpenAndTicked() {
        showNote(beforeSaturday)
        tapBox(bodyText().indexOf("${NoteText.TODO}Charge"))
        compose.mainClock.advanceTimeBy(600)
        shot("06c-note-todos")
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test
    fun eachChoiceInTheAddMenuDoesWhatItsIconDid() {
        showNote(Note(300, "Trip", listOf(Block(301, BlockType.Text, "passport"), Block(302, BlockType.Text, "tickets"), Block(303, BlockType.Text, "snacks")), 500))
        // The cursor in the middle line.
        body.performTextInputSelection(TextRange("passport\ntic".length))
        compose.mainClock.advanceTimeBy(200)
        listOf(BlockType.Heading, BlockType.Todo, BlockType.Bullet, BlockType.Text, BlockType.Todo).forEach { kind ->
            val text = bodyText()
            val at = cursor()
            compose.onNodeWithTag("add").performClick()
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithTag("kind-${kind.name}").performClick()
            compose.mainClock.advanceTimeBy(500)
            // What the icon did: the line the cursor is on becomes that kind, and the cursor keeps its place in the words.
            val icon = NoteText.setKind(text, at, kind)
            assertEquals("$kind", icon.text, bodyText())
            assertEquals("$kind", icon.cursor, cursor())
            compose.onAllNodes(hasTestTag("kind-Text")).assertCountEquals(0)
        }
        assertEquals(BlockType.Todo to "tickets", saved().blocks[1].let { it.type to it.text })
        assertEquals(listOf("passport", "snacks"), saved().blocks.filter { it.type == BlockType.Text }.map { it.text })
    }

    @Test
    fun theAddMenuOpensWhereTheIconsWereAndAPressElsewhereOnlyClosesIt() {
        showNote(beforeSaturday)
        compose.onNodeWithText("‹ NOTES").assertIsDisplayed()
        compose.onNodeWithTag("add").performClick()
        compose.mainClock.advanceTimeBy(500)
        listOf("Text", "Heading", "To-do", "Bullet").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        shot("06d-note-add-menu")
        // A press on a to-do's box while it is open closes the menu, and ticks nothing.
        val before = bodyText()
        tapBox(before.indexOf("${NoteText.TODO}Charge"))
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodes(hasTestTag("kind-Todo")).assertCountEquals(0)
        assertEquals(before, bodyText())
        // Nor does a press on DELETE do anything but close it.
        compose.onNodeWithTag("add").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("DELETE").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodes(hasTestTag("kind-Todo")).assertCountEquals(0)
        compose.onAllNodes(hasText("SURE?")).assertCountEquals(0)
        assertEquals(before, bodyText())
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
