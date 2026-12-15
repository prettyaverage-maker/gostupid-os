package com.gostupid.launcher.apps

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Looper
import android.telecom.Call
import android.telephony.SmsManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.MainActivity
import com.gostupid.launcher.Status
import com.gostupid.launcher.messages.EXTRA_ADDRESS
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.paper.Guest
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.CallScreen
import com.gostupid.launcher.phone.InCallActivity
import com.gostupid.launcher.phone.Line
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.phone.callFields
import com.gostupid.launcher.phone.callReading
import com.gostupid.launcher.phone.callTitle
import com.gostupid.launcher.phone.canTextInstead
import com.gostupid.launcher.phone.draftIntent
import com.gostupid.launcher.phone.lastSpoke
import com.gostupid.launcher.phone.ringPulse
import com.gostupid.launcher.phone.roomOf
import com.gostupid.launcher.phone.whenUnlocked
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val sydney = TimeZone.getTimeZone("Australia/Sydney")
private fun dec(day: Int, h: Int, m: Int = 0) = Calendar.getInstance(sydney).apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis
private val NOW = dec(14, 22, 14)

private fun line(id: Int, name: String, state: Int, number: String = "+6141255501$id", connected: Long = 0) = Line(id, name, number, state, connected)

/** What the call screen is told of the phone's calls, before any of it is drawn. */
class CallLogicTest {
    @Test
    fun theRoomIsYouAndOnePersonForEachCallThatHasNotEnded() {
        val marcus = line(1, "Marcus Vance", Call.STATE_ACTIVE)
        assertEquals(listOf(Guest("Marcus Vance", 1), Guest("You")), roomOf(listOf(marcus)))
        // A second call while the first is held: both are there, in the order the calls began, and the held one is dimmed and says so.
        val two = roomOf(listOf(marcus.copy(state = Call.STATE_HOLDING), line(2, "Toni McNally", Call.STATE_ACTIVE)))
        assertEquals(listOf(Guest("Marcus Vance", 1, note = "on hold", dim = true), Guest("Toni McNally", 2), Guest("You")), two)
        // A call that has ended is not in the room, though the phone may still list it for a moment.
        assertEquals(listOf("Toni McNally", "You"), roomOf(listOf(marcus.copy(state = Call.STATE_DISCONNECTED), line(2, "Toni McNally", Call.STATE_ACTIVE))).map { it.name })
        // One that is ending still is, until it has.
        assertEquals(2, roomOf(listOf(marcus.copy(state = Call.STATE_DISCONNECTING))).size)
        // Still ringing out: their face may pulse. Once answered, it is still.
        assertTrue(roomOf(listOf(line(3, "Maya Chen", Call.STATE_DIALING))).first().ringing)
        assertTrue(roomOf(listOf(line(3, "Maya Chen", Call.STATE_CONNECTING))).first().ringing)
        assertFalse(roomOf(listOf(line(3, "Maya Chen", Call.STATE_ACTIVE))).first().ringing)
        // Muted, you are dimmed; nobody else is.
        assertEquals(listOf(false, true), roomOf(listOf(marcus), muted = true).map { it.dim })
        // You are always last, and alone when there is no call.
        assertEquals(listOf(Guest("You")), roomOf(emptyList()))
        // Nobody is ever marked as talking: nothing listens to a call to know.
        assertTrue(two.none { it.talking } && roomOf(listOf(marcus), muted = true).none { it.talking })
        // Two calls from people with the same name are still two people.
        assertEquals(3, roomOf(listOf(line(1, "Sam", Call.STATE_HOLDING), line(2, "Sam", Call.STATE_ACTIVE))).map { it.id }.toSet().size)
    }

    @Test
    fun theTitleIsOneNameInFullOrFirstNamesSideBySide() {
        assertEquals("Marcus Vance", callTitle(listOf("Marcus Vance")))
        assertEquals("Marcus and Toni", callTitle(listOf("Marcus Vance", "Toni McNally")))
        assertEquals("Marcus, Toni and Maya", callTitle(listOf("Marcus Vance", "Toni McNally", "Maya Chen")))
        // A number is never cut down to its first few figures.
        assertEquals("+61 412 555 019", callTitle(listOf("+61 412 555 019")))
        assertEquals("Marcus and +61 412 555 019", callTitle(listOf("Marcus Vance", "+61 412 555 019")))
        assertEquals("", callTitle(emptyList()))
    }

    @Test
    fun theReadingIsTheRunningTimeOnceAnswered() {
        assertEquals("04:32", callReading(Call.STATE_ACTIVE, NOW - 272_000, NOW))
        assertEquals("00:00", callReading(Call.STATE_ACTIVE, NOW + 5_000, NOW))
        assertEquals("61:01", callReading(Call.STATE_ACTIVE, NOW - 3_661_000, NOW))
        assertEquals("CALLING…", callReading(Call.STATE_DIALING, 0, NOW))
        assertEquals("CALLING…", callReading(Call.STATE_CONNECTING, 0, NOW))
        assertEquals("ON HOLD", callReading(Call.STATE_HOLDING, NOW - 60_000, NOW))
        assertEquals("ENDING…", callReading(Call.STATE_DISCONNECTING, NOW - 60_000, NOW))
        assertEquals("INCOMING CALL", callReading(Call.STATE_RINGING, 0, NOW))
    }

    @Test
    fun theTableSaysOnlyWhatIsKnown() {
        fun table(line: Line, label: String? = null, spoke: Long? = null) = callFields(line, label, spoke, NOW, sydney, Locale.ENGLISH).map { it.key to it.value }
        val marcus = Line(1, "Marcus Vance", "+61 412 555 019", Call.STATE_ACTIVE, dec(14, 22, 9))
        // A call with someone you know: their number, what the address book calls it, and when it was answered.
        assertEquals(listOf("number" to "+61 412 555 019", "line" to "Mobile", "started" to "22:09"), table(marcus, "Mobile"))
        assertEquals(listOf("number" to "+61 412 555 019", "started" to "22:09"), table(marcus))
        // On hold it began when it began.
        assertEquals("22:09", table(marcus.copy(state = Call.STATE_HOLDING)).last().second)
        // Still ringing out, it has not started.
        assertEquals(listOf("number" to "+61 412 555 019"), table(marcus.copy(state = Call.STATE_DIALING, connected = 0)))
        // A stranger: the title is already the number, so it is not said twice, and there may be nothing to say at all.
        val stranger = Line(2, "+61 400 000 003", "+61 400 000 003", Call.STATE_ACTIVE, dec(14, 22, 9))
        assertEquals(listOf("started" to "22:09"), table(stranger))
        assertTrue(table(stranger.copy(state = Call.STATE_DIALING, connected = 0)).isEmpty())
        assertTrue(table(Line(3, "Unknown", "", Call.STATE_RINGING)).isEmpty())
        // Ringing in: the number, and when you last spoke if the call log still says. The kind of line is in the card's header instead.
        val toni = Line(4, "Toni McNally", "+61 412 555 019", Call.STATE_RINGING)
        assertEquals(listOf("number" to "+61 412 555 019", "last spoke" to "21 days ago"), table(toni, "Mobile", dec(23, 18) - 30L * 86_400_000))
        assertEquals(listOf("number" to "+61 412 555 019", "last spoke" to "yesterday"), table(toni, spoke = dec(13, 9)))
        assertEquals(listOf("number" to "+61 412 555 019"), table(toni))
        // Once answered, when you last spoke is this call.
        assertEquals(listOf("number", "started"), table(toni.copy(state = Call.STATE_ACTIVE, connected = NOW), spoke = dec(13, 9)).map { it.first })
    }

    @Test
    fun youLastSpokeOnTheLastCallThatWasAnswered() {
        val log = listOf(
            RecentCall("+61412555019", "Toni McNally", CallKind.Missed, dec(14, 9), 0),
            RecentCall("0412 555 019", "Toni McNally", CallKind.Outgoing, dec(13, 12), 0),          // rang out: not speaking
            RecentCall("+61 400 000 002", "Dad", CallKind.Incoming, dec(12, 20), 300),
            RecentCall("0412 555 019", "Toni McNally", CallKind.Incoming, dec(10, 18), 320),
            RecentCall("+61412555019", "Toni McNally", CallKind.Outgoing, dec(2, 8), 45),
        )
        // However the number was written down that day.
        assertEquals(dec(10, 18), lastSpoke(log, "+61 412 555 019"))
        assertEquals(dec(12, 20), lastSpoke(log, "0400000002"))
        assertNull(lastSpoke(log, "+61 499 999 999"))
        assertNull("a hidden number is nobody", lastSpoke(log, ""))
        assertNull(lastSpoke(emptyList(), "+61 412 555 019"))
    }

    @Test
    fun aTextInsteadNeedsANumberAndNoOtherCall() {
        val toni = line(1, "Toni McNally", Call.STATE_RINGING)
        assertTrue(canTextInstead(listOf(toni), toni))
        // A hidden number is nobody to write to.
        val hidden = toni.copy(number = "")
        assertFalse(canTextInstead(listOf(hidden), hidden))
        // Already on a call, or holding one: leaving for Messages would put its keys out of reach.
        val waiting = line(2, "Maya Chen", Call.STATE_RINGING)
        assertFalse(canTextInstead(listOf(line(1, "Marcus Vance", Call.STATE_ACTIVE), waiting), waiting))
        assertFalse(canTextInstead(listOf(line(1, "Marcus Vance", Call.STATE_HOLDING), waiting), waiting))
        // A call that has ended is not in the way.
        assertTrue(canTextInstead(listOf(line(1, "Marcus Vance", Call.STATE_DISCONNECTED), waiting), waiting))
    }

    @Test
    fun aRingAroundACallerGoesOutAndFades() {
        // It starts a little small and unseen, is at its brightest a quarter of the way, and is gone as it reaches full size.
        assertEquals(.9f to 0f, ringPulse(0f))
        assertEquals(.9f, ringPulse(.25f).second, .001f)
        assertEquals(1.08f, ringPulse(1f).first, .001f)
        assertEquals(0f, ringPulse(1f).second, .001f)
        // It only ever grows, and after the quarter only ever fades.
        val steps = (0..100).map { ringPulse(it / 100f) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b.first >= a.first })
        assertTrue(steps.drop(25).zipWithNext().all { (a, b) -> b.second <= a.second })
        assertTrue(steps.all { it.second in 0f..(.9f) })
    }
}

/** The call screen and the incoming call, shown without a call behind them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class CallTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val status = Status("22:14", "Monday, December 14", "5G", "84%")
    private val did = mutableListOf<String>()
    private val known = listOf(Field("number", "+61 412 555 019"), Field("line", "Mobile"), Field("started", "22:09"))

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")
    /** The clock held, and moved on a frame at a time as a phone's is, each frame finished before the next. */
    private fun frames(count: Int) = repeat(count) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
    private fun count(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** How much of the screen as it is drawn now is red: inside [box], and anywhere else. */
    private fun red(box: Rect): Pair<Int, Int> {
        val view = compose.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(picture)) }
        val pixels = IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }
        var inside = 0
        var outside = 0
        pixels.forEachIndexed { i, colour ->
            val r = colour shr 16 and 255
            // Red, bright or dim: much more red in it than green or blue.
            if (r > 48 && r > (colour shr 8 and 255) * 2 && r > (colour and 255) * 2) {
                if (box.contains(Offset((i % picture.width).toFloat(), (i / picture.width).toFloat()))) inside++ else outside++
            }
        }
        return inside to outside
    }

    private fun call(
        name: String = "Marcus Vance", timer: String = "04:32", people: List<Guest> = listOf(Guest("Marcus Vance"), Guest("You")),
        fields: List<Field> = known, muted: Boolean = false, speaker: Boolean = false, held: Boolean = false, ended: Boolean = false,
    ) = compose.setContent {
        GoTheme {
            CallScreen(
                name, timer, incoming = false, ended = ended, status = status, people = people, fields = fields, muted = muted, speaker = speaker, held = held,
                onHold = { did += "hold" }, onAddCall = { did += "add" }, onAnswer = { did += "answer" }, onDecline = { did += "decline" }, onText = { did += "text" },
                onEnd = { did += "end" }, onMute = { did += "mute" }, onSpeaker = { did += "speaker" }, onKeypad = { did += "keypad" },
            )
        }
    }

    private fun incoming(locked: Boolean = false, canText: Boolean = true, name: String = "Toni McNally") = compose.setContent {
        GoTheme {
            CallScreen(
                name, "INCOMING CALL", incoming = true, ended = false, status = status, line = "Mobile", locked = locked,
                fields = listOf(Field("number", "+61 412 555 019"), Field("last spoke", "21 days ago")),
                onAnswer = { did += "answer" }, onDecline = { did += "decline" }, onText = if (canText) ({ did += "text" }) else null, onEnd = { did += "end" },
            )
        }
    }

    @Test
    fun everyKeyCallsItsFunction() {
        call()
        // The card: what it is and for how long, who, and what is known.
        listOf("CALL", "04:32", "Marcus Vance", "NUMBER", "+61 412 555 019", "LINE", "MOBILE", "STARTED", "22:09").forEach { compose.onNodeWithText(it).assertExists() }
        // The room: them and you.
        compose.onNodeWithContentDescription("Marcus Vance").assertExists()
        compose.onNodeWithContentDescription("You").assertExists()
        // By the thumb, a key for everything the call can do, each big enough to press, and one way to end it.
        listOf("mute" to "MUTE", "keypad" to "KEYPAD", "speaker" to "SPEAKER", "add" to "ADD", "hold" to "HOLD").forEach { (key, label) ->
            compose.onNodeWithTag("key-$key").assertHeightIsAtLeast(44.dp).assertTextEquals(label).performClick()
        }
        compose.onNodeWithTag("end-call").assertHeightIsAtLeast(44.dp).assertTextEquals("END CALL").performClick()
        assertEquals(listOf("mute", "keypad", "speaker", "add", "hold", "end"), did)
        // A call you are on is not one to answer, decline or text.
        listOf("answer", "decline", "text-instead").forEach { assertEquals(it, 0, count(it)) }
        val keys = compose.onNodeWithTag("key-mute").fetchSemanticsNode().boundsInRoot
        val end = compose.onNodeWithTag("end-call").fetchSemanticsNode().boundsInRoot
        assertTrue("the keys sit just above END CALL, at the bottom of the screen", keys.bottom < end.top && end.bottom > 915 * 3 - 30 * 3)
    }

    /** Red means waiting, or END CALL. On a call that is one thing; on an incoming one it is the light behind the caller and nothing else. */
    @Test
    fun endCallIsTheOneRedThing() {
        call(muted = true, speaker = true, held = true)
        val (onEndCall, elsewhere) = red(bounds("end-call"))
        assertTrue("END CALL is red: $onEndCall", onEndCall > 100_000)
        assertEquals("nothing else on the call screen is", 0, elsewhere)
    }

    @Test
    fun onAnIncomingCallOnlyTheLightBehindTheCallerIsRed() {
        incoming()
        val (behindTheCaller, elsewhere) = red(bounds("ringing"))
        assertTrue("the light is on: $behindTheCaller", behindTheCaller > 10_000)
        assertEquals(0, elsewhere)
        // It sits round the middle of the rings, well inside them.
        val rings = bounds("ringing")
        val (atTheHeart, _) = red(Rect(rings.center, 80f * 3))
        assertEquals(behindTheCaller, atTheHeart)
    }

    @Test
    fun aKeyThatIsOnSaysSo() {
        call(muted = true, speaker = true, held = true, timer = "ON HOLD", people = listOf(Guest("Marcus Vance", note = "on hold", dim = true), Guest("You", dim = true)))
        compose.onNodeWithTag("key-mute").assertIsOn().assertTextEquals("MUTED")
        compose.onNodeWithTag("key-speaker").assertIsOn()
        compose.onNodeWithTag("key-hold").assertIsOn().assertTextEquals("RESUME")
        compose.onNodeWithTag("key-keypad").assertIsOff()
        compose.onNodeWithText("ON HOLD").assertExists()
        compose.onNodeWithContentDescription("Marcus Vance, on hold").assertExists()
        // Pressing one that is on is how it is turned off: the same function is called.
        compose.onNodeWithTag("key-mute").performClick()
        compose.onNodeWithTag("key-hold").performClick()
        assertEquals(listOf("mute", "hold"), did)
    }

    @Test
    fun theKeypadPlaysEachKeyAndShowsWhatYouTyped() {
        var keypad by mutableStateOf(false)
        var digits by mutableStateOf("")
        val tones = mutableListOf<Char>()
        compose.setContent {
            GoTheme {
                CallScreen("Marcus Vance", "04:32", incoming = false, ended = false, status = status, fields = known, keypad = keypad, digits = digits,
                    onKeypad = { keypad = !keypad }, onDigit = { digits += it; tones += it }, onEnd = { did += "end" })
            }
        }
        assertEquals(0, count("dtmf-1"))
        compose.onNodeWithTag("key-keypad").assertIsOff().performClick()
        compose.onNodeWithTag("key-keypad").assertIsOn()
        // The pad takes the room's place; until something is typed the card still says who.
        compose.onNodeWithTag("call-title").assertTextEquals("Marcus Vance")
        compose.onAllNodes(hasContentDescription("You")).assertCountEquals(0)
        "123456789*0#".forEach { compose.onNodeWithTag("dtmf-$it").assertHeightIsAtLeast(44.dp).performClick() }
        assertEquals("123456789*0#".toList(), tones)
        compose.onNodeWithTag("call-title").assertTextEquals("123456789*0#")
        shot("32c-call-keypad")
        // Every other key is still there with the pad open, and so is the way out.
        compose.onNodeWithTag("end-call").performClick()
        assertEquals(listOf("end"), did)
        // Closing it brings the room back.
        compose.onNodeWithTag("key-keypad").performClick()
        compose.onNodeWithTag("call-title").assertTextEquals("Marcus Vance")
        compose.onNodeWithContentDescription("You").assertExists()
        assertEquals(0, count("dtmf-1"))
    }

    @Test
    fun aCallWithTwoPeopleShowsWhoIsOnHold() {
        call(name = "Marcus and Toni", timer = "00:41", people = listOf(Guest("Marcus Vance", note = "on hold", dim = true), Guest("Toni McNally"), Guest("You")),
            fields = listOf(Field("number", "+61 400 000 007"), Field("started", "22:13")))
        compose.onNodeWithText("Marcus and Toni").assertExists()
        compose.onNodeWithContentDescription("Marcus Vance, on hold").assertExists()
        compose.onNodeWithContentDescription("Toni McNally").assertExists()
        fun left(who: String) = compose.onNodeWithContentDescription(who).fetchSemanticsNode().boundsInRoot.left
        assertTrue(left("Marcus Vance, on hold") < left("Toni McNally") && left("Toni McNally") < left("You"))
        shot("32b-call-two-people")
    }

    @Test
    fun mutedYouAreDimmedAndTheKeyIsLit() {
        call(muted = true, people = listOf(Guest("Marcus Vance"), Guest("You", dim = true)))
        compose.onNodeWithTag("key-mute").assertIsOn()
        shot("32d-call-muted")
    }

    @Test
    fun ringingOutTheirFacePulsesUntilTheyAnswer() {
        compose.mainClock.autoAdvance = false
        call(timer = "CALLING…", people = listOf(Guest("Marcus Vance", ringing = true), Guest("You")), fields = listOf(Field("number", "+61 412 555 019")))
        frames(40)
        compose.onNodeWithText("CALLING…").assertExists()
        // It has not started, so the card does not say when.
        compose.onAllNodes(hasText("STARTED")).assertCountEquals(0)
        shot("32e-call-ringing-out")
    }

    @Test
    fun aCallThatHasEndedSaysSoAndOffersNothing() {
        compose.setContent { GoTheme { CallScreen("Call ended", "", incoming = false, ended = true, status = status, fields = listOf(Field("with", "Marcus Vance"))) } }
        compose.onNodeWithText("Call ended").assertExists()
        compose.onNodeWithText("MARCUS VANCE").assertExists()
        listOf("key-mute", "key-keypad", "key-speaker", "key-add", "key-hold", "end-call", "answer", "decline", "text-instead").forEach { assertEquals(it, 0, count(it)) }
        compose.onAllNodes(hasContentDescription("You")).assertCountEquals(0)
        shot("32f-call-ended")
    }

    @Test
    fun anIncomingCallSaysWhoAndWhatIsKnown() {
        incoming()
        listOf("INCOMING", "MOBILE", "Toni McNally", "is calling you", "NUMBER", "+61 412 555 019", "LAST SPOKE", "21 DAYS AGO").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithTag("decline").assertHeightIsAtLeast(44.dp)
        compose.onNodeWithTag("text-instead").assertHeightIsAtLeast(44.dp)
        compose.onNodeWithTag("answer").assertHeightIsAtLeast(44.dp)
        // A call you have not answered has none of a live call's keys, and nothing to end.
        listOf("key-mute", "key-keypad", "key-speaker", "key-add", "key-hold", "end-call").forEach { assertEquals(it, 0, count(it)) }
        compose.onNodeWithTag("decline").performClick()
        compose.onNodeWithTag("text-instead").performClick()
        assertEquals(listOf("decline", "text"), did)
    }

    @Test
    fun textInsteadIsNotOfferedOnALockedPhone() {
        incoming(locked = true)
        assertEquals(0, count("text-instead"))
        compose.onAllNodes(hasText("TEXT INSTEAD")).assertCountEquals(0)
        // Everything else about the call is as it is unlocked: it can be answered or declined.
        compose.onNodeWithTag("answer").assertExists()
        compose.onNodeWithTag("decline").performClick()
        assertEquals(listOf("decline"), did)
        shot("33b-call-incoming-locked")
    }

    @Test
    fun textInsteadIsNotOfferedToACallerWithNoNumber() {
        incoming(canText = false, name = "Unknown")
        assertEquals(0, count("text-instead"))
        compose.onNodeWithTag("decline").assertExists()
    }

    /** The answer control is 380dp wide here, so its capsule has 316 to go. A point [dp] along it, at its middle height. */
    private fun along(dp: Float) = Offset(dp * 3, 32f * 3)

    @Test
    fun slidingToTheVeryEndAnswersAtThatMoment() {
        compose.mainClock.autoAdvance = false
        incoming()
        frames(40)
        // The rings are going out from the caller and the face is rippling.
        shot("33a-call-incoming-ringing")
        compose.onNodeWithTag("answer").performTouchInput { down(along(32f)); moveTo(along(120f)); moveTo(along(210f)) }
        frames(2)
        shot("33c-call-slide-part-way")
        // Let go there and nothing is answered.
        compose.onNodeWithTag("answer").performTouchInput { up() }
        frames(60)
        assertTrue(did.isEmpty())
        // All the way, and let go: answered, there and then, before anything has settled.
        compose.onNodeWithTag("answer").performTouchInput { down(along(32f)); moveTo(along(200f)); moveTo(along(360f)) }
        frames(1)
        assertTrue("not while it is still held", did.isEmpty())
        compose.onNodeWithTag("answer").performTouchInput { up() }
        assertEquals(listOf("answer"), did)
        frames(44)
        shot("33d-call-slide-answered")
        // It cannot be answered twice.
        compose.onNodeWithTag("answer").performTouchInput { down(along(32f)); moveTo(along(360f)); up() }
        frames(4)
        assertEquals(listOf("answer"), did)
    }

    @Test
    fun aTapOnTheSlideAnswersNothing() {
        incoming()
        compose.onNodeWithTag("answer").performClick()
        compose.onNodeWithTag("answer").performTouchInput { down(along(350f)); up() }
        compose.onNodeWithTag("answer").performTouchInput { down(along(32f)); moveTo(along(300f)); up() }
        compose.waitForIdle()
        assertTrue(did.isEmpty())
    }

    @Test
    fun aScreenReaderAnswersWithoutSliding() {
        compose.mainClock.autoAdvance = false
        incoming(locked = true)
        frames(4)
        compose.onNodeWithContentDescription("Slide to answer").assertExists()
        assertEquals("Answer", compose.onNodeWithTag("answer").fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        compose.onNodeWithTag("answer").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("answer"), did)
        frames(30)
        compose.onNodeWithContentDescription("Answered").assertExists()
    }
}

/** What the call screen may open, and what it may never do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallGuardsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val app get() = shadowOf(context as android.app.Application)

    @After fun nothingPending() { Router.pending = null }

    /** TEXT INSTEAD: a new message to the caller, opened for you to write. Nothing is written or sent for you. */
    @Test
    fun textInsteadOpensAnEmptyMessageAndSendsNothing() {
        val draft = draftIntent(context, "+61412555019")
        // GoStupid has its own Messages: it opens there, the way a message's notification does.
        assertEquals(MainActivity::class.java.name, draft.component?.className)
        assertEquals("+61412555019", draft.getStringExtra(EXTRA_ADDRESS))
        assertTrue(draft.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        Robolectric.buildActivity(MainActivity::class.java, draft).create()
        assertEquals(Route.Conversation("+61412555019", draft = ""), Router.pending)
        // Where texts are the phone's own app's, the number is handed to it with nothing written.
        val handed = draftIntent(context, "+61412555019", own = false)
        assertEquals(Intent.ACTION_SENDTO, handed.action)
        assertEquals("smsto", handed.data?.scheme)
        assertEquals("+61412555019", handed.data?.schemeSpecificPart)
        assertEquals("", handed.getStringExtra("sms_body"))
        assertNull(handed.component)
        // Either way, no text has gone anywhere.
        assertNull(shadowOf(SmsManager.getDefault()).lastSentTextMessageParams)
    }

    /** With no call there is nothing to show: the screen says the call has ended and closes itself. */
    @Test
    fun withNoCallTheScreenClosesItself() {
        val screen = Robolectric.buildActivity(InCallActivity::class.java).setup().get()
        assertFalse(screen.isFinishing)
        // It may show over the lock and beside the camera hole, as it must for a call that comes while the phone is locked.
        assertEquals(android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, screen.window.attributes.layoutInDisplayCutoutMode)
        // "Call ended" stands for a little over half a second, by the real clock and not the test's.
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(screen.isFinishing)
        var waited = 0
        while (!screen.isFinishing && waited++ < 50) { Thread.sleep(100); shadowOf(Looper.getMainLooper()).idle() }
        assertTrue(screen.isFinishing)
        assertTrue("not before its moment was up", waited >= 5)
    }

    /** ADD opens GoStupid's keypad, which must never be put over a locked phone: Android is asked to unlock first. */
    @Test
    fun addingACallWaitsForThePhoneToBeUnlocked() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val keyguard = shadowOf(activity.getSystemService(KeyguardManager::class.java))
        var opened = 0
        // Unlocked: at once.
        whenUnlocked(activity) { opened++ }
        assertEquals(1, opened)
        // Locked: nothing opens. Android has been asked for the PIN or fingerprint.
        keyguard.setKeyguardLocked(true)
        whenUnlocked(activity) { opened++ }
        assertEquals(1, opened)
        assertNull("nothing was started over the lock", app.nextStartedActivity)
        // Given: it opens, once.
        keyguard.setKeyguardLocked(false)
        assertEquals(2, opened)
        // Asked again and refused: nothing opens, then or later.
        keyguard.setKeyguardLocked(true)
        whenUnlocked(activity) { opened++ }
        keyguard.setKeyguardLocked(true)
        assertEquals(2, opened)
    }

    /**
     * Rule 6: nothing listens to call audio. Who is "talking" in the room could only be known by hearing
     * the call, and the user has not said yes to that. Today none of the three manifests holds
     * RECORD_AUDIO or MODIFY_AUDIO_SETTINGS; this fails the day one of them does.
     */
    @Test
    fun nothingListensToACall() {
        val hearing = listOf("RECORD_AUDIO", "MODIFY_AUDIO_SETTINGS", "CAPTURE_AUDIO_OUTPUT")
        listOf("src/main/AndroidManifest.xml", "src/os/AndroidManifest.xml", "src/launcher/AndroidManifest.xml").forEach { path ->
            val manifest = File(path).readText()
            assertTrue("$path is a manifest", manifest.contains("<manifest"))
            hearing.forEach { assertEquals("$it in $path", 0, Regex(it).findAll(manifest).count()) }
        }
        // Nor does the app as it is built ask for them, whatever a library might have brought along.
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        assertTrue("the built app's permissions can be read", asked.contains("android.permission.CALL_PHONE"))
        hearing.forEach { name -> assertTrue("the built app asks for $name", asked.none { it.endsWith(name) }) }
        // And nothing in the code opens the microphone or taps what the phone is playing.
        val listeners = listOf("AudioRecord", "MediaRecorder", "Visualizer", "AudioPlaybackCapture", "MediaProjection")
        val sources = listOf("src/main/java", "src/os/java", "src/launcher/java").flatMap { File(it).walkTopDown().filter { f -> f.extension == "kt" || f.extension == "java" }.toList() }
        assertTrue("the code was found", sources.size > 50)
        sources.forEach { file -> listeners.forEach { assertFalse("${file.path} uses $it", file.readText().contains(it)) } }
        // The room can ripple a face that is told it is talking. Nothing in the app tells one so.
        sources.filter { it.name != "Room.kt" }.forEach { assertFalse("${it.path} tells a face it is talking", Regex("talking\\s*=").containsMatchIn(it.readText())) }
    }
}
