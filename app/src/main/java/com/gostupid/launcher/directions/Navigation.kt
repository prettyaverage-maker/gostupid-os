package com.gostupid.launcher.directions

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gostupid.launcher.Colors
import com.gostupid.launcher.LocalImmersive
import com.gostupid.launcher.Type
import com.gostupid.launcher.rememberStatus
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** What the navigation overlay shows. A null [turn] means there is no instruction yet. */
data class NavInfo(
    val turn: Turn?,
    val metersToNext: Int,
    val road: String?,
    val remainingSeconds: Int,
    val remainingMeters: Int,
    val note: String?,
)

private const val OFF_ROUTE_METERS = 50.0
private const val SNAP_METERS = 30.0

@Composable
fun NavigationScreen(client: HereClient, initial: Route, destination: Place, mode: Mode, onExit: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val setImmersive = LocalImmersive.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        setImmersive(true)
        onDispose {
            view.keepScreenOn = false
            setImmersive(false)
        }
    }
    BackHandler(onBack = onExit)

    var tracker by remember { mutableStateOf(RouteTracker(initial)) }
    var position by remember { mutableStateOf<LatLng?>(null) }
    var gpsBearing by remember { mutableStateOf<Float?>(null) }
    var progress by remember { mutableStateOf<Progress?>(null) }
    var rerouting by remember { mutableStateOf(false) }
    var following by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        var offRouteFixes = 0
        context.locationUpdates().collect { location ->
            val here = location.toLatLng()
            position = here
            if (location.hasBearing() && location.speed > 1f) gpsBearing = location.bearing
            val p = tracker.locate(here)
            progress = p
            offRouteFixes = if (p != null && p.offRouteMeters > OFF_ROUTE_METERS) offRouteFixes + 1 else 0
            if (offRouteFixes >= 3 && !rerouting) {
                offRouteFixes = 0
                rerouting = true
                scope.launch {
                    runCatching { client.route(here, destination.position, mode) }
                        .onSuccess { tracker = RouteTracker(it) }
                    rerouting = false
                }
            }
        }
    }

    val p = progress
    val onRoute = p != null && p.offRouteMeters < SNAP_METERS
    val info = when {
        position == null -> NavInfo(null, 0, null, initial.durationSeconds, initial.lengthMeters, "Waiting for GPS…")
        p == null -> NavInfo(null, 0, null, 0, 0, "No route to follow")
        p.arrived -> NavInfo(Turn.Arrive, 0, destination.title, 0, 0, "You have arrived")
        else -> {
            val next = p.next
            NavInfo(
                turn = next?.turn ?: Turn.Arrive,
                metersToNext = p.metersToNext,
                road = if (next == null || next.turn == Turn.Arrive) destination.title else next.road ?: next.instruction,
                remainingSeconds = p.remainingSeconds,
                remainingMeters = p.remainingMeters,
                note = if (rerouting) "Rerouting…" else null,
            )
        }
    }
    val status = rememberStatus()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        NavMap(
            client = client,
            path = tracker.route.path,
            passedIndex = p?.segmentIndex ?: 0,
            position = if (onRoute) p!!.snapped else position,
            bearing = if (onRoute) p!!.bearing else gpsBearing ?: 0f,
            following = following,
            onUserPan = { following = false },
        )
        NavigationOverlay(info, status.time, status.battery, following, onExit, onRecenter = { following = true })
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun NavMap(
    client: HereClient,
    path: List<LatLng>,
    passedIndex: Int,
    position: LatLng?,
    bearing: Float,
    following: Boolean,
    onUserPan: () -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            createHereMapView(context, client).apply {
                controller.setZoom(17.5)
                setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_MOVE) onUserPan()
                    false
                }
            }
        },
        update = { map ->
            map.overlays.removeAll { it is RouteLine || it is PositionDot }
            if (path.size >= 2) {
                val split = passedIndex.coerceIn(0, path.lastIndex - 1)
                map.overlays += RouteLine(map, android.graphics.Color.GRAY, 12f).apply {
                    setPoints(path.subList(0, split + 1).toGeoPoints())
                }
                map.overlays += RouteLine(map, android.graphics.Color.WHITE, 14f).apply {
                    setPoints(listOfNotNull(position).plus(path.subList(split + 1, path.size)).toGeoPoints())
                }
            }
            position?.let {
                val point = GeoPoint(it.lat, it.lng)
                map.overlays += PositionDot(point)
                if (following) {
                    map.mapOrientation = -bearing
                    map.controller.setCenter(point)
                }
            }
            map.invalidate()
        },
        onRelease = { it.onDetach() },
    )
}

@Composable
fun NavigationOverlay(
    info: NavInfo,
    time: String,
    battery: String,
    following: Boolean,
    onExit: () -> Unit,
    onRecenter: () -> Unit,
) {
    val scrim = Color.Black
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to scrim, 0.75f to scrim.copy(alpha = 0.85f), 1f to Color.Transparent))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 40.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Text(time, style = Type.value.copy(color = Colors.text, letterSpacing = Type.label.letterSpacing))
                Text(battery, style = Type.label, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                info.turn?.let {
                    TurnArrow(it, Modifier.size(60.dp))
                    Spacer(Modifier.width(20.dp))
                }
                Column {
                    if (info.turn != null && info.turn != Turn.Arrive) {
                        Text(formatDistance(info.metersToNext), style = Type.title)
                    }
                    Text(
                        info.road ?: info.note.orEmpty(),
                        style = if (info.turn == null) Type.title else Type.row.copy(color = Colors.secondary),
                        maxLines = 2,
                    )
                }
            }
            if (info.note != null && info.turn != null) {
                Spacer(Modifier.height(10.dp))
                Text(info.note, style = Type.value)
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to scrim.copy(alpha = 0.85f), 1f to scrim))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(formatDuration(info.remainingSeconds), style = Type.row)
                Text(formatDistance(info.remainingMeters), style = Type.value)
            }
            IconButton(onExit) { CloseIcon() }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (!following) IconButton(onRecenter) { RecenterIcon() }
            }
        }
    }
}

@Composable
private fun IconButton(onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(56.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) { icon() }
}

@Composable
private fun CloseIcon() = Canvas(Modifier.size(22.dp)) {
    val stroke = 2.dp.toPx()
    drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), stroke, StrokeCap.Round)
    drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), stroke, StrokeCap.Round)
}

@Composable
private fun RecenterIcon() = Canvas(Modifier.size(26.dp)) {
    val stroke = 2.dp.toPx()
    val c = center
    val r = size.minDimension * 0.3f
    drawCircle(Color.White, r, c, style = Stroke(stroke))
    drawCircle(Color.White, stroke * 1.2f, c)
    val tick = size.minDimension * 0.18f
    listOf(Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f)).forEach { d ->
        drawLine(Color.White, c + d * r, c + d * (r + tick), stroke, StrokeCap.Round)
    }
}

@Composable
fun TurnArrow(turn: Turn, modifier: Modifier = Modifier) = Canvas(modifier) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun o(x: Float, y: Float) = Offset(w * x, h * y)

    if (turn == Turn.Arrive) {
        val head = o(0.5f, 0.36f)
        drawCircle(Color.White, w * 0.22f, head, style = stroke)
        drawCircle(Color.White, w * 0.06f, head)
        drawLine(Color.White, o(0.5f, 0.58f), o(0.5f, 0.94f), stroke.width, StrokeCap.Round)
        return@Canvas
    }

    val points = when (turn) {
        Turn.Left -> listOf(o(0.62f, 0.95f), o(0.62f, 0.45f), o(0.12f, 0.45f))
        Turn.Right -> listOf(o(0.38f, 0.95f), o(0.38f, 0.45f), o(0.88f, 0.45f))
        Turn.SlightLeft -> listOf(o(0.6f, 0.95f), o(0.6f, 0.55f), o(0.22f, 0.12f))
        Turn.SlightRight -> listOf(o(0.4f, 0.95f), o(0.4f, 0.55f), o(0.78f, 0.12f))
        Turn.SharpLeft -> listOf(o(0.66f, 0.95f), o(0.66f, 0.22f), o(0.16f, 0.72f))
        Turn.SharpRight -> listOf(o(0.34f, 0.95f), o(0.34f, 0.22f), o(0.84f, 0.72f))
        Turn.UTurn -> listOf(o(0.72f, 0.95f), o(0.72f, 0.3f), o(0.3f, 0.3f), o(0.3f, 0.78f))
        else -> listOf(o(0.5f, 0.95f), o(0.5f, 0.08f))
    }
    drawPath(
        Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        },
        Color.White,
        style = stroke,
    )
    val end = points.last()
    val prev = points[points.size - 2]
    val angle = atan2(end.y - prev.y, end.x - prev.x)
    val length = w * 0.24f
    for (side in listOf(-1f, 1f)) {
        val a = angle + PI.toFloat() + side * 0.65f
        drawLine(Color.White, end, Offset(end.x + length * cos(a), end.y + length * sin(a)), stroke.width, StrokeCap.Round)
    }
}
