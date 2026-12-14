package com.gostupid.launcher.together

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class HaloLogicTest {
    @Test
    fun anArcLightsOnlyTheDotsInsideIt() {
        // The whole ring, and none of it.
        listOf(0f, 77f, 359f).forEach { assertEquals(1f, arcWeight(it, -90f, 360f)); assertEquals(0f, arcWeight(it, -90f, 0f)) }
        // Typing: a fifth of the ring from twelve o'clock. Dots well inside are lit, the far side is dark.
        assertEquals(1f, arcWeight(-60f, -90f, 72f))
        assertEquals(0f, arcWeight(90f, -90f, 72f))
        assertEquals(0f, arcWeight(-120f, -90f, 72f))
        // At the very end of an arc a dot is half lit, so it fades in and out as the arc passes.
        assertEquals(.5f, arcWeight(-90f, -90f, 72f), .001f)
        assertEquals(.5f, arcWeight(-18f, -90f, 72f), .001f)
        assertTrue(arcWeight(-88f, -90f, 72f) in .6f..1f)
        // An arc across three o'clock, and one whose start has run on past a full turn (typing adds 55 degrees a key).
        assertEquals(1f, arcWeight(10f, 300f, 90f))
        assertEquals(1f, arcWeight(350f, 300f, 90f))
        assertEquals(0f, arcWeight(200f, 300f, 90f))
        assertEquals(arcWeight(20f, 10f, 72f), arcWeight(20f, 10f + 720f, 72f), .001f)
        assertEquals(arcWeight(20f, 10f, 72f), arcWeight(20f - 360f, 10f, 72f), .001f)
    }

    @Test
    fun anArcOpeningOrClosingNeverMakesADotBlink() {
        // Closing a tool sweeps the ring away to nothing: the last dot dims all the way down.
        var last = 1f
        var sweep = 360f
        while (sweep >= 0f) {
            val w = arcWeight(-89f, -90f, sweep)
            assertTrue("no jump at $sweep: $last to $w", kotlin.math.abs(w - last) < .12f)
            last = w; sweep -= 1f
        }
        assertEquals(0f, last)
        // And a dot opposite the start goes dark smoothly as the arc's end passes it.
        last = 1f; sweep = 360f
        while (sweep >= 0f) {
            val w = arcWeight(90f, -90f, sweep)
            assertTrue("no jump at $sweep: $last to $w", kotlin.math.abs(w - last) < .12f)
            last = w; sweep -= 1f
        }
    }

    @Test
    fun atRestTheRingsTurnVerySlowlyAndOppositeWays() {
        assertEquals(0f, haloTurn(0).first)
        assertEquals(90f, haloTurn(10_000).first)       // the outer ring: once round in forty seconds
        assertEquals(0f, haloTurn(40_000).first)
        assertEquals(-90f, haloTurn(16_000).second)     // the inner one the other way, in sixty-four
        assertTrue("under a degree a frame", haloTurn(64).first < 1f)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HaloTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(breathing: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.size(120.dp).background(Color.Black)) { HaloOverlay(breathing = breathing) } }
        compose.mainClock.advanceTimeBy(100)
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("screenshots/together/halo-$name.png")

    private fun frame(event: HaloEvent, at: Long, name: String) {
        show()
        Halo.emit(event)
        compose.mainClock.advanceTimeBy(at)
        shot(name)
    }

    @Test fun atRest() { show(); compose.mainClock.advanceTimeBy(5_000); shot("rest") }
    @Test fun whileSomethingNeedsYou() { show(breathing = true); compose.mainClock.advanceTimeBy(1_700); shot("needs-you") }
    @Test fun incoming() = frame(HaloEvent.Incoming, 300, "incoming")
    @Test fun typing() = frame(HaloEvent.Type, 120, "type")
    @Test fun open() = frame(HaloEvent.Open, 150, "open")
    @Test fun call() = frame(HaloEvent.Call, 500, "call")
    @Test fun sent() = frame(HaloEvent.Sent, 300, "sent")
    @Test fun shutter() = frame(HaloEvent.Shutter, 90, "shutter")
    @Test fun closing() = frame(HaloEvent.Close, 240, "close")

    /** The rings are drawn as dots now, but what each event does to them is what it always did. */
    @Test
    fun everyReactionPlaysAndComesBackToRest() {
        compose.mainClock.autoAdvance = false
        lateinit var state: HaloState
        compose.setContent { val scope = rememberCoroutineScope(); state = remember { HaloState(scope) } }
        HaloEvent.entries.forEach { event ->
            compose.runOnIdle { state.play(event) { false } }
            compose.mainClock.advanceTimeBy(64)
            assertTrue("$event shows", state.alpha.value > 0f || state.ripples.isNotEmpty())
            when (event) {
                HaloEvent.Type -> assertEquals(72f, state.sweep.value)
                HaloEvent.Sent -> assertEquals(90f, state.sweep.value)
                HaloEvent.SwipeForward, HaloEvent.SwipeBack -> assertEquals(80f, state.sweep.value)
                HaloEvent.Close, HaloEvent.Hangup -> assertTrue(state.sweep.value < 360f)
                HaloEvent.Open -> assertTrue(state.scale.value < 1f)
                HaloEvent.Shutter -> assertTrue(state.scale.value != 1f)   // snaps wide, then shut, within a tenth of a second
                HaloEvent.Swallow -> assertTrue(state.scale.value > 1f)
                HaloEvent.Incoming, HaloEvent.Call -> assertTrue(state.ripples.isNotEmpty())
                HaloEvent.Tick, HaloEvent.Absorb -> assertEquals(360f, state.sweep.value)
            }
            // The longest, a call ringing out, is eight seconds.
            compose.mainClock.advanceTimeBy(12_000)
            assertEquals("$event sweep", 360f, state.sweep.value)
            assertEquals("$event start", -90f, state.start.value)
            assertEquals("$event scale", 1f, state.scale.value)
            assertEquals("$event light", 0f, state.alpha.value, .001f)
            assertTrue("$event ripples", state.ripples.isEmpty())
        }
        // With something waiting, it settles into a slow breath instead of going dark.
        compose.runOnIdle { state.play(HaloEvent.Tick) { true } }
        compose.mainClock.advanceTimeBy(3_000)
        assertTrue(state.alpha.value in .08f..(.55f))
    }
}
