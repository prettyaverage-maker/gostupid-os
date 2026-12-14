// Ported from Bencho's "Wake slider" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The wake behind a dragged value. Each bar holds a little energy: when the value crosses a bar, that bar
 * takes energy from the speed of the drag, and every frame all of it decays at one rate, so the bars
 * crossed longest ago have fallen furthest. The tallest are always at the hand and the run tails off
 * behind it. That falloff is the wake; nothing draws it.
 *
 * [at] runs from [min] to 1. With [steps] it keeps to that many equal steps (a phone's volume has fifteen).
 */
class WakeModel(val bars: Int = 49, at: Float = 0f, val min: Float = 0f, val steps: Int = 0) {
    var at = snap(at)
        private set
    private val energy = FloatArray(bars)
    private val shade = FloatArray(bars) { if (lit(it)) 1f else 0f }
    private var speed = 0f

    private fun snap(f: Float) = (if (steps > 0) (f * steps).roundToInt() / steps.toFloat() else f).coerceIn(min, 1f)
    private fun bar(f: Float) = (f * (bars - 1)).roundToInt()

    /** The reading, 0 to 100. */
    val value: Int get() = (at * 100).roundToInt()

    /** Whether bar [i] is within the value: solid, not faint. */
    fun lit(i: Int) = value > 0 && i <= bar(at)

    /** How tall bar [i] stands: 1 at rest, up to 2.6 times that at the top of the fastest drag. */
    fun height(i: Int) = 1f + energy[i] * 1.6f

    /** How solid bar [i] is drawn, 0 faint to 1 solid. It follows [lit] over a sixth of a second. */
    fun shade(i: Int) = shade[i]

    /** A finger lands at [f]: the value goes there, and no wake, because nothing has moved fast yet. */
    fun press(f: Float) { speed = 0f; to(f, 0f) }

    /** The finger moves to [f], having gone [dp] in [seconds]. */
    fun drag(f: Float, dp: Float, seconds: Float) {
        // Speed in dp a second, smoothed so one jittery frame cannot fake a fling.
        speed = speed * .5f + abs(dp) / seconds.coerceAtLeast(.008f) * .5f
        to(f, speed)
    }

    /** A step from a key or a screen reader: a small, quick move, so a little wake. */
    fun step(f: Float) = to(f, 600f)

    /** The value as the phone now has it: put there with no wake. */
    fun set(f: Float) { at = snap(f) }

    /** Moves the value to [f], waking every bar it passes. [speed] is in dp a second. */
    fun to(f: Float, speed: Float) {
        val from = bar(at)
        at = snap(f)
        // How hard: the speed through a curve that saturates, so no drag is fast enough to break the row.
        val push = 1f - exp(-speed / 900f)
        for (i in minOf(from, bar(at))..maxOf(from, bar(at))) energy[i] = maxOf(energy[i], push)
    }

    /**
     * One frame, [seconds] long: everything decays. False once every bar is back at rest, which is when
     * the frame loop stops; it runs only while something is live.
     */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most, so the wake never vanishes in one jump.
        val dt = seconds.coerceIn(0f, .05f)
        val fall = exp(-dt * 6.5f)
        var live = false
        for (i in 0 until bars) {
            energy[i] *= fall
            if (energy[i] < .002f) energy[i] = 0f else live = true
            val target = if (lit(i)) 1f else 0f
            if (shade[i] != target) {
                shade[i] = if (target > shade[i]) minOf(target, shade[i] + dt / .16f) else maxOf(target, shade[i] - dt / .16f)
                if (shade[i] != target) live = true
            }
        }
        return live
    }
}

/**
 * A range with no thumb: a row of thin bars, solid up to the value and faint after it, under a [label]
 * and the reading. Tap or drag along it. Drag slowly and the bars simply fill; drag fast and every bar
 * the value sweeps past springs up and settles back. The value changes at once: the wake only reports it.
 *
 * [value] is 0 to 1 and must follow [onValue], as with any slider. It never goes under [min], and with
 * [steps] it keeps to that many equal steps.
 */
@Composable
fun WakeSlider(label: String, value: Float, onValue: (Float) -> Unit, modifier: Modifier = Modifier, min: Float = 0f, steps: Int = 0) {
    val model = remember(min, steps) { WakeModel(at = value, min = min, steps = steps) }
    val changed by rememberUpdatedState(onValue)
    var at by remember(model) { mutableFloatStateOf(model.at) }
    var held by remember { mutableStateOf(false) }
    // The heights change every frame of a wake, so they are drawn straight from the model: [frame] only
    // says "draw again", and the loop that bumps it runs only while some bar is still moving.
    var frame by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running, model) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val live = model.tick((now - last) / 1e9f)
            last = now
            frame++
            if (!live) break
        }
        running = false
    }
    fun moved(tell: Boolean = true) {
        val before = at
        at = model.at
        frame++
        running = true
        // Said once per change: a finger moving inside one step of the volume has nothing new to say.
        if (tell && model.at != before) changed(model.at)
    }
    // Whatever the phone says the value is wins, whenever no finger is on it.
    LaunchedEffect(value, held) { if (!held && model.at != value) { model.set(value); moved(tell = false) } }

    Column(
        modifier.progressSemantics(at, min..1f, if (steps > 1) steps - 1 else 0)
            .semantics(mergeDescendants = true) { setProgress { target -> model.step(target); moved(); true } },
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(label.uppercase(), style = Paper.Label, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            Text("${(at * 100).roundToInt()}", style = Paper.Reading, modifier = Modifier.alignByBaseline())
        }
        Canvas(
            Modifier.fillMaxWidth().height(58.dp)
                .pointerInput(model) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // Only a sideways drag is for the bars: a swipe up or down across them is left to the page.
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (start != null) {
                            held = true
                            model.press(start.position.x / size.width)
                            moved()
                            try {
                                horizontalDrag(start.id) { change ->
                                    model.drag(change.position.x / size.width, (change.position.x - change.previousPosition.x) / density, (change.uptimeMillis - change.previousUptimeMillis) / 1000f)
                                    change.consume()
                                    moved()
                                }
                            } finally {
                                held = false
                            }
                        } else {
                            // Lifted where it landed, and nobody else took it: a tap puts the value there.
                            val up = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (up != null && !up.pressed && !up.isConsumed && (up.position - down.position).getDistance() < viewConfiguration.touchSlop) {
                                up.consume()
                                model.press(up.position.x / size.width)
                                moved()
                            }
                        }
                    }
                },
        ) {
            frame.let { }   // read, so that a new frame draws again
            val bar = 3.dp.toPx()
            val pitch = (size.width - bar) / (model.bars - 1)
            for (i in 0 until model.bars) {
                val x = bar / 2f + i * pitch
                // A bar 22dp tall at rest, round at both ends, growing from its middle.
                val reach = (22.dp.toPx() * model.height(i) - bar) / 2f
                drawLine(lerp(Paper.Faint, Paper.Ink, model.shade(i)), Offset(x, center.y - reach), Offset(x, center.y + reach), bar, StrokeCap.Round)
            }
        }
    }
}
