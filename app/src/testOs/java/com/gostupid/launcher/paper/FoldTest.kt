package com.gostupid.launcher.paper

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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

class FoldModelTest {
    private val frame = 1 / 60f
    private fun FoldModel.run(seconds: Float) { var t = 0f; while (t < seconds - 1e-4f) { tick(frame); t += frame } }

    @Test
    fun theWindowIsTheCardsPictureFoldedAndTheWholePlaceOpen() {
        val shut = foldedWindow(392f, 840f)
        val open = unfoldedWindow(392f, 840f)
        assertEquals(shut, foldWindow(0f, shut, open))
        assertEquals(open, foldWindow(1f, shut, open))
        assertEquals(FoldWindow(0f, 0f, 392f, 840f, 28f), open)
        // The card is 300 wide, in the middle, a little above the middle; its picture 256 by 150.
        assertEquals(256f, shut.width, 1e-3f)
        assertEquals(150f, shut.height, 1e-3f)
        assertEquals((392f - 256f) / 2f, shut.left, 1e-3f)
        assertTrue(shut.top > 200f && shut.bottom < 500f)
        // A narrow place gets a narrower card, never one wider than its place.
        val narrow = foldedWindow(280f, 600f)
        assertTrue(narrow.left - 22f >= 24f - 1e-3f && narrow.right + 22f <= 280f - 24f + 1e-3f)
    }

    @Test
    fun everyEdgeAndTheCornerMoveOnTheOneNumber() {
        val shut = foldedWindow(392f, 840f)
        val open = unfoldedWindow(392f, 840f)
        var last = shut
        for (i in 1..20) {
            val p = i / 20f
            val w = foldWindow(p, shut, open)
            // Each is the same share of its own way: nothing arrives before anything else.
            assertEquals(p, (w.left - shut.left) / (open.left - shut.left), 1e-4f)
            assertEquals(p, (w.top - shut.top) / (open.top - shut.top), 1e-4f)
            assertEquals(p, (w.right - shut.right) / (open.right - shut.right), 1e-4f)
            assertEquals(p, (w.bottom - shut.bottom) / (open.bottom - shut.bottom), 1e-4f)
            assertEquals(p, (w.corner - shut.corner) / (open.corner - shut.corner), 1e-4f)
            assertTrue(w.left <= last.left && w.top <= last.top && w.right >= last.right && w.bottom >= last.bottom && w.corner >= last.corner)
            last = w
        }
    }

    @Test
    fun itUnfoldsOnQuartOutInUnderHalfASecondAndNeverPastTheEnd() {
        val m = FoldModel()
        assertEquals(0f, m.p)
        assertTrue(m.resting)
        m.set(true)
        var last = 0f
        var t = 0f
        while (t < .46f) {
            m.tick(frame); t += frame
            assertTrue("never back, never past", m.p >= last && m.p <= 1f)
            last = m.p
        }
        // Quick off the mark: most of the way in the first third of the time.
        val quick = FoldModel().apply { set(true); run(.15f) }
        assertTrue(quick.p > .75f)
        m.run(.02f)
        assertEquals(1f, m.p)
        assertTrue(m.resting)
        assertFalse(m.tick(frame))
    }

    @Test
    fun whatItDecidesHappensAtOnce() {
        val m = FoldModel()
        // Folded, what is under it takes no touches.
        assertTrue(m.blocks)
        m.set(true)
        // Told to open, it lets touches through before it has moved at all.
        assertFalse(m.blocks)
        assertEquals(0f, m.p)
        m.run(.2f)
        m.set(false)
        // Told to fold part way open, it blocks at once and turns back from where it had got to.
        assertTrue(m.blocks)
        val turned = m.p
        assertTrue(turned > .5f && turned < 1f)
        m.tick(frame)
        assertTrue(m.p < turned)
        m.run(.5f)
        assertEquals(0f, m.p)
    }

    @Test
    fun theCardGoesEarlyAndWhatRidesOnTheMapComesLate() {
        val m = FoldModel()
        assertEquals(1f, m.card); assertEquals(0f, m.riding)
        m.set(true)
        while (m.p < .34f) m.tick(1 / 240f)
        assertEquals(0f, m.card, .03f)
        assertEquals(0f, m.riding)
        m.run(.5f)
        assertEquals(0f, m.card); assertEquals(1f, m.riding)
    }

    @Test
    fun aPhoneThatAsksForStillnessGetsItAtOnce() {
        val m = FoldModel()
        m.set(true)
        m.rest()
        assertEquals(1f, m.p)
        assertTrue(m.resting)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FoldTest {
    @get:Rule
    val compose = createComposeRule()

    private var open by mutableStateOf(false)
    private var touches = 0

    private fun show() = compose.setContent {
        GoTheme {
            Fold(
                open, "Sydney", "Driving map · 1 : 25 000", { open = true }, Modifier.size(392.dp, 820.dp).testTag("place"),
                label = "Unfold the map of Sydney", hint = "Tap the map to unfold it",
                under = { Box(Modifier.fillMaxSize().clickable { touches++ }.testTag("map")) },
            ) { Text("FOLD", Modifier.clickable { open = false }.testTag("fold")) }
        }
    }

    private fun touch(x: Float, y: Float) = compose.onNodeWithTag("place").performTouchInput { click(Offset(x, y)) }

    @Test
    fun foldedTheMapTakesNoTouchesAndTheCardSaysWhatATapDoes() {
        show()
        compose.onNodeWithText("Sydney").assertExists()
        compose.onNodeWithText("Driving map · 1 : 25 000").assertExists()
        compose.onNodeWithText("Tap the map to unfold it").assertExists()
        // Anywhere off the card: nothing reaches the map, and nothing unfolds.
        touch(30f, 30f); touch(600f, 2300f); touch(1100f, 1200f)
        assertEquals(0, touches)
        assertFalse(open)
        // What rides on the open map cannot be pressed through the cover either.
        touch(20f, 20f)
        assertFalse(open); assertEquals(0, touches)
    }

    @Test
    fun tappingTheCardUnfoldsItAndThenTheMapIsTouched() {
        show()
        compose.onNodeWithTag("fold-card").performClick()
        assertTrue(open)
        compose.waitForIdle()
        compose.onAllNodesWithTag("fold-cover").assertCountEquals(0)
        compose.onAllNodesWithText("Tap the map to unfold it").assertCountEquals(0)
        touch(600f, 1500f)
        assertEquals(1, touches)
    }

    @Test
    fun foldPutsItBackAndItBlocksAgain() {
        open = true
        show()
        compose.onAllNodesWithTag("fold-cover").assertCountEquals(0)
        touch(600f, 1500f)
        assertEquals(1, touches)
        compose.onNodeWithTag("fold").performClick()
        assertFalse(open)
        compose.waitForIdle()
        compose.onNodeWithTag("fold-cover").assertExists()
        compose.onNodeWithText("Tap the map to unfold it").assertExists()
        touch(600f, 1500f); touch(40f, 2000f)
        assertEquals(1, touches)
    }

    @Test
    fun aScreenReaderIsToldTheCardIsAButtonThatUnfolds() {
        show()
        val card = compose.onNodeWithTag("fold-card")
        val node = card.fetchSemanticsNode()
        assertEquals(listOf("Unfold the map of Sydney"), node.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(androidx.compose.ui.semantics.Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        // The card is where the window says it is: 300dp wide, in the middle.
        val bounds = node.boundsInRoot
        assertEquals(300f * 3f, bounds.width, 1.5f)
        assertEquals((392f - 300f) / 2f * 3f, bounds.left, 1.5f)
        card.performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(open)
    }
}
