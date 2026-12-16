// Ported from Bencho's "Search" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.pow

/**
 * A lens that becomes a field, as one object: one box whose width is the state, with the lens and the field
 * in it the whole time. Shut it is a circle, open a pill as wide as its place, and every other reading is
 * worked out from how far its width has got, so nothing can arrive at the wrong moment against anything else.
 *
 * A tap is a real beat: it presses in, and only then grows, so it reads as having been pushed rather than
 * triggered. The field arrives in the last part of the width's way. Left with nothing typed, it closes.
 */
class SeekModel {
    /** How wide it is open, in dp: as wide as the place it is given. */
    var span = SHUT
        private set
    var open = false
        private set

    /** The width the spring has it at, in dp. */
    var width = SHUT
        private set
    // In dp a sixtieth of a second, as the block counts.
    private var speed = 0f
    private var held = false
    // Seconds left of the beat between a tap and the opening; under nought when none is due.
    private var beat = -1f
    private var sinkGoal = 0f
    private var sinkFrom = 0f
    private var sinkSince = 10f
    private var busy = 0f
    /** How far the lens has thickened for typing, 0 to 1. */
    var weight = 0f
        private set

    private val target get() = if (open) maxOf(SHUT, span) else SHUT

    /** What is drawn: never narrower than round. A close that settles under it spends that as nothing. */
    val seen: Float get() = maxOf(SHUT, width)

    /** How far open, 0 shut to 1 open; a little over while it settles. */
    val p: Float get() = if (span <= SHUT) (if (open) 1f else 0f) else ((width - SHUT) / (span - SHUT)).coerceAtLeast(0f)

    /** How much of the field is there: it arrives over the last 45 parts in a hundred of the width's way. */
    val say: Float get() = ((p - .55f) / .45f).coerceIn(0f, 1f)

    /** How much it has pressed in: 0 not at all, 1 all the way. */
    val sink: Float get() = along(sinkFrom, sinkGoal, sinkSince, if (sinkGoal > sinkFrom) .16f else .22f, Arrive)

    /** The size it is drawn at: pressed in, 0.94 of itself. */
    val scale: Float get() = 1f - .06f * sink

    val resting: Boolean
        get() = beat < 0f && width == target && speed == 0f && sink == sinkGoal && busy <= 0f && weight == (if (busy > 0f) 1f else 0f)

    /** The place it is given is [dp] wide. Standing open, it simply is that wide. */
    fun resize(dp: Float) {
        span = dp
        if (open && speed == 0f && beat < 0f) width = target
    }

    /** A finger lands on the lens. */
    fun press() {
        if (open || beat >= 0f) return
        held = true
        sinkTo(1f)
    }

    /** The finger lifts where it landed: a tap. It stays pressed in for the beat, and then opens. */
    fun release() {
        if (!held) return
        held = false
        beat = BEAT
    }

    /** The touch went elsewhere: nothing opens. */
    fun cancel() {
        if (!held) return
        held = false
        sinkTo(0f)
    }

    /** Opened without a finger, by a screen reader: the same beat, then open. */
    fun tap() {
        if (open || beat >= 0f) return
        sinkTo(1f)
        beat = BEAT
    }

    /** Closes it, whatever is typed. */
    fun close() {
        open = false
        held = false
        beat = -1f
        sinkTo(0f)
    }

    /** Focus has left the field. With nothing typed there is nothing to keep it open for; with something, it stays. */
    fun away(text: String) { if (text.isBlank()) close() }

    /** Something was typed: the lens thickens a hair, once for a burst of typing rather than once a key. */
    fun typed() { busy = .34f }

    /** One frame, [seconds] long. False once everything is still, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most, and as 2.5 of the block's frames.
        val dt = seconds.coerceIn(0f, .05f)
        val frames = (seconds * 60f).coerceIn(0f, 2.5f)
        if (beat >= 0f) {
            beat -= dt
            if (beat < 0f) { open = true; sinkTo(0f) }
        }
        sinkSince += dt
        if (width != target || speed != 0f) {
            speed += (target - width) * STIFF * frames
            speed *= KEEP.pow(frames)
            width += speed * frames
            if (abs(target - width) < .02f && abs(speed) < .02f) { width = target; speed = 0f }
        }
        busy = (busy - dt).coerceAtLeast(0f)
        val thick = if (busy > 0f) 1f else 0f
        weight = if (weight < thick) minOf(thick, weight + dt / .22f) else maxOf(thick, weight - dt / .22f)
        return !resting
    }

    /** Everything where it is going at once, for a phone that has asked for no animations. */
    fun rest() {
        if (beat >= 0f) { beat = -1f; open = true; sinkGoal = 0f }
        width = target
        speed = 0f
        sinkFrom = sinkGoal
        sinkSince = 10f
        busy = 0f
        weight = 0f
    }

    private fun sinkTo(goal: Float) {
        if (goal == sinkGoal) return
        sinkFrom = sink
        sinkGoal = goal
        sinkSince = 0f
    }

    companion object {
        /** Shut, a circle this wide: the height and the shut width are one number. */
        const val SHUT = 48f
        /** The beat between the tap and the opening, in seconds: long enough to be felt, too short to wait for. */
        const val BEAT = .09f
        /**
         * The block's spring with its own knob at 10 of 100: pulled 0.096 of the way a frame, keeping 0.64 of its
         * speed. That is the board's curve: about 4dp past on a phone's width, so it arrives rather than stops.
         */
        const val STIFF = .096f
        const val KEEP = .64f
    }
}

/**
 * The lens, on an 18 grid scaled to fill the canvas: a ring and its handle, [weight] grid units thick. Drawn
 * rather than taken from an icon set, so that it can thicken.
 */
fun DrawScope.lens(color: Color, weight: Float = 1.5f) {
    val unit = size.minDimension / 18f
    drawCircle(color, 5.4f * unit, Offset(7.6f * unit, 7.6f * unit), style = Stroke(weight * unit))
    drawLine(color, Offset(11.6f * unit, 11.6f * unit), Offset(15.4f * unit, 15.4f * unit), weight * unit, StrokeCap.Round)
}

/** Words typed into a lens, and into any search field. */
val SeekWords = Paper.Sub.copy(color = Paper.Ink, lineHeight = 20.sp, letterSpacing = (-.01f).em)

/**
 * Search, by the thumb: a lens that grows into a field as wide as its place. A tap presses it in and opens
 * it, with the keyboard arriving as it grows. [text] is what is typed and must follow [onText]. Focus leaving
 * with nothing typed closes it; with something typed it stays open. Pressing the lens again, back or Escape
 * clears it and closes it. [onOpen] hears each opening and closing; [onSearch] is the keyboard's search key,
 * which otherwise just puts the keyboard away. [label] is what a screen reader calls the lens. Given [ask],
 * it also opens and closes when told to, for a screen that sends people to its search from elsewhere.
 */
@Composable
fun Seek(
    text: String,
    onText: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String = placeholder,
    closeLabel: String = "Close",
    onOpen: (Boolean) -> Unit = {},
    onSearch: (() -> Unit)? = null,
    ask: Boolean? = null,
) {
    val still = rememberStill()
    val model = remember { SeekModel() }
    // The width changes on every frame of a move, so it is read straight from the model where it is used:
    // [frame] only says "lay out and draw again", and the loop that bumps it runs only while something moves.
    var frame by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    // The field is there while open and while it fades on the way shut.
    var field by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val heard by rememberUpdatedState(onOpen)
    val typed by rememberUpdatedState(text)
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    fun follow() {
        frame++
        if (model.open != open) { open = model.open; heard(open) }
        val shown = model.open || model.say > 0f
        if (field != shown) field = shown
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        while (true) {
            val live = withFrameNanos { now ->
                // The first frame has none before it to measure from: it counts as an ordinary one.
                val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                last = now
                model.tick(seconds)
            }
            if (still) model.rest()
            follow()
            if (!live || still) break
        }
        running = false
    }
    fun wake() { follow(); running = true }
    fun shut() {
        onText("")
        model.close()
        focusManager.clearFocus()
        wake()
    }
    // Focus arrives with the width: the caret is there as the field grows, not after.
    LaunchedEffect(open) { if (open) runCatching { focus.requestFocus() } }
    BackHandler(open) { shut() }
    LaunchedEffect(ask) {
        if (ask == true && !model.open) { model.tap(); wake() }
        if (ask == false && model.open) { model.close(); focusManager.clearFocus(); wake() }
    }

    BoxWithConstraints(modifier) {
        val span = maxWidth.value
        SideEffect { if (model.span != span) { model.resize(span); frame++ } }
        Box(
            Modifier
                .layout { measurable, _ ->
                    frame.let { }
                    val w = model.seen.dp.roundToPx()
                    val h = SeekModel.SHUT.dp.roundToPx()
                    val skin = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { skin.place(0, 0) }
                }
                .graphicsLayer {
                    frame.let { }
                    scaleX = model.scale
                    scaleY = model.scale
                    shape = CircleShape
                    clip = true
                }
                .background(Paper.Well),
        ) {
            // The lens never moves within the box: at the shut width its inset centres it, open it is the field's margin.
            Canvas(Modifier.align(Alignment.CenterStart).padding(start = 14.dp).size(20.dp)) {
                frame.let { }
                lens(lerp(Paper.Grey, Paper.Ink, model.p.coerceAtMost(1f)), 1.5f + .3f * model.weight)
            }
            if (field) BasicTextField(
                value = text,
                onValueChange = { onText(it); model.typed(); wake() },
                enabled = open,
                singleLine = true,
                textStyle = SeekWords,
                cursorBrush = SolidColor(Paper.Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() ?: focusManager.clearFocus() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text(placeholder, style = SeekWords.copy(color = Paper.Grey), maxLines = 1)
                        inner()
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    // As wide as it will be open, whatever the box is now: the box uncovers it rather than squeezing it.
                    .padding(start = 45.dp)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .width((span - 59f).coerceAtLeast(1f).dp)
                    .graphicsLayer {
                        frame.let { }
                        alpha = model.say
                        translationX = (1f - model.say) * -6.dp.toPx()
                    }
                    .focusRequester(focus)
                    .onFocusChanged {
                        if (focused && !it.isFocused) { model.away(typed); wake() }
                        focused = it.isFocused
                    }
                    .onPreviewKeyEvent {
                        val escape = it.key == Key.Escape
                        if (escape && it.type == KeyEventType.KeyDown) shut()
                        escape
                    }
                    .testTag("seek-field"),
            )
            if (!open) Box(
                Modifier.matchParentSize()
                    .pointerInput(model) {
                        awaitEachGesture {
                            awaitFirstDown()
                            model.press()
                            wake()
                            val up = waitForUpOrCancellation()
                            if (up != null) { up.consume(); model.release() } else model.cancel()
                            wake()
                        }
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = label
                        onClick { model.tap(); wake(); true }
                    }
                    .testTag("seek-lens"),
            ) else Box(
                // Open, the lens is the way to put it away.
                Modifier.align(Alignment.CenterStart).width(46.dp).fillMaxHeight()
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { shut() }
                    .semantics { contentDescription = closeLabel }
                    .testTag("seek-close"),
            )
        }
    }
}
