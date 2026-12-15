// Ported from Bencho's "Huddle" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot

/** A face is this many dots across, and as many down. */
const val FACE = 9

/**
 * The face of a name: 9 x 9 dots in a disc, row by row, each 2, 4, 6 or 8 tenths of its cell across, or
 * 0 outside the disc. It is made from a hash of the name, so a name always has the same face, and its
 * left half is its right half mirrored, as a face is. People are drawn this way: there are no photos.
 */
fun faceDots(name: String): IntArray {
    // FNV-1a over the name's characters.
    var h = 0x811C9DC5.toInt()
    for (c in name) h = (h xor c.code) * 16777619
    return IntArray(FACE * FACE) { cell ->
        val i = cell % FACE
        val j = cell / FACE
        val m = minOf(i, FACE - 1 - i)
        // Nothing further than 4.4 cells from the middle: that is what makes the square a disc.
        if (hypot(i - 4.0, j - 4.0) > 4.4) 0
        else 2 + 2 * (((h ushr ((j * 5 + m) % 29)) xor (h ushr ((m * 7 + j * 3) % 31))) and 3)
    }
}

private val InOut = CubicBezierEasing(.42f, 0f, .58f, 1f)

/** How swollen a dot is at [phase] (0 to 1) of a ripple: none, all the way at the half, none again, easing both ways. */
internal fun ripple(phase: Float): Float = InOut.transform(if (phase < .5f) phase * 2f else (1f - phase) * 2f)

/**
 * [name]'s face in dots, [size] across. It can move: [ringing] sends a ripple through it from the rim
 * while a call rings, [talking] sends one across it. Nothing in the app sets [talking] from sound,
 * because nothing listens to a call.
 */
@Composable
fun DotFace(name: String, modifier: Modifier = Modifier, size: Dp = 90.dp, color: Color = Paper.Ink, talking: Boolean = false, ringing: Boolean = false) {
    val dots = remember(name) { faceDots(name) }
    val still = rememberStill()
    // The ripple's clock. While it is under nought the face is at rest, and is not drawn again.
    var time by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(talking, ringing, still) {
        time = -1L
        if (still || !(talking || ringing)) return@LaunchedEffect
        val began = withInfiniteAnimationFrameMillis { it }
        while (true) time = withInfiniteAnimationFrameMillis { it } - began
    }
    Canvas(modifier.size(size)) {
        val cell = this.size.minDimension / FACE
        val t = time
        for (j in 0 until FACE) for (i in 0 until FACE) {
            val dot = dots[j * FACE + i]
            if (dot == 0) continue
            val swell = when {
                t < 0 -> 1f
                // Ringing: 1.6 seconds, half as big again, a dot 180ms ahead for each cell it is from the middle.
                ringing -> 1f + .5f * ripple((t + hypot(i - 4f, j - 4f) * 180f) % 1600f / 1600f)
                // Talking: 1.1 seconds, to 1.6 times, each column 90ms ahead of the one before.
                else -> 1f + .6f * ripple((t + i * 90f) % 1100f / 1100f)
            }
            drawCircle(color, dot / 20f * cell * swell, Offset((i + .5f) * cell, (j + .5f) * cell))
        }
    }
}

/**
 * Someone in a [Room]. Their [name] draws their face; [id] tells them apart when two share a name.
 * A [note] is written under them in small capitals ("on hold"). [dim] quietens their face and name;
 * [ringing] and [talking] move the face, as [DotFace] says.
 */
data class Guest(val name: String, val id: Any = name, val note: String = "", val dim: Boolean = false, val ringing: Boolean = false, val talking: Boolean = false) {
    /** What is written under the face: a first name, or the last four figures of a number. */
    val label: String
        get() = if (name.any { it.isLetter() }) name.trim().substringBefore(' ') else name.filter { it.isDigit() }.let { if (it.length > 4) "…" + it.takeLast(4) else name.trim() }
}

/**
 * How far apart [count] people stand in a room [width] dp wide, and how big they are drawn. The board's
 * numbers: two stand 124 apart at full size, three 102 apart at 0.86. More than fit share the room there is.
 */
internal fun roomPlaces(count: Int, width: Float): Pair<Float, Float> {
    val (apart, size) = if (count <= 2) 124f to 1f else 102f to .86f
    val gap = minOf(apart, width / count.coerceAtLeast(1))
    // A person is 96 wide; at 106 apart there are ten between neighbours.
    return gap to minOf(size, gap / 106f)
}

/**
 * Where everyone in a room stands. The row lays itself out and each person moves to their own new place,
 * so someone joining is not a person being placed: it is the others moving over on a spring and one
 * growing into the gap they leave, and someone leaving is the same thing backwards.
 */
class RoomModel {
    /** One person's place. [x] is how far their middle is from the room's, in dp. */
    class Seat internal constructor(val id: Any, guest: Guest) {
        var guest = guest
            internal set
        var x = 0f
            internal set
        var scale = 1f
            internal set
        /** How much of them is there: 0 as they arrive, 1 once in, back to 0 as they go. */
        var alpha = 1f
            internal set
        /** How lit their face and name are: 1, or 0.45 when dimmed. */
        var shade = 1f
            internal set
        /** False once they have left and are only fading out. */
        var here = true
            internal set
        internal var toX = 0f
        internal var toScale = 1f
        internal var vx = 0f
        internal var vs = 0f
        internal val toShade get() = if (guest.dim) DIM else 1f
        internal val resting get() = here && x == toX && scale == toScale && alpha == 1f && shade == toShade
    }

    /** Everyone drawn: those in the room in their order, then anyone still on their way out. */
    var seats: List<Seat> = emptyList()
        private set

    /**
     * Who is in the room now, and how wide it is in dp. True if anything has to move for it. The first
     * people in an empty room are simply there.
     */
    fun set(people: List<Guest>, width: Float): Boolean {
        val empty = seats.isEmpty()
        val (apart, size) = roomPlaces(people.size, width)
        val known = seats.associateBy { it.id }
        val staying = people.mapIndexed { i, guest ->
            val to = (i - (people.size - 1) / 2f) * apart
            val seat = known[guest.id] ?: Seat(guest.id, guest).apply {
                // Someone new stands in their place from the start and grows into it from 0.4.
                x = to
                scale = if (empty) size else SMALL
                alpha = if (empty) 1f else 0f
                shade = if (guest.dim) DIM else 1f
            }
            seat.apply { this.guest = guest; here = true; toX = to; toScale = size }
        }
        val leaving = seats.filter { seat -> staying.none { it === seat } }.onEach { it.here = false }
        seats = staying + leaving
        return seats.any { !it.resting }
    }

    /** One frame, [seconds] long. False once everyone is where they belong, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        // A stalled frame counts as a twentieth of a second at most, taken in steps short enough to keep the springs true.
        var left = seconds.coerceIn(0f, .05f)
        while (left > 0f) {
            val h = minOf(left, .004f)
            left -= h
            seats.forEach { it.step(h) }
        }
        if (seats.any { !it.here && it.alpha == 0f }) seats = seats.filter { it.here || it.alpha > 0f }
        return seats.any { !it.resting }
    }

    /** Puts everyone where they belong at once, for a phone that has asked for no animations. */
    fun rest() {
        seats = seats.filter { it.here }.onEach { it.x = it.toX; it.scale = it.toScale; it.alpha = 1f; it.shade = it.toShade; it.vx = 0f; it.vs = 0f }
    }

    private fun Seat.step(h: Float) {
        // The block's own spring moves the row over: stiffness 500, damping 18, so it arrives a little past and comes back.
        vx += (-STIFF * (x - toX) - DAMP * vx) * h
        x += vx * h
        if (abs(x - toX) < .05f && abs(vx) < 1f) { x = toX; vx = 0f }
        if (here) {
            vs += (-STIFF * (scale - toScale) - DAMP * vs) * h
            scale += vs * h
            if (abs(scale - toScale) < .0005f && abs(vs) < .01f) { scale = toScale; vs = 0f }
            // Seen within a fifth of a second.
            alpha = minOf(1f, alpha + h / .2f)
        } else {
            // Gone in 0.16 seconds, shrinking back to 0.4 as they fade.
            val remaining = alpha * .16f
            scale += (SMALL - scale) * minOf(1f, h / remaining.coerceAtLeast(h))
            alpha = maxOf(0f, alpha - h / .16f)
        }
        // Dimming and brightening take a fifth of a second.
        val change = h * (1f - DIM) / .2f
        shade = if (shade < toShade) minOf(toShade, shade + change) else maxOf(toShade, shade - change)
    }

    private companion object {
        const val STIFF = 500f
        const val DAMP = 18f
        /** The size someone arrives at and leaves by. */
        const val SMALL = .4f
        /** A muted "You", or someone on hold. */
        const val DIM = .45f
    }
}

private val Name = Paper.Sub.copy(fontWeight = FontWeight.Medium, lineHeight = 20.sp)

/**
 * The people in a call, in a row: each a face in dots with their first name under it. When [people]
 * changes, the ones who stay move over and the newcomer grows into the gap, or the gap closes behind
 * someone who has gone.
 */
@Composable
fun Room(people: List<Guest>, modifier: Modifier = Modifier) {
    val still = rememberStill()
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 136.dp), contentAlignment = Alignment.TopCenter) {
        val width = maxWidth.value
        val model = remember { RoomModel().apply { set(people, width) } }
        var seats by remember { mutableStateOf(model.seats) }
        // Places change on every frame of a move, so they are read straight from the model where they are
        // used: [frame] only says "place them again", and the loop that bumps it runs only while someone moves.
        var frame by remember { mutableIntStateOf(0) }
        LaunchedEffect(people, width) {
            var live = model.set(people, width)
            if (still) { model.rest(); live = false }
            seats = model.seats
            frame++
            var last = 0L
            while (live) {
                live = withFrameNanos { now ->
                    // The first frame has none before it to measure from: it counts as an ordinary one.
                    val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                    last = now
                    model.tick(seconds)
                }
                seats = model.seats
                frame++
            }
        }
        seats.forEach { seat ->
            key(seat.id) {
                // Someone on their way out is no longer in [people]: they keep the look they left with.
                val guest = people.firstOrNull { it.id == seat.id } ?: seat.guest
                Column(
                    Modifier.width(96.dp)
                        .graphicsLayer {
                            frame.let { }
                            translationX = seat.x.dp.toPx()
                            scaleX = seat.scale
                            scaleY = seat.scale
                            alpha = seat.alpha
                            // They grow and shrink about the middle of the face and name, as on the board.
                            transformOrigin = TransformOrigin(.5f, 60.dp.toPx() / size.height.coerceAtLeast(1f))
                        }
                        .clearAndSetSemantics { contentDescription = listOf(guest.name, guest.note).filter { it.isNotEmpty() }.joinToString(", ") },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.graphicsLayer { frame.let { }; alpha = seat.shade },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DotFace(guest.name, talking = guest.talking, ringing = guest.ringing)
                        Text(guest.label, style = if (guest.talking) Name.copy(color = Paper.Ink) else Name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // Said at full strength, so a dimmed person's reason can still be read.
                    if (guest.note.isNotEmpty()) Text(guest.note.uppercase(), style = Paper.Mark, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}
