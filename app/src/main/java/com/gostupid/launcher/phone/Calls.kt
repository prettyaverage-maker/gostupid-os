package com.gostupid.launcher.phone

import android.Manifest
import android.annotation.SuppressLint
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
import com.gostupid.launcher.R
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.ui.Notice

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
