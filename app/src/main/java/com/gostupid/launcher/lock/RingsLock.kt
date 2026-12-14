package com.gostupid.launcher.lock

import android.content.Context
import android.hardware.fingerprint.FingerprintManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Status
import com.gostupid.launcher.together.BesideHole
import com.gostupid.launcher.together.Halo
import com.gostupid.launcher.together.HaloEvent
import com.gostupid.launcher.together.HomeData
import com.gostupid.launcher.together.Now
import com.gostupid.launcher.together.loadHomeData
import com.gostupid.launcher.together.nowItems
import com.gostupid.launcher.together.rememberHole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

private val Muted = Color(0xFF8C8C8C)
private val Dim = Color(0xFF4A4A4A)

/** The lock screen's one line: the most urgent thing, and a count of the rest. */
internal fun lockLines(items: List<Now>): Pair<String, String> {
    val first = items.firstOrNull { it is Now.Missed || it is Now.Unread } ?: return "Nothing new" to ""
    val rest = items.filter { it !== first }
    val texts = rest.count { it is Now.Unread }
    val sub = when {
        texts == 1 -> "and 1 new message"
        texts > 1 -> "and $texts new messages"
        rest.any { it is Now.Missed } -> "and a missed call"
        else -> ""
    }
    val head = if (first is Now.Unread) "${first.detail.removePrefix("from ").substringBefore(' ')} texted" else first.headline
    return head to sub
}

/** Where the under-display fingerprint sensor is, in this window's pixels. */
data class Sensor(val center: Offset, val radius: Float)

@Composable
fun rememberSensor(heightPx: Float, widthPx: Float): Sensor {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    // Nothing Phone (1): centred, about 89% of the way down.
    val fallback = Sensor(Offset(widthPx / 2f, heightPx * .89f), with(density) { 34.dp.toPx() })
    return remember(heightPx, widthPx) { readSensor(context, view) ?: fallback }
}

/** Asks Android where the fingerprint sensor is: its hidden sensor properties first, then the overlay config. */
private fun readSensor(context: Context, view: android.view.View): Sensor? = runCatching {
    val onScreen = IntArray(2).also { view.getLocationOnScreen(it) }
    val fm = context.getSystemService(FingerprintManager::class.java) ?: return null
    val props = fm.javaClass.getMethod("getSensorPropertiesInternal").invoke(fm) as? List<*>
    props?.firstNotNullOfOrNull { p ->
        p ?: return@firstNotNullOfOrNull null
        val loc = runCatching { p.javaClass.getMethod("getLocation").invoke(p) }.getOrNull() ?: p
        val x = loc.javaClass.getField("sensorLocationX").getInt(loc)
        val y = loc.javaClass.getField("sensorLocationY").getInt(loc)
        val r = loc.javaClass.getField("sensorRadius").getInt(loc)
        if (r > 0) Sensor(Offset(x.toFloat() - onScreen[0], y.toFloat() - onScreen[1]), r.toFloat()) else null
    }
}.getOrNull() ?: runCatching {
    val res = android.content.res.Resources.getSystem()
    val id = res.getIdentifier("config_udfps_sensor_props", "array", "android")
    val a = res.getIntArray(id)
    if (a.size >= 3 && a[2] > 0) Sensor(Offset(a[0].toFloat(), a[1].toFloat()), a[2].toFloat()) else null
}.getOrNull()

/** One character's random trip into the camera hole. */
private class Flight(val delay: Int, val duration: Int, val bend: Float, val spin: Float, val along: Float, val lift: Float) {
    val progress = Animatable(0f)
}

/** A line of text drawn a character at a time, so each one can fly off on its own. */
private class GlyphLine(val text: String, val style: TextStyle) {
    val centers = arrayOfNulls<Offset>(text.length)
    var flights: List<Flight?> by mutableStateOf(emptyList())
}

/**
 * Two rings: the camera hole at the top and the fingerprint sensor at the bottom, the time beside
 * the camera, the day, and one line of what needs you. Android's own lock is underneath and does
 * the unlocking. When it lets you in ([leaving]), every letter and number flies into the camera
 * hole on its own random path, the home arrives as most are in ([onHomeReady]), and the lock goes
 * once the last one lands ([onDone]).
 */
@Composable
fun RingsLock(status: Status, leaving: Boolean, onUnlock: () -> Unit, onHomeReady: () -> Unit, onDone: () -> Unit, data: HomeData? = null) {
    val context = LocalContext.current
    val loaded by produceState(data ?: HomeData(), data, LockState.wakes, com.gostupid.launcher.messages.SmsEvents.version) { if (data == null) value = withContext(Dispatchers.IO) { loadHomeData(context) } }
    val (head, sub) = remember(loaded) { lockLines(nowItems(loaded)) }
    val hole = rememberHole()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val lines = remember(status.time, status.date, head, sub) {
        listOf(
            GlyphLine(status.time, TextStyle(fontFamily = Mono, fontSize = 15.sp, color = Muted)),
            GlyphLine(status.date.uppercase(), TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 2.sp, color = Dim)),
            GlyphLine(head, TextStyle(fontFamily = Grotesk, fontSize = 30.sp, letterSpacing = (-.6).sp, color = Color.White)),
            GlyphLine(sub.uppercase(), TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.5.sp, color = Muted)),
        )
    }
    val backdrop = remember { Animatable(1f) }
    val ringFlash = remember { Animatable(0f) }
    val ringRipple = remember { Animatable(0f) }
    var started by remember { mutableStateOf(false) }
    val ringMiss = remember { Animatable(0f) }

    // Direct unlock: read the fingerprint right here on the ring. A match asks Android to unlock;
    // if Android won't take it (after a reboot it wants the PIN), fall back to its own prompt.
    val wakes = LockState.wakes
    var reading by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(leaving, wakes, retry) {
        if (leaving) { DirectUnlock.stopListening(); reading = false; return@LaunchedEffect }
        val awake = context.getSystemService(android.os.PowerManager::class.java).isInteractive
        DirectUnlock.setup(context)
        if (!awake || !DirectUnlock.ready(context)) { reading = false; return@LaunchedEffect }
        reading = true
        DirectUnlock.listen(
            context,
            onMatch = {
                scope.launch {
                    DirectUnlock.note("Fingerprint matched")
                    if (!DirectUnlock.unlock()) { DirectUnlock.note("No unlock service: used Android's prompt"); onUnlock() }
                    else { delay(900); if (LockState.locked && !LockState.leaving) { DirectUnlock.note("Android didn't accept the unlock: used its prompt"); onUnlock() } else DirectUnlock.note("Unlocked directly") }
                }
            },
            onMiss = { scope.launch { ringMiss.snapTo(1f); ringMiss.animateTo(0f, tween(450)) } },
            // The reader stopped (too many tries, or the sensor was busy): try again shortly.
            onStopped = { reading = false; scope.launch { delay(1200); retry++ } },
        )
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { DirectUnlock.stopListening() } }

    LaunchedEffect(leaving) {
        if (!leaving || started) return@LaunchedEffect
        started = true
        // The ring answers the fingerprint: a flash, one ripple, then it fades.
        launch { ringFlash.snapTo(1f); ringFlash.animateTo(0f, tween(380)) }
        launch { ringRipple.snapTo(0f); ringRipple.animateTo(1f, tween(380)) }
        val all = lines.flatMap { l -> l.text.indices.filter { l.text[it] != ' ' }.map { l to it } }
        val maxD = all.maxOfOrNull { (l, i) -> l.centers[i]?.let { hypot(it.x - hole.center.x, it.y - hole.center.y) } ?: 0f }?.coerceAtLeast(1f) ?: 1f
        lines.forEach { l ->
            l.flights = l.text.mapIndexed { i, ch ->
                if (ch == ' ') null else {
                    val d = l.centers[i]?.let { hypot(it.x - hole.center.x, it.y - hole.center.y) } ?: maxD
                    Flight(
                        delay = Random.nextInt(0, 240) + (d / maxD * 90).roundToInt(),
                        duration = Random.nextInt(340, 600),
                        bend = (if (Random.nextBoolean()) 1 else -1) * Random.nextFloat().let { 40f + it * 150f },
                        spin = (if (Random.nextBoolean()) 1 else -1) * (90f + Random.nextFloat() * 530f),
                        along = .25f + Random.nextFloat() * .35f,
                        lift = Random.nextFloat() * 60f,
                    )
                }
            }
        }
        val flights = lines.flatMap { it.flights.filterNotNull() }
        var landed = 0
        var lastFlare = 0L
        var homeShown = false
        val jobs = flights.map { f ->
            launch {
                delay(f.delay.toLong())
                f.progress.animateTo(1f, tween(f.duration, easing = LinearEasing))
                landed++
                val now = System.currentTimeMillis()
                if (now - lastFlare > 70) { lastFlare = now; Halo.emit(HaloEvent.Absorb) }
                if (!homeShown && landed > flights.size * .5f) {
                    homeShown = true
                    onHomeReady()
                    scope.launch { backdrop.animateTo(0f, tween(260)) }
                }
            }
        }
        jobs.forEach { it.join() }
        if (!homeShown) onHomeReady()
        Halo.emit(HaloEvent.Swallow)
        backdrop.snapTo(0f)
        onDone()
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = backdrop.value))
            // While the ring is reading fingerprints itself, touching the screen does nothing: only "PIN" asks
            // Android. If the direct read isn't available, a touch falls back to Android's own prompt.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !leaving && !reading, onClick = onUnlock),
    ) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val sensor = rememberSensor(hPx, wPx)
        val toDp = { px: Float -> with(density) { px.toDp() } }

        // Time, beside the camera hole
        GlyphRow(lines[0], hole.center, Modifier.offset(x = toDp(hole.center.x + hole.radius) + BesideHole, y = toDp(hole.center.y) - 10.dp))
        // The day, the one line, and the rest
        Column(Modifier.fillMaxWidth().padding(top = toDp(hPx * .38f)), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphRow(lines[1], hole.center)
            Box(Modifier.size(1.dp, toDp(hPx * .1f)))
            GlyphRow(lines[2], hole.center)
            Box(Modifier.size(1.dp, 10.dp))
            GlyphRow(lines[3], hole.center)
        }

        // The fingerprint ring, exactly over the sensor
        Canvas(Modifier.fillMaxSize()) {
            val r = sensor.radius.coerceAtLeast(30.dp.toPx())
            val flash = ringFlash.value
            val gone = if (leaving && flash == 0f) 0f else 1f
            val miss = ringMiss.value
            val shake = kotlin.math.sin(miss * 6 * Math.PI).toFloat() * 7.dp.toPx() * miss
            val ringCenter = Offset(sensor.center.x + shake, sensor.center.y)
            drawCircle(lerp(Color(0xFF2A2A2A), Color.White, maxOf(flash, miss * .5f)).copy(alpha = gone), r, ringCenter, style = Stroke((1.5f + flash).dp.toPx()))
            if (ringRipple.value in 0.001f..0.999f) {
                val p = ringRipple.value
                drawCircle(Color.White.copy(alpha = .9f * (1 - p)), r * (1 + 1.6f * p), sensor.center, style = Stroke(1.4.dp.toPx()))
            }
        }
        if (!leaving) Text(
            "PIN",
            style = TextStyle(fontFamily = Mono, fontSize = 10.sp, letterSpacing = 2.sp, color = Color(0xFF4A4A4A)),
            modifier = Modifier.align(Alignment.TopCenter)
                .offset { IntOffset(0, (sensor.center.y + sensor.radius.coerceAtLeast(30.dp.toPx()) + 16.dp.toPx()).roundToInt()) }
                .clickable(onClick = onUnlock).padding(8.dp),
        )
    }
}

/** Draws a line one character at a time; while a character is flying, it follows its own path into [hole]. */
@Composable
private fun GlyphRow(line: GlyphLine, hole: Offset, modifier: Modifier = Modifier) {
    if (line.text.isBlank()) return
    Row(modifier) {
        line.text.forEachIndexed { i, ch ->
            val flight = line.flights.getOrNull(i)
            Text(
                ch.toString(),
                style = line.style.copy(color = if (flight == null) line.style.color else lerp(line.style.color, Color.White, flight.progress.value)),
                modifier = Modifier
                    .onGloballyPositioned { line.centers[i] = it.boundsInWindow().center }
                    .graphicsLayer {
                        val f = flight ?: return@graphicsLayer
                        val start = line.centers[i] ?: return@graphicsLayer
                        val e = f.progress.value.pow(2.1f)          // slow to leave, fast at the end
                        val dx = hole.x - start.x
                        val dy = hole.y - start.y
                        val d = hypot(dx, dy).coerceAtLeast(1f)
                        val cx = start.x + dx * f.along - dy / d * f.bend
                        val cy = start.y + dy * f.along + dx / d * f.bend - f.lift
                        val bx = (1 - e) * (1 - e) * start.x + 2 * (1 - e) * e * cx + e * e * hole.x
                        val by = (1 - e) * (1 - e) * start.y + 2 * (1 - e) * e * cy + e * e * hole.y
                        translationX = bx - start.x
                        translationY = by - start.y
                        val stretch = 1 + 1.6f * e * e
                        val shrink = (1 - .96f * e.pow(1.3f)).coerceAtLeast(.04f)
                        // Stretch along the way it's travelling, then spin.
                        val tx = 2 * (1 - e) * (cx - start.x) + 2 * e * (hole.x - cx)
                        val ty = 2 * (1 - e) * (cy - start.y) + 2 * e * (hole.y - cy)
                        val dir = Math.toDegrees(atan2(ty, tx).toDouble()).toFloat()
                        rotationZ = dir * e + f.spin * e
                        scaleX = shrink * stretch
                        scaleY = shrink / sqrt(stretch)
                        alpha = if (e > .88f) 1 - (e - .88f) / .12f else 1f
                    },
            )
        }
    }
}
