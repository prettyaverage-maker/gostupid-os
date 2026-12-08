package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Geist
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Screen
import com.gostupid.launcher.Status
import com.gostupid.launcher.messages.SmsEvents
import com.gostupid.launcher.messages.SmsRepository
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.ui.ContactActionSheet
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Ink = Color(0xFFF4F4F4)
private val Muted = Color(0xFF8C8C8C)
private val Faint = Color(0xFF2B2B2B)
private val Alert = Color(0xFFFF453A)
private val Snappy = CubicBezierEasing(.2f, .8f, .2f, 1f)

private val Kicker = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.5.sp, color = Muted)
private val Meta = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted)
private val Action = TextStyle(fontFamily = Mono, fontSize = 13.sp, letterSpacing = 1.3.sp, color = Ink)
private val RowName = TextStyle(fontFamily = Geist, fontSize = 20.sp, color = Ink)

/**
 * The type-first home: one line to say it, one stream of what has happened, and a row of chips above
 * a keyboard that is always there. Tools open from the chips and take the screen.
 */
@Composable
fun TogetherHome(status: Status, open: (Screen) -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val data by produceState(HomeData(), SmsEvents.version, refresh, com.gostupid.launcher.lock.LockState.unlocks) {
        value = withContext(Dispatchers.IO) { loadHomeData(context) }
    }
    // Stay current: a call or text arriving (or being read elsewhere) updates the card and dots at once.
    DisposableEffect(Unit) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refresh++ }
        }
        runCatching { context.contentResolver.registerContentObserver(android.provider.CallLog.Calls.CONTENT_URI, true, observer) }
        runCatching { context.contentResolver.registerContentObserver(android.provider.Telephony.Sms.CONTENT_URI, true, observer) }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }
    TogetherScreen(status = status, data = data, open = open, onChanged = { refresh++ })
}

/** The stateful layout without data loading, so tests can feed it examples. */

/** One spring for the whole home screen: everything that moves when a tool opens moves on this. */
private val Motion = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 300f)

/** The stateful layout without data loading, so tests can feed it examples. */
@Composable
fun TogetherScreen(status: Status, data: HomeData, open: (Screen) -> Unit = {}, onChanged: () -> Unit = {}, startWith: Word? = null) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val chrome = com.gostupid.launcher.ui.LocalChrome.current
    var word by rememberSaveable { mutableStateOf(startWith) }
    var text by rememberSaveable { mutableStateOf("") }
    var notesStart by remember { mutableStateOf(NotesStart.List) }
    val now = remember(data) { nowItems(data) }
    val rules = remember(text, data.people, data.apps, data.notes) { matches(text, data.people, data.apps, data.notes) }
    // A sentence the rules didn't understand goes to the model on the phone, once you've paused.
    // Its answer joins the suggestions at the top; nothing happens until you press Go on it.
    var thought by remember { mutableStateOf<Match?>(null) }
    var thinking by remember { mutableStateOf(false) }
    LaunchedEffect(text, word) {
        thought = null; thinking = false
        val model = com.gostupid.launcher.sayit.SayModel
        if (word != null || text.isBlank() || !model.usable(context)) return@LaunchedEffect
        model.warm(context, data.people.map { it.first }, data.notes)
        if (!worthAsking(text, rules)) return@LaunchedEffect
        kotlinx.coroutines.delay(650)
        thinking = true
        try { thought = model.ask(context, text.trim(), data.people, data.notes) } finally { thinking = false }
    }
    val found = remember(rules, thought) { (listOfNotNull(thought) + rules).distinctBy { it.label }.take(6) }
    // A sentence nothing understood, and the model isn't on the phone: say where to get it.
    val modelMissing = remember(text, rules, com.gostupid.launcher.sayit.ModelFile.version) {
        rules.isEmpty() && worthAsking(text, rules) && !com.gostupid.launcher.sayit.ModelFile.present(context)
    }

    // One motion. [openness] runs 0 → 1 as a tool opens and back as it closes, and the card, the gap,
    // every name, the travelling name and the tool itself are all placed from it, so they move together.
    // [shown] is the tool being drawn; it stays through the closing motion.
    var shown by remember { mutableStateOf(startWith) }
    val openness = remember { androidx.compose.animation.core.Animatable(if (startWith != null) 1f else 0f) }
    LaunchedEffect(word) {
        val w = word
        if (w != null) { shown = w; openness.animateTo(1f, Motion) }
        else { openness.animateTo(0f, Motion); shown = null }
    }
    val typing by animateFloatAsState(if (text.isNotBlank() && word == null) 1f else 0f, Motion, label = "typing")

    fun dismissKeyboard() { keyboard?.hide(); focus.clearFocus() }
    fun close() { if (word != null) Halo.emit(HaloEvent.Close); word = null; text = ""; notesStart = NotesStart.List; onChanged() }
    fun openWord(w: Word) {
        // On the launcher some words are the phone's own apps: they open there, not in place.
        if (com.gostupid.launcher.Product.handoff(context, w) != null || w !in com.gostupid.launcher.Product.words) {
            dismissKeyboard(); text = ""
            if (com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.Product.handoff(context, w))) Halo.emit(HaloEvent.Open)
            else com.gostupid.launcher.ui.Notice.show("No ${w.label} app on this phone")
            return
        }
        dismissKeyboard(); word = w; text = ""; Halo.emit(HaloEvent.Open)
        // Looking is enough: opening a tool clears its dot and its card.
        when (w) {
            Word.Phone -> { Seen.markCalls(context); onChanged() }
            Word.Messages -> { Seen.markMessages(context); onChanged() }
            else -> Unit
        }
    }
    fun run(m: Match) {
        val p = m.person
        when {
            // A sentence understood: do it, say so, and open a tool only if there's something to see.
            m.act != null -> {
                if (m.act is Act.Answer) return
                val done = runCatching { perform(context, m.act) }.getOrElse { Done("Couldn't do that") }
                Halo.emit(HaloEvent.Sent)
                done.notice?.let { com.gostupid.launcher.ui.Notice.show(it) }
                // Done without leaving home: the line clears and the keyboard stays, ready for the next thing.
                if (done.open != null) openWord(done.open) else { text = ""; onChanged() }
            }
            // Where GoStupid is the phone it rings and opens its own tools; on the launcher the phone's dialler
            // and messaging app open with the number filled in.
            p != null && m.verb == "call" -> { placeCall(context, p.number); if (com.gostupid.launcher.Product.WHOLE_PHONE) openWord(Word.Phone) else { dismissKeyboard(); text = "" } }
            p != null && !com.gostupid.launcher.Product.WHOLE_PHONE -> { dismissKeyboard(); text = ""; com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.system.Handoff.text(p.number, "")) }
            p != null -> { Router.go(Route.Conversation(p.number)); openWord(Word.Messages) }
            m.word != null -> openWord(m.word)
            m.screen != null -> { dismissKeyboard(); text = ""; open(m.screen) }
            m.app != null -> {
                dismissKeyboard(); text = ""
                runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(m.app.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { com.gostupid.launcher.ui.Notice.show("Can't open ${m.app.label} here") }
            }
        }
    }

    SideEffect {
        TogetherLayout.focused = word != null || text.isNotBlank()
        TogetherLayout.needsYou = now.isNotEmpty()
    }
    // A tool asked for from elsewhere (a notification, a call link) opens here, in place.
    LaunchedEffect(TogetherLayout.wanted) {
        TogetherLayout.wanted?.let { openWord(it); TogetherLayout.wanted = null }
    }
    DisposableEffect(Unit) {
        TogetherLayout.collapse = {
            when {
                word != null -> { close(); true }
                text.isNotEmpty() -> { text = ""; true }
                else -> false
            }
        }
        onDispose { TogetherLayout.collapse = null; TogetherLayout.focused = false }
    }

    val hole = rememberHole()
    val density = LocalDensity.current
    // Arriving from the lock screen: everything fades and rises in, top to bottom, a beat apart.
    val arrival = remember { androidx.compose.animation.core.Animatable(if (TogetherLayout.freshStart) 0f else 1f) }
    // Starting up: after Android's plain black start-up screen, the halo opens and everything arrives.
    LaunchedEffect(Unit) {
        if (TogetherLayout.freshStart) {
            TogetherLayout.freshStart = false
            Halo.emit(HaloEvent.Open)
            arrival.animateTo(1f, tween(700, delayMillis = 120, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    LaunchedEffect(com.gostupid.launcher.lock.LockState.unlocks) {
        if (com.gostupid.launcher.lock.LockState.unlocks > 0) { arrival.snapTo(0f); arrival.animateTo(1f, tween(560, easing = androidx.compose.animation.core.LinearEasing)) }
    }
    fun Modifier.arrive(i: Int) = this.graphicsLayer {
        val p = ((arrival.value - i * .06f) / .5f).coerceIn(0f, 1f)
        val e = Snappy.transform(p)
        alpha *= e
        translationY = (1 - e) * 18.dp.toPx()
    }
    // The say-it line starts just right of the camera hole and is centred on it.
    val promptStart = with(density) { (hole.center.x + hole.radius).toDp() } + 16.dp
    val promptTop = with(density) { hole.center.y.toDp() } - 17.dp
    val p = openness.value

    // What the phone knows right now, for the stream and the chips.
    val offline by produceState(false) {
        while (true) {
            value = runCatching { context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null }.getOrDefault(false)
            kotlinx.coroutines.delay(4_000)
        }
    }
    LaunchedEffect(Unit) { runCatching { com.gostupid.launcher.clock.TimerState.load(context) } }
    val timerRunning = com.gostupid.launcher.clock.TimerState.phase == com.gostupid.launcher.clock.TimerPhase.Running
    val second by produceState(0L, timerRunning) { while (timerRunning) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) } }
    // Reading [second] makes this follow the clock while a timer runs.
    val timerLeft = if (timerRunning) second.let { com.gostupid.launcher.clock.TimerState.remaining() } else null
    val items = remember(data, timerLeft?.let { (it + 999) / 1000 }) { stream(data, timerLeftMs = timerLeft) }
    val chips = remember(text, found, data, offline, timerRunning) {
        chipRow(text, found, com.gostupid.launcher.Product.words, data, offline = offline, timerLeftMs = timerLeft)
    }

    /** Opens the conversation with someone, with [body] written and waiting. Nothing is sent from the home screen. */
    fun writeTo(address: String, body: String) {
        if (com.gostupid.launcher.Product.WHOLE_PHONE) { Router.go(Route.Conversation(address, body)); openWord(Word.Messages) }
        else { dismissKeyboard(); com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.system.Handoff.text(address, body)) }
    }
    fun tap(chip: Chip) {
        when (val d = chip.does) {
            is ChipDo.Draft -> writeTo(d.address, d.body)
            is ChipDo.Call -> { placeCall(context, d.number); Seen.markCalls(context); onChanged() }
            ChipDo.Wifi -> {
                val on = runCatching { com.gostupid.launcher.system.Wifi(context).setEnabled(true) }.getOrDefault(false)
                if (on) com.gostupid.launcher.ui.Notice.show("Wi-fi on")
                else com.gostupid.launcher.system.Privilege.open(context, com.gostupid.launcher.system.Privilege.switchFor("wifi"))
            }
            ChipDo.StopTimer -> com.gostupid.launcher.clock.TimerState.reset(context)
            is ChipDo.Tool -> { notesStart = NotesStart.List; openWord(d.word) }
            ChipDo.More -> { dismissKeyboard(); TogetherLayout.openDrawer?.invoke() }
            is ChipDo.Run -> run(d.match)
        }
    }
    fun tapItem(item: StreamItem) {
        when (item.via) {
            Via.Sms, Via.Call -> item.address?.let { writeTo(it, "") }
            Via.Clock -> { dismissKeyboard(); open(Screen.Clock) }
        }
    }

    // The home screen is always ready to be typed at: whenever it is at rest, the say-it line holds the keyboard.
    val sayFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val locked = com.gostupid.launcher.lock.LockState.locked
    LaunchedEffect(word, shown, locked, com.gostupid.launcher.lock.LockState.wakes, TogetherLayout.covered) {
        if (word == null && shown == null && !locked && !TogetherLayout.covered) {
            kotlinx.coroutines.delay(120)
            runCatching { sayFocus.requestFocus() }
            keyboard?.show()
        } else if (TogetherLayout.covered) keyboard?.hide()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            // The top line: say it, or where you are inside the open tool.
            Row(
                Modifier.fillMaxWidth().padding(start = promptStart, top = promptTop.coerceAtLeast(8.dp), end = 24.dp).height(34.dp).arrive(0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("›", style = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = Muted))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    val here = word?.let { (chrome.title ?: it.label).lowercase() }
                    if (text.isEmpty()) Text(here ?: "say it", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = if (here != null) Ink else Color(0xFF3A3A3A)))
                    BasicTextField(
                        value = text,
                        onValueChange = { v ->
                            if (word != null) word = null
                            text = v.lowercase()
                            Halo.emit(if (v.isEmpty()) HaloEvent.Close else HaloEvent.Type)
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = Ink),
                        cursorBrush = SolidColor(Ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onGo = { found.firstOrNull()?.let(::run) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(sayFocus).testTag("say-it"),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text("${status.time} · ${status.battery}", style = Meta)
            }
            Spacer(Modifier.height(10.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Home. The stream fills the screen with the chips under it; typing swaps the stream for
                // what return will do. It fades out from under a tool as the tool opens.
                if (p < 1f) Column(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - p * 1.7f).coerceIn(0f, 1f) }) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp).arrive(2)) {
                        if (text.isNotBlank()) Answer(found, thinking, modelMissing, onGetModel = { dismissKeyboard(); text = ""; open(Screen.Settings) })
                        else StreamList(items, status, ::tapItem)
                    }
                    ChipRow(chips, Modifier.arrive(4), ::tap)
                }
                // The open tool takes the screen, rising a little into place.
                val w = shown
                if (w != null) Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = ((p - .25f) / .75f).coerceIn(0f, 1f)
                        translationY = (1f - p) * 22.dp.toPx()
                    },
                ) { ToolContent(w, notesStart, onClose = ::close, onChanged = onChanged) }
            }
        }
    }
}

/** The stream: newest lowest, by the thumb. Each row says who or what, a line of it, where it came from and when. */
@Composable
private fun StreamList(items: List<StreamItem>, status: Status, onTap: (StreamItem) -> Unit) {
    if (items.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(bottom = 14.dp), verticalArrangement = Arrangement.Bottom) {
            Text("ALL CLEAR", style = Kicker)
            Text("Nothing new", style = TextStyle(fontFamily = Grotesk, fontSize = 38.sp, letterSpacing = (-.6).sp, color = Ink), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
            Text(status.date, style = Meta)
        }
        return
    }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), reverseLayout = true) {
        items(items.size, key = { items[items.lastIndex - it].key }) { n ->
            val item = items[items.lastIndex - n]
            Column(
                Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap(item) }
                    .padding(vertical = 11.dp).testTag("stream-${item.key}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.waiting) { Dot(); Spacer(Modifier.width(9.dp)) }
                    Text(item.title, style = RowName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(item.via.mark, style = TextStyle(fontFamily = Mono, fontSize = 9.sp, letterSpacing = 1.3.sp, color = Muted),
                        modifier = Modifier.padding(start = 10.dp).border(1.dp, Faint, androidx.compose.foundation.shape.CircleShape).padding(horizontal = 6.dp, vertical = 2.dp))
                    if (item.time.isNotEmpty()) Text(item.time, style = Meta, modifier = Modifier.padding(start = 10.dp))
                }
                Text(item.text, style = TextStyle(fontFamily = Grotesk, fontSize = 15.sp, lineHeight = 20.sp, color = Muted), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/**
 * The chips above the keyboard. What fits the moment is outlined bright and comes first; the tools
 * follow in an order that never changes. While typing, the filled chip is what return runs.
 */
@Composable
private fun ChipRow(chips: List<Chip>, modifier: Modifier = Modifier, onTap: (Chip) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).testTag("chips"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(chips.size, key = { chips[it].label + chips[it].moment }) { n ->
            val chip = chips[n]
            val shape = androidx.compose.foundation.shape.CircleShape
            Row(
                Modifier.clip(shape)
                    .then(if (chip.first) Modifier.background(Ink) else Modifier.border(1.dp, if (chip.moment) Ink else Faint, shape))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap(chip) }
                    .padding(horizontal = 13.dp, vertical = 7.dp).testTag("chip-${chip.label}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (chip.first) "${chip.label} ↵" else chip.label, maxLines = 1,
                    style = TextStyle(fontFamily = Grotesk, fontSize = 15.sp, color = if (chip.first) Color.Black else Ink))
                if (chip.waiting) { Spacer(Modifier.width(7.dp)); Dot() }
            }
        }
    }
}

/**
 * The tool itself: the whole thing, in place. Nothing here opens a second screen. The map runs nearly
 * edge to edge with rounded corners; the rest keep the page margin. The top line has already cleared
 * the status bar and the camera hole, so nothing inside needs to again.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ToolContent(word: Word, notesStart: NotesStart, onClose: () -> Unit, onChanged: () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(com.gostupid.launcher.LocalAppBar provides true) {
        Box(Modifier.fillMaxSize().consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.safeDrawing)) {
            when (word) {
                Word.Phone -> com.gostupid.launcher.phone.PhoneScreen()
                Word.Messages -> com.gostupid.launcher.messages.MessagesScreen()
                Word.Music -> com.gostupid.launcher.music.MusicScreen()
                Word.Notes -> Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) { NotesStage(notesStart, onChanged) }
                Word.Camera -> com.gostupid.launcher.camera.CameraScreen(secure = false, onExit = onClose, card = true)
                Word.Maps -> Box(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))) {
                    com.gostupid.launcher.maps.MapsScreen(onExit = onClose)
                }
                // The phone's own apps: these never open in place.
                Word.Mail, Word.Wallet -> Unit
            }
        }
    }
}

/**
 * What's been typed, answered where the stream was: what return will do, in large, with a word about
 * it. The other things it could mean are the chips underneath.
 */
@Composable
private fun Answer(found: List<Match>, thinking: Boolean, modelMissing: Boolean = false, onGetModel: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        val first = found.firstOrNull()
        when {
            first != null -> {
                Text(if (first.act is Act.Answer) "ANSWER" else "RETURN DOES THIS", style = Kicker)
                Text(first.label, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Grotesk, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-.5).sp, color = Ink),
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp).testTag("answer"))
                val hint = first.hint.ifEmpty { first.person?.name ?: if (first.app != null) "app" else if (first.screen != null) "open" else "" }
                if (hint.isNotEmpty()) Text(hint, style = Meta)
                if (thinking) Text("thinking…", style = Meta, modifier = Modifier.padding(top = 10.dp).testTag("thinking"))
            }
            thinking -> Text("thinking…", style = Meta, modifier = Modifier.padding(vertical = 14.dp).testTag("thinking"))
            modelMissing -> Column(Modifier.padding(vertical = 10.dp)) {
                Text("not something the rules know", style = Meta)
                WordAction("ADD THE MODEL FOR SENTENCES LIKE THIS →", onClick = onGetModel, modifier = Modifier.testTag("get-model"))
            }
            else -> Text("nothing called that", style = Meta, modifier = Modifier.padding(vertical = 14.dp))
        }
    }
}
