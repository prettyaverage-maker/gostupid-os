package com.gostupid.launcher.paper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckTest {
    private val frame = 1 / 60f
    private fun Check.settle(): Int { var frames = 0; while (tick(frame)) frames++; return frames }

    @Test
    fun oneNumberDrivesTheBoxTheTickTheRuleAndTheFade() {
        val c = Check()
        assertEquals(listOf(0f, 0f, 0f, 1f), listOf(c.fill, c.drawn, c.rule, c.ink))
        assertTrue("a tick has somewhere to go", c.set(true))
        var swelled = false
        repeat(40) {
            c.tick(frame)
            // Every reading is the one number, read four ways: nothing can arrive before anything else.
            assertEquals(c.at, c.fill)
            assertEquals(c.at.coerceIn(0f, 1f), c.drawn)
            assertEquals(((c.drawn - .12f) / .72f).coerceIn(0f, 1f), c.rule, 1e-6f)
            assertEquals(1f - .58f * c.drawn, c.ink, 1e-6f)
            assertTrue("the tick never draws past its end", c.drawn <= 1f)
            assertTrue("the rule never runs off the words", c.rule <= 1f)
            if (c.fill > 1.2f) swelled = true
        }
        // The box swells past full and settles; the words keep 0.42 of their ink.
        assertTrue(swelled)
        assertEquals(listOf(1f, 1f, 1f), listOf(c.fill, c.drawn, c.rule))
        assertEquals(.42f, c.ink, 1e-6f)
    }

    @Test
    fun itRunsOnTheBlocksSpringAFrameAtATime() {
        // Pulled 0.16 of the way a frame, keeping 0.72 of its speed: the block's bounce at its middle.
        val c = Check().apply { set(true) }
        val seen = (1..9).map { c.tick(frame); c.at }
        listOf(.1152f, .3001f, .5138f, .7237f, .9067f, 1.0492f, 1.1461f, 1.1990f, 1.2142f).forEachIndexed { i, at ->
            assertEquals("frame ${i + 1}", at, seen[i], .001f)
        }
        // It comes to rest about four tenths of a second in, and then the loop stops.
        assertEquals(13, c.settle())
        assertEquals(1f, c.at)
        assertFalse(c.tick(frame))
        assertTrue(c.resting)
    }

    @Test
    fun theBoxAnswersFirstAndTheWordsAreCrossedOutAfter() {
        val c = Check().apply { set(true) }
        c.tick(frame)
        // A tenth of the way in, the box has begun and the rule has not.
        assertTrue(c.drawn > .1f)
        assertEquals(0f, c.rule)
        c.tick(frame)
        assertEquals(.25f, c.rule, .01f)
        c.tick(frame)
        c.tick(frame)
        // And the rule is across before the tick has finished drawing.
        assertEquals(.84f, c.rule, .01f)
        assertTrue(c.drawn < 1f)
        c.tick(frame)
        assertEquals(1f, c.rule)
    }

    @Test
    fun untickingRunsTheSameWayBackAndTheBoxBouncesOnItsWayOut() {
        val c = Check(done = true)
        assertEquals(listOf(1f, 1f, 1f), listOf(c.fill, c.drawn, c.rule))
        assertTrue(c.set(false))
        var lowest = 1f
        while (c.tick(frame)) {
            lowest = minOf(lowest, c.fill)
            assertTrue(c.drawn >= 0f && c.rule >= 0f && c.ink <= 1f)
        }
        // The fill goes a fifth past empty, which the box shows as a little fill coming back and going again.
        assertEquals(-.214f, lowest, .002f)
        assertEquals(listOf(0f, 0f, 0f, 1f), listOf(c.fill, c.drawn, c.rule, c.ink))
    }

    @Test
    fun aStalledFrameCountsAsTwoAndAHalf() {
        val stalled = Check().apply { set(true); tick(1f) }
        val long = Check().apply { set(true); tick(2.5f / 60f) }
        assertEquals(long.at, stalled.at, 1e-6f)
        // However the time is cut up, it gets to the same place.
        val fine = Check().apply { set(true) }
        val coarse = Check().apply { set(true) }
        repeat(120) { fine.tick(1 / 120f) }
        repeat(60) { coarse.tick(frame) }
        assertEquals(coarse.at, fine.at, .01f)
    }

    @Test
    fun withNoAnimationsItIsSimplyTickedOrNot() {
        val c = Check().apply { set(true); rest() }
        assertEquals(1f, c.at)
        assertFalse(c.tick(frame))
        c.set(false); c.rest()
        assertEquals(0f, c.at)
    }
}

class ChecklistTest {
    @Test
    fun aListMovesForATickAndIsSimplySoWhenItsToDosChange() {
        val list = Checklist()
        // The to-dos a note opens with are as they are.
        assertFalse(list.set(listOf(false, true, false)))
        assertEquals(listOf(0f, 1f, 0f), list.checks.map { it.at })
        // A tick moves that one, and only that one.
        assertTrue(list.set(listOf(false, true, true)))
        list.tick(1 / 60f)
        assertEquals(listOf(0f, 1f), list.checks.take(2).map { it.at })
        assertTrue(list.checks[2].at in .1f..1f)
        // A to-do added (or taken away) means which is which can't be told: everything is simply as it is.
        assertFalse(list.set(listOf(false, true, true, false)))
        assertEquals(listOf(0f, 1f, 1f, 0f), list.checks.map { it.at })
        assertFalse(list.tick(1 / 60f))
        // Nothing changed is nothing to move.
        assertFalse(list.set(listOf(false, true, true, false)))
    }

    @Test
    fun theLoopRunsUntilEveryToDoHasSettled() {
        val list = Checklist().apply { set(listOf(false, false)) }
        list.set(listOf(true, false))
        var frames = 0
        while (list.tick(1 / 60f)) frames++
        assertEquals(22, frames)
        list.set(listOf(true, true))
        list.rest()
        assertEquals(listOf(1f, 1f), list.checks.map { it.at })
    }
}
