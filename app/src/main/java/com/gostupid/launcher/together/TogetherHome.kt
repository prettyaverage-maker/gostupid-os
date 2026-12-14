package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Screen
import com.gostupid.launcher.Status
import com.gostupid.launcher.messages.SmsEvents
import com.gostupid.launcher.messages.SmsRepository
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Hairline
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.PaperCard
import com.gostupid.launcher.paper.RedLight
import com.gostupid.launcher.paper.Table
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.system.Week
import com.gostupid.launcher.ui.ContactActionSheet
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Paper.Ink
private val Muted = Paper.Grey
private val Snappy = CubicBezierEasing(.2f, .8f, .2f, 1f)

private val Meta = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted)

/** Together: one line to say it, the one thing that needs you, and five words that open in place. */
@Composable
fun TogetherHome(status: Status, open: (Screen) -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val data by produceState(HomeData(), SmsEvents.version, refresh, com.gostupid.launcher.lock.LockState.unlocks, com.gostupid.launcher.apps.AppShelf.version, com.gostupid.launcher.system.Pickups.version) {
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

    // What's on the home screen: GoStupid's tools (less any taken off), then the apps you've put there.
    val shelf = com.gostupid.launcher.apps.AppShelf.version
    val chosen = remember(shelf) { com.gostupid.launcher.apps.AppShelf.homeWords(context) }
    val homeApps = remember(shelf, data.apps) { com.gostupid.launcher.apps.AppShelf.homeApps(context).mapNotNull { p -> data.apps.firstOrNull { it.packageName == p } } }
    val names = chosen.size + homeApps.size
    // The cards carry their tables only while every name under them keeps a row big enough to press.
    // That is found out by looking, at rest, and then kept, so nothing flips back and forth.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    var tables by remember(names, now.size, config.screenHeightDp, config.fontScale) { mutableStateOf(true) }
    val ime = androidx.compose.foundation.layout.WindowInsets.ime
    val density = LocalDensity.current
    val keyboardUp by remember(ime, density) { androidx.compose.runtime.derivedStateOf { ime.getBottom(density) > 0 } }

    // Where the travelling name starts (its row at rest) and ends (the top line), in this screen's coordinates.
    var frame by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val rest = remember { androidx.compose.runtime.mutableStateMapOf<Word, Offset>() }
    var promptAt by remember { mutableStateOf<Offset?>(null) }
    var titleLeft by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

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
                if (done.open != null) openWord(done.open) else { dismissKeyboard(); text = ""; onChanged() }
            }
            // GoStupid rings and opens its own Phone and Messages; a build that leaves those to the phone's own
            // apps opens them with the number filled in instead.
            p != null && m.verb == "call" -> { placeCall(context, p.number); if (com.gostupid.launcher.Product.OWN_CALLS) openWord(Word.Phone) else { dismissKeyboard(); text = "" } }
            p != null && !com.gostupid.launcher.Product.OWN_TEXTS -> { dismissKeyboard(); text = ""; com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.system.Handoff.text(p.number, "")) }
            p != null -> { Router.go(Route.Conversation(p.number)); openWord(Word.Messages) }
            m.word != null -> openWord(m.word)
            m.screen != null -> { dismissKeyboard(); text = ""; open(m.screen) }
            m.app != null -> {
                dismissKeyboard(); text = ""
                if (!com.gostupid.launcher.apps.AppShelf.launch(context, m.app.packageName)) com.gostupid.launcher.ui.Notice.show("Can't open ${m.app.label} here")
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
                text.isNotEmpty() -> { text = ""; dismissKeyboard(); true }
                else -> false
            }
        }
        onDispose { TogetherLayout.collapse = null; TogetherLayout.focused = false }
    }

    val hole = rememberHole()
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
        // A beat apart, but never so late that the last names on a full home screen don't finish arriving.
        val p = ((arrival.value - minOf(i * .06f, .5f)) / .5f).coerceIn(0f, 1f)
        val e = Snappy.transform(p)
        alpha *= e
        translationY = (1 - e) * 18.dp.toPx()
    }
    // The say-it line starts just right of the camera hole's rings and is centred on it.
    val promptStart = with(density) { (hole.center.x + hole.radius).toDp() } + BesideHole
    val promptTop = with(density) { hole.center.y.toDp() } - 17.dp
    val p = openness.value
    val inFlight = shown != null && p > 0.001f && p < 0.999f

    Box(Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { frame = it }) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            // The top line: say it, or where you are inside the open tool. [titleLeft] is where its words
            // start inside the field, so the opening tool's name can land exactly on them.
            val line: @Composable (TextAlign) -> Unit = { align ->
                val here = word?.let { (chrome.title ?: it.label).lowercase() }
                if (text.isEmpty()) Text(here ?: "say it", maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align,
                    onTextLayout = { titleLeft = it.getLineLeft(0) },
                    style = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = if (here != null) Ink else Muted),
                    modifier = Modifier.fillMaxWidth())
                BasicTextField(
                    value = text,
                    onValueChange = { v ->
                        if (word != null) word = null
                        text = v.lowercase()
                        Halo.emit(if (v.isEmpty()) HaloEvent.Close else HaloEvent.Type)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, color = Ink, textAlign = align),
                    cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { found.firstOrNull()?.let(::run) }),
                    modifier = Modifier.fillMaxWidth().testTag("say-it"),
                )
            }
            val lineBox = Modifier.alpha(if (inFlight) 0f else 1f).onGloballyPositioned { c -> frame?.let { promptAt = it.localPositionOf(c, Offset.Zero) } }
            val phoneBars = com.gostupid.launcher.system.LocalPhoneBars.current
            if (holeIsCentred(hole) || phoneBars) {
                // A camera hole in the middle of the top edge: the clock and the battery sit either side of it,
                // and the say-it line is centred under it, with the whole width to type in.
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, top = promptTop.coerceAtLeast(8.dp), end = 24.dp).height(34.dp).arrive(0),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // With the phone's own status bar on screen, the clock and battery are its to show.
                    if (!phoneBars) Text(status.time, style = Meta, modifier = Modifier.testTag("clock"))
                    Spacer(Modifier.weight(1f))
                    if (!phoneBars) Text(status.battery, style = Meta)
                }
                Box(Modifier.fillMaxWidth().padding(start = 24.dp, top = 4.dp, end = 24.dp).arrive(1).then(lineBox)) { line(TextAlign.Center) }
            } else Row(
                Modifier.fillMaxWidth().padding(start = promptStart, top = promptTop.coerceAtLeast(8.dp), end = 24.dp).height(34.dp).arrive(0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("›", style = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = Muted))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f).then(lineBox)) { line(TextAlign.Start) }
                Spacer(Modifier.width(12.dp))
                Text("${status.time} · ${status.battery}", style = Meta)
            }
            Spacer(Modifier.height(10.dp))

            // What needs you. It folds away as a tool opens or as you type.
            val folded = maxOf(p, typing)
            Box(
                Modifier.fillMaxWidth().fold(1f - folded).graphicsLayer { alpha = (1f - folded * 1.7f).coerceIn(0f, 1f) }.arrive(2),
            ) {
                NowPager(now, data.week, status, data.at, tables, awake = folded < 1f,
                    onCall = { placeCall(context, it); Seen.markCalls(context); onChanged() },
                    onText = { number, _ -> Router.go(Route.Conversation(number)); openWord(Word.Messages) },
                    onReply = { Router.go(Route.Conversation(it.address)); openWord(Word.Messages) },
                    onThread = { Router.go(Route.Conversation(it.address)); openWord(Word.Messages) },
                    onNote = { how -> notesStart = how; openWord(Word.Notes) },
                    onMaps = { openWord(Word.Maps) },
                )
            }
            if (typing > 0.01f && word == null) Box(Modifier.padding(horizontal = 24.dp).graphicsLayer { alpha = typing }) { Suggestions(found, thinking, modelMissing, onGetModel = { dismissKeyboard(); text = ""; open(Screen.Settings) }, run = ::run) }

            // The tools. At rest their names sit packed at the bottom; the one you open grows to fill the
            // room while the others fold away beneath it.
            val lit = found.mapNotNull { it.word }.toSet()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val total = maxHeight
                // A tool opened from elsewhere while it's off the home screen still gets its place.
                val words = chosen + listOfNotNull(shown?.takeIf { it !in chosen })
                val count = names
                val row = minOf(66.dp, total / count.coerceAtLeast(1))
                if (tables && word == null && shown == null && text.isBlank() && typing == 0f && !keyboardUp && total < Paper.Press * count) SideEffect { tables = false }
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height((total - row * count) * (1f - p)))
                    words.forEach { w ->
                        val mine = w == shown
                        val dim by animateFloatAsState(if (word == null && text.isNotBlank() && w !in lit) .18f else 1f, Motion, label = "dim")
                        ToolSection(
                            word = w, mine = mine, p = if (shown == null) 0f else p, row = row, total = total,
                            waiting = waiting(w, data),
                            onPlaced = { c -> if (word == null && shown == null && text.isBlank() && arrival.value == 1f) frame?.let { rest[w] = it.localPositionOf(c, Offset.Zero) } },
                            modifier = Modifier
                                .height(if (mine) row + (total - row) * p else row * (1f - (if (shown == null) 0f else p)))
                                .graphicsLayer { alpha = if (mine) 1f else dim * (1f - (if (shown == null) 0f else p) * 1.7f).coerceIn(0f, 1f) }
                                .arrive(3 + w.ordinal),
                            onOpen = { notesStart = NotesStart.List; openWord(w) },
                        ) { ToolContent(w, notesStart, onClose = ::close, onChanged = onChanged) }
                    }
                    // The apps you've put on the home screen: a name each, like the tools, opening the app itself.
                    val away = if (shown == null) 0f else p
                    homeApps.forEachIndexed { i, app ->
                        val dim by animateFloatAsState(if (word == null && text.isNotBlank() && found.none { it.app?.packageName == app.packageName }) .18f else 1f, Motion, label = "dim")
                        Row(
                            Modifier.fillMaxWidth().height(row * (1f - away)).clipToBounds()
                                .graphicsLayer { alpha = dim * (1f - away * 1.7f).coerceIn(0f, 1f) }
                                .arrive(3 + Word.entries.size + i)
                                .padding(horizontal = 24.dp)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = p == 0f) {
                                    dismissKeyboard(); text = ""
                                    if (!com.gostupid.launcher.apps.AppShelf.launch(context, app.packageName)) com.gostupid.launcher.ui.Notice.show("Can't open ${app.label} here")
                                }
                                .testTag("home-app-${app.packageName}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(app.label.lowercase(), style = TextStyle(fontFamily = Grotesk, fontSize = 34.sp, letterSpacing = (-.5).sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // The open tool's name, on its way between its row and the top line. Scaled in a layer, so the
        // text is never laid out again mid-flight.
        val w = shown
        val from = w?.let { rest[it] }
        val to = promptAt?.let { it + Offset(titleLeft, 0f) }
        if (w != null && inFlight && from != null && to != null) {
            Text(
                w.label,
                style = TextStyle(fontFamily = Grotesk, fontSize = 34.sp, letterSpacing = (-.5).sp, color = Ink),
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    val s = 1f + (22f / 34f - 1f) * p
                    scaleX = s; scaleY = s
                    translationX = from.x + (to.x - from.x) * p
                    translationY = from.y + (to.y - from.y) * p
                },
            )
        }
    }
}

/** Shows a fraction of its content's height, from the top, without re-measuring the content each frame. */
private fun Modifier.fold(fraction: Float) = this.clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height * fraction.coerceIn(0f, 1f)).roundToInt()) { placeable.place(0, 0) }
}

/** Lays its content out once at [height], pinned to the top, however tall its parent currently is. */
private fun Modifier.pinnedHeight(height: androidx.compose.ui.unit.Dp) = this.layout { measurable, constraints ->
    val h = height.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
    layout(placeable.width, constraints.constrainHeight(h)) { placeable.place(0, 0) }
}

/**
 * One tool on the home screen. At rest it is its name (and a dot if something is waiting). As it
 * opens ([p] 0 → 1) the section grows; the tool itself is already laid out at full size underneath
 * and is simply uncovered, fading in, so nothing inside it has to re-arrange while it moves.
 */
@Composable
private fun ToolSection(
    word: Word, mine: Boolean, p: Float, row: androidx.compose.ui.unit.Dp, total: androidx.compose.ui.unit.Dp, waiting: Boolean,
    onPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit, modifier: Modifier, onOpen: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().clipToBounds()) {
        if (mine) Box(
            Modifier.fillMaxWidth().pinnedHeight(total).graphicsLayer {
                alpha = ((p - .25f) / .75f).coerceIn(0f, 1f)
                translationY = (1f - p) * 22.dp.toPx()
            },
        ) { content() }
        if (!mine || p < 1f) Row(
            Modifier.fillMaxWidth().height(row).padding(horizontal = 24.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = p == 0f, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                word.label,
                style = TextStyle(fontFamily = Grotesk, fontSize = 34.sp, letterSpacing = (-.5).sp, color = Ink),
                maxLines = 1,
                // The opening tool's own name is the one travelling; hide the copy left behind.
                modifier = Modifier.alpha(if (mine && p > 0f) 0f else 1f).onGloballyPositioned(onPlaced),
            )
            Spacer(Modifier.weight(1f))
            // One red dot: something is waiting in this tool.
            // Faded without a layer of its own, which would cut its glow off square.
            if (waiting) Dot(Modifier.size(20.dp).graphicsLayer { alpha = 1f - p; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }.testTag("dot-${word.label}"))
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
                Word.Calendar -> com.gostupid.launcher.calendar.CalendarScreen()
                // The phone's own apps: these never open in place.
                Word.Mail, Word.Wallet -> Unit
            }
        }
    }
}

/**
 * The cards: each thing that needs you (or one saying nothing does), then this week, always last.
 * Swipe between them, or press a number under them. With [tables] off there is too little room, and
 * the cards keep to what they are and what you can do. [awake] is false while a tool or the typing
 * covers them, and then nothing in them moves.
 */
@Composable
private fun NowPager(
    items: List<Now>, week: Week, status: Status, at: Long, tables: Boolean, awake: Boolean,
    onCall: (String) -> Unit, onText: (String, String) -> Unit, onReply: (Thread) -> Unit,
    onThread: (Thread) -> Unit, onNote: (NotesStart) -> Unit, onMaps: () -> Unit,
) {
    val count = items.size.coerceAtLeast(1) + 1
    val pager = rememberPagerState { count }
    val scope = rememberCoroutineScope()
    var last by remember { mutableIntStateOf(0) }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage != last) Halo.emit(if (pager.currentPage > last) HaloEvent.SwipeForward else HaloEvent.SwipeBack)
        last = pager.currentPage
    }
    // Every card is as tall as the tallest, so turning the page moves nothing under it.
    var tallest by remember(items, tables) { mutableIntStateOf(0) }
    val sameHeight = Modifier.heightIn(min = with(LocalDensity.current) { tallest.toDp() }).onSizeChanged { if (it.height > tallest) tallest = it.height }
    // All the cards are laid out, to know the tallest; only the one in front can be read or pressed by a screen reader.
    fun card(page: Int) = if (page == pager.currentPage) sameHeight else sameHeight.clearAndSetSemantics { }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        HorizontalPager(
            pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 16.dp,
            beyondViewportPageCount = count, verticalAlignment = Alignment.Top,
        ) { page ->
            val number = "%02d / %02d".format(java.util.Locale.ROOT, page + 1, count)
            val item = items.getOrNull(page)
            when {
                page == count - 1 -> WeekCard(week, number, tables, Modifier.testTag("week").then(card(page)))
                item == null -> PaperCard(card(page)) {
                    CardHeader(number, "all clear")
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Nothing new", style = Paper.Title)
                        Text(status.date, style = Paper.Sub)
                    }
                }
                else -> PaperCard(
                    card(page),
                    // What you can do sits at the card's bottom edge, in the same place on every card.
                    footer = {
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            when (item) {
                                is Now.Missed -> { WordAction("CALL", underlined = true) { onCall(item.call.number) }; WordAction("TEXT", underlined = true) { onText(item.call.number, item.call.name ?: item.call.number) } }
                                is Now.Unread -> { WordAction("REPLY", underlined = true) { onReply(item.thread) }; WordAction("OPEN", underlined = true) { onThread(item.thread) } }
                                is Now.Note -> { WordAction("OPEN", underlined = true) { onNote(NotesStart.Latest) }; WordAction("NEW NOTE +", underlined = true) { onNote(NotesStart.New) } }
                                is Now.Home -> WordAction("GO →", underlined = true, onClick = onMaps)
                            }
                        }
                    },
                ) {
                    CardHeader(number, item.kind, light = if (item.waiting) ({ RedLight(breathing = awake && page == pager.currentPage) }) else null)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.headline, style = Paper.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.sub.isNotEmpty()) Text(item.sub, style = Paper.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val fields = remember(item, at) { item.fields(at) }
                    if (tables && fields.isNotEmpty()) { Hairline(); Table(fields) }
                }
            }
        }
        Row(Modifier.padding(start = 24.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(count) { i ->
                val on = i == pager.currentPage
                val ink by animateColorAsState(if (on) Ink else Muted, tween(160), label = "tab")
                Box(
                    Modifier.size(Paper.Press)
                        .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { scope.launch { pager.animateScrollToPage(i) } }
                        .semantics { contentDescription = "Card ${i + 1} of $count" }
                        .testTag("tab-${i + 1}"),
                    contentAlignment = Alignment.Center,
                ) { Text("%02d".format(java.util.Locale.ROOT, i + 1), style = Paper.Tab.copy(color = ink)) }
            }
        }
    }
}

@Composable
private fun Suggestions(found: List<Match>, thinking: Boolean, modelMissing: Boolean = false, onGetModel: () -> Unit = {}, run: (Match) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (thinking) Text("thinking…", style = Meta, modifier = Modifier.padding(vertical = if (found.isEmpty()) 14.dp else 6.dp).testTag("thinking"))
        else if (found.isEmpty() && modelMissing) Column(Modifier.padding(vertical = 10.dp)) {
            Text("not something the rules know", style = Meta)
            WordAction("ADD THE MODEL FOR SENTENCES LIKE THIS →", onClick = onGetModel, modifier = Modifier.testTag("get-model"))
        }
        else if (found.isEmpty()) Text("nothing called that", style = Meta, modifier = Modifier.padding(vertical = 14.dp))
        found.forEachIndexed { i, m ->
            Row(
                Modifier.fillMaxWidth().clickable { run(m) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(m.label, style = TextStyle(fontFamily = Grotesk, fontSize = 24.sp, color = Ink))
                if (i == 0) Text("  ↵", style = Meta)
                Spacer(Modifier.weight(1f))
                Text(m.hint.ifEmpty { m.person?.name ?: if (m.app != null) "app" else if (m.screen != null) "open" else "" }, style = Meta)
            }
        }
    }
}

/** One word: big while idle, the whole stage when open (state 1), a small label when another is open (state -1). */
