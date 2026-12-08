package com.gostupid.launcher.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * GoStupid's view of the phone's notifications, once you give it notification access. It does two
 * things and nothing else: puts away the notifications of apps you haven't let through (when the
 * filter is on), and reads message notifications so those conversations can sit in Messages.
 * Nothing it sees leaves the phone.
 */
class GoListener : NotificationListenerService() {
    override fun onListenerConnected() {
        Log.i(TAG, "Notification access is on")
        runCatching { activeNotifications?.forEach(::handle) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { sbn?.let { runCatching { handle(it) }.onFailure { e -> Log.w(TAG, "Couldn't read a notification", e) } } }

    /** Its notification went away in the other app (read there, or swiped): it no longer waits for you here. */
    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        sbn ?: return
        if (reason != REASON_CANCEL && reason != REASON_CLICK && reason != REASON_APP_CANCEL) return
        val n = sbn.notification ?: return
        runCatching { readChat(sbn.packageName, "", n, sbn.tag, sbn.postTime)?.let { Chats.markRead(this, it.id) } }
    }

    private fun handle(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        val app = sbn.packageName
        if (app == packageName) return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(app, 0)).toString() }.getOrDefault(app)
        val through = Filter.through(this)

        // Other messaging apps' conversations go to Messages. The phone's own texting app is already there.
        val chat = if (Chats.on(this) && app != runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull())
            readChat(app, label, n, sbn.tag, sbn.postTime, Chats.keeper(this)) else null
        if (chat != null) Chats.take(this, chat, n)

        val decided = verdict(
            on = Filter.on(this), app = app, self = packageName, through = through, category = n.category,
            ongoing = sbn.isOngoing, clearable = sbn.isClearable,
        )
        if (decided == Verdict.Through) return
        // A summary only stands for the ones under it, and a message is already in Messages.
        if (n.flags and Notification.FLAG_GROUP_SUMMARY == 0 && chat == null) {
            val title = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (n.extras?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (title.isNotBlank() || text.isNotBlank()) Held.add(this, HeldNotice(sbn.key, app, label, title.trim(), text.trim(), sbn.postTime), n.contentIntent)
        }
        runCatching { cancelNotification(sbn.key) }
    }

    private companion object { const val TAG = "GoNotify" }
}
