package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.GoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class PullModelTest {
    private fun PullModel.run(seconds: Float) { var t = 0f; while (t < seconds + .005f) { tick(.01f); spin(.01f); t += .01f } }

    /** How far the finger must go for the card to be drawn [card] down. */
    private fun PullModel.finger(card: Float) = card * give / (give - card)

    @Test
    fun theCardFollowsTheFingerWithResistance() {
        val m = PullModel()
        // Rubber, not a rail: near the start it follows the finger nearly one for one, and every step costs more than the last.
        assertEquals(37.09f, m.drawn(40f), .01f)
        var last = 0f
        var step = Float.MAX_VALUE
        for (x in 10..600 step 10) {
            val d = m.drawn(x.toFloat())
            assertTrue(d > last && d - last < step)
            step = d - last
            last = d
        }
        assertTrue("never past where the rubber gives up", m.drawn(1e6f) < 510f)
        m.press()
        m.drag(40f)
        assertEquals(m.drawn(40f), m.at)
    }

    @Test
    fun itCommitsAtTheDistanceWithTheFingerStillDown() {
        val m = PullModel()
        assertTrue(m.press())
        // The board's 58 of card wants about 65 of finger.
        assertEquals(65.4f, m.finger(58f), .1f)
        assertFalse(m.drag(60f))
        assertFalse(m.working)
        assertTrue("committed on the way, not on the lift", m.drag(66f))
        assertTrue(m.working && m.held)
        m.release()
        assertTrue(m.working)
    }

    @Test
    fun aShortPullLetGoDecidesNothing() {
        val m = PullModel()
        m.press()
        assertFalse(m.drag(64f))
        m.release()
        assertFalse(m.working)
        m.run(.5f)
        assertEquals(0f, m.at, .001f)
        assertTrue(m.resting)
        assertFalse(m.settling)
    }

    @Test
    fun onePullCommitsOnceAndAPullWhileWorkingIsNotTaken() {
        val m = PullModel()
        m.press()
        assertTrue(m.drag(70f))
        // Back above the line and down past it again, still the same pull: nothing more.
        assertFalse(m.drag(30f))
        assertFalse(m.drag(120f))
        m.release()
        assertFalse(m.press())
        assertFalse(m.drag(200f))
        m.done()
        m.run(.5f)
        assertTrue(m.press())
        assertTrue("once it is over, the next pull can", m.drag(70f))
    }

    @Test
    fun letGoAfterTheCommitItHoldsAtTheRingThenGoesHomeALittlePast() {
        val m = PullModel()
        m.press()
        m.drag(150f)
        m.release()
        m.run(.5f)
        assertEquals(58f, m.at, .01f)
        assertFalse("held at the ring, nothing settles", m.tick(1 / 60f))
        assertTrue("but the ring turns while it works", m.working && !m.resting)
        m.done()
        var lowest = m.at
        var t = 0f
        while (t < .5f) { m.tick(.01f); t += .01f; lowest = minOf(lowest, m.at) }
        assertTrue("it lands a little past home and comes back: $lowest", lowest < 0f && lowest > -8f)
        assertEquals(0f, m.at, .01f)
        assertTrue(m.resting)
    }

    @Test
    fun theRingWindsWithThePullAndTurnsWhileItWorks() {
        val m = PullModel()
        m.press()
        m.drag(m.finger(29f))
        assertEquals(.5f, m.ring, .001f)
        assertEquals("wound halfway of 220 degrees", 110f, m.wind, .1f)
        assertEquals("drawn in from 15 to 12", 13.5f, m.spread, .01f)
        m.drag(m.finger(58f) + 1f)
        assertEquals(listOf(1f, 0f, 12f), listOf(m.ring, m.wind, m.spread))
        repeat(120) { m.spin(.01f) }
        assertEquals("a turn in 2.4 seconds", 180f, m.turn, .5f)
    }

    @Test
    fun withNoAnimationsItIsWhereItBelongsAndTheRingHoldsStill() {
        val m = PullModel()
        m.press()
        m.drag(150f)
        m.release()
        m.tick(.1f)
        m.rest()
        assertEquals(58f, m.at, .001f)
        assertEquals(0f, m.turn)
        m.done()
        m.rest()
        assertEquals(0f, m.at, .001f)
    }

    @Test
    fun aScreenReaderRefreshesWithoutAPull() {
        val m = PullModel()
        assertTrue(m.start())
        assertTrue(m.working)
        assertFalse("not twice", m.start())
        m.run(.5f)
        assertEquals(58f, m.at, .01f)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class PullTest {
    @get:Rule
    val compose = createComposeRule()

    private var refreshes = 0
    private var refreshing by mutableStateOf(false)

    private fun show() = compose.setContent {
        GoTheme {
            Column(Modifier.fillMaxSize().background(Paper.Ground).padding(top = 40.dp)) {
                Pull(refreshing, { refreshes++; refreshing = true }, Modifier.padding(horizontal = 16.dp).testTag("pull")) {
                    PaperCard(Modifier.height(240.dp)) { CardHeader("markets", "portfolio") }
                }
                Box(Modifier.fillMaxWidth().height(300.dp))
            }
        }
    }

    private fun pull(vararg moves: Float) = compose.onNodeWithTag("pull").performTouchInput {
        down(Offset(width / 2f, 60f))
        moves.forEach { moveBy(Offset(0f, it.dp.toPx()), delayMillis = 16) }
        up()
    }

    @Test
    fun aPullPastTheLineRefreshesOnceHoweverItGoesAfter() {
        show()
        // Down past the line, back up over it, down again: one refresh.
        pull(20f, 20f, 20f, 20f, 20f, -60f, 60f, 40f)
        assertEquals(1, refreshes)
        // While it works, another pull is not taken.
        pull(30f, 30f, 30f, 30f)
        assertEquals(1, refreshes)
        compose.runOnIdle { refreshing = false }
        compose.waitForIdle()
        pull(30f, 30f, 30f, 30f)
        assertEquals(2, refreshes)
    }

    @Test
    fun aShortPullDoesNotRefresh() {
        show()
        pull(20f, 20f, 15f)
        assertEquals(0, refreshes)
    }

    @Test
    fun aDragUpOrSidewaysIsNotAPull() {
        show()
        pull(-30f, 60f, 60f)
        compose.onNodeWithTag("pull").performTouchInput {
            down(Offset(width / 4f, 60f))
            repeat(6) { moveBy(Offset(30.dp.toPx(), 8.dp.toPx()), delayMillis = 16) }
            up()
        }
        assertEquals(0, refreshes)
    }

    @Test
    fun aScreenReaderCanRefreshWithoutPulling() {
        show()
        val action = compose.onNodeWithTag("pull").fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals("Refresh", action.label)
        compose.runOnIdle { action.action() }
        assertEquals(1, refreshes)
        assertTrue(refreshing)
    }
}
