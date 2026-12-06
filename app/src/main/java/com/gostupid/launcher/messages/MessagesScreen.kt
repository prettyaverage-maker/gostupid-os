package com.gostupid.launcher.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.MobileStackShell
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.InnerBack
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.phone.DefaultAppHint
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.ui.Notice
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.SearchField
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

@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    val repo = remember { SmsRepository(context) }
    val contacts = remember { ContactsRepository(context) }
    var view by remember { mutableStateOf<MessagesView>(MessagesView.Inbox) }
    val events = SmsEvents.version

    LaunchedEffect(Router.pending) { Router.take<Route.Conversation>()?.let { view = MessagesView.Thread(it.address, it.draft) } }
    InnerBack(view != MessagesView.Inbox) { view = MessagesView.Inbox }

    when (val v = view) {
        MessagesView.Inbox -> {
            var conversations by remember { mutableStateOf(emptyList<Pair<Conversation, String>>()) }
            LaunchedEffect(events) {
                conversations = withContext(Dispatchers.IO) { repo.conversations().map { it to (contacts.nameFor(it.address) ?: it.address) } }
            }
            MobileStackShell(
                title = "Messages",
                onBack = { },
                content = {
                    if (!remember { repo.isDefault }) DefaultAppHint("messaging", "android.app.role.SMS")
                    Inbox(conversations, onOpen = { view = MessagesView.Thread(it.address) }, onNew = { view = MessagesView.New })
                },
            )
        }
        MessagesView.New -> {
            MobileStackShell(
                title = "New message",
                onBack = { view = MessagesView.Inbox },
                content = {
                    var all by remember { mutableStateOf(emptyList<Contact>()) }
                    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { contacts.all() } }
                    NewMessage(all) { view = MessagesView.Thread(it) }
                },
            )
        }
        is MessagesView.Thread -> {
            val name = remember(v.address) { contacts.nameFor(v.address) ?: v.address }
            MobileStackShell(
                title = name,
                onBack = { view = MessagesView.Inbox },
                content = {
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
                    )
                },
            )
        }
    }
}

@Composable
fun Inbox(conversations: List<Pair<Conversation, String>>, onOpen: (Conversation) -> Unit, onNew: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("MESSAGES", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onNew).padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Edit, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("NEW", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface))
                }
            }
        }
        if (conversations.isEmpty()) Text("No messages yet", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(conversations, key = { it.first.threadId }) { (c, name) ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.Normal,
                        ), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        Text((if (c.fromMe) "You: " else "") + c.snippet, style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = if (c.unread > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        ), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(shortTime(c.date), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp))
                        if (c.unread > 0) {
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NewMessage(contacts: List<Contact>, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        SearchField(query, { query = it }, "Name or number")
        val digits = query.filter { it.isDigit() || it == '+' }
        if (digits.length >= 3 && digits.length == query.trim().length) {
            Text("Send to $query", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().clickable { onPick(digits) }.padding(vertical = 14.dp))
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            ContactsRepository.filter(contacts, query).forEach { c ->
                c.numbers.forEach { n ->
                    item {
                        Column(Modifier.fillMaxWidth().clickable { onPick(n.number) }.padding(vertical = 10.dp)) {
                            Text(c.name, style = MaterialTheme.typography.bodyMedium)
                            Text("${n.label} · ${n.number}".uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
                        }
                    }
                }
            }
        }
    }
}

private val stamp = SimpleDateFormat("MMM d HH:mm", Locale.getDefault())

/** A conversation, laid out like the LightOS thread: your messages on the right, theirs on the left. */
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

@Composable
fun Thread(messages: List<Message>, onSend: (String) -> Unit, onCall: () -> Unit, onSendTracked: ((String, Long) -> Unit)? = null, startDraft: String = "") {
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

    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item { Spacer(Modifier.height(8.dp)) }
            items(shown, key = { it.id }) { m ->
                // A message you just sent starts down by the writing field and settles up into the thread.
                val rise = remember(m.id) { androidx.compose.animation.core.Animatable(if (m.id < 0) 0f else 1f) }
                LaunchedEffect(m.id) { rise.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .82f, stiffness = 260f)) }
                Column(
                    Modifier.fillMaxWidth().animateItem().graphicsLayer {
                        alpha = rise.value.coerceIn(0f, 1f)
                        translationY = (1f - rise.value) * 64.dp.toPx()
                        val sc = .94f + .06f * rise.value
                        scaleX = sc; scaleY = sc
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
                    },
                    horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start,
                ) {
                    val delivery = deliveryShown(m, Outgoing.status[-m.id])
                    Text(
                        when (delivery) {
                            Delivery.Sending -> "SENDING…"
                            Delivery.Failed -> "NOT SENT · TAP TO RETRY"
                            else -> stamp.format(Date(m.date)).uppercase()
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = if (delivery == Delivery.Failed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant),
                        modifier = if (delivery == Delivery.Failed) Modifier.clickable { send(m.body) } else Modifier,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        m.body,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp, color = if (m.fromMe) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.secondary),
                        textAlign = if (m.fromMe) TextAlign.End else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(0.85f),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.clickable(onClick = onCall).padding(10.dp).size(22.dp))
            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF111111)).padding(horizontal = 16.dp, vertical = 11.dp)) {
                if (draft.isEmpty()) Text("Message", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, color = MaterialTheme.colorScheme.outlineVariant))
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.Send, "Send",
                tint = if (draft.isBlank()) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clickable(enabled = draft.isNotBlank()) { send(draft.trim()); draft = "" }.padding(10.dp).size(22.dp),
            )
        }
    }
}