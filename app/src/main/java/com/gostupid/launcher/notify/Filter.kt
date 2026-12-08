package com.gostupid.launcher.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A notification GoStupid put away for later: who it was from and what it said. */
data class HeldNotice(val key: String, val app: String, val label: String, val title: String, val text: String, val time: Long)

/** What happens to a notification: it reaches you as usual, or it is put away quietly. */
enum class Verdict { Through, Hold }

/**
 * The rule. Calls, alarms, navigation, anything that's running (music, a timer, a download), the
 * phone's own notices, and every app you've let through reach you as they always did. The rest are
 * put away. With the filter off, everything goes through.
 */
fun verdict(
    on: Boolean, app: String, self: String, through: Set<String>, category: String?, ongoing: Boolean, clearable: Boolean,
): Verdict = when {
    !on -> Verdict.Through
    app == self || app in through || app in SYSTEM -> Verdict.Through
    category in URGENT -> Verdict.Through
    ongoing || !clearable -> Verdict.Through
    else -> Verdict.Hold
}

private val SYSTEM = setOf("android", "com.android.systemui")
private val URGENT = setOf(
    Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_NAVIGATION,
    Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SYSTEM, "missed_call",
)

/** The filter's settings: whether it's on, and which apps are let through. */
object Filter {
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("notify", Context.MODE_PRIVATE)

    fun on(context: Context) = prefs(context).getBoolean("on", false)
    fun setOn(context: Context, on: Boolean) { prefs(context).edit().putBoolean("on", on).apply(); version++ }

    /** The apps you've chosen to hear from. */
    fun chosen(context: Context): Set<String> = prefs(context).getStringSet("through", emptySet()).orEmpty().toSet()

    fun setThrough(context: Context, app: String, through: Boolean) {
        prefs(context).edit().putStringSet("through", if (through) chosen(context) + app else chosen(context) - app).apply(); version++
    }

    /** Chosen apps, plus the phone's calling and texting apps, which always get through. */
    fun through(context: Context): Set<String> = chosen(context) + listOfNotNull(
        runCatching { context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull(),
        runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
    )

    /** Whether Android has given GoStupid notification access. Without it none of this runs. */
    fun allowed(context: Context): Boolean =
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { it.startsWith(context.packageName + "/") }

    /** Android's page where notification access is switched on. */
    fun openAccess(context: Context) = com.gostupid.launcher.system.Privilege.open(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
}

/** The quiet list: what was put away, newest first. Kept on the phone, in GoStupid's own files. */
object Held {
    private const val KEEP = 100

    var version by mutableIntStateOf(0)
        private set

    /** Where a held notification would have taken you, while GoStupid is still running. */
    private val opens = mutableMapOf<String, PendingIntent>()

    private fun file(context: Context) = File(context.filesDir, "held.json")

    @Synchronized fun all(context: Context): List<HeldNotice> = runCatching {
        val a = JSONArray(file(context).readText())
        (0 until a.length()).map { a.getJSONObject(it).let { o -> HeldNotice(o.getString("key"), o.getString("app"), o.getString("label"), o.getString("title"), o.getString("text"), o.getLong("time")) } }
    }.getOrDefault(emptyList())

    private fun write(context: Context, list: List<HeldNotice>) {
        runCatching {
            file(context).writeText(JSONArray(list.map { JSONObject().put("key", it.key).put("app", it.app).put("label", it.label).put("title", it.title).put("text", it.text).put("time", it.time) }).toString())
        }
        version++
    }

    /** Puts one away. The same notification posted again replaces its earlier self. */
    @Synchronized fun add(context: Context, notice: HeldNotice, open: PendingIntent? = null) {
        if (open != null) opens[notice.key] = open
        write(context, (listOf(notice) + all(context).filterNot { it.key == notice.key }).sortedByDescending { it.time }.take(KEEP))
    }

    @Synchronized fun clear(context: Context, key: String) { opens.remove(key); write(context, all(context).filterNot { it.key == key }) }
    @Synchronized fun clearApp(context: Context, app: String) { write(context, all(context).filterNot { it.app == app }) }
    @Synchronized fun clearAll(context: Context) { opens.clear(); write(context, emptyList()) }

    /** Opens what the notification pointed at, or failing that the app itself. */
    fun open(context: Context, notice: HeldNotice): Boolean {
        val sent = opens[notice.key]?.let { runCatching { it.send(); true }.getOrDefault(false) } ?: false
        return sent || com.gostupid.launcher.apps.AppShelf.launch(context, notice.app)
    }
}
