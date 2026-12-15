// Ported from Bencho's "Create menu" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * How the add menu moves: one shape that is the pill shut and the panel open. Its width, height and corner
 * all run on [shape], one curve that never goes past where it is going, since a spring past the panel would
 * take the corners with it, a wobble rather than a bounce. Opening, the rows arrive just after the shape
 * starts, each a beat after the one above it; going, they all go at once. A change of mind part way carries
 * on from wherever everything is, and takes only as long as is left to go.
 */
class MenuModel(val rows: Int) {
    var open = false
        private set
    // Seconds since it last opened or closed. A new menu is shut and still: nothing to run a frame for.
    private var since = 10f
    private var shapeFrom = 0f
    private var pillFrom = 1f
    private val alphaFrom = FloatArray(rows)
    private val liftFrom = FloatArray(rows)

    private val goal get() = if (open) 1f else 0f

    /** 0 the pill, 1 the panel. */
    val shape: Float get() = along(shapeFrom, goal, since, SHAPE, Arrive)

    /** How much the pill's own word is there: all of it shut, none open. */
    val pill: Float get() = along(pillFrom, 1f - goal, since, FADE, Ease)

    /** How long after the shape starts row [i] starts: opening, 30ms and then 22 more for each row down; going, at once. */
    fun delay(i: Int): Float = if (open) .03f + .022f * i else 0f

    /** How much of row [i] is there. */
    fun alpha(i: Int): Float = along(alphaFrom[i], goal, since - delay(i), FADE, Ease)

    /** How far row [i] has come up into its place: 0 is 6dp under it, 1 in it. */
    fun lift(i: Int): Float = along(liftFrom[i], goal, since - delay(i), RISE, Arrive)

    val resting: Boolean get() = since >= maxOf(SHAPE, delay(rows - 1) + maxOf(FADE, RISE))

    fun open() = change(true)
    fun close() = change(false)

    private fun change(to: Boolean) {
        if (open == to) return
        shapeFrom = shape
        pillFrom = pill
        for (i in 0 until rows) { alphaFrom[i] = alpha(i); liftFrom[i] = lift(i) }
        open = to
        since = 0f
    }

    /** One frame, [seconds] long. False once everything is where it is going, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most.
        since += seconds.coerceIn(0f, .05f)
        return !resting
    }

    /** Everything where it is going at once, for a phone that has asked for no animations. */
    fun rest() { since = 10f }

    private companion object {
        /** The board's times: the shape in 0.28 seconds, a fade in 0.16, a row's rise in 0.22. */
        const val SHAPE = .28f
        const val FADE = .16f
        const val RISE = .22f
    }
}

/** One thing the add menu offers: its word, the test tag it goes by, and its mark, drawn in the colour given. */
class MenuItem(val label: String, val tag: String = label, val mark: DrawScope.(Color) -> Unit = {})

/** Whether the add menu is open, and where its panel is, for [closesAddMenu]. */
@Stable
class AddMenuState {
    var open by mutableStateOf(false)
    internal var panel: LayoutCoordinates? = null
    internal var holder: LayoutCoordinates? = null
}

@Composable
fun rememberAddMenuState(): AddMenuState = remember { AddMenuState() }

/**
 * Put on whatever holds the menu. While it is open, a press anywhere in here but on the panel closes it,
 * and that press goes no further: nothing under it is pressed, typed into or scrolled.
 */
fun Modifier.closesAddMenu(state: AddMenuState): Modifier = onPlaced { state.holder = it }.pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!state.open) return@awaitEachGesture
        val holder = state.holder
        val panel = state.panel
        val onPanel = holder != null && panel != null && holder.isAttached && panel.isAttached &&
            holder.localBoundingBoxOf(panel, clipBounds = false).contains(down.position)
        if (onPanel) return@awaitEachGesture
        state.open = false
        down.consume()
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

private val PillW = 96.dp
private val PillH = 44.dp
private val PanelW = 212.dp
private val PanelH = 202.dp
private val PillWords = Paper.Reading.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = null)
private val RowWords = Paper.Sub.copy(color = Paper.Ink, lineHeight = 20.sp)

/**
 * An "Add" pill that opens in place into the panel it was all along: a list of [items] growing up and to
 * the right from where the pill sits. It takes the pill's room and no more; the panel is drawn over what is
 * above it and beside it. Choosing one calls [onChoose] with its place in [items] and closes the menu. Put
 * [closesAddMenu] on the screen around it so a press anywhere else closes it. [marked] is the item that is
 * already so, if any.
 */
@Composable
fun AddMenu(items: List<MenuItem>, state: AddMenuState, onChoose: (Int) -> Unit, modifier: Modifier = Modifier, label: String = "Add", marked: Int = -1) {
    val still = rememberStill()
    val model = remember(items.size) { MenuModel(items.size) }
    // The shape changes on every frame of a move, so it is read straight from the model where it is used:
    // [frame] only says "lay out and draw again", and the loop that bumps it runs only while something moves.
    var frame by remember { mutableIntStateOf(0) }
    // The rows are there while the menu is open and on its way shut; shut, there is nothing to find in it.
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(state.open, model) {
        if (state.open) { model.open(); showing = true } else model.close()
        if (still) model.rest()
        frame++
        var last = 0L
        while (!model.resting) {
            withFrameNanos { now ->
                // The first frame has none before it to measure from: it counts as an ordinary one.
                model.tick(if (last == 0L) .016f else (now - last) / 1e9f)
                last = now
            }
            frame++
        }
        if (!state.open) showing = false
    }
    BackHandler(state.open) { state.open = false }
    // Pressed, the pill gives a little before it opens; the outcome does not wait for it.
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val give by animateFloatAsState(if (pressed && !state.open) .94f else 1f, tween(160, easing = Arrive), label = "give")

    Box(
        modifier
            // Over its neighbours, so the panel is drawn over them and takes the presses that land on it.
            .zIndex(1f)
            .layout { measurable, _ ->
                frame.let { }
                val s = model.shape
                val w = lerp(PillW, PanelW, s).roundToPx()
                val h = lerp(PillH, PanelH, s).roundToPx()
                val body = measurable.measure(Constraints.fixed(w, h))
                val slot = PillH.roundToPx()
                layout(PillW.roundToPx(), slot) { body.place(0, slot - h) }
            }
            .onPlaced { state.panel = it }
            .graphicsLayer {
                frame.let { }
                scaleX = give
                scaleY = give
                transformOrigin = TransformOrigin(.5f, .5f)
                shape = RoundedCornerShape(lerp(PillH / 2, 24.dp, model.shape))
                clip = true
            }
            .background(Paper.Well),
    ) {
        if (showing) Column(
            // The rows keep their size and their place at the panel's bottom left; the growing shape uncovers them.
            Modifier.align(Alignment.BottomStart).wrapContentSize(Alignment.BottomStart, unbounded = true).padding(10.dp).width(192.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEachIndexed { i, item ->
                Row(
                    Modifier.fillMaxWidth().height(Paper.Press)
                        .graphicsLayer {
                            frame.let { }
                            alpha = model.alpha(i)
                            translationY = (1f - model.lift(i)) * 6.dp.toPx()
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (i == marked) Paper.Ink.copy(alpha = .08f) else Color.Transparent)
                        .clickable(remember { MutableInteractionSource() }, indication = null, enabled = state.open, role = Role.Button) {
                            onChoose(i)
                            state.open = false
                        }
                        .semantics { selected = i == marked }
                        .testTag(item.tag)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.size(18.dp)) { item.mark(this, Paper.Ink) }
                    Spacer(Modifier.width(12.dp))
                    Text(item.label, style = RowWords, maxLines = 1)
                }
            }
        }
        // The pill's word, where the pill is: the shape's bottom left. Open, it is not there to press.
        Row(
            Modifier.align(Alignment.BottomStart).size(PillW, PillH)
                .graphicsLayer { frame.let { }; alpha = model.pill }
                .clickable(press, indication = null, enabled = !state.open, role = Role.Button, onClickLabel = "Open") { state.open = true },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(16.dp)) { grid(Paper.Ink, 2.2f, 12f, 5f, 12f, 19f, 5f, 12f, 19f, 12f) }
            Spacer(Modifier.width(8.dp))
            Text(label, style = PillWords, maxLines = 1)
        }
    }
}

/** Strokes on a 24 grid, scaled to fill the canvas: [weight] in grid units, each four numbers one line from x, y to x, y. */
fun DrawScope.grid(color: Color, weight: Float, vararg lines: Float) {
    val unit = size.minDimension / 24f
    for (i in lines.indices step 4) {
        drawLine(color, Offset(lines[i] * unit, lines[i + 1] * unit), Offset(lines[i + 2] * unit, lines[i + 3] * unit), weight * unit, StrokeCap.Round)
    }
}
