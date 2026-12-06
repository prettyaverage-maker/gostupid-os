package com.gostupid.launcher.messages

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.os.IBinder
import android.provider.Telephony
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.gostupid.launcher.MainActivity
import com.gostupid.launcher.R
import com.gostupid.launcher.contacts.ContactsRepository

data class Conversation(val threadId: Long, val address: String, val snippet: String, val date: Long, val unread: Int, val fromMe: Boolean)

enum class Delivery { Received, Sending, Sent, Failed }

data class Message(val id: Long, val body: String, val date: Long, val fromMe: Boolean, val delivery: Delivery)

/** Bumped whenever a text arrives or a send finishes, so open screens reload. */
object SmsEvents {
    var version by mutableIntStateOf(0)
}

class SmsRepository(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    val isDefault get() = Sms.getDefaultSmsPackage(app) == app.packageName
    private fun canRead() = app.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun conversations(): List<Conversation> {
        if (!canRead()) return emptyList()
        val threads = linkedMapOf<Long, Conversation>()
        val unread = mutableMapOf<Long, Int>()
        runCatching {
            resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.READ), null, null, "${Sms.DATE} DESC")
                ?.use { c ->
                    while (c.moveToNext()) {
                        val thread = c.getLong(0)
                        val incoming = c.getInt(4) == Sms.MESSAGE_TYPE_INBOX
                        if (incoming && c.getInt(5) == 0) unread[thread] = (unread[thread] ?: 0) + 1
                        if (thread !in threads) {
                            threads[thread] = Conversation(thread, c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3), 0, !incoming)
                        }
                    }
                }
        }
        return threads.values.map { it.copy(unread = unread[it.threadId] ?: 0) }
    }

    fun threadId(address: String): Long = runCatching { Telephony.Threads.getOrCreateThreadId(app, address) }.getOrDefault(-1)

    fun messages(threadId: Long): List<Message> {
        if (!canRead() || threadId < 0) return emptyList()
        return runCatching {
            resolver.query(Sms.CONTENT_URI, arrayOf(Sms._ID, Sms.BODY, Sms.DATE, Sms.TYPE), "${Sms.THREAD_ID} = ?", arrayOf(threadId.toString()), "${Sms.DATE} ASC")
                ?.use { c ->
                    buildList {
                        while (c.moveToNext()) {
                            val type = c.getInt(3)
                            add(Message(
                                id = c.getLong(0),
                                body = c.getString(1).orEmpty(),
                                date = c.getLong(2),
                                fromMe = type != Sms.MESSAGE_TYPE_INBOX,
                                delivery = when (type) {
                                    Sms.MESSAGE_TYPE_INBOX -> Delivery.Received
                                    Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_QUEUED -> Delivery.Sending
                                    Sms.MESSAGE_TYPE_FAILED -> Delivery.Failed
                                    else -> Delivery.Sent
                                },
                            ))
                        }
                    }
                }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun markRead(threadId: Long) {
        if (!isDefault) return
        runCatching {
            resolver.update(Sms.CONTENT_URI, ContentValues().apply { put(Sms.READ, 1); put(Sms.SEEN, 1) },
                "${Sms.THREAD_ID} = ? AND ${Sms.READ} = 0", arrayOf(threadId.toString()))
        }
    }

    fun unreadCount(): Int = conversations().sumOf { it.unread }

    fun saveIncoming(address: String, body: String, date: Long): Uri? = runCatching {
        resolver.insert(Sms.Inbox.CONTENT_URI, ContentValues().apply {
            put(Sms.ADDRESS, address); put(Sms.BODY, body); put(Sms.DATE, date)
            put(Sms.DATE_SENT, date); put(Sms.READ, 0); put(Sms.SEEN, 0)
        })
    }.getOrNull()

    /**
     * Sends a text. As the default SMS app GoStupid records it itself; otherwise Android does.
     * [token] identifies this send to the screen that started it, so it can show sent or failed
     * even if the stored copy is slow or missing.
     */
    fun send(address: String, body: String, token: Long = System.nanoTime()): Boolean {
        if (app.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Send refused: no SEND_SMS permission")
            Outgoing.status[token] = Delivery.Failed
            return false
        }
        val default = isDefault
        val uri = if (default) store(address, body, Sms.MESSAGE_TYPE_OUTBOX) else null
        Log.i(TAG, "Sending: default SMS app=$default, stored as $uri")
        val sent = PendingIntent.getBroadcast(
            app, token.hashCode(),
            Intent(app, SmsSentReceiver::class.java).setData(uri)
                .putExtra(SmsSentReceiver.TOKEN, token).putExtra(SmsSentReceiver.ADDRESS, address).putExtra(SmsSentReceiver.BODY, body).putExtra(SmsSentReceiver.STORE, default),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return runCatching {
            val sms = app.getSystemService(SmsManager::class.java)
            val parts = sms.divideMessage(body)
            sms.sendMultipartTextMessage(address, null, parts, ArrayList(parts.mapIndexed { i, _ -> if (i == parts.lastIndex) sent else null }), null)
            SmsEvents.version++
            com.gostupid.launcher.together.Halo.emit(com.gostupid.launcher.together.HaloEvent.Sent)
            true
        }.getOrElse {
            Log.w(TAG, "Send failed before it left the phone", it)
            uri?.let { u -> setType(u, Sms.MESSAGE_TYPE_FAILED) }
            Outgoing.status[token] = Delivery.Failed
            false
        }
    }

    /** Writes one of your own messages into the phone's store. Null (and logged) if the store refuses. */
    fun store(address: String, body: String, type: Int): Uri? = runCatching {
        resolver.insert(Sms.CONTENT_URI, ContentValues().apply {
            put(Sms.ADDRESS, address); put(Sms.BODY, body); put(Sms.DATE, System.currentTimeMillis()); put(Sms.READ, 1); put(Sms.SEEN, 1); put(Sms.TYPE, type)
        })
    }.onFailure { Log.w(TAG, "Couldn't store the message", it) }.getOrNull()

    fun setType(uri: Uri, type: Int) = runCatching { resolver.update(uri, ContentValues().apply { put(Sms.TYPE, type) }, null, null) }
        .onFailure { Log.w(TAG, "Couldn't mark $uri as type $type", it) }
}

private const val TAG = "GoSms"

/** What became of each text sent this session, by its token: the network's answer, as soon as it comes. */
object Outgoing {
    val status = androidx.compose.runtime.mutableStateMapOf<Long, Delivery>()
}

/** Android calls this when the network has taken (or refused) a text. */
class SmsSentReceiver : BroadcastReceiver() {
    companion object {
        const val TOKEN = "token"; const val ADDRESS = "address"; const val BODY = "body"; const val STORE = "store"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        val row = intent.data
        Log.i(TAG, "Network answered: result=$resultCode (${if (ok) "sent" else "failed"}), stored row=$row")
        val repo = SmsRepository(context)
        if (row != null) repo.setType(row, if (ok) Sms.MESSAGE_TYPE_SENT else Sms.MESSAGE_TYPE_FAILED)
        // It went but was never stored (the store refused it earlier): store it now so it's in the thread.
        else if (intent.getBooleanExtra(STORE, false)) {
            val address = intent.getStringExtra(ADDRESS); val body = intent.getStringExtra(BODY)
            if (address != null && body != null) repo.store(address, body, if (ok) Sms.MESSAGE_TYPE_SENT else Sms.MESSAGE_TYPE_FAILED)
        }
        intent.getLongExtra(TOKEN, 0L).takeIf { it != 0L }?.let { Outgoing.status[it] = if (ok) Delivery.Sent else Delivery.Failed }
        SmsEvents.version++
    }
}

/** Incoming texts. Only the default SMS app gets this broadcast, and it must save the message itself. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parts = Sms.Intents.getMessagesFromIntent(intent) ?: return
        val repo = SmsRepository(context)
        parts.groupBy { it.displayOriginatingAddress.orEmpty() }.forEach { (address, pieces) ->
            val body = pieces.joinToString("") { it.displayMessageBody.orEmpty() }
            repo.saveIncoming(address, body, pieces.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis())
            notifyMessage(context, address, body)
        }
        SmsEvents.version++
        com.gostupid.launcher.together.Halo.emit(com.gostupid.launcher.together.HaloEvent.Incoming)
    }
}

/** Picture/group messages (MMS) aren't supported yet; say so instead of silently dropping them. */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        notifyMessage(context, null, "You received a picture or group message. GoStupid can't show these yet.")
    }
}

/** "Reply with a message" when declining a call. */
class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val address = intent?.data?.schemeSpecificPart?.substringBefore('?')
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (!address.isNullOrBlank() && !text.isNullOrBlank()) SmsRepository(this).send(address, text)
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

private const val CHANNEL = "messages"
const val EXTRA_ADDRESS = "com.gostupid.launcher.ADDRESS"

private fun notifyMessage(context: Context, address: String?, body: String) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH))
    val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply { address?.let { putExtra(EXTRA_ADDRESS, it) } }
    val title = address?.let { ContactsRepository(context).nameFor(it) ?: it } ?: "Messages"
    val notification = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_gostupid)
        .setContentTitle(title)
        .setContentText(body)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(context, address.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()
    runCatching { nm.notify(address.hashCode(), notification) }
}
