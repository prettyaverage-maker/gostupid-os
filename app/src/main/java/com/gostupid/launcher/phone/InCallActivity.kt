package com.gostupid.launcher.phone

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Status
import com.gostupid.launcher.TopLine
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.DotFace
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.paper.Guest
import com.gostupid.launcher.paper.Hairline
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.PaperCard
import com.gostupid.launcher.paper.RedLight
import com.gostupid.launcher.paper.Room
import com.gostupid.launcher.paper.SlideToConfirm
import com.gostupid.launcher.paper.Table
import com.gostupid.launcher.paper.dotRing
import com.gostupid.launcher.paper.rememberStill
import com.gostupid.launcher.paper.ripple
import com.gostupid.launcher.rememberStatus
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.HaloOverlay
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.underTopLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class InCallActivity : ComponentActivity() {
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // As on every other screen, the picture runs round the camera hole and the top line sits beside it.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "gostupid:call")
        }
        setContent {
            GoTheme {
                Box(Modifier.fillMaxSize().background(Paper.Ground)) {
                    InCall(onFinished = ::finish, onActive = ::nearEar, onAdd = ::addCall)
                    HaloOverlay(breathing = false)
                }
            }
        }
    }

    /** Screen goes dark against your ear once the call is connected. */
    private fun nearEar(active: Boolean) {
        val lock = proximity ?: return
        if (active && !lock.isHeld) lock.acquire(60 * 60 * 1000L)
        if (!active && lock.isHeld) lock.release()
    }

    /**
     * Another call, dialled on GoStupid's own keypad. The keypad is never put over a locked phone: Android
     * is asked to unlock first, and it opens once that is done.
     */
    private fun addCall() = whenUnlocked(this) {
        startActivity(Intent(Intent.ACTION_DIAL).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onDestroy() {
        nearEar(false)
        super.onDestroy()
    }
}

@Composable
private fun InCall(onFinished: () -> Unit, onActive: (Boolean) -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val version = CallManager.version
    val call = CallManager.current
    val status = rememberStatus()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }
    // Who the call was with, kept for the moment after it has ended.
    var who by remember { mutableStateOf("") }

    LaunchedEffect(call == null) {
        if (call == null) {
            delay(600)
            onFinished()
        }
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(500) }
    }
    if (call == null) {
        CallScreen("Call ended", "", incoming = false, ended = true, status = status, fields = listOfNotNull(who.takeIf { it.isNotEmpty() }?.let { Field("with", it) }))
        return
    }

    val contacts = remember { ContactsRepository(context) }
    val names = remember { mutableMapOf<String, String>() }
    // Every call the phone has, as it reports them now.
    val lines = remember(version, CallManager.calls) {
        CallManager.calls.map { c ->
            val number = c.number()
            Line(c, names.getOrPut(number) { contacts.nameFor(number) ?: number.ifBlank { "Unknown" } }, number, c.details.state, c.details.connectTimeMillis)
        }
    }
    // The one in front: the screen's keys act on it.
    val line = lines.firstOrNull { it.id === call } ?: return
    LaunchedEffect(line.state) { onActive(line.state == Call.STATE_ACTIVE) }
    val ringing = line.state == Call.STATE_RINGING
    val title = if (ringing) line.name else callTitle(lines.filter { it.live }.map { it.name })
    SideEffect { who = title }

    // What the address book calls their number, and when you last spoke: looked up off the screen's own thread.
    val known by produceState<Pair<String?, Long?>>(null to null, line.number) {
        value = withContext(Dispatchers.IO) { contacts.labelFor(line.number) to runCatching { lastSpoke(recentCalls(context, 200), line.number) }.getOrNull() }
    }
    val (label, spoke) = known
    // Locked is Android's lock or GoStupid's own. Read again with the clock, since either can go while a call rings.
    val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
    val locked = remember(now) { keyguard.isKeyguardLocked } || LockState.locked

    CallScreen(
        name = title,
        timer = callReading(line.state, line.connected, now),
        incoming = ringing,
        ended = false,
        status = status,
        people = roomOf(lines, CallManager.muted),
        fields = callFields(line, label, spoke, now),
        line = label.orEmpty(),
        locked = locked,
        muted = CallManager.muted,
        speaker = CallManager.speaker,
        keypad = keypad,
        digits = digits,
        held = line.state == Call.STATE_HOLDING,
        onHold = CallManager::toggleHold,
        onAddCall = onAdd,
        onAnswer = CallManager::answer,
        onDecline = CallManager::decline,
        // Decline, then a new message to them, waiting to be written. Nothing is sent for you.
        onText = line.number.takeIf { canTextInstead(lines, line) }?.let { number -> { CallManager.decline(); Handoff.open(context, draftIntent(context, number)) } },
        onEnd = CallManager::hangUp,
        onMute = CallManager::toggleMute,
        onSpeaker = CallManager::toggleSpeaker,
        onKeypad = { keypad = !keypad },
        onDigit = { digits += it; CallManager.tone(it) },
    )
}

private val CallTitle = Paper.Heading.copy(fontSize = 30.sp, lineHeight = 34.sp)
// How a key gives under a thumb, and how long it takes to change colour: the boards' numbers.
private val Give = tween<Float>(160, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))
private const val TURN = 220

/**
 * The call screen, without a call behind it, so tests can show it. [name] is the card's title and [timer]
 * the reading beside it; [people] are drawn in the room and [fields] in the table. A call that is
 * [incoming] is answered by sliding; with the phone [locked] it cannot be answered with a text, so
 * [onText] is not offered.
 */
@Composable
fun CallScreen(
    name: String,
    timer: String,
    incoming: Boolean,
    ended: Boolean,
    status: Status,
    people: List<Guest> = listOf(Guest(name), Guest(YOU)),
    fields: List<Field> = emptyList(),
    line: String = "",
    locked: Boolean = false,
    muted: Boolean = false,
    speaker: Boolean = false,
    keypad: Boolean = false,
    digits: String = "",
    held: Boolean = false,
    onHold: () -> Unit = {},
    onAddCall: () -> Unit = {},
    onAnswer: () -> Unit = {},
    onDecline: () -> Unit = {},
    onText: (() -> Unit)? = null,
    onEnd: () -> Unit = {},
    onMute: () -> Unit = {},
    onSpeaker: () -> Unit = {},
    onKeypad: () -> Unit = {},
    onDigit: (Char) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Paper.Ground).underTopLine()) {
        TopLine("phone", onBack = null, status = status)
        if (incoming) {
            Incoming(name, line, fields, onAnswer, onDecline, onText.takeIf { !locked })
            return@Column
        }
        val pad = keypad && !ended
        Column(Modifier.weight(1f)) {
            PaperCard(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp), gap = 16.dp) {
                CardHeader("call", timer, bright = true)
                // With the keypad open the title is what you have typed, once you have typed something.
                val typed = pad && digits.isNotEmpty()
                Text(if (typed) digits.takeLast(16) else name, style = CallTitle, maxLines = if (typed) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("call-title"))
                when {
                    ended -> Unit
                    pad -> DtmfPad(onDigit)
                    else -> Room(people)
                }
                if (fields.isNotEmpty() && !pad) { Hairline(); Table(fields) }
            }
        }
        if (ended) return@Column
        // By the thumb: a round key for everything the call can do, and one red thing to end it.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val place = Modifier.weight(1f)
            CallKey(if (muted) "Muted" else "Mute", if (muted) MicOff else Mic, muted, place.testTag("key-mute"), onClick = onMute)
            CallKey("Keypad", Keypad, keypad, place.testTag("key-keypad"), onClick = onKeypad)
            CallKey("Speaker", Speaker, speaker, place.testTag("key-speaker"), onClick = onSpeaker)
            CallKey("Add", Plus, false, place.testTag("key-add"), toggles = false, onClick = onAddCall)
            CallKey(if (held) "Resume" else "Hold", Pause, held, place.testTag("key-hold"), onClick = onHold)
        }
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val give by animateFloatAsState(if (pressed) .94f else 1f, Give, label = "give")
        Box(
            Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp).fillMaxWidth().height(56.dp)
                .graphicsLayer { scaleX = give; scaleY = give }
                .background(Paper.Red, CircleShape)
                .clickable(source, indication = null, role = Role.Button, onClick = onEnd)
                .testTag("end-call"),
            contentAlignment = Alignment.Center,
        ) { Text("END CALL", style = Paper.Word.copy(color = Paper.OnInk)) }
    }
}

/** Someone is ringing: rings of dots going out from their face, the red light behind it, who they are, and the slide that answers. */
@Composable
private fun ColumnScope.Incoming(name: String, line: String, fields: List<Field>, onAnswer: () -> Unit, onDecline: () -> Unit, onText: (() -> Unit)?) {
    Column(Modifier.weight(1f)) {
        // The rings take what room there is, up to the board's 320.
        Ringing(name, Modifier.weight(1f, fill = false).fillMaxWidth().padding(top = 5.dp).height(320.dp).testTag("ringing"))
        PaperCard(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp)) {
            CardHeader("incoming", line)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = Paper.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("is calling you", style = Paper.Sub)
            }
            if (fields.isNotEmpty()) { Hairline(); Table(fields) }
        }
    }
    SlideToConfirm("Slide to answer", "Answered", "Answer", onAnswer, Modifier.padding(horizontal = 16.dp).testTag("answer"))
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 15.dp, end = 24.dp, bottom = 22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        WordAction("DECLINE", underlined = true, modifier = Modifier.testTag("decline"), onClick = onDecline)
        if (onText != null) WordAction("TEXT INSTEAD", underlined = true, modifier = Modifier.testTag("text-instead"), onClick = onText)
    }
}

private class Ring(val across: Dp, val dot: Dp, val dots: Int, val rest: Float)

// The board's three, the nearest the caller the heaviest. Each is a dot and a gap its own size, all the way round.
private val Rings = listOf(Ring(160.dp, 3.dp, 82, .9f), Ring(220.dp, 2.dp, 171, .5f), Ring(280.dp, 2.dp, 218, .25f))
private val Out = CubicBezierEasing(0f, 0f, .58f, 1f)

/**
 * A ring at [phase] (0 to 1) of its 2.4 second pulse: how big it is, growing from 0.9 to 1.08, and how
 * lit, up to 0.9 by a quarter of the way and then away to nothing. Both ease out.
 */
internal fun ringPulse(phase: Float): Pair<Float, Float> {
    val light = if (phase < .25f) Out.transform(phase / .25f) else 1f - Out.transform((phase - .25f) / .75f)
    return .9f + .18f * Out.transform(phase) to .9f * light
}

@Composable
private fun Ringing(name: String, modifier: Modifier) {
    val still = rememberStill()
    // The pulse's clock. While it is under nought nothing moves: the rings stand at their own strengths.
    var time by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        val began = withInfiniteAnimationFrameMillis { it }
        while (true) time = withInfiniteAnimationFrameMillis { it } - began
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Drawn for a space 320 each way. In less, all of it is smaller.
        val k = minOf(1f, maxHeight / 320.dp, maxWidth / 320.dp)
        Canvas(Modifier.matchParentSize()) {
            val t = time
            Rings.forEachIndexed { i, ring ->
                // One after another, 0.3 seconds apart, from the caller outward.
                val (grow, light) = if (t < 0) 1f to ring.rest else ringPulse(Math.floorMod(t - i * 300L, 2400L) / 2400f)
                dotRing(center, (ring.across - ring.dot).toPx() * k / 2f * grow, ring.dots, ring.dot.toPx() * k * grow, Paper.Ink.copy(alpha = light))
            }
        }
        Glow(84.dp * k) { time }
        DotFace(name, size = 90.dp * k, ringing = true)
    }
}

/** The red light behind a caller, in step with the rings: down to half and back every 2.4 seconds. */
@Composable
private fun Glow(size: Dp, time: () -> Long) {
    val t = time()
    RedLight(size = size, strength = if (t < 0) .6f else .6f * (1f - .5f * ripple(t % 2400 / 2400f)), breathing = false)
}

/** One round key with its name under it. Lit, it is on. */
@Composable
private fun CallKey(label: String, icon: ImageVector, on: Boolean, modifier: Modifier, toggles: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val ground by animateColorAsState(if (on) Paper.Ink else Paper.WellHigh, tween(TURN), label = "ground")
    val ink by animateColorAsState(if (on) Paper.OnInk else Paper.Ink, tween(TURN), label = "ink")
    val give by animateFloatAsState(if (pressed) .94f else 1f, Give, label = "give")
    Column(
        modifier.then(
            if (toggles) Modifier.toggleable(on, source, indication = null, role = Role.Switch) { onClick() }
            else Modifier.clickable(source, indication = null, role = Role.Button, onClick = onClick),
        ),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(56.dp).graphicsLayer { scaleX = give; scaleY = give }.background(ground, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
        }
        Text(label.uppercase(), style = Paper.Mark, maxLines = 1)
    }
}

private val padKeys = listOf("123", "456", "789", "*0#")

/** The keys for a menu on the other end ("press 1 for…"). Each plays its tone down the line. */
@Composable
private fun DtmfPad(onDigit: (Char) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        padKeys.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    val source = remember { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    Box(
                        Modifier.weight(1f).height(56.dp).clickable(source, indication = null) { onDigit(key) }.testTag("dtmf-$key"),
                        contentAlignment = Alignment.Center,
                    ) { Text("$key", style = Paper.Figure.copy(fontSize = 28.sp, lineHeight = 32.sp, color = if (pressed) Paper.Grey else Paper.Ink)) }
                }
            }
        }
    }
}

/** A mark on the boards' 24 by 24 grid: each of [strokes] drawn two wide with round ends, and [solid] filled in as well. */
private fun mark(vararg strokes: String, solid: String? = null): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        val ink = SolidColor(Color.Black)
        solid?.let { addPath(addPathNodes(it), fill = ink, stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
        strokes.forEach { addPath(addPathNodes(it), stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    }.build()

private fun dot(x: Int, y: Int, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"

private const val MIC = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1 -6 0v-5a3 3 0 0 1 3 -3z"
private const val STAND = "M5 11a7 7 0 0 0 14 0M12 18v3"
private val Mic by lazy { mark(MIC, STAND) }
private val MicOff by lazy { mark(MIC, STAND, "M4 4l16 16") }
private val Keypad by lazy { mark(solid = listOf(5, 12, 19).joinToString("") { y -> listOf(5, 12, 19).joinToString("") { x -> dot(x, y, .8f) } }) }
private val Speaker by lazy { mark("M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11", solid = "M4 9.5v5h3.5l4.5 4v-13l-4.5 4h-3.5z") }
private val Plus by lazy { mark("M12 5v14M5 12h14") }
private val Pause by lazy { mark("M9 6v12M15 6v12") }
