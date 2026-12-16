// Ported from Bencho's "Pull to refresh" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * A pull, as numbers. The card follows the finger with resistance: rubber, not a rail, so the last of the way
 * costs more than the first and the resistance is what you feel. Crossing [reach] is the commitment, and it
 * happens with the finger still down: you know it will refresh before you let go, and letting go only lets
 * the card settle. One pull commits once, and a pull while it is still working does nothing.
 *
 * [reach] is in dp of the card's travel; [give] is where the rubber gives up: the card is drawn
 * give × x / (give + x) down for a finger x down, so the board's 58 takes about 65 of finger.
 */
class PullModel(val reach: Float = 58f, val give: Float = 510f) {
    var held = false
        private set
    /** Committed, and not yet told the work is over. */
    var working = false
        private set
    private var down = 0f
    private var committed = false
    // Settling: from where, how long since, towards [home].
    private var from = 0f
    private var since = 10f
    /** How far the whole ring has turned while working, in degrees. */
    var turn = 0f
        private set

    private val home get() = if (working) reach else 0f

    /** Where the card is drawn for a finger [down] dp below where it pressed. */
    fun drawn(down: Float): Float = down.coerceAtLeast(0f).let { give * it / (give + it) }

    /** Where the card is, in dp below its place: on the finger while held, else settling, a little past home and back. */
    val at: Float
        get() = if (held) drawn(down) else from + (home - from) * Settle.transform((since / SETTLE).coerceIn(0f, 1f))

    /** How whole the ring is: nothing at rest, all of it at the commitment and while working. */
    val ring: Float get() = if (working) 1f else (at / reach).coerceIn(0f, 1f)

    /** How far round the ring has wound with the pull, in degrees: 220 at the commitment. */
    val wind: Float get() = if (working) 0f else ring * 220f

    /** How far each dot is from the ring's middle, in dp: drawn in from 15 to 12 as the pull comes. */
    val spread: Float get() = if (working) 12f else 15f - 3f * ring

    /** Moving by itself towards where it belongs: from the lift, for half a second. */
    val settling: Boolean get() = !held && since < SETTLE

    val resting: Boolean get() = !working && !settling

    /** A finger takes hold. False while it is still working: there is nothing to pull for. */
    fun press(): Boolean {
        if (working) return false
        held = true
        down = 0f
        committed = false
        return true
    }

    /** The finger is [down] dp below where it took hold. True if that has just committed: refresh now. */
    fun drag(down: Float): Boolean {
        if (!held) return false
        this.down = down.coerceAtLeast(0f)
        if (committed || working || drawn(this.down) < reach) return false
        committed = true
        working = true
        turn = 0f
        return true
    }

    /** The finger lets go, or is taken away: the card settles where it belongs. Nothing is decided here. */
    fun release() {
        if (!held) return
        from = drawn(down)
        since = 0f
        held = false
    }

    /** Refreshing without a pull, as a screen reader asks: the card goes down to the ring as if pulled. */
    fun start(): Boolean {
        if (working || held) return false
        from = at
        since = 0f
        working = true
        turn = 0f
        return true
    }

    /** The work is over: the card goes home. */
    fun done() {
        if (!working) return
        from = at
        since = 0f
        working = false
    }

    /** One frame of the settle, [seconds] long. False once it has settled, which is when its frame loop stops. */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most.
        since += seconds.coerceIn(0f, .05f)
        return settling
    }

    /** One frame of the working ring turning, [seconds] long. It turns for as long as the work goes on. */
    fun spin(seconds: Float) {
        if (working) turn = (turn + seconds.coerceIn(0f, .05f) * 360f / SPIN) % 360f
    }

    /** Where it belongs at once, for a phone that has asked for no animations. The working ring holds still. */
    fun rest() {
        since = SETTLE
        turn = 0f
    }

    companion object {
        /** The board's settle: half a second, quick off the mark and landing a little past home. */
        const val SETTLE = .5f
        val Settle = CubicBezierEasing(.3f, 1.35f, .5f, 1f)
        /** One turn of the working ring, in seconds: a spinner that races reads as panic. */
        const val SPIN = 2.4f
    }
}

/**
 * Pull [content] down to refresh it. It follows the finger with resistance and a ring of six dots winds up
 * above it; when the ring is whole [onRefresh] is called, with the finger still down. Let go and it settles
 * to the ring, which turns until [refreshing] is false, and then it goes home. [onRefresh] should make
 * [refreshing] true at once; a commit it leaves false is over in a frame.
 *
 * Only a drag that starts downward is a pull, and only while [canPull] says so (the page is at its top): a
 * drag up or sideways is left to the page and to what is inside. A screen reader refreshes it by [label].
 */
@Composable
fun Pull(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    canPull: () -> Boolean = { true },
    label: String = "Refresh",
    content: @Composable () -> Unit,
) {
    val still = rememberStill()
    val model = remember { PullModel() }
    // The card moves on every frame of a settle and every move of a pull, so it is read straight from the
    // model where it is drawn: [frame] only says "draw again", and the loop runs only while something moves.
    var frame by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(false) }
    var commits by remember { mutableIntStateOf(0) }
    val refresh by rememberUpdatedState(onRefresh)
    val busy by rememberUpdatedState(refreshing)
    val allowed by rememberUpdatedState(canPull)
    // The settle after a lift: a short loop, over once the card is where it belongs.
    LaunchedEffect(settling) {
        if (!settling) return@LaunchedEffect
        if (still) model.rest()
        var last = 0L
        while (model.settling) {
            withFrameNanos { now ->
                // The first frame has none before it to measure from: it counts as an ordinary one.
                model.tick(if (last == 0L) .016f else (now - last) / 1e9f)
                last = now
            }
            frame++
        }
        settling = false
    }
    // The ring turning while the work goes on, which may be a while: an animation with no end of its own.
    LaunchedEffect(spinning) {
        if (!spinning || still) return@LaunchedEffect
        var last = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                model.spin(if (last == 0L) .016f else (now - last) / 1e9f)
                last = now
            }
            frame++
        }
    }
    fun wake() {
        frame++
        if (model.settling) settling = true
        spinning = model.working
    }
    fun commit() { commits++; refresh(); wake() }
    // Over when the screen says so: a frame after the commit at the soonest, so it has had the chance to begin.
    LaunchedEffect(refreshing, commits) {
        if (refreshing || !model.working) return@LaunchedEffect
        withFrameNanos { }
        if (!busy) { model.done(); wake() }
    }

    Box(
        modifier
            .pointerInput(model) {
                awaitEachGesture {
                    // Seen before what is inside, so that once this is a pull, nothing inside has it too.
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!allowed() || model.working) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    var travel = Offset.Zero
                    var pulling = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == first.id } ?: break
                            if (!change.pressed) {
                                if (pulling) change.consume()
                                break
                            }
                            travel += change.position - change.previousPosition
                            if (!pulling) {
                                if (change.isConsumed) break
                                // Up is the page's scroll, and sideways is for what is inside: neither is a pull.
                                if (travel.y < -slop || (abs(travel.x) > slop && abs(travel.x) > abs(travel.y))) break
                                if (travel.y <= slop || !model.press()) continue
                                pulling = true
                            }
                            change.consume()
                            // From where it became a pull, so the card does not jump by the slop.
                            if (model.drag((travel.y - slop) / density)) commit() else wake()
                        }
                    } finally {
                        if (pulling) { model.release(); wake() }
                    }
                }
            }
            .semantics {
                customActions = listOf(CustomAccessibilityAction(label) { if (model.start()) commit(); true })
            },
    ) {
        // Under the card, revealed as it comes down off it: six dots that wind up as it is pulled, whole at the commitment.
        Canvas(Modifier.matchParentSize()) {
            frame.let { }
            val ring = model.ring
            if (ring <= 0f) return@Canvas
            val middle = Offset(center.x, 28.dp.toPx())
            scale(.82f + .18f * ring, middle) {
                dotRing(middle, model.spread.dp.toPx(), 6, 4.dp.toPx(), Paper.Grey.copy(alpha = ring), -90f + model.wind + model.turn)
            }
        }
        Box(Modifier.graphicsLayer { frame.let { }; translationY = model.at.dp.toPx() }) { content() }
    }
}
