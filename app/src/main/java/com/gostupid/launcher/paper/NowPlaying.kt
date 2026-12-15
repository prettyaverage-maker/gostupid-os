// Ported from Bencho's "Now playing" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Outfit
import kotlin.math.pow

/** Quart-out: quick off the mark, and landing without ever passing the number it is going to. */
internal val Quart = Easing { t -> 1f - (1f - t).pow(4) }

/** In and out: for the one thing here that leaves a shape as well as arriving at one. */
internal val Swing = Easing { t -> if (t < .5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f }

/**
 * The bar and the player are one object, and one number is its state: [p], 0 the bar, 1 the player. Every
 * position and size is read off it, so nothing can arrive early against anything else. It is eased, not
 * sprung: a spring past the player would take the corner with it, a wobble rather than an opening. A
 * change of mind part way turns it round from where it is, and takes only as long as is left to go.
 */
class NowPlayingModel(open: Boolean = false) {
    var open = open
        private set
    // Seconds since it last opened or closed. A new one is still: nothing to run a frame for.
    private var since = 10f
    private var pFrom = if (open) 1f else 0f
    private var lateFrom = if (open) 1f else 0f

    private val goal get() = if (open) 1f else 0f

    /** 0 the bar, 1 the player, on quart-out over 0.46 seconds. */
    val p: Float get() = along(pFrom, goal, since, OPEN, Quart)

    /**
     * How much is there of what only the player has: the times under the rail and what sits beside the
     * transport. Opening, it waits until the shape has nearly stopped growing (0.26 seconds) and comes in
     * over 0.2; closing, it goes at once, in 0.1.
     */
    val late: Float
        get() = if (open) along(lateFrom, 1f, since - LATE_WAIT, LATE_IN, Ease) else along(lateFrom, 0f, since, LATE_OUT, Ease)

    val resting: Boolean get() = p == goal && late == goal

    fun set(open: Boolean) {
        if (this.open == open) return
        pFrom = p
        lateFrom = late
        this.open = open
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

    companion object {
        /** The board's 460ms for the whole way. */
        const val OPEN = .46f
        const val LATE_WAIT = .26f
        const val LATE_IN = .2f
        const val LATE_OUT = .1f
    }
}

/**
 * Where everything is at [p], in a bar [width] dp wide, in dp. These are the board's numbers, drawn for a bar
 * 358 wide; what depends on the width (where the transport sits, how far the words may run) is worked out
 * from it. Shut and open have the same arrangement, sleeve on the left and words beside it, so the only
 * thing that travels is the transport: from the end of the row to the middle, under everything.
 */
class NowPlayingShape(val p: Float, val width: Float) {
    private fun mix(shut: Float, open: Float) = shut + (open - shut) * p

    val height = mix(SHUT, OPEN)
    /** The sleeve, square: the hinge everything else takes its lead from. */
    val art = mix(48f, 72f)
    /** The sleeve's corner, the same fraction of its side at both ends. */
    val artCorner = art * 16f / 72f
    /** The box's corner is the sleeve's and the margin, so the two curves stay parallel. */
    val corner = artCorner + PAD
    val wordsX = PAD + art + 12f
    /** Shut, the words stop 8 short of the transport; open, at the margin. */
    val wordsWidth = mix(width - PAD - SHUT_ROW - 8f - (PAD + 48f + 12f), width - PAD - (PAD + 72f + 12f))
    /** The title's and the artist's sizes, in sp: the type grows with the sleeve, not on its own. */
    val title = mix(15f, 17f)
    val artist = mix(13f, 14f)
    /** The rail's top: along the foot of the bar, and 22 under the sleeve in the player. */
    val railY = mix(SHUT - PAD - RAIL, PAD + 72f + 22f)
    /** The middle of the transport row. */
    val opsX = mix(width - PAD - SHUT_ROW / 2f, width / 2f)
    val opsY = mix(PAD + 48f / 2f, OPEN - PAD - 56f / 2f)
    /** The buttons either side of play, play itself, and the gap between them. */
    val side = mix(40f, 44f)
    val lead = mix(44f, 56f)
    val gap = mix(2f, 14f)
    /** What a press opens or closes it by: the whole bar shut, the sleeve and words open. */
    val tapX = mix(0f, PAD)
    val tapY = mix(0f, PAD)
    val tapWidth = mix(width, width - PAD * 2f)
    val tapHeight = mix(SHUT, 72f)

    /** Where the middle of the button before play, and of the one after it, are across the bar. */
    val beforeX get() = opsX - lead / 2f - gap - side / 2f
    val afterX get() = opsX + lead / 2f + gap + side / 2f

    companion object {
        /** One margin, both states: the sleeve's inset, the rail's, and the room under the transport. */
        const val PAD = 12f
        const val SHUT = 92f
        /** The sleeve, 22 of gap, the rail, 8, the times, 16, play, and the margin under it. */
        const val OPEN = 213f
        const val RAIL = 3f
        /** The transport row's width on the bar: 40, 2, 44, 2, 40. */
        const val SHUT_ROW = 128f
    }
}

/**
 * Play and pause as one mark: 0 is the pause's two bars, 1 the play's triangle cut down its own middle. The
 * difference between them is where eight points are, so nothing appears and nothing leaves, and there is no
 * frame where the button is in two minds about what it does. It moves in 0.3 seconds, eased in and out.
 */
class PlayMark(playing: Boolean) {
    var playing = playing
        private set
    private var since = 10f
    private var from = if (playing) 0f else 1f

    private val goal get() = if (playing) 0f else 1f

    val shape: Float get() = along(from, goal, since, CHANGE, Swing)

    val resting: Boolean get() = shape == goal

    fun set(playing: Boolean) {
        if (this.playing == playing) return
        from = shape
        this.playing = playing
        since = 0f
    }

    fun tick(seconds: Float): Boolean {
        since += seconds.coerceIn(0f, .05f)
        return !resting
    }

    fun rest() { since = 10f }

    companion object {
        const val CHANGE = .3f
        // Four corners each, x then y on a 24 grid, wound the same way in both shapes or a half would
        // turn inside out on the way across. The play's right half is a triangle: its two right corners meet.
        private val PauseLeft = floatArrayOf(6f, 4f, 10f, 4f, 10f, 20f, 6f, 20f)
        private val PlayLeft = floatArrayOf(6.5f, 4f, 13.25f, 8f, 13.25f, 16f, 6.5f, 20f)
        private val PauseRight = floatArrayOf(14f, 4f, 18f, 4f, 18f, 20f, 14f, 20f)
        private val PlayRight = floatArrayOf(13.25f, 8f, 20f, 12f, 20f, 12f, 13.25f, 16f)

        /** The left half of the mark ([left]) or the right one at [shape]: four corners, x then y. */
        fun half(left: Boolean, shape: Float): FloatArray {
            val a = if (left) PauseLeft else PauseRight
            val b = if (left) PlayLeft else PlayRight
            return FloatArray(8) { a[it] + (b[it] - a[it]) * shape }
        }
    }
}

/** One of the two buttons beside play: what it is called, what it does, and an [icon] for anything but a skip. */
class Beside(val label: String, val icon: ImageVector? = null, val onClick: () -> Unit)

private val Rail = Color(0xFF2B2B2B)
// Made when first drawn, not when the models here are first used: they are the phone's own objects.
private val Grey by lazy { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
private val Back by lazy { PathParser().parsePathString("M19 5v14L8 12z").toPath() }
private val Ahead by lazy { PathParser().parsePathString("M5 5v14l11-7z").toPath() }
private val Clock = Paper.Reading.copy(fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Normal, color = Paper.Grey)

/**
 * What is playing, as a bar that opens in place into the player and folds back as one. Shut, it is a sleeve,
 * the words and the transport in a row, with a rail along its foot; [open], the sleeve grows, the transport
 * moves to the middle under the rail, and the times come in. Pressing the bar (the sleeve and words, once
 * open) calls [onTap]: the screen decides whether that opens it, closes it or goes somewhere.
 *
 * [progress] is how far through it is, 0 to 1. Given [onSeek], the open rail can be pressed or dragged
 * along, and says where to with a share of the whole. [art] is shown in grey; without it the sleeve is a
 * record in dots. [gone] and [left] are the times either side of the rail, [note] a word between them.
 * [start] and [end] sit at the two ends of the open transport row and belong to the player alone.
 */
@Composable
fun NowPlayingBar(
    title: String,
    artist: String,
    playing: Boolean,
    progress: Float,
    onPlay: () -> Unit,
    previous: Beside,
    next: Beside,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    tapLabel: String = if (open) "Collapse the player" else "Open the player",
    art: ImageBitmap? = null,
    gone: String = "",
    left: String = "",
    note: String = "",
    onSeek: ((Float) -> Unit)? = null,
    start: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val still = rememberStill()
    val model = remember { NowPlayingModel(open) }
    val mark = remember { PlayMark(playing) }
    // Everything moves on every frame of an opening, so it is read straight from the models where it is
    // used: [frame] only says "lay out and draw again", and the loop that bumps it runs only while
    // something moves.
    var frame by remember { mutableIntStateOf(0) }
    // What only the player has is there while it is open and while it fades on the way shut.
    var player by remember { mutableStateOf(open) }
    LaunchedEffect(open, playing) {
        model.set(open)
        mark.set(playing)
        if (open) player = true
        if (still) { model.rest(); mark.rest() }
        frame++
        var last = 0L
        while (!model.resting || !mark.resting) {
            withFrameNanos { now ->
                // The first frame has none before it to measure from: it counts as an ordinary one.
                val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                last = now
                model.tick(seconds)
                mark.tick(seconds)
            }
            frame++
        }
        if (!model.open) player = false
    }
    val seek by rememberUpdatedState(onSeek)
    // Where a finger on the rail has it, while it is there; the player hears where on the lift.
    var held by remember { mutableStateOf<Float?>(null) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth.value
        fun now() = frame.let { NowPlayingShape(model.p, width) }
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val h = now().height.dp.roundToPx()
                    val body = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                    layout(body.width, h) { body.place(0, 0) }
                }
                .graphicsLayer {
                    shape = RoundedCornerShape(now().corner.dp)
                    clip = true
                }
                .background(Paper.Card)
                .testTag("now-playing"),
        ) {
            // The hinge: it never fades or swaps, it only grows.
            Box(
                Modifier.spot({ NowPlayingShape.PAD }, { NowPlayingShape.PAD }, { now().art }, { now().art })
                    .graphicsLayer { shape = RoundedCornerShape(now().artCorner.dp); clip = true }
                    .background(Paper.WellHigh),
            ) {
                if (art != null) Image(art, null, contentScale = ContentScale.Crop, colorFilter = Grey, modifier = Modifier.fillMaxSize())
                else Canvas(Modifier.fillMaxSize()) { record() }
            }
            // Beside the sleeve at both ends, and centred by it.
            Column(
                Modifier.spot({ now().wordsX }, { NowPlayingShape.PAD }, { now().wordsWidth }, { now().art }),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                val s = now()
                Text(title, style = Words.copy(fontSize = s.title.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = By.copy(fontSize = s.artist.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The rail, on the bar too: a bar with no sense of how far through it is has lost what a bar is for.
            Canvas(Modifier.spot({ NowPlayingShape.PAD }, { now().railY }, { width - NowPlayingShape.PAD * 2f }, { NowPlayingShape.RAIL })) {
                val r = CornerRadius(size.height / 2f + 1f)
                drawRoundRect(Rail, cornerRadius = r)
                val run = (held ?: progress).coerceIn(0f, 1f) * size.width
                if (run > 0f) drawRoundRect(Paper.Ink, size = Size(run, size.height), cornerRadius = r)
            }
            if (player) Row(
                Modifier.spot({ NowPlayingShape.PAD }, { now().railY + NowPlayingShape.RAIL + 8f }, { width - NowPlayingShape.PAD * 2f }, { 12f })
                    .graphicsLayer { frame.let { }; alpha = model.late },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(gone, style = Clock, maxLines = 1)
                Text(note.uppercase(), style = Paper.Label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Text(left, style = Clock, maxLines = 1)
            }
            // Declared before the transport, so a press that lands on both is the button's.
            Box(
                Modifier.spot({ now().tapX }, { now().tapY }, { now().tapWidth }, { now().tapHeight })
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onTap)
                    .semantics { contentDescription = tapLabel }
                    .testTag("now-playing-tap"),
            )
            if (player && onSeek != null) Box(
                // A band a thumb can find, over the rail and the times, under the sleeve's row.
                Modifier.spot({ NowPlayingShape.PAD }, { now().railY + NowPlayingShape.RAIL / 2f - 22f }, { width - NowPlayingShape.PAD * 2f }, { 44f })
                    .pointerInput(Unit) { detectTapGestures { seek?.invoke((it.x / size.width).coerceIn(0f, 1f)) } }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { held = (it.x / size.width).coerceIn(0f, 1f) },
                            onDragEnd = { held?.let { at -> seek?.invoke(at) }; held = null },
                            onDragCancel = { held = null },
                        ) { change, _ -> change.consume(); held = (change.position.x / size.width).coerceIn(0f, 1f) }
                    }
                    .progressSemantics(progress.coerceIn(0f, 1f))
                    .semantics { contentDescription = "Position"; setProgress { at -> seek?.invoke(at.coerceIn(0f, 1f)); true } }
                    .testTag("now-playing-rail"),
            )
            Transport(previous, Modifier.spot({ now().beforeX - hit(now().side) / 2f }, { now().opsY - 22f }, { hit(now().side) }, { 44f })) { glow ->
                Box(Modifier.size(now().side.dp), contentAlignment = Alignment.Center) {
                    if (previous.icon != null) Icon(previous.icon, null, tint = Paper.Ink, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = glow; scaleY = glow })
                    else Canvas(Modifier.size(18.dp).graphicsLayer { scaleX = glow; scaleY = glow }) { skip(Back, 5f) }
                }
            }
            Box(
                Modifier.spot({ now().opsX - hit(now().lead) / 2f }, { now().opsY - hit(now().lead) / 2f }, { hit(now().lead) }, { hit(now().lead) })
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onPlay)
                    .semantics { contentDescription = if (playing) "Pause" else "Play" }
                    .testTag("now-playing-play"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(now().lead.dp).clip(CircleShape)) {
                    frame.let { }
                    drawCircle(Paper.Ink)
                    playMark(mark.shape, center, 20.dp.toPx())
                }
            }
            Transport(next, Modifier.spot({ now().afterX - hit(now().side) / 2f }, { now().opsY - 22f }, { hit(now().side) }, { 44f })) { glow ->
                Box(Modifier.size(now().side.dp), contentAlignment = Alignment.Center) {
                    if (next.icon != null) Icon(next.icon, null, tint = Paper.Ink, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = glow; scaleY = glow })
                    else Canvas(Modifier.size(18.dp).graphicsLayer { scaleX = glow; scaleY = glow }) { skip(Ahead, 19f) }
                }
            }
            if (player) {
                if (start != null) Box(
                    Modifier.spot({ NowPlayingShape.PAD }, { now().opsY - 22f }, { 44f }, { 44f }).graphicsLayer { frame.let { }; alpha = model.late },
                    contentAlignment = Alignment.Center,
                ) { start() }
                if (end != null) Box(
                    Modifier.spot({ width - NowPlayingShape.PAD - 44f }, { now().opsY - 22f }, { 44f }, { 44f }).graphicsLayer { frame.let { }; alpha = model.late },
                    contentAlignment = Alignment.Center,
                ) { end() }
            }
        }
    }
}

private val Words = Paper.Reading.copy(fontFeatureSettings = null, lineHeight = 1.25.em, letterSpacing = (-.01f).em)
private val By = Paper.Sub.copy(lineHeight = 1.25.em)

/** Anything pressable is at least 44 across, whatever size it is drawn. */
private fun hit(drawn: Float) = maxOf(44f, drawn)

/** A button beside play: drawn without a ground, and giving a little while pressed. */
@Composable
private fun Transport(beside: Beside, modifier: Modifier, mark: @Composable (Float) -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val give by animateFloatAsState(if (pressed) .94f else 1f, tween(160, easing = Arrive), label = "give")
    Box(
        modifier
            .clickable(press, indication = null, role = Role.Button, onClick = beside.onClick)
            .semantics { contentDescription = beside.label },
        contentAlignment = Alignment.Center,
    ) { mark(give) }
}

/**
 * Puts this [x], [y] dp into its parent and makes it [w] by [h] dp, all read again whenever they change. It
 * goes first on a modifier chain, so that what is pressed is where it is drawn.
 */
private fun Modifier.spot(x: () -> Float, y: () -> Float, w: () -> Float, h: () -> Float) = layout { measurable, _ ->
    val body = measurable.measure(Constraints.fixed(w().dp.roundToPx().coerceAtLeast(0), h().dp.roundToPx().coerceAtLeast(0)))
    layout(body.width, body.height) { body.place(x().dp.roundToPx(), y().dp.roundToPx()) }
}

/** The sleeve when there is no art: a record in dots, two grooves and the label's hole. */
private fun DrawScope.record() {
    val side = size.minDimension
    val dot = 2.dp.toPx()
    // The same count of dots at every size, so the grooves grow with the sleeve rather than gaining dots.
    dotRing(center, side * .4f - dot / 2f, 36, dot, Paper.Ink)
    dotRing(center, side * .23f - dot / 2f, 20, dot, Paper.Ink.copy(alpha = .5f))
    drawCircle(Paper.Ink, side * .06f)
}

/** A skip, on a 24 grid scaled to fill the canvas: the triangle, and its bar at [bar] across. */
private fun DrawScope.skip(triangle: Path, bar: Float) {
    val unit = size.minDimension / 24f
    withTransform({ scale(unit, unit, Offset.Zero) }) {
        drawPath(triangle, Paper.Ink)
        drawPath(triangle, Paper.Ink, style = Stroke(2f, join = StrokeJoin.Round))
        drawLine(Paper.Ink, Offset(bar, 5f), Offset(bar, 19f), 2f, StrokeCap.Round)
    }
}

/** The play mark at [shape], [across] wide about [middle], on what is under it. */
private fun DrawScope.playMark(shape: Float, middle: Offset, across: Float) {
    val unit = across / 24f
    for (left in listOf(true, false)) {
        val q = PlayMark.half(left, shape)
        val path = Path().apply {
            moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close()
        }
        withTransform({
            translate(middle.x - 12f * unit, middle.y - 12f * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            // Filled, and stroked with a round join: that is where the softened corners come from.
            drawPath(path, Paper.OnInk)
            drawPath(path, Paper.OnInk, style = Stroke(2f, join = StrokeJoin.Round))
        }
    }
}
