package com.gostupid.launcher.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.viewinterop.AndroidView
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.messages.Delivery
import com.gostupid.launcher.messages.Message
import com.gostupid.launcher.messages.deliveryShown
import com.gostupid.launcher.messages.withPending
import com.gostupid.launcher.panelRange
import com.gostupid.launcher.panelTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class KeyboardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun layout() {
        val rows = keyboardRows(Page.Letters)
        assertEquals("qwertyuiop", rows[0].joinToString("") { it.label })
        assertEquals(Special.Shift, rows[2].first().special)
        assertEquals(Special.Backspace, rows[2].last().special)
        assertEquals(listOf(Special.Symbols, null, Special.Space, null, Special.Enter), rows[3].map { it.special })
        // Every row fits the width, and each page has the same four rows.
        Page.entries.forEach { page ->
            val placed = placeKeys(keyboardRows(page), 1000f, 0f, 100f, 0f)
            assertEquals(4, keyboardRows(page).size)
            assertTrue(placed.all { it.rect.left >= -0.01f && it.rect.right <= 1000.01f })
        }
        // A touch lands on its key; a touch in the gap beside a short row goes to the nearest key.
        val placed = placeKeys(rows, 1000f, 0f, 100f, 0f)
        assertEquals("q", keyAt(placed, 10f, 50f)?.key?.label)
        assertEquals("p", keyAt(placed, 990f, 50f)?.key?.label)
        assertEquals("a", keyAt(placed, 5f, 150f)?.key?.label)
        assertEquals(Special.Space, keyAt(placed, 500f, 350f)?.key?.special)
        // There are no dead spots: a touch just under or over the keys still means the nearest key.
        assertEquals(Special.Space, keyAt(placed, 500f, 900f)?.key?.special)
        assertEquals("t", keyAt(placed, 450f, -20f)?.key?.label)
    }

    @Test
    fun whereSuggestionsBelong() {
        val text = android.text.InputType.TYPE_CLASS_TEXT
        assertTrue(takesSuggestions(text))
        assertTrue(takesSuggestions(text or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        // Never in a password, an address, a number, or where the app asks for none (the say-it line).
        assertTrue(!takesSuggestions(text or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(!takesSuggestions(text or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(!takesSuggestions(text or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertTrue(!takesSuggestions(text or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        assertTrue(!takesSuggestions(android.text.InputType.TYPE_CLASS_NUMBER))
        // The word being typed is the letters at the very end.
        assertEquals("tomo", wordAtEnd("see you tomo"))
        assertEquals("don't", wordAtEnd("I don't"))
        assertEquals("", wordAtEnd("see you "))
        assertEquals("", wordAtEnd("room 12"))
    }

    @Test
    fun theActionKeyFollowsTheField() {
        val text = InputType.TYPE_CLASS_TEXT
        assertEquals(EditorInfo.IME_ACTION_GO, enterAction(EditorInfo.IME_ACTION_GO, text))
        assertEquals(EditorInfo.IME_ACTION_SEND, enterAction(EditorInfo.IME_ACTION_SEND, text))
        // A notes page or a message: return is a new line.
        assertEquals(null, enterAction(EditorInfo.IME_ACTION_UNSPECIFIED, text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertEquals(null, enterAction(EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION, text))
        assertEquals(Page.Symbols, startPage(InputType.TYPE_CLASS_PHONE))
        assertEquals(Page.Symbols, startPage(InputType.TYPE_CLASS_NUMBER))
        assertEquals(Page.Letters, startPage(text))
    }

    @Test
    fun enablingKeepsTheOtherKeyboards() {
        val mine = "com.gostupid.launcher/.keyboard.GoKeyboard"
        assertEquals("com.android.inputmethod.latin/.LatinIME:$mine", KeyboardSetup.withEnabled("com.android.inputmethod.latin/.LatinIME", mine))
        assertEquals(mine, KeyboardSetup.withEnabled(null, mine))
        assertEquals("a/.B:$mine", KeyboardSetup.withEnabled("a/.B:$mine", mine))   // already there: unchanged
    }

    @Test
    fun swipesUndoThemselves() {
        // From the other tools a drag can only come back to home; from the controls likewise.
        assertEquals(-1f to 0f, panelRange(-1f))
        assertEquals(0f to 1f, panelRange(1f))
        assertEquals(-1f to 1f, panelRange(0f))
        // In the other tools: a flick down, or dragging a third of the way, goes home. A small nudge stays.
        assertEquals(0f, panelTarget(-1f, -.9f, 1500f))
        assertEquals(0f, panelTarget(-1f, -.5f, 0f))
        assertEquals(-1f, panelTarget(-1f, -.9f, 0f))
        // In the controls: a flick up goes home, never through to the other tools.
        assertEquals(0f, panelTarget(1f, .8f, -2000f))
        assertEquals(1f, panelTarget(1f, .9f, 0f))
        // On home: down for controls, up for the other tools.
        assertEquals(1f, panelTarget(0f, .1f, 1200f))
        assertEquals(-1f, panelTarget(0f, -.5f, 0f))
        assertEquals(0f, panelTarget(0f, .2f, 0f))
    }

    @Test
    fun aSentTextShowsAtOnce() {
        val stored = listOf(Message(1, "see you at 7?", 1_000, fromMe = false, delivery = Delivery.Received))
        val mine = Message(-5, "yes, leaving now", 50_000, fromMe = true, delivery = Delivery.Sending)
        // Before the phone has stored it, it's already the last thing in the thread.
        assertEquals(listOf(1L, -5L), withPending(stored, listOf(mine)).map { it.id })
        // Once the stored copy arrives, that takes its place: never two.
        val after = stored + Message(2, "yes, leaving now", 50_400, fromMe = true, delivery = Delivery.Sent)
        assertEquals(listOf(1L, 2L), withPending(after, listOf(mine)).map { it.id })
        // The bubble takes the network's answer the moment it comes.
        assertEquals(Delivery.Sending, deliveryShown(mine, null, 51_000))
        assertEquals(Delivery.Sent, deliveryShown(mine, Delivery.Sent, 51_000))
        assertEquals(Delivery.Failed, deliveryShown(mine, Delivery.Failed, 51_000))
        // A stored message the phone never heard back about stops claiming to be sending.
        val stuck = Message(9, "hello", 1_000, fromMe = true, delivery = Delivery.Sending)
        assertEquals(Delivery.Sending, deliveryShown(stuck, null, 60_000))
        assertEquals(Delivery.Sent, deliveryShown(stuck, null, 1_000 + 4 * 60_000))
        // The same words sent long ago don't hide a new send.
        val old = stored + Message(3, "yes, leaving now", 1_500, fromMe = true, delivery = Delivery.Sent)
        assertEquals(listOf(1L, 3L, -5L), withPending(old, listOf(mine)).map { it.id })
    }

    @Test
    fun sentTextsSurviveWithoutThePhonesStore() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // GoStupid isn't the messaging app here, so the phone's store takes nothing: its own copy is kept.
        com.gostupid.launcher.messages.LocalSent.add(context, "+61 412 345 678", "on my way", 50_000, failed = false)
        com.gostupid.launcher.messages.LocalSent.add(context, "0499 000 111", "someone else", 51_000, failed = false)
        val mine = com.gostupid.launcher.messages.LocalSent.forAddress(context, "0412345678")
        assertEquals(listOf("on my way"), mine.map { it.body })
        assertTrue(mine.single().fromMe && mine.single().delivery == Delivery.Sent)
        // In the thread it sits in time order: after the text before it, before the reply after it.
        val stored = listOf(
            Message(1, "where are you?", 40_000, fromMe = false, delivery = Delivery.Received),
            Message(2, "great", 60_000, fromMe = false, delivery = Delivery.Received),
        )
        assertEquals(listOf("where are you?", "on my way", "great"), com.gostupid.launcher.messages.mergeSent(stored, mine).map { it.body })
        // If the phone's store has it too, it shows once.
        val both = stored + Message(3, "on my way", 50_200, fromMe = true, delivery = Delivery.Sent)
        assertEquals(3, com.gostupid.launcher.messages.mergeSent(both, mine).size)
        assertTrue(com.gostupid.launcher.messages.sameNumber("+61 412 345 678", "0412345678"))
        assertTrue(!com.gostupid.launcher.messages.sameNumber("+61 412 345 678", "0412345679"))
        assertTrue(com.gostupid.launcher.messages.sameNumber("Telstra", "telstra"))
    }

    @Test
    fun aReplyLandsBelowWhatYouSent() {
        val mine = Message(-5, "yes, leaving now", 50_000, fromMe = true, delivery = Delivery.Sending)
        val reply = Message(4, "ok!", 55_000, fromMe = false, delivery = Delivery.Received)
        assertEquals(listOf("yes, leaving now", "ok!"), withPending(listOf(reply), listOf(mine)).map { it.body })
    }

    private fun render(name: String, setup: (KeyboardView) -> Unit) {
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.Black)) {
                AndroidView(factory = { KeyboardView(it, {}).also(setup) }, modifier = Modifier.fillMaxWidth())
            }
        }
        compose.onRoot().captureRoboImage("screenshots/keyboard/$name.png")
    }

    @Test fun letters() = render("01-letters") { }
    @Test fun capitals() = render("02-capitals") { it.shift = 1; it.actionLabel = "→" }
    @Test fun symbols() = render("03-symbols") { it.page = Page.Symbols }
    @Test fun suggestions() = render("04-suggestions") { it.strip = Strip(listOf("teh", "the", "they"), best = 1, fix = "the") }
}
