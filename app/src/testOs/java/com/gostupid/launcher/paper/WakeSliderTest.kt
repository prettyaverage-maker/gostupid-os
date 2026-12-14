package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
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
import kotlin.math.exp

class WakeModelTest {
    /** Drags from [from] to [to] at [speed] dp a second along a 340dp track, a frame at a time. */
    private fun WakeModel.sweep(from: Float, to: Float, speed: Float) {
        press(from)
        val step = speed * .016f / 340f * if (to > from) 1 else -1
        var f = from
        while (if (to > from) f < to else f > to) {
            f = if (to > from) minOf(to, f + step) else maxOf(to, f + step)
            drag(f, speed * .016f, .016f)
            tick(.016f)
        }
    }

    @Test
    fun barsAreSolidUpToTheValueAndFaintAfter() {
        val m = WakeModel(at = .5f)
        assertEquals(50, m.value)
        assertTrue((0..24).all { m.lit(it) })
        assertTrue((25..48).none { m.lit(it) })
        assertEquals(1f, m.shade(0)); assertEquals(0f, m.shade(48))
        // Nothing at all is lit at nought.
        assertTrue((0..48).none { WakeModel(at = 0f).lit(it) })
        assertTrue((0..48).all { WakeModel(at = 1f).lit(it) })
    }

    @Test
    fun aSlowDragJustFillsTheBars() {
        val m = WakeModel(at = .2f)
        m.sweep(.2f, .6f, speed = 30f)
        assertEquals(60, m.value)
        assertTrue("no bar rises to speak of", (0..48).all { m.height(it) < 1.06f })
    }

    @Test
    fun aFastDragLeavesAWakeThatIsTallestAtTheHand() {
        val m = WakeModel(at = 0f)
        m.sweep(0f, 1f, speed = 1500f)
        assertEquals(100, m.value)
        // Every bar it swept past is up, and the ones passed longest ago have fallen furthest.
        assertTrue((1..48).all { m.height(it) > 1f })
        assertTrue(m.height(47) > m.height(30) && m.height(30) > m.height(12) && m.height(12) > m.height(2))
        assertTrue(m.height(47) > 2f)
        // Sweeping back wakes them again from the other end.
        m.sweep(1f, .5f, speed = 1500f)
        assertEquals(50, m.value)
        assertTrue(m.height(25) > m.height(46))
    }

    @Test
    fun theNumbersThatMakeTheWake() {
        // What a bar takes from the drag: the speed through a curve that saturates.
        val m = WakeModel(at = 0f)
        m.to(.5f, speed = 900f)
        val push = 1f - exp(-1f)
        assertEquals(1f + push * 1.6f, m.height(12), .0001f)
        assertEquals(1f, m.height(30))
        // It falls by exp(-6.5 t): a sixtieth of a second, then a twentieth.
        m.tick(1 / 60f)
        assertEquals(1f + push * exp(-6.5f / 60f) * 1.6f, m.height(12), .0001f)
        m.tick(.05f)
        assertEquals(1f + push * exp(-6.5f / 60f) * exp(-6.5f * .05f) * 1.6f, m.height(12), .0001f)
        // A stalled frame counts as a twentieth of a second, no more: the wake never vanishes in one jump.
        val before = m.height(12)
        m.tick(3f)
        assertEquals(1f + (before - 1f) * exp(-6.5f * .05f), m.height(12), .0001f)
        // However fast the hand, a bar never stands more than 2.6 times its height.
        val fast = WakeModel(at = 0f).apply { to(1f, speed = 1_000_000f) }
        assertEquals(2.6f, fast.height(20), .0001f)
    }

    @Test
    fun theSpeedIsSmoothedSoOneJitteryFrameCannotFakeAFling() {
        val m = WakeModel(at = 0f)
        m.press(0f)
        // One wild sample after stillness counts for half.
        m.drag(.1f, dp = 34f, seconds = .016f)
        assertEquals(1f + (1f - exp(-(34f / .016f / 2f) / 900f)) * 1.6f, m.height(3), .0001f)
        // And a sample with almost no time in it is taken as eight thousandths of a second.
        val n = WakeModel(at = 0f).apply { press(0f); drag(.1f, dp = 8f, seconds = 0f) }
        assertEquals(1f + (1f - exp(-(8f / .008f / 2f) / 900f)) * 1.6f, n.height(3), .0001f)
    }

    @Test
    fun everythingComesBackToRestAndThenTheLoopStops() {
        val m = WakeModel(at = 0f)
        assertFalse("nothing to animate at rest", m.tick(.016f))
        m.sweep(0f, 1f, speed = 2000f)
        var frames = 0
        while (m.tick(.016f)) frames++
        assertTrue("about a second", frames in 30..90)
        assertTrue((0..48).all { m.height(it) == 1f && m.shade(it) == 1f })
        assertFalse(m.tick(.016f))
    }

    @Test
    fun aLandingFingerOrAValueFromOutsideLeavesNoWake() {
        val m = WakeModel(at = .1f)
        m.press(.9f)
        assertEquals(90, m.value)
        assertTrue((0..48).all { m.height(it) == 1f })
        // The bars it now covers turn solid over a sixth of a second.
        assertEquals(0f, m.shade(40))
        assertTrue(m.tick(.05f))
        assertEquals(.05f / .16f, m.shade(40), .0001f)
        repeat(4) { m.tick(.05f) }
        assertEquals(1f, m.shade(40))
        m.set(.3f)
        assertEquals(30, m.value)
        assertTrue((0..48).all { m.height(it) == 1f })
    }

    @Test
    fun aStepFromAKeyOrAScreenReaderLeavesALittleWake() {
        val m = WakeModel(at = .5f)
        m.step(.52f)
        assertEquals(52, m.value)
        assertEquals(1f + (1f - exp(-600f / 900f)) * 1.6f, m.height(24), .0001f)
        assertEquals(1f, m.height(30))
    }

    @Test
    fun theValueKeepsToItsLimitsAndItsSteps() {
        val brightness = WakeModel(at = .5f, min = .02f)
        brightness.press(-3f)
        assertEquals(2, brightness.value)
        assertTrue(brightness.lit(0))
        brightness.press(7f)
        assertEquals(100, brightness.value)
        // A phone's volume has fifteen steps: the reading only ever shows one of them.
        val volume = WakeModel(at = .44f, steps = 15)
        assertEquals(7 / 15f, volume.at)
        assertEquals(47, volume.value)
        volume.press(.02f)
        assertEquals(0, volume.value)
        volume.press(.05f)
        assertEquals(7, volume.value)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WakeSliderTest {
    @get:Rule
    val compose = createComposeRule()

    private var value by mutableFloatStateOf(.5f)
    private val told = mutableListOf<Float>()

    private fun show(min: Float = 0f, steps: Int = 0) = compose.setContent {
        GoTheme {
            Column(Modifier.background(Paper.Ground).padding(24.dp)) {
                Box(Modifier.width(300.dp)) { WakeSlider("brightness", value, { value = it; told += it }, Modifier.testTag("slider"), min, steps) }
            }
        }
    }

    // The bars are 58dp high under a 15dp line of label: aim at the middle of them.
    private val bars = 15f * 3 + 29f * 3

    @Test
    fun draggingAlongItSetsTheValueAsTheFingerGoes() {
        show()
        compose.onNodeWithText("BRIGHTNESS").assertExists()
        compose.onNodeWithText("50").assertExists()
        compose.onNodeWithTag("slider").performTouchInput {
            down(Offset(width * .2f, bars))
            moveTo(Offset(width * .4f, bars))
            moveTo(Offset(width * .6f, bars))
            moveTo(Offset(width * .8f, bars))
            up()
        }
        compose.waitForIdle()
        assertEquals(.8f, value, .01f)
        assertTrue("it said so on the way, not only at the end", told.size >= 3 && told.zipWithNext().all { (a, b) -> b >= a })
        compose.onNodeWithText("80").assertExists()
    }

    @Test
    fun aTapPutsItThere() {
        show()
        compose.onNodeWithTag("slider").performTouchInput { down(Offset(width * .25f, bars)); up() }
        compose.waitForIdle()
        assertEquals(.25f, value, .01f)
        compose.onNodeWithText("25").assertExists()
    }

    /** It lives in the pull-down controls, where a swipe up closes the panel: that swipe must not change anything. */
    @Test
    fun aSwipeUpOrDownAcrossItChangesNothing() {
        show()
        compose.onNodeWithTag("slider").performTouchInput {
            down(Offset(width * .9f, bars + 60f))
            moveTo(Offset(width * .9f, bars))
            moveTo(Offset(width * .9f + 6f, bars - 60f))
            up()
        }
        compose.waitForIdle()
        assertEquals(.5f, value)
        assertTrue(told.isEmpty())
        // Nor does a finger that lands, wanders and lifts: only a tap that stays put counts as one.
        compose.onNodeWithTag("slider").performTouchInput {
            down(Offset(width * .2f, bars - 70f))
            moveTo(Offset(width * .2f + 10f, bars + 70f))
            up()
        }
        compose.waitForIdle()
        assertEquals(.5f, value)
    }

    @Test
    fun itFollowsTheValueItIsGiven() {
        show()
        compose.runOnIdle { value = .1f }
        compose.onNodeWithText("10").assertExists()
        assertTrue("and tells nobody, since nobody moved it", told.isEmpty())
    }

    @Test
    fun aScreenReaderCanSetIt() {
        show(min = .02f)
        compose.onNodeWithTag("slider").assertRangeInfoEquals(ProgressBarRangeInfo(.5f, .02f..1f))
        compose.onNodeWithTag("slider").performSemanticsAction(SemanticsActions.SetProgress) { it(.3f) }
        compose.waitForIdle()
        assertEquals(.3f, value, .001f)
        compose.onNodeWithTag("slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.waitForIdle()
        assertEquals("never darker than its floor", .02f, value, .001f)
    }

    @Test
    fun withStepsTheReadingIsOnlyEverAStep() {
        value = 7 / 15f
        show(steps = 15)
        compose.onNodeWithText("47").assertExists()
        compose.onNodeWithTag("slider").performTouchInput { down(Offset(width * .62f, bars)); up() }
        compose.waitForIdle()
        assertEquals(9 / 15f, value, .0001f)
        compose.onNodeWithText("60").assertExists()
    }

    @Test
    fun itOnlySpeaksWhenTheValueHasChanged() {
        value = 7 / 15f
        show(steps = 15)
        // A drag that stays inside the step it started on sets nothing; the first new step is said once.
        compose.onNodeWithTag("slider").performTouchInput {
            down(Offset(width * .45f, bars))
            moveTo(Offset(width * .48f, bars))
            moveTo(Offset(width * .49f, bars))
            moveTo(Offset(width * .48f, bars))
        }
        compose.waitForIdle()
        assertTrue(told.isEmpty())
        compose.onNodeWithTag("slider").performTouchInput { moveTo(Offset(width * .59f, bars)); moveTo(Offset(width * .61f, bars)); up() }
        compose.waitForIdle()
        assertEquals(listOf(9 / 15f), told)
        // A tap where the value already is says nothing either.
        compose.onNodeWithTag("slider").performTouchInput { down(Offset(width * .6f, bars)); up() }
        compose.waitForIdle()
        assertEquals(1, told.size)
    }

    @Test
    fun aFastDragLeavesItsWake() {
        compose.mainClock.autoAdvance = false
        value = .1f
        show()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithTag("slider").performTouchInput {
            down(Offset(width * .1f, bars))
            (2..9).forEach { moveTo(Offset(width * it / 10f, bars), delayMillis = 16) }
            up()
        }
        // With the clock held, what the finger changed is only noticed once the app's own queue has run.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("90").assertExists()
        compose.onRoot().captureRoboImage("screenshots/paper/02-wake-slider.png")
        // A moment later it has all settled and nothing is still being drawn.
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(.9f, value, .01f)
        compose.onRoot().captureRoboImage("screenshots/paper/03-wake-slider-at-rest.png")
    }
}
