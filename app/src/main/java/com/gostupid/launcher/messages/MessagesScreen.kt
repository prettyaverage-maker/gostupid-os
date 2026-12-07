package com.gostupid.launcher.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.phone.DefaultAppHint
import com.gostupid.launcher.phone.placeCall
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
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface MessagesView {
    data object Inbox : MessagesView
    data object New : MessagesView
    data class Thread(val address: String, val draft: String = "") : MessagesView
}

/**
 * Messages: a plain inbox, unread marked with a dot. Tap someone for the whole conversation, with
 * the reply at the bottom. The inbox and a conversation trade places with a slide, in the same card.
 */
@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    val repo = remember { SmsRepository(context) }
    val contacts = remember { ContactsRepository(context) }
    var view by remember { mutableStateOf<MessagesView>(MessagesView.Inbox) }
    val events = SmsEvents.version

    LaunchedEffect(Router.pending) { Router.take<Route.Conversation>()?.let { view = MessagesView.Thread(it.address, it.draft) } }
    InnerBack(view != MessagesView.Inbox) { view = MessagesView.Inbox }

    Flow(view, forward = view != MessagesView.Inbox, modifier = Modifier.fillMaxSize()) { v ->
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            when (v) {
                MessagesView.Inbox -> {
                    var conversations by remember { mutableStateOf(emptyList<Pair<Conversation, String>>()) }
                    LaunchedEffect(events) {
                        conversations = withContext(Dispatchers.IO) { repo.conversations().map { it to (contacts.nameFor(it.address) ?: it.address) } }
                    }
                    if (!remember { repo.isDefault }) DefaultAppHint("messaging", "android.app.role.SMS")
                    Inbox(conversations, onOpen = { view = MessagesView.Thread(it.address) }, onNew = { view = MessagesView.New })
                }
                MessagesView.New -> {
                    ScreenTitle("new message")
                    var all by remember { mutableStateOf(emptyList<Contact>()) }
                    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { contacts.all() } }
                    NewMessage(all, onBack = { view = MessagesView.Inbox }) { view = MessagesView.Thread(it) }
                }
                is MessagesView.Thread -> {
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

/** The inbox stacks up from the thumb: the latest conversation lowest, + NEW MESSAGE under it. */
@Composable
fun Inbox(conversations: List<Pair<Conversation, String>>, onOpen: (Conversation) -> Unit, onNew: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(conversations, key = { it.first.threadId }) { (c, name) ->
                ListRow(name, (if (c.fromMe) "You: " else "") + c.snippet, trailing = shortTime(c.date), dot = c.unread > 0) { onOpen(c) }
            }
            if (conversations.isEmpty()) item { Text("No messages yet", style = Look.Meta, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        WordAction("+ NEW MESSAGE", onClick = onNew, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp).testTag("new-message"))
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
    startDraft: String = "", name: String = "", onBack: () -> Unit = {},
) {
    var draft by remember(startDraft) { mutableStateOf(startDraft) }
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
                        Box(
                            Modifier.widthIn(max = widest).clip(shape)
                                .then(if (m.fromMe) Modifier.background(Look.Ink) else Modifier.border(1.dp, Look.Faint, shape))
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                        ) { Text(m.body, style = TextStyle(fontFamily = Outfit, fontSize = 17.sp, lineHeight = 23.sp, color = if (m.fromMe) Color.Black else Look.Ink)) }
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
            WordAction("CALL", color = Look.Muted, onClick = onCall)
        }
    }
}
