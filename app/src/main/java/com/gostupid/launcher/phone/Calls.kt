package com.gostupid.launcher.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.gostupid.launcher.MainActivity
import com.gostupid.launcher.Product
import com.gostupid.launcher.R
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.messages.EXTRA_ADDRESS
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.paper.Guest
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.agoLabel
import com.gostupid.launcher.ui.Notice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Live call state shared between the in-call service and the in-call screen. */
object CallManager {
    var calls by mutableStateOf(emptyList<Call>())
        private set
    var muted by mutableStateOf(false)
    var speaker by mutableStateOf(false)
    /** Bumped on every call state change so the UI re-reads [Call.getDetails]. */
    var version by mutableIntStateOf(0)
    internal var service: InCallService? = null

    val current: Call? get() = calls.lastOrNull { it.details.state != Call.STATE_DISCONNECTED }

    internal fun add(call: Call) { calls = calls + call; version++ }
    internal fun remove(call: Call) { calls = calls - call; version++ }

    fun answer() = current?.answer(VideoProfile.STATE_AUDIO_ONLY)
    fun decline() = current?.reject(false, null)
    fun hangUp() = current?.disconnect()
    fun toggleMute() = service?.setMuted(!muted)

    val onHold: Boolean get() = current?.details?.state == Call.STATE_HOLDING
    fun toggleHold() { current?.let { if (it.details.state == Call.STATE_HOLDING) it.unhold() else it.hold() } }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() = service?.setAudioRoute(if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)

    fun tone(digit: Char) {
        current?.playDtmfTone(digit)
        current?.stopDtmfTone()
    }
}

fun Call.number(): String = details.handle?.schemeSpecificPart.orEmpty()

open class GoInCallService : InCallService() {
    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            CallManager.version++
            if (state != Call.STATE_RINGING) cancelIncomingNotification(this@GoInCallService)
        }
        override fun onDetailsChanged(call: Call, details: Call.Details) { CallManager.version++ }
    }

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        call.registerCallback(callback)
        CallManager.add(call)
        val intent = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (call.details.state == Call.STATE_RINGING) showIncomingNotification(this, call, intent)
        runCatching { startActivity(intent) }
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        CallManager.remove(call)
        cancelIncomingNotification(this)
    }

    // Android 14+ reports mute and audio route separately; the older combined callback covers earlier versions.
    override fun onMuteStateChanged(isMuted: Boolean) { CallManager.muted = isMuted }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        CallManager.speaker = callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER
    }

    @Deprecated("Replaced by onMuteStateChanged and onCallEndpointChanged on Android 14+")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        CallManager.muted = audioState.isMuted
        CallManager.speaker = audioState.route == CallAudioState.ROUTE_SPEAKER
    }
}

private const val CALL_CHANNEL = "calls"
private const val INCOMING_ID = 41

/**
 * The incoming-call card: it pops over whatever you're doing, or fills the screen when the phone is
 * locked, with Answer and Decline on it. Also opens the call screen if that can't open by itself.
 */
private fun showIncomingNotification(context: Context, call: Call, intent: Intent) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CALL_CHANNEL, "Calls", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
    val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    fun action(code: Int, what: String) = PendingIntent.getBroadcast(
        context, code, Intent(context, CallActionReceiver::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE,
    )
    val name = ContactsRepository(context).nameFor(call.number()) ?: call.number().ifBlank { "Unknown" }
    val caller = android.app.Person.Builder().setName(name).setImportant(true).build()
    val notification = Notification.Builder(context, CALL_CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_gostupid)
        .setStyle(Notification.CallStyle.forIncomingCall(caller, action(1, CallActionReceiver.DECLINE), action(2, CallActionReceiver.ANSWER)))
        .setCategory(Notification.CATEGORY_CALL)
        .setOngoing(true)
        .setFullScreenIntent(open, true)
        .setContentIntent(open)
        .build()
    runCatching { nm.notify(INCOMING_ID, notification) }
}

/** Answer and Decline on the incoming-call card. */
class CallActionReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ANSWER -> {
                CallManager.answer()
                context.startActivity(Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            DECLINE -> CallManager.decline()
        }
        cancelIncomingNotification(context)
    }

    companion object {
        const val ANSWER = "com.gostupid.launcher.CALL_ANSWER"
        const val DECLINE = "com.gostupid.launcher.CALL_DECLINE"
    }
}

private fun cancelIncomingNotification(context: Context) =
    context.getSystemService(NotificationManager::class.java).cancel(INCOMING_ID)

@SuppressLint("MissingPermission")
fun placeCall(context: Context, number: String) {
    val clean = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
    if (clean.isEmpty()) return
    // A build that leaves calls to the phone's own app opens its dialler with the number in it.
    if (!com.gostupid.launcher.Product.OWN_CALLS) {
        if (!com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.system.Handoff.dial(clean))) Notice.show("No phone app on this phone")
        return
    }
    if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
        Notice.show("Calling needs the phone permission. Open Phone and make GoStupid the phone app")
        return
    }
    runCatching { context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", clean, null), Bundle()) }
        .onSuccess { com.gostupid.launcher.together.Halo.emit(com.gostupid.launcher.together.HaloEvent.Call) }
        .onFailure { Notice.show("Couldn't place the call") }
}

fun isDefaultDialer(context: Context) = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)

enum class CallKind { Incoming, Outgoing, Missed }

data class RecentCall(val number: String, val name: String?, val kind: CallKind, val date: Long, val durationSeconds: Long)

fun recentCalls(context: Context, limit: Int = 100): List<RecentCall> {
    if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return emptyList()
    return runCatching {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
            null, null, "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            buildList {
                while (c.moveToNext() && size < limit) {
                    add(RecentCall(
                        number = c.getString(0).orEmpty(),
                        name = c.getString(1)?.ifBlank { null },
                        kind = when (c.getInt(2)) {
                            CallLog.Calls.OUTGOING_TYPE -> CallKind.Outgoing
                            CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> CallKind.Missed
                            else -> CallKind.Incoming
                        },
                        date = c.getLong(3),
                        durationSeconds = c.getLong(4),
                    ))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}

fun formatCallTimer(seconds: Long): String = "%02d:%02d".format(seconds / 60, seconds % 60)

/**
 * One call as the phone reports it: who it is with, and which of [Call]'s states it is in. [id] tells
 * two calls apart; [connected] is when it was answered, or 0 if it has not been.
 */
data class Line(val id: Any, val name: String, val number: String, val state: Int, val connected: Long = 0) {
    val live get() = state != Call.STATE_DISCONNECTED
}

const val YOU = "You"

/**
 * Who is in the room: one person for each call that has not ended, in the order the calls began, then
 * you. Someone on hold is dimmed and says so; someone still being rung is marked as ringing; muted,
 * you are dimmed. Nothing here joins two calls into one: the room shows what the phone reports.
 */
fun roomOf(lines: List<Line>, muted: Boolean = false): List<Guest> = lines.filter { it.live }.map {
    val held = it.state == Call.STATE_HOLDING
    Guest(it.name, it.id, note = if (held) "on hold" else "", dim = held, ringing = it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING)
} + Guest(YOU, dim = muted)

/** The call card's title: one name in full; more than one, first names side by side. A number is never cut short. */
fun callTitle(names: List<String>): String {
    fun short(name: String) = if (name.any { it.isLetter() }) name.trim().substringBefore(' ') else name.trim()
    return when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ", transform = ::short) + " and " + short(names.last())
    }
}

/** The reading at the top of the call card: the running time once it is answered, otherwise what the call is doing. */
fun callReading(state: Int, connected: Long, now: Long): String = when (state) {
    Call.STATE_RINGING -> "INCOMING CALL"
    Call.STATE_DIALING, Call.STATE_CONNECTING -> "CALLING…"
    Call.STATE_HOLDING -> "ON HOLD"
    Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "ENDING…"
    Call.STATE_ACTIVE -> formatCallTimer(((now - connected) / 1000).coerceAtLeast(0))
    else -> ""
}

/**
 * A call's small table: only what is truly known of it. The number, unless the title is already the
 * number; what the address book calls that number ([label]), which a call that is still ringing shows
 * in its header instead; when it was answered; and, while it rings, when you last spoke ([lastSpoke]).
 */
fun callFields(line: Line, label: String?, lastSpoke: Long?, now: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): List<Field> {
    val ringing = line.state == Call.STATE_RINGING
    return listOfNotNull(
        line.number.takeIf { it.isNotBlank() && it != line.name }?.let { Field("number", it) },
        label?.takeIf { it.isNotBlank() && !ringing }?.let { Field("line", it) },
        line.connected.takeIf { it > 0 && (line.state == Call.STATE_ACTIVE || line.state == Call.STATE_HOLDING) }
            ?.let { Field("started", SimpleDateFormat("HH:mm", locale).apply { timeZone = zone }.format(Date(it))) },
        lastSpoke?.takeIf { ringing }?.let { Field("last spoke", agoLabel(it, now, zone)) },
    )
}

/** When you last really spoke with [number], on a call that was answered, if the call log still says. */
fun lastSpoke(recents: List<RecentCall>, number: String): Long? {
    fun tail(n: String) = n.filter { it.isDigit() }.takeLast(9)
    val who = tail(number)
    if (who.isEmpty()) return null
    return recents.firstOrNull { it.kind != CallKind.Missed && it.durationSeconds > 0 && tail(it.number) == who }?.date
}

/**
 * Whether a call that is [ringing] can be answered with a text instead: there has to be a number to
 * write to, and no other call going on, because leaving for Messages would put that call's keys out of reach.
 */
fun canTextInstead(lines: List<Line>, ringing: Line): Boolean = ringing.number.isNotBlank() && lines.none { it.live && it.id != ringing.id }

/**
 * A new message to [number], waiting to be written: GoStupid's own Messages where texts are its [own],
 * otherwise the phone's messaging app with nothing in it. Either way nothing is sent: you write it and
 * you send it.
 */
fun draftIntent(context: Context, number: String, own: Boolean = Product.OWN_TEXTS): Intent =
    if (own) Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_ADDRESS, number)
    else Handoff.text(number, "")

/**
 * Runs [then] with the phone unlocked: at once if it already is, otherwise only after Android has asked
 * for the PIN or fingerprint and been given it. Refused or cancelled, nothing happens. The call screen
 * may show over the lock; this is how it opens anything that may not.
 */
fun whenUnlocked(activity: Activity, then: () -> Unit) {
    val keyguard = activity.getSystemService(KeyguardManager::class.java)
    if (!keyguard.isKeyguardLocked) { then(); return }
    keyguard.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
        override fun onDismissSucceeded() = then()
    })
}
