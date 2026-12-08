package com.gostupid.launcher.notify

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

data class ChatMessage(val sender: String?, val text: String, val time: Long, val fromMe: Boolean)

/** A conversation in another messaging app, as its notifications told it. */
data class Chat(val id: String, val app: String, val label: String, val name: String, val group: Boolean, val messages: List<ChatMessage>, val unread: Boolean) {
    val last get() = messages.lastOrNull()
    /** A stand-in thread number for the inbox. Negative, so it can never be one of the phone's own. */
    val threadId: Long get() = -(abs(id.hashCode().toLong()) + 1)
    val address get() = PREFIX + id

    companion object {
        const val PREFIX = "chat:"
    }
}

/**
 * What a messaging app's notification says, as a conversation: who, and the messages it carries.
 * Null if it isn't a message (a summary of several, a backup notice, a call).
 */
fun readChat(app: String, label: String, n: Notification, tag: String?, postTime: Long): Chat? {
    if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
    val extras = n.extras ?: return null
    val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    if (style == null) {
        // No conversation inside: only take it if the app calls it a message.
        if (n.category != Notification.CATEGORY_MESSAGE) return null
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() || text.isEmpty()) return null
        return Chat("$app|${n.shortcutId ?: tag ?: title}", app, label, title, false, listOf(ChatMessage(null, text, postTime, false)), true)
    }
    val me = style.user.name?.toString()
    val messages = style.messages.mapNotNull { m ->
        val text = m.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return@mapNotNull null
        val sender = m.person?.name?.toString()
        ChatMessage(sender, text, m.timestamp.takeIf { it > 0 } ?: postTime, fromMe = m.person == null || (me != null && sender == me))
    }
    if (messages.isEmpty()) return null
    val name = style.conversationTitle?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
        ?: title.ifEmpty { messages.lastOrNull { !it.fromMe }?.sender ?: label }
    return Chat("$app|${n.shortcutId ?: tag ?: name}", app, label, name, style.isGroupConversation, messages, messages.last().fromMe.not())
}

/** Adds what a notification carried to what's already known, without repeating a message. */
fun mergeChat(known: Chat?, fresh: Chat, keep: Int = 60): Chat {
    if (known == null) return fresh.copy(messages = fresh.messages.sortedBy { it.time }.takeLast(keep))
    val have = known.messages.map { Triple(it.text, it.time, it.fromMe) }.toSet()
    // Your own replies were added the moment you sent them; the app then reports them back with its own time.
    val added = fresh.messages.filter { m ->
        Triple(m.text, m.time, m.fromMe) !in have && !(m.fromMe && known.messages.any { it.fromMe && it.text == m.text && abs(it.time - m.time) < 120_000 })
    }
    return known.copy(
        name = fresh.name, label = fresh.label, group = fresh.group,
        messages = (known.messages + added).sortedBy { it.time }.takeLast(keep),
        unread = known.unread || added.any { !it.fromMe },
    )
}

/**
 * Conversations from other messaging apps, gathered from their notifications so they can sit in
 * Messages beside your texts. GoStupid only knows what the notifications said: it never opens those
 * apps' own stores, and what it keeps stays in its own files on the phone.
 */
object Chats {
    var version by mutableIntStateOf(0)
        private set

    /** The reply button of each conversation's latest notification, while GoStupid is still running. */
    private val replies = mutableMapOf<String, NotificationCompat.Action>()

    private fun file(context: Context) = File(context.filesDir, "chats.json")
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("notify", Context.MODE_PRIVATE)

    fun on(context: Context) = prefs(context).getBoolean("chats", true)
    fun setOn(context: Context, on: Boolean) { prefs(context).edit().putBoolean("chats", on).apply(); version++ }

    @Synchronized fun all(context: Context): List<Chat> = runCatching {
        val a = JSONArray(file(context).readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val ms = o.getJSONArray("messages")
            Chat(
                o.getString("id"), o.getString("app"), o.getString("label"), o.getString("name"), o.optBoolean("group"),
                (0 until ms.length()).map { j -> ms.getJSONObject(j).let { m -> ChatMessage(m.optString("sender").ifEmpty { null }, m.getString("text"), m.getLong("time"), m.optBoolean("me")) } },
                o.optBoolean("unread"),
            )
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, chats: List<Chat>) {
        runCatching {
            file(context).writeText(JSONArray(chats.map { c ->
                JSONObject().put("id", c.id).put("app", c.app).put("label", c.label).put("name", c.name).put("group", c.group).put("unread", c.unread)
                    .put("messages", JSONArray(c.messages.map { JSONObject().put("sender", it.sender.orEmpty()).put("text", it.text).put("time", it.time).put("me", it.fromMe) }))
            }).toString())
        }
        version++
    }

    fun byAddress(context: Context, address: String): Chat? = all(context).firstOrNull { it.address == address }

    /** A notification from a messaging app arrived. */
    @Synchronized fun take(context: Context, fresh: Chat, n: Notification? = null) {
        if (n != null) replyAction(n)?.let { replies[fresh.id] = it }
        val known = all(context)
        write(context, known.filterNot { it.id == fresh.id } + mergeChat(known.firstOrNull { it.id == fresh.id }, fresh))
    }

    /** You've seen it, here or in the app itself. */
    @Synchronized fun markRead(context: Context, id: String) {
        val known = all(context)
        if (known.any { it.id == id && it.unread }) write(context, known.map { if (it.id == id) it.copy(unread = false) else it })
    }

    @Synchronized fun remove(context: Context, id: String) { replies.remove(id); write(context, all(context).filterNot { it.id == id }) }

    fun canReply(id: String) = id in replies

    /**
     * Answers through the app's own notification, exactly as replying from the notification would.
     * False if that notification has gone, in which case the reply has to be written in the app.
     */
    @Synchronized fun reply(context: Context, id: String, text: String): Boolean {
        val action = replies[id] ?: return false
        val inputs = action.remoteInputs ?: return false
        val sent = runCatching {
            val intent = Intent()
            RemoteInput.addResultsToIntent(inputs, intent, Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } })
            action.actionIntent!!.send(context, 0, intent)
        }.isSuccess
        if (sent) {
            val known = all(context)
            write(context, known.map { if (it.id == id) it.copy(messages = it.messages + ChatMessage(null, text, System.currentTimeMillis(), true), unread = false) else it })
        }
        return sent
    }

    /** The notification's reply button: the action that takes typed words. */
    private fun replyAction(n: Notification): NotificationCompat.Action? =
        (0 until NotificationCompat.getActionCount(n)).mapNotNull { NotificationCompat.getAction(n, it) }
            .firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true && a.actionIntent != null }
}
