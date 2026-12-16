package com.gostupid.launcher.paper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The window a fold leaves in its cover: its four edges and its corner, in dp. */
data class FoldWindow(val left: Float, val top: Float, val right: Float, val bottom: Float, val corner: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

/** The window [p] of the way from [shut] to [open]: every edge and the corner move on the one number. */
fun foldWindow(p: Float, shut: FoldWindow, open: FoldWindow): FoldWindow {
    fun mix(a: Float, b: Float) = a + (b - a) * p
    return FoldWindow(mix(shut.left, open.left), mix(shut.top, open.top), mix(shut.right, open.right), mix(shut.bottom, open.bottom), mix(shut.corner, open.corner))
}

/** Unfolded, the window is the whole place, with a card's corners. */
fun unfoldedWindow(width: Float, height: Float) = FoldWindow(0f, 0f, width, height, Paper.Corner.value)

/**
 * Folded, the window is the picture on a card: the card 300dp wide where there is room for it, standing a
 * little above the middle, with its flap above the window and its two lines of words below.
 */
fun foldedWindow(width: Float, height: Float): FoldWindow {
    val card = minOf(Folded.CARD, width - 2 * Folded.MARGIN).coerceAtLeast(2 * Folded.SIDE + 1f)
    val w = card - 2 * Folded.SIDE
    val h = minOf(Folded.WINDOW, (height - Folded.ABOVE - Folded.BELOW - Folded.HINT).coerceAtLeast(1f))
    val whole = Folded.ABOVE + h + Folded.BELOW + Folded.HINT
    val top = ((height - whole) * .4f).coerceAtLeast(0f) + Folded.ABOVE
    val left = (width - w) / 2f
    return FoldWindow(left, top, left + w, top + h, Folded.CORNER)
}

/** The folded card's measures, in dp. */
internal object Folded {
    const val CARD = 300f
    const val MARGIN = 24f
    const val SIDE = 22f
    const val WINDOW = 150f
    /** The flap, and the card's own edge above the window. */
    const val FLAP = 44f
    const val ABOVE = FLAP + 16f
    /** The two lines of words and the card's edge below it. */
    const val BELOW = 10f + 26f + 2f + 18f + 20f
    /** The line under the card saying what a tap does. */
    const val HINT = 18f + 18f
    const val CORNER = 4f
    const val CARD_CORNER = 10f
}

/**
 * A fold, as one number: 0 folded to a card, 1 open, on quart-out over 0.46 seconds, never past either end.
 * What it decides happens at once (the thing under it takes touches from the moment it is told to open, and
 * none from the moment it is told to fold); the travelling is only the report of it.
 */
class FoldModel(open: Boolean = false) {
    var open = open
        private set
    private var since = 10f
    private var from = if (open) 1f else 0f
    private val goal get() = if (open) 1f else 0f

    val p: Float get() = along(from, goal, since, SECONDS, Quart)

    /** How much of the folded card is there: gone a third of the way open. */
    val card: Float get() = (1f - p * 3f).coerceIn(0f, 1f)

    /** How much is there of what rides on the open map: it comes over the second half of the way. */
    val riding: Float get() = ((p - .5f) * 2f).coerceIn(0f, 1f)

    /** Folded, or folding: what is under it takes no touches. */
    val blocks: Boolean get() = !open

    val resting: Boolean get() = p == goal

    fun set(open: Boolean) {
        if (this.open == open) return
        from = p
        this.open = open
        since = 0f
    }

    /** One frame, [seconds] long. False once it is where it is going, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        since += seconds.coerceIn(0f, .05f)
        return !resting
    }

    /** Where it is going at once, for a phone that has asked for no animations. */
    fun rest() { since = 10f }

    companion object {
        /** The board's curve takes about this long for the whole way. */
        const val SECONDS = .46f
    }
}

private val CardBody = Color(0xFF1A1A1A)
private val CardFlap = Color(0xFF141414)

/**
 * Something live and full-size ([under]) that folds away to a card and unfolds from it. Nothing under it is
 * resized or redrawn for the fold: a black cover lies above it with a card-shaped window, and the window's
 * edges and corners travel between the card's picture and the whole place. Folded, the card carries [title]
 * and [line], a tap on it unfolds ([onUnfold]), and nothing under the cover can be touched. What rides on
 * the open thing ([over]) goes with the fold and comes back with it.
 */
@Composable
fun Fold(
    open: Boolean,
    title: String,
    line: String,
    onUnfold: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Unfold",
    hint: String = "Tap to unfold it",
    under: @Composable () -> Unit,
    over: @Composable BoxScope.() -> Unit,
) {
    val still = rememberStill()
    val model = remember { FoldModel(open) }
    // The window moves on every frame of a fold, so it is read straight from the model where it is drawn:
    // [frame] only says "draw again", and the loop that bumps it runs only while the fold is moving.
    var frame by remember { mutableIntStateOf(0) }
    // The card's words are there while it is folded and while it fades on the way open.
    var card by remember { mutableStateOf(!open) }
    LaunchedEffect(open) {
        model.set(open)
        if (!open) card = true
        if (still) model.rest()
        frame++
        var last = 0L
        while (!model.resting) {
            withFrameNanos { now ->
                val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                last = now
                model.tick(seconds)
            }
            frame++
        }
        if (model.open) card = false
    }

    BoxWithConstraints(modifier) {
        val w = maxWidth.value
        val h = maxHeight.value
        val shut = remember(w, h) { foldedWindow(w, h) }
        val wide = remember(w, h) { unfoldedWindow(w, h) }
        fun window() = frame.let { foldWindow(model.p, shut, wide) }

        under()
        Box(Modifier.fillMaxSize().graphicsLayer {
            frame.let { }
            alpha = model.riding
            translationY = (1f - model.riding) * 24.dp.toPx()
        }, content = over)

        Canvas(Modifier.fillMaxSize()) {
            val win = window()
            val dp = density
            val hole = RoundRect(Rect(win.left * dp, win.top * dp, win.right * dp, win.bottom * dp), CornerRadius(win.corner * dp))
            // Open and still, only the slivers outside its four corners are left of the cover.
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(hole) }, Paper.Ground)
            val there = model.card
            if (there <= 0f) return@Canvas
            // The card keeps its margins round the window as the window grows, and fades as it goes.
            val card = Rect((win.left - Folded.SIDE) * dp, (win.top - Folded.ABOVE) * dp, (win.right + Folded.SIDE) * dp, (win.bottom + Folded.BELOW) * dp)
            val corner = CornerRadius(Folded.CARD_CORNER * dp)
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRoundRect(RoundRect(card, corner)); addRoundRect(hole) }, CardBody, alpha = there)
            // The flap: the card's top edge, a shade darker and dotted, as paper folded over.
            val flap = Rect(card.left, card.top, card.right, card.top + Folded.FLAP * dp)
            clipRect(flap.left, flap.top, flap.right, flap.bottom) {
                drawRoundRect(CardFlap, card.topLeft, Size(card.width, card.height), corner, alpha = there)
                val step = 4f * dp
                var y = flap.top + step / 2f
                while (y < flap.bottom) {
                    var x = flap.left + step / 2f
                    while (x < flap.right) { drawCircle(Paper.Ink, .7f * dp, Offset(x, y), alpha = .1f * there); x += step }
                    y += step
                }
            }
        }

        // The card's words follow the window's bottom edge.
        if (card) Column(
            Modifier
                .offset { window().let { IntOffset((it.left * density).toInt(), ((it.bottom + 10f) * density).toInt()) } }
                .width((shut.width).dp)
                .graphicsLayer { frame.let { }; alpha = model.card },
        ) {
            Text(title, style = Paper.Figure.copy(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, style = Paper.Sub.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.em), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (card) Text(
            hint, style = Paper.Sub.copy(fontSize = 13.sp, lineHeight = 18.sp), textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.align(Alignment.TopCenter)
                .offset { IntOffset(0, ((window().bottom + Folded.BELOW + 18f) * density).toInt()) }
                .graphicsLayer { frame.let { }; alpha = model.card },
        )

        if (!open) Box(
            // Folded, every touch stops here: nothing reaches what is under the cover.
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }.testTag("fold-cover"),
        ) {
            Box(
                Modifier
                    .offset((shut.left - Folded.SIDE).dp, (shut.top - Folded.ABOVE).dp)
                    .size((shut.width + 2 * Folded.SIDE).dp, (shut.height + Folded.ABOVE + Folded.BELOW).dp),
            ) {
                Box(
                    Modifier.matchParentSize()
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onUnfold)
                        .semantics { contentDescription = label }
                        .testTag("fold-card"),
                )
            }
        }
    }
}
