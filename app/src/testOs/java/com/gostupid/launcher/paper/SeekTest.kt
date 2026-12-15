package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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

class SeekModelTest {
    private val frame = 1 / 60f
    private fun lens(span: Float = 380f) = SeekModel().apply { resize(span) }
    private fun SeekModel.run(seconds: Float) { var t = 0f; while (t < seconds - 1e-4f) { tick(frame); t += frame } }
    private fun SeekModel.opened() = apply { press(); release(); run(.1f) }

    @Test
    fun aTapPressesInForABeatAndThenOpens() {
        val m = lens()
        m.press()
        m.run(.05f)
        // Held, it gives: down towards 0.94 of itself, and nothing opens while the finger is on it.
        assertTrue(m.scale < 1f && m.scale >= .94f)
        assertFalse(m.open)
        m.run(.2f)
        assertEquals(.94f, m.scale, 1e-4f)
        assertFalse(m.open)
        // Let go: it stays pressed in for the beat, then opens.
        m.release()
        m.run(.07f)
        assertFalse(m.open)
        assertEquals(48f, m.width)
        m.run(.03f)
        assertTrue(m.open)
        // Open, the width grows at once, and the press lets go as it does.
        m.run(.05f)
        assertTrue(m.width > 48f)
        assertTrue(m.scale > .94f)
    }

    @Test
    fun theWidthOpensOnTheBlocksSpringJustPastItsPlace() {
        val m = lens()
        m.press(); m.release()
        var widest = 0f
        var frames = 0
        while (m.tick(frame)) { widest = maxOf(widest, m.width); frames++ }
        // About 4.6dp past 380 on the way, as the board's curve goes, and then exactly as wide as its place.
        assertEquals(384.6f, widest, .3f)
        assertEquals(380f, m.width)
        assertEquals(1f, m.p)
        assertTrue("settled in under a second: $frames frames", frames < 60)
    }

    @Test
    fun theFieldArrivesOverTheLastPartOfTheWay() {
        val m = lens().opened()
        val seen = mutableListOf<Pair<Float, Float>>()
        repeat(20) { m.tick(frame); seen += m.p to m.say }
        // Nothing of the field until the width is past 55 parts in a hundred of the way, all of it by the end.
        seen.forEach { (p, say) -> assertEquals(((p - .55f) / .45f).coerceIn(0f, 1f), say, 1e-5f) }
        assertTrue(seen.any { it.second == 0f } && seen.any { it.second in .01f..0.99f } && seen.last().second == 1f)
    }

    @Test
    fun leftWithNothingTypedItClosesAndWithSomethingItStays() {
        val m = lens().opened()
        m.away("maya")
        assertTrue(m.open)
        m.away("   ")
        assertFalse(m.open)
        val n = lens().opened().apply { run(1f) }
        n.away("")
        assertFalse(n.open)
        // Closing, the spring takes it under round, but it is never drawn narrower than a circle.
        var narrowest = 999f
        var drawn = 999f
        while (n.tick(frame)) { narrowest = minOf(narrowest, n.width); drawn = minOf(drawn, n.seen) }
        assertTrue("$narrowest", narrowest < 46f)
        assertEquals(48f, drawn)
        assertEquals(48f, n.width)
    }

    @Test
    fun aTouchThatWanderedOffOpensNothing() {
        val m = lens()
        m.press()
        m.run(.05f)
        m.cancel()
        m.run(1f)
        assertFalse(m.open)
        assertEquals(1f, m.scale)
        assertFalse(m.tick(frame))
    }

    @Test
    fun aScreenReaderOpensItWithTheSameBeat() {
        val m = lens()
        m.tap()
        m.run(.05f)
        assertFalse(m.open)
        m.run(.05f)
        assertTrue(m.open)
    }

    @Test
    fun typingThickensTheLensOnceForABurst() {
        val m = lens().opened()
        m.run(1f)
        assertEquals(0f, m.weight)
        m.typed()
        m.run(.1f)
        m.typed()
        m.run(.25f)
        // Each key keeps it up; it settles back a third of a second after the last.
        assertEquals(1f, m.weight)
        m.run(.4f)
        assertEquals(0f, m.weight)
        assertFalse(m.tick(frame))
    }

    @Test
    fun standingOpenItKeepsToItsPlaceAndWithNoAnimationsItSimplyIs() {
        val m = lens().opened()
        m.run(1f)
        m.resize(300f)
        assertEquals(300f, m.width)
        val still = lens().apply { press(); release(); tick(frame); rest() }
        assertTrue(still.open)
        assertEquals(380f, still.width)
        assertEquals(1f, still.scale)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SeekTest {
    @get:Rule
    val compose = createComposeRule()

    private var text by mutableStateOf("")
    private val heard = mutableListOf<Boolean>()
    private lateinit var focus: FocusManager

    private fun show() = compose.setContent {
        GoTheme {
            focus = LocalFocusManager.current
            Box(Modifier.background(Paper.Ground).padding(16.dp).width(380.dp)) {
                Seek(text, { text = it }, "Find", Modifier.testTag("seek"), label = "Find a conversation", onOpen = { heard += it })
            }
        }
    }

    @Test
    fun aTapOpensTheLensIntoAFieldWithTheCaretInIt() {
        show()
        compose.onNodeWithTag("seek").assertWidthIsEqualTo(48.dp)
        // Shut, it is a button that says what it is for.
        val lens = compose.onNodeWithTag("seek-lens").fetchSemanticsNode().config
        assertEquals("Find a conversation", lens.getOrNull(SemanticsProperties.ContentDescription)?.single())
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        compose.onNodeWithTag("seek-lens").performClick()
        compose.onNodeWithTag("seek").assertWidthIsEqualTo(380.dp)
        compose.onNodeWithTag("seek-field").assertIsFocused()
        assertEquals(listOf(true), heard)
        compose.onNodeWithTag("seek-field").performTextInput("maya")
        assertEquals("maya", text)
    }

    @Test
    fun leftWithNothingTypedItClosesAndWithSomethingTypedItStays() {
        show()
        compose.onNodeWithTag("seek-lens").performClick()
        compose.runOnIdle { focus.clearFocus() }
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        compose.onNodeWithTag("seek").assertWidthIsEqualTo(48.dp)
        assertEquals(listOf(true, false), heard)
        compose.onNodeWithTag("seek-lens").performClick()
        compose.onNodeWithTag("seek-field").performTextInput("dad")
        compose.runOnIdle { focus.clearFocus() }
        compose.onNodeWithTag("seek").assertWidthIsEqualTo(380.dp)
        assertEquals("dad", text)
        // The lens, open, clears it and puts it away.
        compose.onNodeWithTag("seek-close").performClick()
        assertEquals("", text)
        compose.onNodeWithTag("seek").assertWidthIsEqualTo(48.dp)
        assertEquals(listOf(true, false, true, false), heard)
    }

    @Test
    fun aScreenReaderOpensItWithoutTheTouch() {
        show()
        compose.onNodeWithTag("seek-lens").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("seek-field").assertIsFocused()
    }

    @Test
    fun aTouchThatMovesAwayOpensNothing() {
        show()
        compose.onNodeWithTag("seek-lens").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(400f, 0f)); up() }
        compose.waitForIdle()
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        assertTrue(heard.isEmpty())
    }
}
