package com.gostupid.launcher.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.notify.Chat
import com.gostupid.launcher.notify.Chats
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.Seek
import com.gostupid.launcher.phone.DefaultAppHint
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.together.Dot
import com.gostupid.launcher.together.Flow
import com.gostupid.launcher.together.ListRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ui.InnerBack
import com.gostupid.launcher.ui.Notice
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private sealed interface MessagesView {
    data object Inbox : MessagesView
    data object Archived : MessagesView
    data object New : MessagesView
    data class Thread(val address: String, val draft: String = "") : MessagesView
}

/**
 * Messages: a plain inbox, unread marked with a dot. Tap someone for the whole conversation, with
 * the reply at the bottom. Swipe someone sideways to put the conversation away or delete it. The
 * inbox and a conversation trade places with a slide, in the same card.
 */
@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    val repo = remember { SmsRepository(context) }
    val contacts = remember { ContactsRepository(context) }
    var view by remember { mutableStateOf<MessagesView>(MessagesView.Inbox) }
    val events = SmsEvents.version
    var conversations by remember { mutableStateOf(emptyList<Pair<Conversation, String>>()) }
    var away by remember { mutableStateOf(Archive.load(context)) }
    val chatsVersion = Chats.version
    LaunchedEffect(events, chatsVersion) {
        conversations = withContext(Dispatchers.IO) {
            (repo.conversations().map { it to (contacts.nameFor(it.address) ?: it.address) } + chatConversations(context)).sortedByDescending { it.first.date }
        }
    }
    val (live, putAway) = remember(conversations, away) { sortAway(conversations, away) }
    val scope = rememberCoroutineScope()
    val delete: (Conversation) -> Unit = { c ->
        scope.launch {
            if (c.address.startsWith(Chat.PREFIX)) {
                // Another app's conversation: GoStupid forgets its copy. The app keeps its own.
                withContext(Dispatchers.IO) { Chats.remove(context, c.address.removePrefix(Chat.PREFIX)); Archive.take(context, c.threadId) }
                away = Archive.load(context)
            } else if (withContext(Dispatchers.IO) { repo.delete(c.threadId, c.address) }) {
                away = Archive.load(context)
            } else {
                // Only the phone's messaging app may delete texts. Put it away rather than pretend.
                away = Archive.put(context, c)
                Notice.show("Only the phone's messaging app can delete. Archived it instead.")
            }
        }
    }

    LaunchedEffect(Router.pending) { Router.take<Route.Conversation>()?.let { view = MessagesView.Thread(it.address, it.draft) } }
    InnerBack(view != MessagesView.Inbox) { view = MessagesView.Inbox }

    Flow(view, forward = view != MessagesView.Inbox, modifier = Modifier.fillMaxSize()) { v ->
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            when (v) {
                MessagesView.Inbox -> {
                    if (!remember { repo.isDefault }) DefaultAppHint("messaging", "android.app.role.SMS")
                    Inbox(
                        live, onOpen = { view = MessagesView.Thread(it.address) }, onNew = { view = MessagesView.New },
                        archived = putAway.size, onArchived = { view = MessagesView.Archived },
                        onPutAway = { away = Archive.put(context, it) }, onDelete = delete,
                    )
                }
                MessagesView.Archived -> {
                    ScreenTitle("archived")
                    Inbox(
                        putAway, onOpen = { view = MessagesView.Thread(it.address) }, onNew = { view = MessagesView.Inbox },
                        onPutAway = { away = Archive.take(context, it.threadId) }, onDelete = delete,
                        putAwayWord = "BRING BACK", bottomWord = "‹ MESSAGES", empty = "Nothing archived", kind = "archived",
                    )
                }
                MessagesView.New -> {
                    ScreenTitle("new message")
                    var all by remember { mutableStateOf(emptyList<Contact>()) }
                    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { contacts.all() } }
                    NewMessage(all, onBack = { view = MessagesView.Inbox }) { view = MessagesView.Thread(it) }
                }
                is MessagesView.Thread -> if (v.address.startsWith(Chat.PREFIX)) {
                    // A conversation from another messaging app, as its notifications told it.
                    val chat = remember(v.address, chatsVersion) { Chats.byAddress(context, v.address) }
                    ScreenTitle(chat?.name ?: "messages")
                    LaunchedEffect(chat?.id, chatsVersion) { chat?.let { Chats.markRead(context, it.id) } }
                    val openApp = { chat?.let { com.gostupid.launcher.apps.AppShelf.launch(context, it.app) }; Unit }
                    Thread(
                        messages = remember(chat) { chatMessages(chat) },
                        onSend = {},
                        onSendTracked = { text, token ->
                            if (chat == null || !Chats.reply(context, chat.id, text)) {
                                Outgoing.status[token] = Delivery.Failed
                                Notice.show("Can't reply from here now: its notification has gone. Reply in ${chat?.label ?: "the app"}.")
                            }
                        },
                        onCall = openApp,
                        startDraft = v.draft,
                        name = chat?.name.orEmpty(),
                        onBack = { view = MessagesView.Inbox },
                        otherWord = "OPEN ${chat?.label?.uppercase() ?: "APP"}",
                    )
                } else {
                    val name = remember(v.address) { contacts.nameFor(v.address) ?: v.address }
                    ScreenTitle(name)
                    var threadId by remember(v.address) { mutableStateOf(-1L) }
                    var messages by remember(v.address) { mutableStateOf(emptyList<Message>()) }
                    LaunchedEffect(v.address, events) {
                        withContext(Dispatchers.IO) {
                            if (threadId < 0) threadId = repo.threadId(v.address)
                            messages = repo.messages(threadId, v.address)
                            repo.markRead(threadId)
                        }
                    }
                    Thread(
                        messages = messages,
                        onSend = { text -> if (!repo.send(v.address, text)) Notice.show("Couldn't send. Check the SMS permission and signal.") },
                        onSendTracked = { text, token -> if (!repo.send(v.address, text, token)) Notice.show("Couldn't send. Check the SMS permission and signal.") },
                        onCall = { placeCall(context, v.address) },
                        startDraft = v.draft,
                        name = name,
                        onBack = { view = MessagesView.Inbox },
                    )
                }
            }
        }
    }
}

/** The conversations whose name or last message holds [query], whatever its case. With nothing asked, all of them. */
fun findConversations(conversations: List<Pair<Conversation, String>>, query: String): List<Pair<Conversation, String>> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return conversations
    return conversations.filter { (c, name) -> name.lowercase().contains(q) || c.snippet.lowercase().contains(q) }
}

private val RowName = Paper.Figure.copy(fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-.01f).em)
private val RowSaid = Paper.Sub.copy(fontSize = 15.sp, lineHeight = 20.sp)
private val RowMeta = Paper.Label.copy(lineHeight = 14.sp, letterSpacing = .12f.em)
/** The room the lens and the words beside it take at the bottom, over the list. */
private val BarHeight = 60.dp

/**
 * The inbox stacks up from the thumb: the latest conversation lowest, the lens and NEW MESSAGE under it,
 * and a line at the top saying how many are waiting. Only the latest [Archive.SHOWN] are listed until
 * SHOW MORE, which sits above the oldest of them. The lens grows into a field that finds conversations by
 * name or by what was said last, among all of them; what it finds is listed ten at a time the same way.
 * Swiping a conversation sideways (or holding it) trades it for what can be done with it.
 */
@Composable
fun Inbox(
    conversations: List<Pair<Conversation, String>>,
    onOpen: (Conversation) -> Unit,
    onNew: () -> Unit,
    archived: Int = 0,
    onArchived: () -> Unit = {},
    onPutAway: (Conversation) -> Unit = {},
    onDelete: (Conversation) -> Unit = {},
    putAwayWord: String = "ARCHIVE",
    bottomWord: String = "NEW MESSAGE",
    empty: String = "No messages yet",
    kind: String = "messages",
) {
    var all by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var seeking by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val found = remember(conversations, query) { findConversations(conversations, query) }
    val shown = if (all) found else found.take(Archive.SHOWN)
    val waiting = conversations.count { it.first.unread > 0 }
    // The words beside the lens step aside while it is a field, which covers them.
    val words by animateFloatAsState(if (seeking) 0f else 1f, tween(200), label = "words")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(kind.uppercase(), style = Paper.Label, maxLines = 1, modifier = Modifier.weight(1f))
            Text(if (waiting > 0) "$waiting WAITING" else "NONE WAITING", style = Paper.Label, maxLines = 1)
            if (waiting > 0) Dot(Modifier.padding(start = 6.dp), size = 7.dp)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize()
                    // While the field is open, a tap on nothing in particular is focus going away from it.
                    .then(if (seeking) Modifier.pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } } else Modifier),
                reverseLayout = true,
                contentPadding = PaddingValues(bottom = BarHeight),
            ) {
                if (query.isNotBlank() && found.isEmpty()) item(key = "none") {
                    Text("No one here by that name.", style = Paper.Sub.copy(fontSize = 20.sp, lineHeight = 26.sp), modifier = Modifier.padding(vertical = 12.dp).testTag("none-found"))
                }
                items(shown, key = { it.first.threadId }) { (c, name) ->
                    SwipeRow(
                        open = open == c.threadId,
                        onOpen = { open = if (it) c.threadId else null },
                        modifier = Modifier.testTag("conversation-${c.threadId}"),
                        actions = { RowActions(name, putAwayWord, onClose = { open = null }, onPutAway = { open = null; onPutAway(c) }, onDelete = { open = null; onDelete(c) }) },
                    ) {
                        ConversationRow(
                            name, (if (c.fromMe) "You: " else "") + c.snippet,
                            meta = listOf(c.source, shortTime(c.date)).filter { it.isNotEmpty() }.joinToString(" · ").uppercase(),
                            waiting = c.unread > 0, onHold = { open = c.threadId },
                        ) { open = null; onOpen(c) }
                    }
                }
                if (found.size > shown.size) item(key = "more") {
                    WordAction("SHOW MORE  ${found.size - shown.size}", underlined = true, modifier = Modifier.testTag("show-more")) { all = true }
                }
                if (conversations.isEmpty()) item { Text(empty, style = Look.Meta, modifier = Modifier.padding(vertical = 12.dp)) }
            }
            // What scrolls under the lens fades into the ground.
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(BarHeight).background(Brush.verticalGradient(0f to Color.Transparent, .46f to Paper.Ground)))
            // The lens sits 16dp from the edge, as on the board, and opens across all but 16dp of the screen.
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().bleed(8.dp).padding(top = 4.dp, bottom = 8.dp)) {
                Row(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(start = 64.dp, end = 8.dp).graphicsLayer { alpha = words },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WordAction(bottomWord, underlined = true, enabled = !seeking, onClick = onNew, modifier = Modifier.testTag("new-message"))
                    Spacer(Modifier.weight(1f))
                    if (archived > 0) WordAction("ARCHIVED  $archived", color = Look.Muted, enabled = !seeking, onClick = onArchived, modifier = Modifier.testTag("archived"))
                }
                Seek(
                    query, { query = it }, "Find", Modifier.align(Alignment.CenterStart).testTag("seek"),
                    label = "Find a conversation", closeLabel = "Stop finding", onOpen = { seeking = it },
                )
            }
        }
    }
}

/** Lays this out [by] wider than its place on each side: the page's margin, that much narrower here. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val side = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + side * 2, maxWidth = constraints.maxWidth + side * 2))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

/** A conversation in the inbox: who, what was said last, where it is kept and when, and the dot while it waits. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(name: String, said: String, meta: String, waiting: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onLongClick = onHold, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = RowName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (said.isNotEmpty()) Text(said, style = RowSaid, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(start = 12.dp, top = 5.dp), horizontalAlignment = Alignment.End) {
            Text(meta, style = RowMeta, maxLines = 1)
            if (waiting) Dot(Modifier.padding(top = 7.dp).testTag("waiting"))
        }
    }
}

/** What a swiped conversation turns into: who it is, and the two things you can do. Delete asks once more. */
@Composable
private fun RowActions(name: String, putAwayWord: String, onClose: () -> Unit, onPutAway: () -> Unit, onDelete: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (sure) "Delete it for good?" else name, style = Look.Name.copy(color = Look.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
        if (sure) {
            WordAction("KEEP", modifier = Modifier.padding(start = 16.dp).testTag("keep"), onClick = onClose)
            WordAction("DELETE", underlined = true, modifier = Modifier.padding(start = 20.dp).testTag("delete-sure"), onClick = onDelete)
        } else {
            WordAction(putAwayWord, modifier = Modifier.padding(start = 16.dp).testTag("put-away"), onClick = onPutAway)
            WordAction("DELETE", modifier = Modifier.padding(start = 20.dp).testTag("delete")) { sure = true }
        }
    }
}

/**
 * A row that follows a sideways drag. Past a short pull, in either direction, it trades places
 * with its [actions]; the same swipe on the actions puts the row back.
 */
@Composable
fun SwipeRow(open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier = Modifier, actions: @Composable () -> Unit, content: @Composable () -> Unit) {
    var pull by remember { mutableFloatStateOf(0f) }
    val reach = with(LocalDensity.current) { 48.dp.toPx() }
    val isOpen by rememberUpdatedState(open)
    Box(
        modifier.fillMaxWidth().pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = { if (abs(pull) > reach) onOpen(!isOpen); pull = 0f },
                onDragCancel = { pull = 0f },
            ) { change, amount -> change.consume(); pull += amount }
        },
    ) {
        Box(Modifier.graphicsLayer { translationX = pull * 0.6f; alpha = 1f - (abs(pull) / (reach * 3f)).coerceAtMost(0.7f) }) {
            if (open) actions() else content()
        }
    }
}

/** Who to write to: the field is at the bottom with the people it finds stacking up from it. */
@Composable
fun NewMessage(contacts: List<Contact>, onBack: () -> Unit = {}, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        val digits = query.filter { it.isDigit() || it == '+' }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            if (digits.length >= 3 && digits.length == query.filterNot { it == ' ' }.length) item {
                ListRow("Send to $query", "A NEW NUMBER") { onPick(digits) }
            }
            ContactsRepository.filter(contacts, query).forEach { c ->
                c.numbers.forEach { n -> item { ListRow(c.name, "${n.label} · ${n.number}".uppercase()) { onPick(n.number) } } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                if (query.isEmpty()) Text("Name or number", style = Look.Field20.copy(color = Look.Ghost))
                BasicTextField(
                    query, { query = it }, singleLine = true, textStyle = Look.Field20, cursorBrush = SolidColor(Look.Ink),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("to"),
                )
            }
            WordAction("‹ MESSAGES", color = Look.Muted, onClick = onBack, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** Other messaging apps' conversations as inbox rows, kept in the app whose name they carry as their source. */
fun chatConversations(context: android.content.Context): List<Pair<Conversation, String>> =
    if (!Chats.on(context)) emptyList() else Chats.all(context).mapNotNull { c ->
        val last = c.last ?: return@mapNotNull null
        val said = (if (last.fromMe) "You: " else if (c.group && last.sender != null) "${last.sender}: " else "") + last.text.ifEmpty { "Photo" }
        Conversation(c.threadId, c.address, said, last.time, if (c.unread) 1 else 0, fromMe = false, source = c.label) to c.name
    }

/** A chat's messages as bubbles. In a group each one says who it's from. */
fun chatMessages(chat: Chat?): List<Message> = chat?.messages.orEmpty().mapIndexed { i, m ->
    val words = if (chat!!.group && !m.fromMe && m.sender != null) "${m.sender}: ${m.text}".trimEnd(' ', ':').let { if (m.text.isEmpty()) m.sender else it } else m.text
    Message(i + 1L, words, m.time, m.fromMe, if (m.fromMe) Delivery.Sent else Delivery.Received, image = m.image)
}

/** Where the web addresses are in a message, and the address each one opens. */
fun linksIn(text: String): List<Pair<IntRange, String>> {
    val found = mutableListOf<Pair<IntRange, String>>()
    val m = android.util.Patterns.WEB_URL.matcher(text)
    while (m.find()) {
        val shown = m.group()
        // An email address is not a web page, and a bare word with a dot needs a real start to count.
        if (m.start() > 0 && text[m.start() - 1] == '@') continue
        val address = if (shown.startsWith("http://", true) || shown.startsWith("https://", true)) shown else "https://$shown"
        found += (m.start() until m.end()) to address
    }
    return found
}

/** A message's words with its web addresses underlined and tappable. They open in the phone's browser. */
fun withLinks(text: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(text)
    linksIn(text).forEach { (range, address) ->
        addLink(
            androidx.compose.ui.text.LinkAnnotation.Url(address, androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))),
            range.first, range.last + 1,
        )
    }
}

/** A picture that came with a message, in black and white like everything else. Tap it to see it whole. */
@Composable
private fun Picture(path: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    }
    bitmap?.let {
        androidx.compose.foundation.Image(
            it, contentDescription = "Picture", contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }),
            modifier = modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        )
    }
}

private val stamp = SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault())

/**
 * What to say about a message's delivery. A bubble you just sent takes the network's answer as soon
 * as it comes. A stored message still marked as sending long after the fact is shown with its time:
 * the phone never heard back, and "sending" would be a lie.
 */
fun deliveryShown(m: Message, answer: Delivery?, now: Long = System.currentTimeMillis()): Delivery = when {
    m.id < 0 && answer != null -> answer
    m.delivery == Delivery.Sending && now - m.date > 3 * 60_000 -> Delivery.Sent
    else -> m.delivery
}

/**
 * The stored conversation plus anything just sent that the phone hasn't stored yet. Once a stored
 * message matches one you sent (same words, same moment), the stored one takes its place.
 */
fun withPending(messages: List<Message>, pending: List<Message>): List<Message> =
    // In time order, so a reply that arrives after your text sits below it, not above.
    (messages + pending.filter { p -> messages.none { it.fromMe && it.body == p.body && it.date >= p.date - 10_000 } }).sortedBy { it.date }

/** Whether a time belongs above this message: the first one, and after any quiet quarter of an hour. */
fun startsNewStretch(previous: Message?, m: Message): Boolean = previous == null || m.date - previous.date > 15 * 60_000

/**
 * A conversation. Theirs are outlined on the left, yours filled on the right; the time is said once
 * per stretch rather than on every bubble. The reply field sits at the bottom, by the keyboard.
 */
@Composable
fun Thread(
    messages: List<Message>, onSend: (String) -> Unit, onCall: () -> Unit, onSendTracked: ((String, Long) -> Unit)? = null,
    startDraft: String = "", name: String = "", onBack: () -> Unit = {}, otherWord: String = "CALL",
) {
    var draft by remember(startDraft) { mutableStateOf(startDraft) }
    // A picture being looked at whole. Back, or a tap, puts it away.
    var viewing by remember { mutableStateOf<String?>(null) }
    InnerBack(viewing != null) { viewing = null }
    val list = rememberLazyListState()
    // What you've just sent shows at once, before the phone has stored it, and rises into place.
    var pending by remember { mutableStateOf(emptyList<Message>()) }
    val shown = remember(messages, pending) { withPending(messages, pending) }
    LaunchedEffect(messages) { pending = pending.filter { p -> messages.none { it.fromMe && it.body == p.body && it.date >= p.date - 10_000 } } }
    LaunchedEffect(shown.size) { if (shown.isNotEmpty()) list.animateScrollToItem(shown.lastIndex + 1) }
    val send = { text: String ->
        // The token ties this bubble to the network's answer, so it can say sent or failed by itself.
        val token = System.nanoTime()
        pending = pending + Message(id = -token, body = text, date = System.currentTimeMillis(), fromMe = true, delivery = Delivery.Sending)
        onSendTracked?.invoke(text, token) ?: onSend(text)
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val widest = maxWidth * .8f
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                items(shown.size, key = { shown[it].id }) { i ->
                    val m = shown[i]
                    // A message you just sent starts down by the writing field and settles up into the thread.
                    val rise = remember(m.id) { Animatable(if (m.id < 0) 0f else 1f) }
                    LaunchedEffect(m.id) { rise.animateTo(1f, spring(dampingRatio = .82f, stiffness = 260f)) }
                    Column(
                        Modifier.fillMaxWidth().animateItem().graphicsLayer {
                            alpha = rise.value.coerceIn(0f, 1f)
                            translationY = (1f - rise.value) * 64.dp.toPx()
                            val sc = .94f + .06f * rise.value
                            scaleX = sc; scaleY = sc
                            transformOrigin = TransformOrigin(1f, 1f)
                        },
                        horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start,
                    ) {
                        if (startsNewStretch(shown.getOrNull(i - 1), m)) Text(
                            stamp.format(Date(m.date)).uppercase(), style = Look.Meta.copy(fontSize = 10.sp, color = Look.Ghost),
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).align(Alignment.CenterHorizontally),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        val shape = RoundedCornerShape(18.dp)
                        m.image?.let { path ->
                            Picture(path, Modifier.widthIn(max = widest).padding(bottom = if (m.body.isEmpty()) 0.dp else 4.dp).clip(shape).testTag("picture")) { viewing = path }
                        }
                        if (m.body.isNotEmpty()) Box(
                            Modifier.widthIn(max = widest).clip(shape)
                                .then(if (m.fromMe) Modifier.background(Look.Ink) else Modifier.border(1.dp, Look.Faint, shape))
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                        ) { Text(remember(m.body) { withLinks(m.body) }, style = TextStyle(fontFamily = Outfit, fontSize = 17.sp, lineHeight = 23.sp, color = if (m.fromMe) Color.Black else Look.Ink)) }
                        when (deliveryShown(m, Outgoing.status[-m.id])) {
                            Delivery.Sending -> Text("SENDING…", style = Look.Meta.copy(fontSize = 10.sp), modifier = Modifier.padding(top = 4.dp))
                            Delivery.Failed -> Text("NOT SENT · TAP TO RETRY", style = Look.Meta.copy(fontSize = 10.sp, color = Look.Alert),
                                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { send(m.body) }.padding(top = 4.dp, bottom = 4.dp))
                            else -> Unit
                        }
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(22.dp)).background(Look.Field).padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                if (draft.isEmpty()) Text(if (name.isBlank()) "Reply" else "Reply to ${name.substringBefore(' ')}", style = Look.Field20.copy(fontSize = 18.sp, color = Look.Ghost), maxLines = 1)
                BasicTextField(
                    value = draft, onValueChange = { draft = it },
                    textStyle = Look.Field20.copy(fontSize = 18.sp), cursorBrush = SolidColor(Look.Ink), maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions.Default,
                    modifier = Modifier.fillMaxWidth().testTag("reply"),
                )
            }
            WordAction("SEND →", color = if (draft.isBlank()) Look.Ghost else Look.Ink, enabled = draft.isNotBlank(), modifier = Modifier.padding(start = 12.dp).testTag("send")) {
                send(draft.trim()); draft = ""
            }
        }
        // Under the field, by the thumb: back to the inbox, and ring them instead.
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            WordAction("‹ MESSAGES", onClick = onBack)
            Spacer(Modifier.weight(1f))
            WordAction(otherWord, color = Look.Muted, onClick = onCall)
        }
    }
    // Over the conversation, which stays as it was underneath: nothing typed or scrolled is lost.
    viewing?.let { path ->
        Box(
            Modifier.fillMaxSize().background(Color.Black).testTag("picture-whole")
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { viewing = null },
            contentAlignment = Alignment.Center,
        ) { Picture(path, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) { viewing = null } }
    }
    }
}
