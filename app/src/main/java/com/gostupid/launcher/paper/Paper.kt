package com.gostupid.launcher.paper

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import kotlin.math.cos
import kotlin.math.sin

// A line of text is exactly its line height with the letters in the middle of it, as on the boards.
private val Boxed = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun type(face: FontFamily, size: Int, line: Int, spacing: Float, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = face, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em, color = color, lineHeightStyle = Boxed)

/** Paper and dots: the look every screen shares, in numbers. */
object Paper {
    val Ground = Color(0xFF000000)
    /** A card on the ground, and the two wells that can sit in one. */
    val Card = Color(0xFF111111)
    val Well = Color(0xFF161616)
    val WellHigh = Color(0xFF1C1C1C)
    val Ink = Color(0xFFF4F4F4)
    val Grey = Color(0xFF8C8C8C)
    /** The hairline's colour. Inside cards only: the page itself keeps no dividing lines. */
    val Rule = Color(0xFF262626)
    /** Marks that are there but not lit: an unfilled bar, an empty hour. */
    val Faint = Color(0xFF454545)
    /** For "waiting" and END CALL only. */
    val Red = Color(0xFFFF453A)
    /** What is written on ink, or on red. */
    val OnInk = Color(0xFF0C0C0C)

    val Corner = 28.dp
    val Pad = 20.dp
    /** Anything pressable is at least this high. */
    val Press = 44.dp

    /** A card's title. */
    val Title = type(Outfit, 36, 40, -.03f, Ink, FontWeight.Medium)
    /** A smaller title, for a card that is mostly a picture. */
    val Heading = type(Outfit, 28, 32, -.03f, Ink, FontWeight.Medium)
    /** The quiet line under a title. */
    val Sub = type(Outfit, 16, 22, 0f, Grey)
    /** A number or a word standing as a reading. */
    val Figure = type(Outfit, 24, 28, -.02f, Ink)
    /** A small reading beside a control. */
    val Reading = type(Outfit, 15, 18, 0f, Ink, FontWeight.Medium).copy(fontFeatureSettings = "tnum")
    /** Small capitals: a card's header, the name of a control. */
    val Label = type(Mono, 10, 15, .14f, Grey)
    /** Small capitals in a table. */
    val Cell = type(Mono, 10, 14, .12f, Ink)
    /** The smallest capitals: the marks along a chart. */
    val Mark = type(Mono, 9, 12, .1f, Grey)
    /** A word you press. */
    val Word = type(Mono, 13, 16, .2f, Ink, FontWeight.Medium)
    /** A number you press to turn to a page. */
    val Tab = type(Mono, 11, 16, .14f, Ink, FontWeight.Medium)
}

/**
 * A card: near-black on black with round corners, its parts 14dp apart unless told another [gap]. A
 * [footer] (the card's actions) keeps to the bottom edge when the card is made taller than its parts.
 */
@Composable
fun PaperCard(modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null, gap: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val card = modifier.fillMaxWidth().background(Paper.Card, RoundedCornerShape(Paper.Corner)).padding(Paper.Pad)
    val parts = Arrangement.spacedBy(gap)
    if (footer == null) Column(card, verticalArrangement = parts, content = content)
    else Column(card, verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = parts, content = content)
        Box(Modifier.padding(top = gap)) { footer() }
    }
}

/**
 * The line at the top of a card: [left] and [right] in small capitals. Given a [light] (the red one),
 * the light takes the left and both labels stack on the right. [bright] writes the right one in ink,
 * for a reading that is live (a call's running time).
 */
@Composable
fun CardHeader(left: String, right: String, modifier: Modifier = Modifier, light: (@Composable () -> Unit)? = null, bright: Boolean = false) {
    val reading = if (bright) Paper.Label.copy(color = Paper.Ink) else Paper.Label
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (light != null) {
            light()
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (left.isNotEmpty()) Text(left.uppercase(), style = Paper.Label, maxLines = 1)
                Text(right.uppercase(), style = reading, maxLines = 1)
            }
        } else {
            Text(left.uppercase(), style = Paper.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(right.uppercase(), style = reading, maxLines = 1)
        }
    }
}

/** One line of a [Table]: a key, and its value in words or, given [content], drawn in their place. */
data class Field(val key: String, val value: String = "", val content: (@Composable () -> Unit)? = null)

/** A two-column table in small capitals: grey keys in a column [keyWidth] wide, values in ink. */
@Composable
fun Table(fields: List<Field>, modifier: Modifier = Modifier, keyWidth: Dp = 96.dp) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        fields.forEach { field ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(field.key.uppercase(), style = Paper.Cell.copy(color = Paper.Grey), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(keyWidth))
                Box(Modifier.weight(1f)) {
                    field.content?.invoke() ?: Text(field.value.uppercase(), style = Paper.Cell, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A hairline between the parts of a card. */
@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Paper.Rule))

/**
 * The one red light: something is waiting. A soft disc [size] across, breathing gently unless told not
 * to (keep [breathing] off while it can't be seen). It is drawn with a gradient, not a blur. Its glow
 * runs a little past the box it is laid out in. [strength] dims the whole of it.
 */
@Composable
fun RedLight(modifier: Modifier = Modifier, size: Dp = 24.dp, strength: Float = 1f, breathing: Boolean = true) {
    // The board's breath: down to a little over half and back, 3.2 seconds in all, easing both ways.
    val breath = if (!breathing) null else rememberInfiniteTransition(label = "light").animateFloat(
        1f, .55f, infiniteRepeatable(tween(1600, easing = CubicBezierEasing(.42f, 0f, .58f, 1f)), RepeatMode.Reverse), label = "breath",
    )
    Spacer(
        // Laid out as the disc, drawn in a layer of its own that takes in the glow: a breath then redraws
        // this much of the screen and no more.
        modifier.size(size).wrapContentSize(unbounded = true).size(size * (22f / 12f)).graphicsLayer { clip = true }.drawWithCache {
            // What a disc looks like under the board's blur: nearly full at the heart, half at its own
            // edge (12 parts of the 22 drawn), gone at not quite twice its radius.
            val reach = this.size.minDimension / 2f
            if (reach <= 0f) return@drawWithCache onDrawBehind { }
            val glow = Brush.radialGradient(
                0f to Paper.Red.copy(alpha = .94f), .27f to Paper.Red.copy(alpha = .9f), .545f to Paper.Red.copy(alpha = .5f),
                .77f to Paper.Red.copy(alpha = .16f), 1f to Paper.Red.copy(alpha = 0f),
                center = this.size.center, radius = reach,
            )
            onDrawBehind { drawCircle(glow, reach, alpha = ((breath?.value ?: 1f) * strength).coerceIn(0f, 1f)) }
        },
    )
}

/** The boards' curve for things that open in place: quick off the mark, landing without passing where it is going. */
internal val Arrive = CubicBezierEasing(.22f, 1f, .36f, 1f)
/** The web's plain "ease", which the boards fade with. */
internal val Ease = CubicBezierEasing(.25f, .1f, .25f, 1f)

/**
 * From [from] to [to] along [curve], [t] seconds in: [seconds] for the whole way between nought and one, and
 * that share of it for part of the way, so a change of mind part way takes only as long as is left to go.
 */
internal fun along(from: Float, to: Float, t: Float, seconds: Float, curve: androidx.compose.animation.core.Easing): Float {
    val span = seconds * kotlin.math.abs(to - from)
    if (span <= 0f || t >= span) return to
    if (t <= 0f) return from
    return from + (to - from) * curve.transform(t / span)
}

/** True while "remove animations" is on in Android's accessibility settings: then nothing here moves by itself. */
@Composable
fun rememberStill(): Boolean {
    val context = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Where a dot sits on a ring: [degrees] round from three o'clock, clockwise. */
fun ringPoint(center: Offset, radius: Float, degrees: Float): Offset {
    val a = Math.toRadians(degrees.toDouble())
    return Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
}

/** Draws [count] round dots, each [dot] across, evenly round a circle; [turn] degrees moves them all round. */
fun DrawScope.dotRing(center: Offset, radius: Float, count: Int, dot: Float, color: Color, turn: Float = 0f) {
    for (i in 0 until count) drawCircle(color, dot / 2f, ringPoint(center, radius, turn + i * 360f / count))
}

/** A ring of round dots that fills its box. Animate [turn] to make it go round. */
@Composable
fun DotRing(count: Int, modifier: Modifier = Modifier, dot: Dp = 2.dp, color: Color = Paper.Ink, turn: Float = 0f) =
    Canvas(modifier) { dotRing(center, (size.minDimension - dot.toPx()) / 2f, count, dot.toPx(), color, turn) }
