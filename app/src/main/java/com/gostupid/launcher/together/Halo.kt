package com.gostupid.launcher.together

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.dotRing
import com.gostupid.launcher.paper.ringPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Things the halo around the camera hole reacts to. */
enum class HaloEvent { Incoming, Type, Open, Close, Call, Hangup, Sent, Shutter, SwipeForward, SwipeBack, Tick, Absorb, Swallow }

/** Fire-and-forget: anything in the app can make the halo react. */
object Halo {
    val events = MutableSharedFlow<HaloEvent>(extraBufferCapacity = 16)
    fun emit(event: HaloEvent) { events.tryEmit(event) }
}

/** Where the camera hole is, in this window's pixels. Falls back to the Nothing Phone (1)'s top-left hole. */
data class Hole(val center: Offset, val radius: Float)

/** Lets a test (or a preview) say where the camera hole is, since only a real screen has one. */
object HoleOverride { var hole: Hole? by mutableStateOf(null) }

@Composable
fun rememberHole(): Hole {
    val view = LocalView.current
    val density = LocalDensity.current
    val fallback = with(density) { Hole(Offset(30.5.dp.toPx(), 27.5.dp.toPx()), 8.5.dp.toPx()) }
    var hole by remember { mutableStateOf(fallback) }
    LaunchedEffect(view) {
        // Insets can arrive after the first layout pass; try for a moment.
        repeat(20) {
            measureHole(view)?.let { hole = it; return@LaunchedEffect }
            delay(50)
        }
    }
    return HoleOverride.hole ?: hole
}

/**
 * Whether the camera hole sits in the middle of the top edge instead of a corner. A corner hole has
 * the top line beside it; a middle one has the clock and battery either side of it and the line
 * centred underneath.
 */
@Composable
fun holeIsCentred(hole: Hole = rememberHole()): Boolean {
    val width = with(LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    return holeIsCentred(hole, width)
}

fun holeIsCentred(hole: Hole, screenWidthPx: Float): Boolean = screenWidthPx > 0 && kotlin.math.abs(hole.center.x - screenWidthPx / 2f) < screenWidthPx * .18f

/** How far past the hole's edge a line beside it starts, clear of the rings: the outer one's dots reach 15dp. */
val BesideHole = 24.dp

// The rings, measured from the hole's edge as the boards draw them: an outer one that is always there
// and an inner one that lights for what happens.
private val OuterGap = 14.dp
private val InnerGap = 6.75.dp
private const val OUTER_DOTS = 36
private const val INNER_DOTS = 32
/** The widest a ripple grows, in inner rings: a call ringing out. */
private const val FARTHEST = 4.2f

/** Where the rings have turned to after [ms] at rest: the outer one once round in 40 seconds, the inner the other way in 64. */
internal fun haloTurn(ms: Long): Pair<Float, Float> = (ms % 40_000) * 360f / 40_000 to -((ms % 64_000) * 360f / 64_000)

/**
 * How brightly an arc lights a dot at [degrees]: 1 well inside the [sweep] degrees after [start], 0 well
 * outside, easing over [soft] degrees at each end so a dot never blinks as an arc passes, opens or closes.
 */
internal fun arcWeight(degrees: Float, start: Float, sweep: Float, soft: Float = 10f): Float {
    if (sweep >= 360f) return 1f
    if (sweep <= 0f) return 0f
    val along = ((degrees - start) % 360f + 360f) % 360f
    // How deep inside the arc the dot is; outside it, how far to the nearer end, as a negative.
    val depth = if (along <= sweep) minOf(along, sweep - along) else -minOf(along - sweep, 360f - along)
    val inArc = ((depth + soft / 2f) / soft).coerceIn(0f, 1f) * (sweep / soft).coerceAtMost(1f)
    // An arc that has all but closed the circle lights the last gap too.
    return 1f - (1f - inArc) * ((360f - sweep) / soft).coerceAtMost(1f)
}

/**
 * The hole's exact centre and size. The cutout path is the hole itself; the bounding rect can be
 * padded and off-centre, so it's only the fallback. Both are in display pixels, so they're moved
 * into this view's coordinates.
 */
internal fun measureHole(view: android.view.View): Hole? {
    val cutout = view.display?.cutout ?: view.rootWindowInsets?.displayCutout ?: return null
    val onScreen = IntArray(2).also { view.getLocationOnScreen(it) }
    val bounds = android.graphics.RectF()
    val path = runCatching { cutout.cutoutPath }.getOrNull()
    path?.computeBounds(bounds, true)
    if (path == null || bounds.isEmpty) {
        val rect = cutout.boundingRects.minByOrNull { it.top } ?: return null
        if (rect.isEmpty) return null
        bounds.set(rect)
    }
    return Hole(Offset(bounds.centerX() - onScreen[0], bounds.centerY() - onScreen[1]), minOf(bounds.width(), bounds.height()) / 2f)
}

internal class Ripple(val to: Float, val progress: Animatable<Float, *>)

/** Animation state for the halo: one arc plus outward ripples. */
internal class HaloState(private val scope: CoroutineScope) {
    val start = Animatable(-90f)
    val sweep = Animatable(360f)
    val alpha = Animatable(0f)
    val scale = Animatable(1f)
    val ripples = mutableStateListOf<Ripple>()
    private var job: Job? = null

    private val snappy = CubicBezierEasing(.2f, .8f, .2f, 1f)
    private val out = CubicBezierEasing(.15f, .7f, .3f, 1f)

    fun ripple(ms: Int, to: Float) {
        val r = Ripple(to, Animatable(0f))
        ripples += r
        scope.launch { r.progress.animateTo(1f, tween(ms, easing = out)); ripples -= r }
    }

    private suspend fun reset(sweepTo: Float = 360f) {
        start.snapTo(-90f); sweep.snapTo(sweepTo); scale.snapTo(1f)
    }

    /** Resting: a slow breath while something needs you, dark otherwise. */
    suspend fun settle(breathing: Boolean) {
        reset()
        if (!breathing) { alpha.animateTo(0f, tween(300)); return }
        while (true) {
            alpha.animateTo(.55f, tween(1800, easing = FastOutSlowInEasing))
            alpha.animateTo(.08f, tween(1800, easing = FastOutSlowInEasing))
        }
    }

    fun play(event: HaloEvent, breathing: () -> Boolean) {
        job?.cancel()
        job = scope.launch {
            when (event) {
                HaloEvent.Incoming -> {
                    reset()
                    listOf(0L, 180L, 360L).forEach { d -> launch { delay(d); ripple(900, 4f) } }
                    alpha.snapTo(0f); alpha.animateTo(1f, tween(300)); alpha.animateTo(.3f, tween(600))
                }
                HaloEvent.Type -> {
                    sweep.snapTo(72f); scale.snapTo(1f); alpha.snapTo(1f)
                    start.animateTo(start.value + 55f, tween(240, easing = snappy))
                    delay(1400)
                }
                HaloEvent.Open -> {
                    reset(); scale.snapTo(.7f); alpha.snapTo(0f)
                    ripple(650, 3f)
                    launch { scale.animateTo(1f, tween(210, easing = snappy)) }
                    alpha.animateTo(1f, tween(210)); alpha.animateTo(0f, tween(310))
                }
                HaloEvent.Close, HaloEvent.Hangup -> {
                    reset(); alpha.snapTo(1f)
                    launch { alpha.animateTo(.4f, tween(480)) }
                    sweep.animateTo(0f, tween(480, easing = CubicBezierEasing(.5f, 0f, .2f, 1f)))
                }
                HaloEvent.Call -> {
                    reset()
                    repeat(8) {
                        ripple(1100, FARTHEST)
                        alpha.animateTo(1f, tween(500)); alpha.animateTo(.35f, tween(500))
                    }
                }
                HaloEvent.Sent -> {
                    reset(90f); alpha.snapTo(1f)
                    start.animateTo(270f, tween(620, easing = CubicBezierEasing(.6f, 0f, .3f, 1f)))
                    sweep.snapTo(360f); start.snapTo(-90f)
                    alpha.animateTo(0f, tween(420))
                }
                HaloEvent.Shutter -> {
                    reset(); scale.snapTo(1.25f); alpha.snapTo(1f)
                    ripple(320, 2f)
                    scale.animateTo(.55f, tween(100))
                    launch { alpha.animateTo(0f, tween(160)) }
                    scale.animateTo(1f, tween(160))
                }
                HaloEvent.SwipeForward, HaloEvent.SwipeBack -> {
                    val dir = if (event == HaloEvent.SwipeForward) 1f else -1f
                    sweep.snapTo(80f); scale.snapTo(1f); start.snapTo(-90f - 40f * dir); alpha.snapTo(1f)
                    launch { alpha.animateTo(0f, tween(420)) }
                    start.animateTo(-90f + 80f * dir, tween(420, easing = snappy))
                }
                // A letter from the lock screen lands in the hole: a quick flare.
                HaloEvent.Absorb -> {
                    reset(); alpha.snapTo(.95f); alpha.animateTo(.25f, tween(260))
                }
                // The last one is in: one soft ring and the hole closes.
                HaloEvent.Swallow -> {
                    reset(); scale.snapTo(1.15f); alpha.snapTo(1f)
                    ripple(500, 2.2f)
                    launch { scale.animateTo(1f, tween(700)) }
                    alpha.animateTo(0f, tween(700))
                }
                HaloEvent.Tick -> {
                    reset(); alpha.snapTo(.6f); alpha.animateTo(0f, tween(160, easing = LinearEasing))
                }
            }
            settle(breathing())
        }
    }

    fun rest(breathing: Boolean) {
        job?.cancel()
        job = scope.launch { settle(breathing) }
    }
}

/**
 * Draws over everything, centred on the camera hole: rings of dots. The outer one is always there,
 * turning very slowly. The inner one lights for what happens. [breathing] is true on the home screen
 * while something needs you: then the inner ring breathes; every other moment it is dark until an action plays.
 */
@Composable
fun HaloOverlay(breathing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val hole = rememberHole()
    val scope = rememberCoroutineScope()
    val state = remember { HaloState(scope) }
    val breathe by rememberUpdatedState(breathing)
    // Respect "remove animations" in Android's accessibility settings.
    val still = remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }

    LaunchedEffect(breathing) { state.rest(breathing && !still) }
    LaunchedEffect(Unit) { Halo.events.collect { if (!still) state.play(it) { breathe } } }
    // The slow turn. A step about twenty times a second moves a dot under half a pixel, so it reads as
    // smooth while the screen is left mostly idle.
    var turned by remember { mutableLongStateOf(0L) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        val began = withInfiniteAnimationFrameMillis { it }
        while (true) {
            turned = withInfiniteAnimationFrameMillis { it } - began
            delay(48)
        }
    }

    // The rings have a small layer of their own, cut to the farthest a ripple travels: the slow turn
    // then redraws this corner of the screen and nothing under or beyond it.
    val density = LocalDensity.current
    val reach = with(density) { (hole.radius + InnerGap.toPx()) * FARTHEST + 2.dp.toPx() }
    val corner = IntOffset((hole.center.x - reach).roundToInt(), (hole.center.y - reach).roundToInt())
    Canvas(modifier.offset { corner }.size(with(density) { (reach * 2).toDp() }).graphicsLayer { clip = true }) {
        drawHalo(hole.center - Offset(corner.x.toFloat(), corner.y.toFloat()), hole.radius, state, turned)
    }
}

private fun DrawScope.drawHalo(c: Offset, hole: Float, state: HaloState, turned: Long) {
    val (outerTurn, innerTurn) = haloTurn(turned)
    dotRing(c, hole + OuterGap.toPx(), OUTER_DOTS, 2.dp.toPx(), Paper.Ink.copy(alpha = .9f), outerTurn)
    val r = hole + InnerGap.toPx()
    // A ripple is the inner ring thrown outward: its dots part and fade as they go.
    state.ripples.forEach { rp ->
        val p = rp.progress.value
        dotRing(c, r * (1f + (rp.to - 1f) * p), INNER_DOTS, 2.dp.toPx() * (1f - .4f * p), Color.White.copy(alpha = .9f * (1f - p)), innerTurn)
    }
    val a = state.alpha.value
    if (a > 0.01f && state.sweep.value > 0.5f) {
        val rr = r * state.scale.value
        // A soft band under crisp dots, so the ring reads as lit rather than drawn.
        drawArc(
            Color.White.copy(alpha = a * .14f), state.start.value, state.sweep.value, false,
            Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round),
        )
        for (i in 0 until INNER_DOTS) {
            val at = innerTurn + i * 360f / INNER_DOTS
            val lit = a * arcWeight(at, state.start.value, state.sweep.value)
            if (lit <= 0.01f) continue
            // A dot at full strength swells a little, but never so far that it touches the next.
            drawCircle(Color.White.copy(alpha = lit), (1.5f + .5f * ((lit - .55f) / .45f).coerceIn(0f, 1f)).dp.toPx() / 2f, ringPoint(c, rr, at))
        }
    }
}
