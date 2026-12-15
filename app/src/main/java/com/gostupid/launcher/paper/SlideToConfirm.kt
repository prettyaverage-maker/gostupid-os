// Ported from Bencho's "Slide to confirm" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A capsule pushed along a track. It follows the finger exactly and is done only when let go at the very
 * end: a slide that fired part of the way could be set off by a knock, which is the one thing the
 * gesture is there to prevent. Let go anywhere else and it springs back.
 *
 * [travel] is how far the capsule's leading end can go, in dp. Done, it stands for [hold] seconds and
 * then puts itself back, so a confirmation that led nowhere can be made again.
 */
class SlideModel(travel: Float = 0f, private val hold: Float = 1.9f) {
    var travel = travel.coerceAtLeast(0f)
        set(value) { field = value.coerceAtLeast(0f) }

    /** Where the finger or the spring has the leading end. Under nought while a return overshoots. */
    var x = 0f
        private set
    var held = false
        private set
    /** It has been confirmed. Nothing confirms it again until it has put itself back. */
    var done = false
        private set
    private var grab = 0f
    private var speed = 0f
    private var stood = 0f

    /** What is drawn. The end of the track is a wall: the overshoot never shows as movement. */
    val seen: Float get() = x.coerceIn(0f, travel)

    /** It shows as a squash against that wall instead: thinner by up to 8 parts in a hundred, and taller to match. */
    val squash: Float get() = 1f - minOf(.08f, maxOf(0f, -x) / 110f)

    /** How much of the "slide to…" words is left. The capsule has taken them by 55 parts in a hundred of the way. */
    val say: Float get() = if (travel <= 0f) 1f else (1f - seen / (travel * .55f)).coerceIn(0f, 1f)

    /** The arrow on the capsule fades over the next 40, and goes at once when it is done. */
    val arrow: Float get() = if (done) 0f else if (travel <= 0f) 1f else (1f - (seen - travel * .55f) / (travel * .4f)).coerceIn(0f, 1f)

    /** How far the word for "done" has come in: it takes a sixth of a second. */
    var said = 0f
        private set

    /**
     * The whole track gives a little as it lands: down to 0.974 and back over 0.42 seconds, a beat
     * behind the commit and deepest late, so it gathers as it arrives instead of pulsing first.
     */
    val pulse: Float
        get() {
            val u = (stood - .1f) / .42f
            return when {
                !done || u <= 0f || u >= 1f -> 1f
                u < .62f -> 1f - .026f * Settle.transform(u / .62f)
                else -> .974f + .026f * Settle.transform((u - .62f) / .38f)
            }
        }

    /**
     * A finger lands [at] dp along the track. Where does not matter: the capsule stays where it is, and
     * every move after this is a change from here.
     */
    fun press(at: Float) {
        if (done) return
        held = true
        grab = at - x
        speed = 0f
    }

    /** The finger is now [at] dp along the track. */
    fun drag(at: Float) {
        if (held) x = (at - grab).coerceIn(0f, travel)
    }

    /** The finger lifts. True if that confirmed it, which only the very end of the track does, and only once. */
    fun release(): Boolean {
        if (!held) return false
        held = false
        return travel > 1f && x >= travel - 1f && commit()
    }

    /** The touch was taken away without a lift: it springs back wherever it was. */
    fun cancel() { held = false }

    /** Confirmed without the drag, by a key or a screen reader. True only the first time. */
    fun confirm(): Boolean = commit()

    private fun commit(): Boolean {
        if (done) return false
        done = true
        held = false
        stood = 0f
        return true
    }

    /** One frame, [seconds] long. False once nothing is moving, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most.
        val dt = seconds.coerceIn(0f, .05f)
        if (done) {
            stood += dt
            if (stood >= hold) { done = false; stood = 0f }
        }
        val word = if (done) 1f else 0f
        said = if (said < word) minOf(word, said + dt / .16f) else maxOf(word, said - dt / .16f)
        if (held) return said != word
        val to = if (done) travel else 0f
        // Going to the end it is damped exactly: that end is a wall, with nowhere for an overshoot to go.
        // Coming home it is damped to 0.62 of that, so it arrives with something left over, spent as the squash.
        val damping = 2f * kotlin.math.sqrt(STIFF) * if (done) 1f else .62f
        var left = dt
        while (left > 0f) {
            val h = minOf(left, .004f)
            left -= h
            speed += (-STIFF * (x - to) - damping * speed) * h
            x += speed * h
        }
        // The far end is a wall whatever the arithmetic says.
        if ((abs(x - to) < .05f && abs(speed) < 1f) || (done && x > to)) { x = to; speed = 0f }
        return done || x != to || said != word
    }

    /** Puts it where it belongs at once, for a phone that has asked for no animations. */
    fun rest() {
        if (held) return
        x = if (done) travel else 0f
        speed = 0f
        said = if (done) 1f else 0f
    }

    private companion object {
        /** The block's spring at its middle speed: stiffness 580 on a mass of 0.9. */
        const val STIFF = 580f / .9f
        val Settle = CubicBezierEasing(.33f, .55f, .2f, 1f)
    }
}

private val Words = Paper.Reading.copy(lineHeight = 20.sp, letterSpacing = (-.01f).em)

/**
 * "Slide to …": a white capsule in a track that grows with the finger. Let go short of the end and it
 * springs back. Let go at the very end and it fills the track, says [done] and calls [onConfirm] at
 * that moment: the settling afterwards only reports it. A screen reader, or Enter on a keyboard,
 * confirms without the drag; [action] is what that does, in a word ("Answer").
 */
@Composable
fun SlideToConfirm(label: String, done: String, action: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val confirm by rememberUpdatedState(onConfirm)
    val still = rememberStill()
    val density = LocalDensity.current.density
    val model = remember { SlideModel() }
    var isDone by remember { mutableStateOf(false) }
    // The capsule changes on every frame of a drag or a spring, so it is drawn straight from the model:
    // [frame] only says "draw again", and the loop that bumps it runs only while something is moving.
    var frame by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var settling by remember { mutableStateOf<Job?>(null) }
    // The outcome happens here, at once. Whatever moves afterwards is only a report of it.
    fun settle(confirmed: Boolean) {
        if (confirmed) { isDone = true; confirm() }
        frame++
        settling?.cancel()
        settling = scope.launch {
            var last = 0L
            do {
                val live = withFrameNanos { now ->
                    // The first frame has none before it to measure from: it counts as an ordinary one.
                    val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                    last = now
                    model.tick(seconds)
                }
                if (still) model.rest()
                isDone = model.done
                frame++
            } while (live)
        }
    }
    Box(
        modifier.fillMaxWidth().height(64.dp)
            // The capsule is as tall as the track less 4 all round, and as wide at rest: the rest is its travel.
            .onSizeChanged { model.travel = (it.width - it.height) / density }
            .graphicsLayer { frame.let { }; scaleX = model.pulse; scaleY = model.pulse }
            .background(Paper.Well, CircleShape)
            // The drag is the whole of it, and it starts by the screen's edge: the phone's own back swipe may not take it.
            .systemGestureExclusion()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    model.press(down.position.x / density)
                    frame++
                    var lifted = false
                    try {
                        lifted = drag(down.id) { change ->
                            model.drag(change.position.x / density)
                            change.consume()
                            frame++
                        }
                    } finally {
                        if (!lifted) model.cancel()
                        settle(lifted && model.release())
                    }
                }
            }
            .onKeyEvent { event ->
                val confirms = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar
                if (confirms && event.type == KeyEventType.KeyUp) settle(model.confirm())
                confirms
            }
            .focusable()
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = if (isDone) done else label
                if (!isDone) onClick(action) { settle(model.confirm()); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Words.copy(color = Paper.Grey), maxLines = 1, modifier = Modifier.graphicsLayer { frame.let { }; alpha = model.say })
        // Drawn over the words, so the capsule's round end takes them as it comes.
        Canvas(Modifier.matchParentSize()) {
            frame.let { }
            val pad = 4.dp.toPx()
            val grip = size.height - pad * 2
            val length = grip + model.seen.dp.toPx()
            val q = model.squash
            scale(q, 1f / q, Offset(pad, center.y)) {
                drawRoundRect(Paper.Ink, Offset(pad, pad), Size(length, grip), CornerRadius(grip / 2f))
            }
            if (model.arrow > 0f) glyph(Offset(pad + length - grip / 2f, center.y), 22.dp.toPx(), 2f, model.arrow, 5f to 12f, 19f to 12f, 13f to 6f, 19f to 12f, 13f to 18f, 19f to 12f)
        }
        Row(
            Modifier.graphicsLayer { frame.let { }; alpha = model.said },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(20.dp)) { glyph(center, size.width, 2.2f, 1f, 5f to 12.5f, 9.5f to 17f, 9.5f to 17f, 19f to 7.5f) }
            Text(done, style = Words.copy(color = Paper.OnInk), maxLines = 1)
        }
    }
}

/** Draws a line mark given on a 24 by 24 grid, [across] wide about [middle]: each pair of [points] is one stroke. */
private fun DrawScope.glyph(middle: Offset, across: Float, weight: Float, alpha: Float, vararg points: Pair<Float, Float>) {
    val unit = across / 24f
    fun at(p: Pair<Float, Float>) = Offset(middle.x + (p.first - 12f) * unit, middle.y + (p.second - 12f) * unit)
    for (i in points.indices step 2) drawLine(Paper.OnInk, at(points[i]), at(points[i + 1]), weight * unit, StrokeCap.Round, alpha = alpha)
}
