package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow

class NowPlayingModelTest {
    private fun NowPlayingModel.run(seconds: Float) { var t = 0f; while (t < seconds - 1e-4f) { tick(.01f); t += .01f } }

    @Test
    fun aNewBarIsShutAndStill() {
        val m = NowPlayingModel()
        assertTrue(m.resting)
        assertFalse("no frames to run for", m.tick(1 / 60f))
        assertEquals(0f, m.p)
        assertEquals(0f, m.late)
    }

    @Test
    fun itOpensOnQuartOutInAboutHalfASecondAndNeverPassesThePlayer() {
        val m = NowPlayingModel()
        m.set(true)
        var last = 0f
        var t = 0f
        while (t < .46f - 1e-4f) {
            m.tick(.01f); t += .01f
            assertTrue("never back, never past: ${m.p}", m.p >= last && m.p <= 1f)
            last = m.p
        }
        assertEquals(1f, m.p)
        // Quick off the mark, as 1 - (1 - t)^4 is: a quarter of the time takes it 70 parts in a hundred of the way.
        val early = NowPlayingModel().apply { set(true); run(.12f) }
        assertEquals(1f - (1f - .12f / .46f).pow(4), early.p, .005f)
        assertTrue(early.p > .69f)
    }

    @Test
    fun whatOnlyThePlayerHasComesInLateAndGoesAtOnce() {
        val m = NowPlayingModel()
        m.set(true)
        m.run(.25f)
        assertEquals("not while the shape is still growing", 0f, m.late)
        m.run(.1f)
        assertTrue(m.late in .01f..0.99f)
        m.run(.12f)
        assertEquals(1f, m.late)
        m.set(false)
        m.run(.05f)
        assertTrue(m.late < 1f)
        m.run(.06f)
        assertEquals("gone in a tenth of a second", 0f, m.late)
        assertTrue("while the shape is still on its way back", m.p > 0f)
    }

    @Test
    fun aChangeOfMindPartWayTurnsItRoundFromWhereItIs() {
        val m = NowPlayingModel()
        m.set(true); m.run(.1f)
        val there = m.p
        m.set(false)
        assertEquals("nothing jumps", there, m.p)
        m.run(.46f * there + .01f)
        assertEquals(0f, m.p)
    }

    @Test
    fun theLoopStopsOnceItHasArrived() {
        val m = NowPlayingModel()
        m.set(true)
        var frames = 0
        while (m.tick(1 / 60f)) frames++
        assertTrue("$frames frames", frames in 26..29)
        assertTrue(m.resting)
    }

    @Test
    fun withNoAnimationsItIsSimplyOpenOrShut() {
        val m = NowPlayingModel().apply { set(true); rest() }
        assertEquals(1f, m.p)
        assertEquals(1f, m.late)
        m.set(false); m.rest()
        assertEquals(0f, m.p)
        assertEquals(0f, m.late)
    }
}

class NowPlayingShapeTest {
    @Test
    fun shutItIsTheBoardsBar() {
        val s = NowPlayingShape(0f, 358f)
        assertEquals(92f, s.height)
        assertEquals(48f, s.art)
        assertEquals(22.67f, s.corner, .01f)
        assertEquals(72f, s.wordsX)
        assertEquals(138f, s.wordsWidth)
        assertEquals(77f, s.railY)
        // The transport sits at the end of the row, its right edge on the margin.
        assertEquals(282f, s.opsX)
        assertEquals(36f, s.opsY)
        assertEquals(358f - 12f, s.afterX + s.side / 2f, .001f)
        assertEquals(listOf(40f, 44f, 2f), listOf(s.side, s.lead, s.gap))
        // The whole bar opens it.
        assertEquals(listOf(0f, 0f, 358f, 92f), listOf(s.tapX, s.tapY, s.tapWidth, s.tapHeight))
    }

    @Test
    fun openItIsTheBoardsPlayer() {
        val s = NowPlayingShape(1f, 358f)
        assertEquals(213f, s.height)
        assertEquals(72f, s.art)
        assertEquals(28f, s.corner, .001f)
        assertEquals(96f, s.wordsX)
        assertEquals(106f, s.railY)
        // The transport is in the middle, under the times.
        assertEquals(179f, s.opsX)
        assertEquals(173f, s.opsY)
        assertEquals(listOf(44f, 56f, 14f), listOf(s.side, s.lead, s.gap))
        // Play's bottom and one margin under it is the bottom of the player.
        assertEquals(213f, s.opsY + s.lead / 2f + 12f, .001f)
        // Open, only the sleeve and the words close it.
        assertEquals(listOf(12f, 12f, 334f, 72f), listOf(s.tapX, s.tapY, s.tapWidth, s.tapHeight))
    }

    @Test
    fun theSleeveAndTheBoxKeepTheirCornersParallelAllTheWay() {
        for (i in 0..20) {
            val s = NowPlayingShape(i / 20f, 380f)
            assertEquals(s.artCorner + 12f, s.corner, 1e-4f)
            assertEquals(16f / 72f, s.artCorner / s.art, 1e-4f)
        }
    }

    @Test
    fun everythingMovesOneWayAsItOpens() {
        var before = NowPlayingShape(0f, 380f)
        for (i in 1..50) {
            val s = NowPlayingShape(i / 50f, 380f)
            assertTrue(s.height > before.height && s.art > before.art && s.railY > before.railY && s.opsY > before.opsY)
            assertTrue("the transport only travels left", s.opsX < before.opsX)
            before = s
        }
    }

    @Test
    fun theWordsGetTheWidthTheBarHas() {
        // On a wider bar the words run further, and stop short of the transport and of the margin.
        val shut = NowPlayingShape(0f, 380f)
        assertEquals(shut.opsX - (shut.lead / 2f + shut.gap + shut.side) - 8f, shut.wordsX + shut.wordsWidth, .001f)
        val open = NowPlayingShape(1f, 380f)
        assertEquals(380f - 12f, open.wordsX + open.wordsWidth, .001f)
    }
}

class PlayMarkTest {
    private fun PlayMark.run(seconds: Float) { var t = 0f; while (t < seconds - 1e-4f) { tick(.01f); t += .01f } }

    @Test
    fun playingShowsThePauseAndPausedShowsThePlay() {
        assertEquals(0f, PlayMark(playing = true).shape)
        assertEquals(1f, PlayMark(playing = false).shape)
        assertArrayEquals(floatArrayOf(6f, 4f, 10f, 4f, 10f, 20f, 6f, 20f), PlayMark.half(true, 0f), 0f)
        // The play's right half is a triangle: its two right corners are one point.
        val right = PlayMark.half(false, 1f)
        assertEquals(right[2], right[4])
        assertEquals(right[3], right[5])
    }

    @Test
    fun theMarkChangesShapeInAThirdOfASecondEasedBothWays() {
        val m = PlayMark(playing = false)
        m.set(true)
        m.run(.03f)
        val start = 1f - m.shape
        m.run(.12f)
        assertEquals("halfway at half the time", .5f, m.shape, .01f)
        m.run(.12f)
        val end = m.shape
        assertTrue("slow to leave and slow to land", start < .01f && end < .01f && end > 0f)
        m.run(.03f)
        assertEquals(0f, m.shape)
        assertTrue(m.resting)
    }

    @Test
    fun everyPointMovesInAStraightLineBetweenTheTwoShapes() {
        for (left in listOf(true, false)) {
            val a = PlayMark.half(left, 0f)
            val b = PlayMark.half(left, 1f)
            val mid = PlayMark.half(left, .5f)
            for (i in 0 until 8) assertEquals((a[i] + b[i]) / 2f, mid[i], 1e-5f)
        }
    }

    @Test
    fun theSameStateAgainMovesNothing() {
        val m = PlayMark(playing = true)
        m.set(true)
        assertTrue(m.resting)
        assertFalse(m.tick(1 / 60f))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NowPlayingTest {
    @get:Rule
    val compose = createComposeRule()

    private var plays = 0
    private var befores = 0
    private var afters = 0
    private val seeks = mutableListOf<Float>()

    private fun show(open: () -> Boolean, onTap: () -> Unit, playing: Boolean = true) = compose.setContent {
        GoTheme {
            Box(Modifier.fillMaxSize().background(Paper.Ground).padding(16.dp), contentAlignment = Alignment.BottomCenter) {
                NowPlayingBar(
                    "Low Tide", "Marlow Quartet", playing, .38f, onPlay = { plays++ },
                    previous = Beside("Previous") { befores++ }, next = Beside("Next") { afters++ },
                    onTap = onTap, open = open(), gone = "1:24", left = "−2:10", note = "on this phone",
                    onSeek = { seeks += it },
                )
            }
        }
    }

    @Test
    fun theBarOpensInPlaceIntoThePlayerAndFoldsBack() {
        var open by mutableStateOf(false)
        show({ open }, { open = !open })
        compose.onNodeWithTag("now-playing").assertHeightIsEqualTo(92.dp)
        // Shut, the times and the rail's band are not there to find or press.
        compose.onAllNodesWithText("1:24").assertCountEquals(0)
        compose.onNodeWithContentDescription("Open the player").performClick()
        assertTrue(open)
        compose.onNodeWithTag("now-playing").assertHeightIsEqualTo(213.dp)
        compose.onAllNodesWithText("1:24").assertCountEquals(1)
        compose.onAllNodesWithText("ON THIS PHONE").assertCountEquals(1)
        compose.onNodeWithContentDescription("Collapse the player").performClick()
        assertFalse(open)
        compose.onNodeWithTag("now-playing").assertHeightIsEqualTo(92.dp)
        compose.onAllNodesWithText("1:24").assertCountEquals(0)
    }

    @Test
    fun theTransportWorksShutAndOpen() {
        var open by mutableStateOf(false)
        show({ open }, { open = !open })
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Previous").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        assertEquals(listOf(1, 1, 1), listOf(plays, befores, afters))
        assertFalse("the buttons are the buttons' own, not the bar's", open)
        open = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        assertEquals(listOf(2, 1, 2), listOf(plays, befores, afters))
        assertTrue(open)
    }

    @Test
    fun theOpenRailSaysWhereToGo() {
        show({ true }, {})
        compose.onNodeWithTag("now-playing-rail").performTouchInput { click(centerLeft.copy(x = width * .75f)) }
        assertEquals(1, seeks.size)
        assertEquals(.75f, seeks[0], .02f)
        // A drag along it says where it was let go, once.
        compose.onNodeWithTag("now-playing-rail").performTouchInput {
            down(centerLeft.copy(x = width * .2f)); moveBy(Offset(width * .1f, 0f)); moveBy(Offset(width * .2f, 0f)); up()
        }
        assertEquals(2, seeks.size)
        assertEquals(.5f, seeks[1], .03f)
    }

    @Test
    fun shutThereIsNoRailToSeekWith() {
        show({ false }, {})
        compose.onAllNodesWithContentDescription("Position").assertCountEquals(0)
    }

    @Test
    fun halfwayEverythingIsHalfwayOnTheOneCurve() {
        var open by mutableStateOf(false)
        show({ open }, { open = !open }, playing = false)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open = true }
        // A tenth of a second in: most of the way, everything at the same share of its way.
        repeat(6) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
        val height = compose.onNodeWithTag("now-playing").fetchSemanticsNode().size.height / (compose.density.density)
        assertTrue("part way: $height", height > 120f && height < 200f)
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/paper/07-now-playing-opening.png")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("now-playing").assertHeightIsEqualTo(213.dp)
    }
}
