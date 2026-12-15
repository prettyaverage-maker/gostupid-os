package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.together.WordAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class MenuModelTest {
    private fun MenuModel.run(seconds: Float) { var t = 0f; while (t < seconds - 1e-4f) { tick(.01f); t += .01f } }

    @Test
    fun aNewMenuIsShutAndStill() {
        val m = MenuModel(4)
        assertTrue(m.resting)
        assertFalse("no frames to run for", m.tick(1 / 60f))
        assertEquals(listOf(0f, 1f, 0f), listOf(m.shape, m.pill, m.alpha(0)))
    }

    @Test
    fun itOpensOnOneCurveThatNeverPassesThePanel() {
        val m = MenuModel(4)
        assertEquals(0f, m.shape)
        m.open()
        var last = 0f
        var t = 0f
        while (t < .28f - 1e-4f) {
            m.tick(.01f); t += .01f
            assertTrue("never back, never past: ${m.shape}", m.shape >= last && m.shape <= 1f)
            last = m.shape
        }
        // Quick off the mark: most of the way in the first third of the time.
        assertEquals(1f, m.shape)
        val early = MenuModel(4).apply { open(); run(.09f) }
        assertTrue(early.shape > .6f)
    }

    @Test
    fun theRowsArriveInAShortStaggerAndGoTogether() {
        val m = MenuModel(4)
        m.open()
        // The board's delays: 30ms, then 22 more for each row down.
        listOf(.03f, .052f, .074f, .096f).forEachIndexed { i, delay -> assertEquals(delay, m.delay(i), 1e-6f) }
        m.run(.04f)
        assertTrue(m.alpha(0) > 0f)
        assertEquals(0f, m.alpha(1))
        assertTrue("a row rises into its place as it comes", m.lift(0) in .01f..1f)
        m.run(.3f)
        assertEquals(listOf(1f, 1f, 1f, 1f), (0..3).map { m.alpha(it) })
        assertEquals(listOf(1f, 1f, 1f, 1f), (0..3).map { m.lift(it) })
        // Going, they all go at once, and are gone in under a fifth of a second.
        m.close()
        assertEquals(listOf(0f, 0f, 0f, 0f), (0..3).map { m.delay(it) })
        m.run(.01f)
        assertTrue((0..3).all { m.alpha(it) < 1f })
        m.run(.17f)
        assertEquals(listOf(0f, 0f, 0f, 0f), (0..3).map { m.alpha(it) })
    }

    @Test
    fun thePillsWordGoesAsItOpensAndComesBackAsItShuts() {
        val m = MenuModel(4)
        assertEquals(1f, m.pill)
        m.open(); m.run(.08f)
        assertTrue(m.pill in .01f..0.99f)
        m.run(.1f)
        assertEquals(0f, m.pill)
        m.close(); m.run(.17f)
        assertEquals(1f, m.pill)
    }

    @Test
    fun aChangeOfMindPartWayCarriesOnFromWhereItWas() {
        val m = MenuModel(4)
        m.open(); m.run(.05f)
        val there = m.shape
        val row = m.alpha(0)
        m.close()
        // Nothing jumps...
        assertEquals(there, m.shape)
        assertEquals(row, m.alpha(0))
        // ...and the way back takes only as long as there is left to go.
        m.run(.28f * there + .01f)
        assertEquals(0f, m.shape)
    }

    @Test
    fun theLoopStopsOnceEverythingHasArrived() {
        val m = MenuModel(4)
        m.open()
        var frames = 0
        while (m.tick(1 / 60f)) frames++
        // The last row starts at 96ms and takes 220 to rise: under a third of a second in all.
        assertTrue("$frames frames", frames in 17..20)
        assertTrue(m.resting)
        assertFalse(m.tick(1 / 60f))
    }

    @Test
    fun withNoAnimationsItIsSimplyOpenOrShut() {
        val m = MenuModel(4).apply { open(); rest() }
        assertEquals(1f, m.shape)
        assertEquals(1f, m.alpha(3))
        assertEquals(0f, m.pill)
        m.close(); m.rest()
        assertEquals(0f, m.shape)
        assertEquals(0f, m.alpha(0))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AddMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = mutableListOf<Int>()
    private var elsewhere = 0
    private var beside = 0
    private val items = listOf("Text", "Heading", "To-do", "Bullet").map { MenuItem(it, "row-$it") }

    private fun show() = compose.setContent {
        GoTheme {
            val state = rememberAddMenuState()
            Column(Modifier.fillMaxSize().background(Paper.Ground).closesAddMenu(state).padding(24.dp)) {
                WordAction("ELSEWHERE", modifier = Modifier.testTag("elsewhere")) { elsewhere++ }
                Spacer(Modifier.weight(1f))
                Row {
                    AddMenu(items, state, { chosen += it }, Modifier.testTag("add"))
                    WordAction("BESIDE", modifier = Modifier.padding(start = 14.dp).testTag("beside")) { beside++ }
                }
            }
        }
    }

    @Test
    fun thePillOpensInPlaceIntoTheRows() {
        show()
        compose.onNodeWithText("Add").assertIsDisplayed()
        compose.onNodeWithTag("add").assertHeightIsAtLeast(Paper.Press)
        // Shut, there is nothing in it to find or press.
        compose.onAllNodesWithTag("row-Text").assertCountEquals(0)
        compose.onNodeWithText("Add").performClick()
        items.forEach { compose.onNodeWithTag("row-${it.label}").assertIsDisplayed().assertHeightIsAtLeast(Paper.Press) }
        // The panel grows up from where the pill is: its rows sit above the pill's bottom edge.
        val pill = compose.onNodeWithTag("add").fetchSemanticsNode().boundsInRoot
        val bullet = compose.onNodeWithTag("row-Bullet").fetchSemanticsNode().boundsInRoot
        val text = compose.onNodeWithTag("row-Text").fetchSemanticsNode().boundsInRoot
        assertTrue(bullet.bottom <= pill.bottom && text.top < bullet.top && text.left >= pill.left)
    }

    @Test
    fun choosingARowSaysWhichAndCloses() {
        show()
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithTag("row-To-do").performClick()
        assertEquals(listOf(2), chosen)
        compose.onAllNodesWithTag("row-To-do").assertCountEquals(0)
        compose.onNodeWithText("Add").assertIsDisplayed()
    }

    @Test
    fun openItIsOverWhatIsBesideIt() {
        show()
        compose.onNodeWithText("Add").performClick()
        // The word beside the pill is under the panel now: a press there is the panel's, here its bottom row.
        compose.onNodeWithTag("beside").performClick()
        assertEquals(0, beside)
        assertEquals(listOf(3), chosen)
        compose.onNodeWithTag("beside").performClick()
        assertEquals(1, beside)
    }

    @Test
    fun aPressAnywhereElseClosesItAndDoesNothingElse() {
        show()
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithTag("elsewhere").performClick()
        assertEquals("the press only closed the menu", 0, elsewhere)
        assertTrue(chosen.isEmpty())
        compose.onAllNodesWithTag("row-Text").assertCountEquals(0)
        // Shut, the same press does what it does.
        compose.onNodeWithTag("elsewhere").performClick()
        assertEquals(1, elsewhere)
    }
}
