package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class SlideModelTest {
    // The board's track: 358 wide, so the capsule's leading end has 294 to go.
    private fun slide() = SlideModel(travel = 294f)
    /** A finger lands at [from] and moves to each of [to] in turn, in dp along the track. */
    private fun SlideModel.push(from: Float, vararg to: Float) { press(from); to.forEach { drag(it) } }
    private fun SlideModel.settle(): Int { var frames = 0; while (tick(.016f)) frames++; return frames }

    @Test
    fun itFollowsTheFingerFromWhereverTheFingerLands() {
        val m = slide()
        // Landing in the middle of the track does not throw the capsule there: only what the finger does next counts.
        m.push(200f)
        assertEquals(0f, m.x)
        m.drag(260f)
        assertEquals(60f, m.x)
        m.drag(230f)
        assertEquals(30f, m.x)
        // It stops at both ends, and stays with a finger that has gone past and comes back.
        m.drag(900f)
        assertEquals(294f, m.x)
        m.drag(520f)
        assertEquals(294f, m.x)
        m.drag(-50f)
        assertEquals(0f, m.x)
        assertTrue(m.held)
    }

    @Test
    fun aShortReleaseSpringsBack() {
        val m = slide()
        m.push(20f, 150f, 250f)
        assertEquals(230f, m.x)
        assertFalse("most of the way is not the way", m.release())
        assertFalse(m.done)
        // It comes home on a spring that has something left over when it gets there...
        var lowest = 0f
        var thinnest = 1f
        var frames = 0
        while (m.tick(.016f)) { frames++; lowest = minOf(lowest, m.x); thinnest = minOf(thinnest, m.squash); assertTrue("never drawn past the wall", m.seen >= 0f) }
        assertTrue("past home: $lowest", lowest < -5f)
        // ...which is spent as a squash against the end of the track, never as movement: 8 parts in a hundred at most.
        assertEquals(.92f, thinnest, .001f)
        assertTrue("home in under a second: $frames frames", frames in 15..60)
        assertEquals(0f, m.x)
        assertEquals(1f, m.squash)
        assertFalse(m.tick(.016f))
    }

    @Test
    fun itCommitsOnlyAtTheVeryEnd() {
        // A dp short of the end is the end; two are not.
        listOf(0f to false, 147f to false, 280f to false, 292f to false, 293f to true, 294f to true, 400f to true).forEach { (to, commits) ->
            val m = slide()
            m.push(0f, to)
            assertEquals("let go at $to", commits, m.release())
            assertEquals(commits, m.done)
        }
        // A tap does nothing, and nor does holding it at the end without letting go.
        val tap = slide().apply { press(30f) }
        assertFalse(tap.release())
        val holding = slide().apply { push(0f, 294f) }
        assertFalse(holding.done)
        assertTrue(holding.held)
        // A touch that is taken away at the end, not lifted, does not count either.
        holding.cancel()
        assertFalse(holding.release())
        assertFalse(holding.done)
    }

    @Test
    fun itCannotCommitTwice() {
        val m = slide()
        m.push(0f, 294f)
        assertTrue(m.release())
        assertFalse(m.release())
        assertFalse(m.confirm())
        // While it stands done, a finger does nothing to it.
        m.push(10f, 100f, 294f)
        assertFalse(m.held)
        assertEquals(294f, m.x)
        assertFalse(m.release())
        assertTrue(m.done)
        // A track that has not been measured yet never commits at all.
        val unmeasured = SlideModel().apply { press(0f); drag(10f) }
        assertFalse(unmeasured.release())
    }

    @Test
    fun onCommitItFillsTheTrackSaysSoAndGivesALittle() {
        val m = slide()
        m.push(0f, 294f)
        m.release()
        // Done is at once. What follows only reports it.
        assertTrue(m.done)
        assertEquals(294f, m.seen)
        assertEquals(0f, m.arrow)
        assertEquals(0f, m.said)
        m.tick(.05f); m.tick(.03f)
        assertEquals(.5f, m.said, .001f)
        repeat(2) { m.tick(.05f) }
        assertEquals(1f, m.said)
        // The track dips a beat behind the landing: nothing for a tenth of a second, deepest 0.26 seconds after that.
        val fresh = slide().apply { push(0f, 294f); release() }
        fresh.tick(.05f); fresh.tick(.04f)
        assertEquals(1f, fresh.pulse)
        repeat(5) { fresh.tick(.05f) }; fresh.tick(.02f)
        assertEquals(.974f, fresh.pulse, .001f)
        repeat(4) { fresh.tick(.05f) }
        assertEquals(1f, fresh.pulse)
        assertEquals(294f, fresh.x)
    }

    @Test
    fun aScreenReaderOrAKeyCommitsWithoutTheDrag() {
        val m = slide()
        assertTrue(m.confirm())
        assertTrue(m.done)
        // The capsule then runs to the end by itself, and never past it: that end is a wall.
        var furthest = 0f
        repeat(40) { assertTrue(m.tick(.016f)); furthest = maxOf(furthest, m.x) }
        assertEquals(294f, m.x)
        assertTrue(furthest <= 294f)
    }

    @Test
    fun theWordsGiveWayToTheCapsuleAndThenTheArrowGoes() {
        val m = slide()
        assertEquals(1f, m.say)
        assertEquals(1f, m.arrow)
        // The words are gone by 55 parts in a hundred of the way; the arrow fades over the next 40.
        m.push(0f, 294f * .275f)
        assertEquals(.5f, m.say, .001f)
        assertEquals(1f, m.arrow)
        m.drag(294f * .55f)
        assertEquals(0f, m.say, .001f)
        assertEquals(1f, m.arrow, .001f)
        m.drag(294f * .75f)
        assertEquals(.5f, m.arrow, .001f)
        m.drag(294f * .95f)
        assertEquals(0f, m.arrow, .001f)
    }

    @Test
    fun doneItStandsAMomentAndThenPutsItselfBack() {
        val m = slide()
        m.push(0f, 294f)
        m.release()
        var seconds = 0f
        while (m.done) { assertTrue(m.tick(.05f)); seconds += .05f }
        assertEquals(1.9f, seconds, .051f)
        m.settle()
        assertEquals(0f, m.x)
        assertEquals(0f, m.said)
        // And then it can be slid again.
        m.push(0f, 294f)
        assertTrue(m.release())
    }

    @Test
    fun withNoAnimationsItIsSimplyWhereItBelongs() {
        val back = slide().apply { push(0f, 200f); release(); rest() }
        assertEquals(0f, back.x)
        val done = slide().apply { confirm(); rest() }
        assertEquals(294f, done.x)
        assertEquals(1f, done.said)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SlideToConfirmTest {
    @get:Rule
    val compose = createComposeRule()

    private var confirmed = 0

    private fun show() = compose.setContent {
        GoTheme {
            Column(Modifier.background(Paper.Ground).padding(16.dp)) {
                Box(Modifier.width(358.dp)) { SlideToConfirm("Slide to answer", "Answered", "Answer", { confirmed++ }, Modifier.testTag("slide")) }
            }
        }
    }

    private val slide get() = compose.onNodeWithTag("slide")
    /** A point [dp] along the track, at its middle height. The capsule's own middle is 32 along at rest. */
    private fun along(dp: Float) = Offset(dp * 3, 32f * 3)

    @Test
    fun lettingGoPartOfTheWaySpringsBack() {
        compose.mainClock.autoAdvance = false
        show()
        compose.mainClock.advanceTimeBy(64)
        slide.performTouchInput { down(along(32f)); moveTo(along(100f)); moveTo(along(190f)) }
        compose.mainClock.advanceTimeBy(32)
        // Held part of the way: the capsule has grown with the finger and taken the words.
        compose.onRoot().captureRoboImage("screenshots/paper/05-slide-part-way.png")
        slide.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(0, confirmed)
        slide.assertContentDescriptionEquals("Slide to answer")
        compose.onRoot().captureRoboImage("screenshots/paper/05a-slide-at-rest.png")
    }

    @Test
    fun lettingGoAtTheVeryEndConfirmsAtThatMoment() {
        compose.mainClock.autoAdvance = false
        show()
        compose.mainClock.advanceTimeBy(64)
        slide.performTouchInput { down(along(32f)); moveTo(along(150f)); moveTo(along(250f)); moveTo(along(340f)) }
        compose.mainClock.advanceTimeBy(32)
        assertEquals("not while it is still held", 0, confirmed)
        slide.performTouchInput { up() }
        // No frame has passed since the finger lifted: the outcome does not wait for the settling.
        assertEquals(1, confirmed)
        compose.mainClock.advanceTimeBy(700)
        slide.assertContentDescriptionEquals("Answered")
        compose.onRoot().captureRoboImage("screenshots/paper/06-slide-done.png")
        // Done, it is not a thing to slide or press again.
        slide.performTouchInput { down(along(32f)); moveTo(along(340f)); up() }
        compose.mainClock.advanceTimeBy(200)
        assertEquals(1, confirmed)
        assertNull(slide.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
    }

    @Test
    fun aTapOrAShortPushConfirmsNothing() {
        show()
        slide.performTouchInput { down(along(32f)); up() }
        slide.performTouchInput { down(along(300f)); up() }
        slide.performTouchInput { down(along(32f)); moveTo(along(320f)); up() }
        compose.waitForIdle()
        assertEquals(0, confirmed)
    }

    @Test
    fun aScreenReaderConfirmsWithoutTheDrag() {
        compose.mainClock.autoAdvance = false
        show()
        compose.mainClock.advanceTimeBy(64)
        // It is offered as a button that says what it is and what pressing it does.
        val node = slide.fetchSemanticsNode().config
        assertEquals("Answer", node.getOrNull(SemanticsActions.OnClick)?.label)
        assertEquals(androidx.compose.ui.semantics.Role.Button, node.getOrNull(SemanticsProperties.Role))
        slide.assertContentDescriptionEquals("Slide to answer")
        slide.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, confirmed)
        compose.mainClock.advanceTimeBy(600)
        slide.assertContentDescriptionEquals("Answered")
        // Left standing with nothing having come of it, it puts itself back to be tried again.
        compose.mainClock.advanceTimeBy(3_000)
        slide.assertContentDescriptionEquals("Slide to answer")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun enterOnAKeyboardConfirmsToo() {
        compose.mainClock.autoAdvance = false
        show()
        compose.mainClock.advanceTimeBy(64)
        slide.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.mainClock.advanceTimeBy(64)
        slide.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, confirmed)
        slide.performKeyInput { pressKey(Key.Enter); pressKey(Key.Spacebar) }
        assertEquals("once is once", 1, confirmed)
    }
}
