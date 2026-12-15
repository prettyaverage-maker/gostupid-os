package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gostupid.launcher.Screen
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.maps.SavedPlaces
import com.gostupid.launcher.messages.SmsRepository
import com.gostupid.launcher.notify.Chat
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.phone.recentCalls
import com.gostupid.launcher.ui.shortTime
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The tools named on the home screen, top to bottom. */
enum class Word(val label: String, val aliases: List<String>) {
    Phone("phone", listOf("phone", "call", "dial")),
    Messages("messages", listOf("messages", "message", "text", "sms")),
    Camera("camera", listOf("camera", "photo", "picture", "shoot")),
    Notes("notes", listOf("notes", "note", "write")),
    Maps("maps", listOf("maps", "map", "where", "go", "directions")),
    Music("music", listOf("music", "songs", "spotify", "play", "playlist")),
    // The launcher's. Calendar is GoStupid's own screen over the calendar the phone keeps.
    Calendar("calendar", listOf("calendar", "agenda", "diary", "schedule", "today", "events")),
    // These open the phone's own apps. GoStupidOS doesn't have them.
    Mail("mail", listOf("mail", "email", "e-mail", "gmail", "inbox")),
    Wallet("wallet", listOf("wallet", "pay", "cards", "card")),
}

/** Everything else is still one word away: type it on the say-it line. */
val OtherScreens: List<Pair<Screen, List<String>>> = listOf(
    Screen.Settings to listOf("settings"),
    Screen.Notifications to listOf("notifications", "held", "filter"),
    Screen.Clock to listOf("clock", "alarm", "timer", "stopwatch"),
    Screen.Contacts to listOf("contacts", "people"),
    Screen.Calculator to listOf("calculator", "calc"),
    Screen.Markets to listOf("markets", "stocks", "shares"),
    Screen.Wifi to listOf("wifi", "wi-fi"),
    Screen.Bluetooth to listOf("bluetooth"),
    Screen.Display to listOf("display", "brightness"),
    Screen.Mobile to listOf("mobile", "data", "network"),
)

data class Person(val name: String, val number: String) {
    val first get() = name.trim().substringBefore(' ').lowercase()
}

data class Thread(val address: String, val name: String, val snippet: String, val time: String, val date: Long, val unread: Boolean, val threadId: Long = -1)

/** Another app installed on the phone, reachable from the say-it line. */
data class AppEntry(val label: String, val packageName: String)

data class HomeData(
    val recents: List<RecentCall> = emptyList(),
    val threads: List<Thread> = emptyList(),
    val note: String = "",
    /** When that note was last written, or 0 if that isn't known. */
    val noteEdited: Long = 0,
    val places: List<String> = emptyList(),
    val homeAddress: String? = null,
    val people: List<Person> = emptyList(),
    val apps: List<AppEntry> = emptyList(),
    /** The names of your notes, so "add milk to groceries" knows where to put it. */
    val notes: List<String> = emptyList(),
    /** Calls and texts older than these have been looked at, so they no longer ask for attention. */
    val seenCalls: Long = 0,
    val seenMessages: Long = 0,
    /** Pick-ups, hour by hour, for the last seven days. */
    val week: com.gostupid.launcher.system.Week = com.gostupid.launcher.system.Week(),
    /** When all this was read: what "today" and "an hour ago" on the home screen are measured from. */
    val at: Long = System.currentTimeMillis(),
)

/** What a say-it line resolves to: open a word, open another screen, or call/text a person. */
data class Match(
    val label: String, val word: Word? = null, val screen: Screen? = null, val person: Person? = null, val verb: String? = null, val app: AppEntry? = null,
    /** A whole sentence understood ("timer 10 min"): the thing to do, and a few words about it. */
    val act: Act? = null, val hint: String = "",
)

/** Best guesses for what's typed, most likely first: "ca" → camera, call; "call m" → call maya. */
fun matches(text: String, people: List<Person>, apps: List<AppEntry> = emptyList(), notes: List<String> = emptyList(), now: Long = System.currentTimeMillis()): List<Match> {
    val q = text.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    // A sentence the phone can simply do comes first; the tool and name matches follow as before.
    val understood = understand(q, people, notes, now)?.let { Match(it.label, act = it.act, hint = it.hint) }
    val head = q.substringBefore(' ')
    val arg = q.substringAfter(' ', "").trim()
    val out = mutableListOf<Match>()
    if (arg.isNotEmpty()) {
        val verb = when {
            "call".startsWith(head) -> "call"
            "text".startsWith(head) || "message".startsWith(head) -> "text"
            else -> null
        }
        if (verb != null) people.filter { it.name.lowercase().startsWith(arg) || it.first.startsWith(arg) }
            .distinctBy { it.number }.take(4)
            .forEach { out += Match("$verb ${it.first}", word = if (verb == "call") Word.Phone else Word.Messages, person = it, verb = verb) }
    } else {
        com.gostupid.launcher.Product.words.filter { w -> w.aliases.any { it.startsWith(head) } }.forEach { out += Match(it.label, word = it) }
        OtherScreens.filter { (_, a) -> a.any { it.startsWith(q) } }.forEach { (s, _) -> out += Match(s.title.lowercase(), screen = s) }
        if (head.length >= 2) people.filter { it.first.startsWith(head) }.distinctBy { it.number }.take(2)
            .forEach { out += Match("call ${it.first}", word = Word.Phone, person = it, verb = "call") }
        // Anything else installed on the phone.
        if (q.length >= 2) apps.filter { a -> a.label.lowercase().let { it.startsWith(q) || it.split(' ').any { w -> w.startsWith(q) } } }.take(3)
            .forEach { out += Match(it.label.lowercase(), app = it) }
    }
    return (listOfNotNull(understood) + out).distinctBy { it.label }.take(6)
}

/**
 * Whether a line is worth the model's time: a sentence (more than one word) that the rules didn't
 * already turn into something to do, and that isn't plainly "call ma…" finding a person.
 */
fun worthAsking(text: String, rules: List<Match>): Boolean {
    val q = text.trim()
    if (q.length < 6 || !q.contains(' ')) return false
    return rules.none { it.act != null || it.person != null }
}

/** Whether something is waiting in a tool: shown as a dot beside its name. The card above says what. */
fun waiting(word: Word, data: HomeData, now: Long = data.at): Boolean = when (word) {
    Word.Phone -> data.recents.firstOrNull()?.let { it.kind == CallKind.Missed && now - it.date < 24 * 3_600_000L && it.date > data.seenCalls } == true
    Word.Messages -> data.threads.any { it.unread && it.date > data.seenMessages }
    else -> false
}

fun noteTitle(note: String) = note.lines().firstOrNull { it.isNotBlank() }?.trim() ?: "Notes"
fun noteLines(note: String): List<String> {
    val all = note.lines()
    val first = all.indexOfFirst { it.isNotBlank() }
    return if (first < 0) emptyList() else all.drop(first + 1).filter { it.isNotBlank() }
}

/**
 * One thing that needs you, shown as a card above the words: what [kind] of thing it is, its [headline],
 * a quiet [detail], and whether it is [waiting] for you (the red light) or simply there.
 */
sealed class Now(val kind: String, val headline: String, val detail: String, val waiting: Boolean = false) {
    /** [times] is how often they rang without an answer; [lastSpoke] when you last talked, if the call log still says. */
    class Missed(val call: RecentCall, val times: Int = 1, val lastSpoke: Long? = null) :
        Now("missed call", "${(call.name ?: call.number).substringBefore(' ')} called", call.number, waiting = true)
    class Unread(val thread: Thread) : Now("new message", thread.snippet, "from ${thread.name}", waiting = true)
    class Note(text: String, val edited: Long = 0) : Now("note", noteTitle(text), noteLines(text).take(4).joinToString(" · ")) {
        val lines = noteLines(text).size
    }
    class Home(address: String) : Now("maps", "Home", address)
}

/** The quiet line under a card's title, when there is something true to say. */
val Now.sub: String get() = if (this is Now.Missed) (if (times > 1) "$times times" else "") else detail

/** A card's small table: only what is truly known about the thing. */
fun Now.fields(now: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): List<Field> = when (this) {
    is Now.Missed -> listOfNotNull(
        Field("when", whenLabel(call.date, now, zone, locale)),
        // Without a name the title is already the number.
        call.name?.let { Field("number", call.number) },
        lastSpoke?.let { Field("last spoke", agoLabel(it, now, zone)) },
    )
    is Now.Unread -> listOfNotNull(
        Field("when", whenLabel(thread.date, now, zone, locale)),
        // A conversation from another app has no number, and a stranger's number is already their name.
        thread.address.takeIf { !it.startsWith(Chat.PREFIX) && it != thread.name }?.let { Field("number", it) },
    )
    is Now.Note -> listOfNotNull(
        lines.takeIf { it > 0 }?.let { Field("lines", "$it") },
        edited.takeIf { it > 0 }?.let { Field("edited", whenLabel(it, now, zone, locale)) },
    )
    is Now.Home -> emptyList()
}

/** How many midnights lie between two moments, where the phone is. */
private fun daysBetween(then: Long, now: Long, zone: TimeZone): Int {
    fun midnight(time: Long) = Calendar.getInstance(zone).apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    // A day the clocks change is an hour short or long: round, don't cut.
    return Math.round((midnight(now) - midnight(then)) / 86_400_000.0).toInt()
}

/** When something happened, for a card's table: "10:23 today", "22:05 yesterday", "Sat 21:40", "18 Jun". */
fun whenLabel(time: Long, now: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): String {
    fun format(pattern: String) = SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(Date(time))
    return when (daysBetween(time, now, zone)) {
        0 -> "${format("HH:mm")} today"
        1 -> "${format("HH:mm")} yesterday"
        in 2..6 -> format("EEE HH:mm")
        else -> format("d MMM")
    }
}

/** How long ago, in days: "today", "yesterday", "2 days ago". */
fun agoLabel(time: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): String = when (val days = daysBetween(time, now, zone)) {
    0 -> "today"
    1 -> "yesterday"
    else -> "$days days ago"
}

/** What needs you, most urgent first: a recent missed call, unread texts, your note, the way home. */
fun nowItems(data: HomeData, now: Long = data.at): List<Now> = buildList {
    fun news(call: RecentCall) = call.kind == CallKind.Missed && now - call.date < 24 * 3_600_000L && call.date > data.seenCalls
    data.recents.firstOrNull()?.takeIf(::news)?.let { call ->
        add(Now.Missed(
            call,
            times = data.recents.count { it.number == call.number && news(it) },
            lastSpoke = data.recents.firstOrNull { it.number == call.number && it.kind != CallKind.Missed && it.durationSeconds > 0 }?.date,
        ))
    }
    data.threads.filter { it.unread && it.date > data.seenMessages }.take(2).forEach { add(Now.Unread(it)) }
    if (data.note.isNotBlank()) add(Now.Note(data.note, data.noteEdited))
    data.homeAddress?.let { add(Now.Home(it)) }
}

internal fun loadHomeData(context: Context): HomeData {
    val contacts = runCatching { ContactsRepository(context) }.getOrNull()
    // Texts, and other messaging apps' conversations beside them. What's been archived doesn't ask for attention.
    val away = runCatching { com.gostupid.launcher.messages.Archive.load(context) }.getOrDefault(emptyMap())
    val texts = runCatching { SmsRepository(context).conversations() }.getOrDefault(emptyList())
        .filterNot { com.gostupid.launcher.messages.Archive.isAway(it, away) }.take(20).map {
            val name = runCatching { contacts?.nameFor(it.address) }.getOrNull() ?: it.address
            Thread(it.address, name, (if (it.fromMe) "You: " else "") + it.snippet, shortTime(it.date), it.date, it.unread > 0, it.threadId)
        }
    val chats = runCatching { com.gostupid.launcher.messages.chatConversations(context) }.getOrDefault(emptyList())
        .filterNot { com.gostupid.launcher.messages.Archive.isAway(it.first, away) }
        .map { (c, name) -> Thread(c.address, name, "${c.source.uppercase()} · ${c.snippet}", shortTime(c.date), c.date, c.unread > 0, c.threadId) }
    val threads = (texts + chats).sortedByDescending { it.date }.take(20)
    val saved = runCatching { SavedPlaces(context) }.getOrNull()
    val places = runCatching { listOfNotNull(saved?.home?.let { "Home" }, saved?.work?.let { "Work" }) + saved?.recents.orEmpty().map { it.title } }.getOrDefault(emptyList())
    val recents = runCatching { recentCalls(context, 30) }.getOrDefault(emptyList())
    val note = runCatching { NotesStore(context).all().firstOrNull() }.getOrNull()
    val people = runCatching { contacts?.all().orEmpty().flatMap { c -> c.numbers.take(1).map { Person(c.name, it.number) } } }.getOrDefault(emptyList()) +
        recents.mapNotNull { r -> r.name?.let { Person(it, r.number) } }
    return HomeData(
        recents = recents,
        threads = threads,
        note = note?.asText().orEmpty(),
        noteEdited = note?.updated ?: 0,
        places = places,
        homeAddress = runCatching { saved?.home?.let { it.address.ifBlank { it.title } } }.getOrNull(),
        people = people.distinctBy { it.number },
        apps = installedApps(context),
        notes = runCatching { NotesStore(context).all().map { it.name } }.getOrDefault(emptyList()),
        seenCalls = Seen.calls(context),
        seenMessages = Seen.messages(context),
        week = runCatching { com.gostupid.launcher.system.Pickups.week(context) }.getOrDefault(com.gostupid.launcher.system.Week()),
    )
}

/** Every other app with a launcher icon that you haven't hidden, for the say-it line and the home screen. */
internal fun installedApps(context: Context): List<AppEntry> = runCatching {
    val pm = context.packageManager
    val hidden = com.gostupid.launcher.apps.AppShelf.hidden(context)
    pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.packageName !in hidden }
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())

/**
 * What you've already looked at. Opening Phone clears the missed-call dot and card; opening
 * Messages clears the new-message ones. Anything that arrives afterwards shows again.
 */
object Seen {
    private fun prefs(context: Context) = context.getSharedPreferences("seen", Context.MODE_PRIVATE)
    fun calls(context: Context) = prefs(context).getLong("calls", 0)
    fun messages(context: Context) = prefs(context).getLong("messages", 0)

    fun markCalls(context: Context) {
        prefs(context).edit().putLong("calls", System.currentTimeMillis()).apply()
        // Also tell Android's call log, so its own missed-call notice goes away.
        runCatching {
            context.contentResolver.update(
                android.provider.CallLog.Calls.CONTENT_URI,
                android.content.ContentValues().apply { put(android.provider.CallLog.Calls.NEW, 0); put(android.provider.CallLog.Calls.IS_READ, 1) },
                "${android.provider.CallLog.Calls.TYPE} = ? AND ${android.provider.CallLog.Calls.NEW} = 1",
                arrayOf(android.provider.CallLog.Calls.MISSED_TYPE.toString()),
            )
        }
    }

    fun markMessages(context: Context) = prefs(context).edit().putLong("messages", System.currentTimeMillis()).apply()
}

/** Shared state between the home screen and the frame around it. */
object TogetherLayout {
    /** True while a tool is open or something is typed, so the halo stays dark and back collapses it. */
    var focused by mutableStateOf(false)
    var needsYou by mutableStateOf(false)
    /** Collapses an open tool or clears the say-it line; returns false if there was nothing to undo. */
    var collapse: (() -> Boolean)? = null
    /** Closes the pull-down controls if they're open; returns false if they weren't. */
    var closePanel: (() -> Boolean)? = null
    /** Raises the drawer of other tools from the bottom of the home screen. */
    var openDrawer: (() -> Unit)? = null
    /** A tool something outside the home screen wants opened; the home screen opens it in place. */
    var wanted by mutableStateOf<Word?>(null)
    /** Set when the app has just started, so the home screen plays its arrival once. */
    var freshStart = false
}

/** The tools that open in place on the home screen, by the screen name the rest of the app knows them by. */
fun wordFor(screen: Screen): Word? = when (screen) {
    Screen.Phone -> Word.Phone
    Screen.Messages -> Word.Messages
    Screen.Camera -> Word.Camera
    Screen.Maps -> Word.Maps
    Screen.Music -> Word.Music
    else -> null
}
