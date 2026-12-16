package com.gostupid.launcher.paper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelModelTest {
    private fun LabelModel.run(seconds: Float) { var t = 0f; while (t < seconds + .005f) { tick(.01f); t += .01f } }

    @Test
    fun theLabelIsThePlaceholderUntilTheFieldIsFocused() {
        val m = LabelModel(8)
        assertEquals(0f, m.lift)
        assertTrue(m.resting)
        m.set(focused = true, filled = false)
        var last = 0f
        var t = 0f
        while (t < .42f) {
            m.tick(.01f); t += .01f
            assertTrue("never back, never past: ${m.lift}", m.lift >= last && m.lift <= 1f)
            last = m.lift
        }
        assertEquals(1f, m.lift)
        assertEquals("in ink while focused", 1f, m.ink)
    }

    @Test
    fun withSomethingTypedItStaysUpWhenFocusLeavesAndGoesGrey() {
        val m = LabelModel(8)
        m.set(focused = true, filled = true)
        m.run(.5f)
        m.set(focused = false, filled = true)
        m.run(.5f)
        assertEquals(1f, m.lift)
        assertEquals(0f, m.ink)
        // Emptied and left, it comes back down to be the placeholder again.
        m.set(focused = false, filled = false)
        m.run(.5f)
        assertEquals(0f, m.lift)
    }

    @Test
    fun theOutlinePartsUnderTheLabelFromTheMiddleOut() {
        // The board's notch: from 17 to 81.6 across, its middle at 49.3.
        val shut = LabelModel.parted(17f, 81.6f, 0f)
        assertEquals(49.3f, shut.start, 1e-4f)
        assertEquals(shut.start, shut.endInclusive, 1e-4f)
        val half = LabelModel.parted(17f, 81.6f, .5f)
        assertEquals(33.15f, half.start, 1e-3f)
        assertEquals(65.45f, half.endInclusive, 1e-3f)
        val open = LabelModel.parted(17f, 81.6f, 1f)
        assertEquals(17f, open.start, 1e-4f)
        assertEquals(81.6f, open.endInclusive, 1e-4f)
    }

    @Test
    fun focusSendsAHopAlongTheLettersOneAfterAnother() {
        val m = LabelModel(8)
        m.set(focused = true, filled = false)
        m.run(.15f)
        // The first letter is up near its top; the last has not started.
        assertTrue(m.hop(0) > .9f)
        assertEquals(0f, m.hop(7))
        assertTrue(m.hop(0) > m.hop(3))
        m.run(.6f)
        assertEquals(listOf(0f, 0f), listOf(m.hop(0), m.hop(7)))
        assertTrue(m.resting)
        assertFalse(m.tick(1 / 60f))
    }

    @Test
    fun withNoAnimationsTheLabelIsSimplyUpAndDoesNotHop() {
        val m = LabelModel(8)
        m.set(focused = true, filled = false)
        m.rest()
        assertEquals(1f, m.lift)
        assertEquals(0f, m.hop(0))
        assertTrue(m.resting)
    }
}
