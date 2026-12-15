// Ported from Bencho's "Checklist" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.pow

/**
 * A to-do's tick, as one number. The box filling, the tick drawing, the rule crossing the words and the
 * words giving up their ink are four readings of it, not four things timed to agree, so none of them
 * can arrive before the others.
 *
 * The number runs on the block's spring, which goes a little past where it is going and comes back. The
 * [fill] takes it raw, so the box swells past full and settles (the box clips it, so the bounce shows on
 * the way out). The tick and the rule take it clamped: a tick that overshoots draws past its own end and
 * pulls back, and a rule that overshoots runs off the end of the words.
 */
class Check(done: Boolean = false) {
    var done = done
        private set

    /** The one number: 0 open, 1 ticked, a little past either while it settles. */
    var at = if (done) 1f else 0f
        private set

    // In sixtieths of a second, as the block counts.
    private var speed = 0f

    private val target get() = if (done) 1f else 0f

    /** How full the box is: raw, so past 1 (and under 0) while it settles. */
    val fill: Float get() = at

    /** How much of the tick is drawn. */
    val drawn: Float get() = at.coerceIn(0f, 1f)

    /**
     * How far the rule has crossed the words: a window on the same number, opening a little after the box
     * starts and closing a little before it ends, so the box answers first and the words are crossed out
     * after, the order it happens in on paper.
     */
    val rule: Float get() = ((drawn - LAG) / RUN).coerceIn(0f, 1f)

    /** How much ink the words keep: all of it open, 0.42 ticked, and in between with the tick. */
    val ink: Float get() = 1f - (1f - FADED) * drawn

    val resting: Boolean get() = at == target && speed == 0f

    /** Ticked or not. True if it has to move to get there. */
    fun set(done: Boolean): Boolean {
        this.done = done
        return !resting
    }

    /** One frame, [seconds] long. False once it has settled, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        if (resting) return false
        // The block counts in frames of a sixtieth, and raises the decay to the frame rather than multiplying,
        // so a dropped frame loses what the two it stands for would have. A stalled one counts as 2.5 at most.
        val frames = (seconds * 60f).coerceIn(0f, 2.5f)
        speed += (target - at) * STIFF * frames
        speed *= KEEP.pow(frames)
        at += speed * frames
        if (abs(target - at) < .02f && abs(speed) < .02f) { at = target; speed = 0f }
        return !resting
    }

    /** Where it belongs at once, for a phone that has asked for no animations. */
    fun rest() { at = target; speed = 0f }

    companion object {
        /** The rule starts 12 parts in a hundred into the tick and is across by 84. */
        const val LAG = .12f
        const val RUN = .72f
        /** What a ticked to-do's words keep of their ink. */
        const val FADED = .42f
        /** The block's spring with its bounce at the middle: pulled 0.16 of the way a frame, keeping 0.72 of its speed. */
        const val STIFF = .16f
        const val KEEP = .72f
    }
}

/**
 * The to-dos of one list, in order, each with its own [Check]. A tick or an untick moves; anything that
 * changes how many there are (a to-do added, deleted, or made into another kind of line) is simply so,
 * since which one is which can no longer be told.
 */
class Checklist {
    var checks: List<Check> = emptyList()
        private set

    /** Each to-do as it now stands, ticked or not. True if anything has to move. */
    fun set(done: List<Boolean>): Boolean {
        if (done.size != checks.size) {
            checks = done.map { Check(it) }
            return false
        }
        var moving = false
        checks.forEachIndexed { i, check -> if (check.set(done[i])) moving = true }
        return moving
    }

    /** One frame for all of them. False once every one has settled. */
    fun tick(seconds: Float): Boolean {
        var live = false
        checks.forEach { if (it.tick(seconds)) live = true }
        return live
    }

    fun rest() = checks.forEach { it.rest() }
}

/** The tick, on a 24 grid: down to the corner, then up. */
private val Tick = listOf(Offset(6f, 12.4f), Offset(10.3f, 16.7f), Offset(18f, 7.6f))

/**
 * A to-do's box, [side] across with its middle at [center], as [check] has it: a faint ring that never
 * changes, a fill that opens from the middle inside it, and a tick drawn on the fill in the ground's own
 * colour, so it can be full strength and still not show until there is something under it.
 */
fun DrawScope.checkBox(check: Check, center: Offset, side: Float = 20.dp.toPx(), ink: Color = Paper.Ink, ground: Color = Paper.Ground) {
    val box = Rect(center.x - side / 2f, center.y - side / 2f, center.x + side / 2f, center.y + side / 2f)
    // The board's 6.5 on a 20 box.
    val corner = side * .325f
    val ring = 1.5.dp.toPx()
    drawRoundRect(
        ink.copy(alpha = .34f), Offset(box.left + ring / 2f, box.top + ring / 2f), Size(side - ring, side - ring),
        CornerRadius(corner - ring / 2f), style = Stroke(ring),
    )
    val fill = abs(check.fill)
    if (fill <= 0f) return
    clipPath(Path().apply { addRoundRect(RoundRect(box, CornerRadius(corner))) }) {
        val s = side * fill
        drawRoundRect(ink, Offset(center.x - s / 2f, center.y - s / 2f), Size(s, s), CornerRadius(corner * fill))
        val drawn = check.drawn
        if (drawn <= 0f) return@clipPath
        // The tick is 14 of the box's 20, on a grid of 24, stroked 2.8 of those.
        val unit = side * .7f / 24f
        fun at(p: Offset) = Offset(center.x + (p.x - 12f) * unit, center.y + (p.y - 12f) * unit)
        val first = (Tick[1] - Tick[0]).getDistance()
        val second = (Tick[2] - Tick[1]).getDistance()
        var left = drawn * (first + second)
        val path = Path().apply {
            moveTo(at(Tick[0]).x, at(Tick[0]).y)
            val a = (left / first).coerceAtMost(1f)
            val p = Tick[0] + (Tick[1] - Tick[0]) * a
            lineTo(at(p).x, at(p).y)
            left -= first
            if (left > 0f) {
                val q = Tick[1] + (Tick[2] - Tick[1]) * (left / second).coerceAtMost(1f)
                lineTo(at(q).x, at(q).y)
            }
        }
        drawPath(path, ground, style = Stroke(2.8f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * The rule through a to-do's words, as far as [check] has crossed them. The words may run over more than
 * one line: [runs] are their pieces in reading order, each drawn through the height given as its middle,
 * and the rule crosses them one after another as if they were one line.
 */
fun DrawScope.ruleThrough(check: Check, runs: List<Rect>, ink: Color = Paper.Ink) {
    val total = runs.sumOf { it.width.toDouble() }.toFloat()
    var left = check.rule * total
    if (left <= 0f) return
    val weight = 1.5.dp.toPx()
    for (run in runs) {
        if (left <= 0f) break
        val length = minOf(left, run.width)
        left -= run.width
        // A rule with round ends, 1.5 thick, from the run's start.
        drawRoundRect(ink, Offset(run.left, run.center.y - weight / 2f), Size(length, weight), CornerRadius(weight / 2f))
    }
}
