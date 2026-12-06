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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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

/** Together: one line to say it, the one thing that needs you, and five words that open in place. */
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
@Composable
fun TogetherScreen(status: Status, data: HomeData, open: (Screen) -> Unit = {}, onChanged: () -> Unit = {}, startWith: Word? = null) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var word by rememberSaveable { mutableStateOf(startWith) }
    var text by rememberSaveable { mutableStateOf("") }
    var target by remember { mutableStateOf<Thread?>(null) }
    var notesStart by remember { mutableStateOf(NotesStart.List) }
    val now = remember(data) { nowItems(data) }
    val found = remember(text, data.people, data.apps) { matches(text, data.people, data.apps) }

    // The name of the tool you open travels from its row up into the top line, and back down when
    // you leave, so you can see where it went. Positions are in this screen's own coordinates.
    var frame by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val rest = remember { androidx.compose.runtime.mutableStateMapOf<Word, Offset>() }
    var promptAt by remember { mutableStateOf<Offset?>(null) }
    var flying by remember { mutableStateOf<Pair<Word, Boolean>?>(null) }
    val fly = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(flying) {
        if (flying != null) { fly.snapTo(0f); fly.animateTo(1f, tween(FlowMs, easing = FlowEase)); flying = null }
    }

    fun dismissKeyboard() { keyboard?.hide(); focus.clearFocus() }
    fun close() { if (word != null) Halo.emit(HaloEvent.Close); word?.let { flying = it to false }; word = null; text = ""; target = null; notesStart = NotesStart.List; onChanged() }
    fun openWord(w: Word, label: String = w.label) {
        dismissKeyboard(); word = w; text = label; Halo.emit(HaloEvent.Open)
        flying = w to true
        // Looking is enough: opening a tool clears its dot and its card.
        when (w) {
            Word.Phone -> { Seen.markCalls(context); onChanged() }
            Word.Messages -> { Seen.markMessages(context); onChanged() }
            else -> Unit
        }
    }
    fun threadFor(number: String, name: String) = data.threads.firstOrNull { it.address.filter(Char::isDigit).takeLast(8) == number.filter(Char::isDigit).takeLast(8) }
        ?: Thread(number, name, "", "", 0, false)
    fun run(m: Match) {
        val p = m.person
        when {
            p != null && m.verb == "call" -> { placeCall(context, p.number); openWord(Word.Phone, m.label) }
            p != null -> { target = threadFor(p.number, p.name); openWord(Word.Messages, m.label) }
            m.word != null -> openWord(m.word, m.label)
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
    DisposableEffect(Unit) {
        TogetherLayout.collapse = {
            when {
                word != null -> { close(); true }
                text.isNotEmpty() -> { text = ""; dismissKeyboard(); true }
                else -> false
            }
        }
        onDispose { TogetherLayout.collapse = null; TogetherLayout.focused = false }
    }

    val hole = rememberHole()
    val density = LocalDensity.current
    // Arriving from the lock screen: everything fades and rises in, top to bottom, a beat apart.
    val arrival = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(com.gostupid.launcher.lock.LockState.unlocks) {
        if (com.gostupid.launcher.lock.LockState.unlocks > 0) { arrival.snapTo(0f); arrival.animateTo(1f, tween(560, easing = androidx.compose.animation.core.LinearEasing)) }
    }
    fun Modifier.arrive(i: Int) = this.graphicsLayer {
        val p = ((arrival.value - i * .06f) / .5f).coerceIn(0f, 1f)
        val e = Snappy.transform(p)
        alpha = e
        translationY = (1 - e) * 18.dp.toPx()
    }
    // The say-it line starts just right of the camera hole and is centred on it.
    val promptStart = with(density) { (hole.center.x + hole.radius).toDp() } + 16.dp
    val promptTop = with(density) { hole.center.y.toDp() } - 17.dp

    Box(Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { frame = it }) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            // Say it
            Row(
                Modifier.fillMaxWidth().padding(start = (promptStart - 24.dp).coerceAtLeast(0.dp), top = promptTop.coerceAtLeast(8.dp)).height(34.dp).arrive(0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("›", style = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = Muted))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f).alpha(if (flying != null) 0f else 1f).onGloballyPositioned { c -> frame?.let { promptAt = it.localPositionOf(c, Offset.Zero) } }) {
                    // Empty line: the open tool's name, or the invitation to say something.
                    if (text.isEmpty()) Text(word?.label ?: "say it", style = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = if (word != null) Ink else Color(0xFF3A3A3A)))
                    BasicTextField(
                        value = text,
                        onValueChange = { v ->
                            if (word != null) { word = null; target = null }
                            text = v.lowercase()
                            Halo.emit(if (v.isEmpty()) HaloEvent.Close else HaloEvent.Type)
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = Ink),
                        cursorBrush = SolidColor(Ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onGo = { found.firstOrNull()?.let(::run) }),
                        modifier = Modifier.fillMaxWidth().testTag("say-it"),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text("${status.time} · ${status.battery}", style = Meta)
            }
            Spacer(Modifier.height(10.dp))

            // What needs you, or what you're typing
            AnimatedVisibility(
                visible = word == null && text.isBlank(),
                enter = expandVertically(tween(240, easing = Snappy)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(220, easing = Snappy)) + fadeOut(tween(120)),
            ) {
                Box(Modifier.arrive(2)) { NowPager(now, status,
                    onCall = { placeCall(context, it); Seen.markCalls(context); onChanged() },
                    onText = { number, name -> target = threadFor(number, name); openWord(Word.Messages) },
                    onReply = { target = it; openWord(Word.Messages) },
                    onThread = { Router.go(Route.Conversation(it.address)) },
                    onNote = { how -> notesStart = how; openWord(Word.Notes) },
                    onMaps = { open(Screen.Maps) },
                ) }
            }
            AnimatedVisibility(visible = word == null && text.isNotBlank(), enter = fadeIn(tween(200)), exit = fadeOut(tween(120))) {
                Suggestions(found, ::run)
            }

            // The five words
            val lit = found.mapNotNull { it.word }.toSet()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val total = maxHeight
                val small = 0.dp
                val count = Word.entries.size
                // At rest the names sit packed at the bottom, in easy reach; an open tool takes the room above.
                val row = minOf(66.dp, total / count)
                val gap by animateDpAsState(if (word == null) total - row * count else 0.dp, tween(260, easing = Snappy), label = "gap")
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(gap))
                    Word.entries.forEach { w ->
                        val h by animateDpAsState(
                            when { word == null -> row; w == word -> total - small * (count - 1); else -> small },
                            tween(260, easing = Snappy), label = "word-height",
                        )
                        val dim by animateFloatAsState(
                            when { word != null && w != word -> 0f; word == null && text.isNotBlank() && w !in lit -> .18f; else -> 1f },
                            tween(140), label = "dim",
                        )
                        WordSection(
                            word = w, state = when { word == null -> 0; w == word -> 1; else -> -1 },
                            waiting = waiting(w, data),
                            hideName = flying?.first == w,
                            // While its name flies home, a closing tool's content fades out under it.
                            fading = flying?.takeIf { it.first == w && !it.second }?.let { 1f - fly.value },
                            onPlaced = { c -> if (word == null && flying == null && text.isBlank() && arrival.value == 1f) frame?.let { rest[w] = it.localPositionOf(c, Offset.Zero) } },
                            modifier = Modifier.height(h).alpha(dim).arrive(3 + w.ordinal),
                            onToggle = { if (word == w) close() else { target = null; notesStart = NotesStart.List; openWord(w) } },
                        ) {
                            when (w) {
                                Word.Phone -> PhoneStage(data, open)
                                Word.Messages -> MessagesStage(data, target)
                                Word.Notes -> NotesStage(notesStart, onChanged)
                                Word.Maps -> CardMap { open(Screen.Maps) }
                                Word.Camera -> CardCamera { open(Screen.Camera) }
                                Word.Music -> CardMusic { open(Screen.Music) }
                            }
                        }
                    }
                }
            }
        }

        flying?.let { (w, opening) ->
            val from = rest[w]
            val to = promptAt
            if (from != null && to != null) {
                val t = if (opening) fly.value else 1f - fly.value
                val size = 34f + (22f - 34f) * t
                Text(
                    w.label,
                    style = TextStyle(fontFamily = Grotesk, fontSize = size.sp, letterSpacing = (-size * .015f).sp, color = Ink),
                    maxLines = 1,
                    modifier = Modifier.offset { IntOffset((from.x + (to.x - from.x) * t).roundToInt(), (from.y + (to.y - from.y) * t).roundToInt()) },
                )
            }
        }
    }
}

@Composable
private fun NowPager(
    items: List<Now>, status: Status,
    onCall: (String) -> Unit, onText: (String, String) -> Unit, onReply: (Thread) -> Unit,
    onThread: (Thread) -> Unit, onNote: (NotesStart) -> Unit, onMaps: () -> Unit,
) {
    val count = items.size.coerceAtLeast(1)
    val pager = rememberPagerState { count }
    var last by remember { mutableIntStateOf(0) }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage != last) Halo.emit(if (pager.currentPage > last) HaloEvent.SwipeForward else HaloEvent.SwipeBack)
        last = pager.currentPage
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (count > 1) repeat(count) { i -> Box(Modifier.width(5.dp).height(5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (i == pager.currentPage) Ink else Faint)) }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth()) { page ->
            val item = items.getOrNull(page)
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp)) {
                if (item == null) {
                    Text("ALL CLEAR", style = Kicker)
                    Text("Nothing new", style = TextStyle(fontFamily = Grotesk, fontSize = 38.sp, letterSpacing = (-.6).sp, color = Ink), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                    Text(status.date, style = Meta)
                    return@Column
                }
                Text(item.kicker.uppercase(), style = Kicker)
                Text(
                    item.headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Grotesk, fontSize = 38.sp, letterSpacing = (-.6).sp, color = Ink),
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    when (item) {
                        is Now.Missed -> { Underlined("CALL") { onCall(item.call.number) }; Underlined("TEXT") { onText(item.call.number, item.call.name ?: item.call.number) } }
                        is Now.Unread -> { Underlined("REPLY") { onReply(item.thread) }; Underlined("OPEN") { onThread(item.thread) } }
                        is Now.Note -> { Underlined("OPEN") { onNote(NotesStart.Latest) }; Underlined("NEW NOTE +") { onNote(NotesStart.New) } }
                        is Now.Home -> Underlined("GO →", onMaps)
                    }
                }
            }
        }
    }
}

@Composable
private fun Underlined(label: String, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Text(label, style = Action)
        Box(Modifier.padding(top = 5.dp).height(1.dp).width((label.length * 9).dp).background(Ink))
    }
}

@Composable
private fun Suggestions(found: List<Match>, run: (Match) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (found.isEmpty()) Text("nothing called that", style = Meta, modifier = Modifier.padding(vertical = 14.dp))
        found.forEachIndexed { i, m ->
            Row(
                Modifier.fillMaxWidth().clickable { run(m) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(m.label, style = TextStyle(fontFamily = Grotesk, fontSize = 24.sp, color = Ink))
                if (i == 0) Text("  ↵", style = Meta)
                Spacer(Modifier.weight(1f))
                Text(m.person?.name ?: if (m.app != null) "app" else if (m.screen != null) "open" else "", style = Meta)
            }
        }
    }
}

/** One word: big while idle, the whole stage when open (state 1), a small label when another is open (state -1). */
@Composable
private fun WordSection(
    word: Word, state: Int, waiting: Boolean, modifier: Modifier,
    hideName: Boolean = false, fading: Float? = null, onPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val size = 34f
    // The tool's content eases in under the top line as its name arrives there.
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(state == 1) {
        if (state == 1) shown.animateTo(1f, tween(FlowMs, delayMillis = 70, easing = FlowEase)) else shown.snapTo(0f)
    }
    Column(modifier.fillMaxWidth().clipToBounds()) {
        if (state != 1) Row(
            Modifier.fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                word.label,
                style = TextStyle(fontFamily = Grotesk, fontSize = size.sp, letterSpacing = (-size * .015f).sp, color = if (state == -1) Muted else Ink),
                maxLines = 1,
                modifier = Modifier.alpha(if (hideName) 0f else 1f).onGloballyPositioned(onPlaced),
            )
            Spacer(Modifier.weight(1f))
            // One red dot: something is waiting in this tool.
            if (waiting) androidx.compose.foundation.Canvas(Modifier.width(20.dp).height(20.dp).testTag("dot-${word.label}")) {
                drawCircle(Alert.copy(alpha = .28f), 8.dp.toPx())
                drawCircle(Alert, 4.dp.toPx())
            }
        }
        if (state == 1 || fading != null) Column(
            Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp).graphicsLayer {
                val a = if (state == 1) shown.value else fading ?: 0f
                alpha = a
                translationY = (1f - a) * 14.dp.toPx()
            },
            content = content,
        )
    }
}

// ---------- What each word opens into ----------

@Composable
private fun StageAction(label: String, color: Color = Ink, onClick: () -> Unit) {
    Text(label, style = Action.copy(color = color), modifier = Modifier.clickable(onClick = onClick).padding(vertical = 12.dp))
}

@Composable
private fun StageRow(title: String, meta: String, dot: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot) { Box(Modifier.width(6.dp).height(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Ink)); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = RowName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ColumnScope.PhoneStage(data: HomeData, open: (Screen) -> Unit) {
    val context = LocalContext.current
    var dialing by remember { mutableStateOf(false) }
    var number by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<Pair<String, String>?>(null) }
    if (dialing) {
        Text(number.ifEmpty { "—" }, style = TextStyle(fontFamily = Mono, fontSize = 30.sp, color = Ink), modifier = Modifier.padding(bottom = 8.dp))
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Text(key.toString(), style = TextStyle(fontFamily = Grotesk, fontSize = 28.sp, color = Ink, textAlign = TextAlign.Center),
                        modifier = Modifier.weight(1f).clickable { if (number.length < 16) { number += key; Halo.emit(HaloEvent.Tick) } }.padding(vertical = 12.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            StageAction("BACK", Muted) { if (number.isEmpty()) dialing = false else number = number.dropLast(1) }
            Spacer(Modifier.weight(1f))
            StageAction("CALL →") { if (number.isNotEmpty()) placeCall(context, number) }
        }
    } else {
        Row(Modifier.fillMaxWidth()) {
            StageAction("+ NEW CALL") { dialing = true }
            Spacer(Modifier.weight(1f))
            StageAction("CONTACTS →", Muted) { open(Screen.Contacts) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(data.recents.distinctBy { it.number }.take(15)) { call ->
                val kind = when (call.kind) { CallKind.Missed -> "missed"; CallKind.Incoming -> "in"; CallKind.Outgoing -> "out" }
                StageRow(call.name ?: call.number, "$kind · ${shortTime(call.date)}") { sheet = (call.name ?: call.number) to call.number }
            }
            if (data.recents.isEmpty()) item { Text("No recent calls", style = Meta) }
        }
    }
    sheet?.let { (name, num) ->
        ContactActionSheet(
            name = name, number = num,
            onCall = { sheet = null; placeCall(context, num) },
            onMessage = { sheet = null; Router.go(Route.Conversation(num)) },
            onDismiss = { sheet = null },
        )
    }
}

@Composable
private fun ColumnScope.MessagesStage(data: HomeData, start: Thread?) {
    val context = LocalContext.current
    var replyTo by remember(start) { mutableStateOf(start) }
    // Reading a conversation marks it read and clears its notification.
    LaunchedEffect(replyTo) {
        val t = replyTo ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { if (t.threadId >= 0) SmsRepository(context).markRead(t.threadId) }
        runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancel(t.address.hashCode()) }
    }
    var composing by remember { mutableStateOf(false) }
    var to by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    Flow(replyTo to composing, forward = replyTo != null || composing, modifier = Modifier.weight(1f).fillMaxWidth()) { (thread, writing) ->
    Column(Modifier.fillMaxSize()) {
    if (thread != null || writing) {
        Text(thread?.name ?: "New message", style = TextStyle(fontFamily = Grotesk, fontSize = 26.sp, color = Ink))
        if (thread != null && thread.snippet.isNotEmpty()) Text(thread.snippet, style = RowName.copy(color = Muted), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
        if (thread == null) InlineField(to, "To") { to = it }
        InlineField(body, "Write…") { body = it; sent = false }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            StageAction("BACK", Muted) { replyTo = null; composing = false; body = ""; to = "" }
            Spacer(Modifier.weight(1f))
            if (thread != null && thread.date > 0) { StageAction("THREAD", Muted) { Router.go(Route.Conversation(thread.address)) }; Spacer(Modifier.width(22.dp)) }
            StageAction(if (sent) "SENT" else "SEND →") {
                val address = thread?.address ?: to.trim()
                if (address.isNotEmpty() && body.isNotBlank() && SmsRepository(context).send(address, body.trim())) { body = ""; sent = true }
            }
        }
    } else {
        StageAction("+ NEW MESSAGE") { composing = true }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(data.threads) { t -> StageRow(t.name, "${t.time} · ${t.snippet}", dot = t.unread) { replyTo = t; sent = false } }
            if (data.threads.isEmpty()) item { Text("No messages", style = Meta) }
        }
    }
    }
    }
}

@Composable
private fun InlineField(value: String, hint: String, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (value.isEmpty()) Text(hint, style = RowName.copy(color = Color(0xFF3A3A3A)))
        BasicTextField(value, onChange, textStyle = RowName, cursorBrush = SolidColor(Ink), modifier = Modifier.fillMaxWidth())
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Faint))
}
