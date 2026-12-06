package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gostupid.launcher.Screen
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.maps.SavedPlaces
import com.gostupid.launcher.messages.SmsRepository
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.phone.recentCalls
import com.gostupid.launcher.ui.shortTime

/** The five words on the Together home, top to bottom. */
enum class Word(val label: String, val aliases: List<String>) {
    Phone("phone", listOf("phone", "call", "dial")),
    Messages("messages", listOf("messages", "message", "text", "sms")),
    Camera("camera", listOf("camera", "photo", "picture", "shoot")),
    Notes("notes", listOf("notes", "note", "write")),
    Maps("maps", listOf("maps", "map", "where", "go", "directions")),
}

/** Everything else is still one word away: type it on the say-it line. */
val OtherScreens: List<Pair<Screen, List<String>>> = listOf(
    Screen.Settings to listOf("settings"),
    Screen.Clock to listOf("clock", "alarm", "timer", "stopwatch"),
    Screen.Music to listOf("music", "spotify", "play"),
    Screen.Contacts to listOf("contacts", "people"),
    Screen.Calculator to listOf("calculator", "calc"),
    Screen.Markets to listOf("markets", "stocks", "shares"),
    Screen.Wifi to listOf("wifi", "wi-fi"),
    Screen.Bluetooth to listOf("bluetooth"),
    Screen.Display to listOf("display", "brightness"),
    Screen.Mobile to listOf("mobile", "data", "network"),
    Screen.LockWidgets to listOf("lock screen", "widgets"),
    Screen.Tools to listOf("tools", "apps", "everything"),
)

data class Person(val name: String, val number: String) {
    val first get() = name.trim().substringBefore(' ').lowercase()
}

data class Thread(val address: String, val name: String, val snippet: String, val time: String, val date: Long, val unread: Boolean)

data class HomeData(
    val recents: List<RecentCall> = emptyList(),
    val threads: List<Thread> = emptyList(),
    val note: String = "",
    val places: List<String> = emptyList(),
    val homeAddress: String? = null,
    val people: List<Person> = emptyList(),
)

/** What a say-it line resolves to: open a word, open another screen, or call/text a person. */
data class Match(val label: String, val word: Word? = null, val screen: Screen? = null, val person: Person? = null, val verb: String? = null)

/** Best guesses for what's typed, most likely first: "ca" → camera, call; "call m" → call maya. */
fun matches(text: String, people: List<Person>): List<Match> {
    val q = text.trim().lowercase()
    if (q.isEmpty()) return emptyList()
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
        Word.entries.filter { w -> w.aliases.any { it.startsWith(head) } }.forEach { out += Match(it.label, word = it) }
        OtherScreens.filter { (_, a) -> a.any { it.startsWith(q) } }.forEach { (s, _) -> out += Match(s.title.lowercase(), screen = s) }
        if (head.length >= 2) people.filter { it.first.startsWith(head) }.distinctBy { it.number }.take(2)
            .forEach { out += Match("call ${it.first}", word = Word.Phone, person = it, verb = "call") }
    }
    return out.distinctBy { it.label }.take(5)
}

/** The short live hint beside each word. */
fun clue(word: Word, data: HomeData): String = when (word) {
    Word.Phone -> data.recents.firstOrNull()?.let { (it.name ?: it.number).trim().substringBefore(' ').lowercase() }?.ifBlank { null } ?: "call"
    Word.Messages -> data.threads.count { it.unread }.let { if (it > 0) "$it new" else "inbox" }
    Word.Camera -> "1x"
    Word.Notes -> data.note.lines().count { it.isNotBlank() }.let { if (it == 1) "1 line" else "$it lines" }
    Word.Maps -> if (data.homeAddress != null) "home" else data.places.size.let { if (it > 0) "$it saved" else "go" }
}

fun noteTitle(note: String) = note.lines().firstOrNull { it.isNotBlank() }?.trim() ?: "Notes"
fun noteLines(note: String): List<String> {
    val all = note.lines()
    val first = all.indexOfFirst { it.isNotBlank() }
    return if (first < 0) emptyList() else all.drop(first + 1).filter { it.isNotBlank() }
}

/** One thing that needs you, shown as a card above the words. */
sealed class Now(val kicker: String, val headline: String, val detail: String) {
    class Missed(val call: RecentCall, time: String) : Now("missed call · $time", "${(call.name ?: call.number).substringBefore(' ')} called", call.number)
    class Unread(val thread: Thread) : Now("new message · ${thread.time}", thread.snippet, "from ${thread.name}")
    class Note(text: String) : Now("note", noteTitle(text), noteLines(text).take(4).joinToString(" · "))
    class Home(address: String) : Now("maps", "Home", address)
}

/** What needs you, most urgent first: a recent missed call, unread texts, your note, the way home. */
fun nowItems(data: HomeData, now: Long = System.currentTimeMillis()): List<Now> = buildList {
    data.recents.firstOrNull()?.takeIf { it.kind == CallKind.Missed && now - it.date < 24 * 3_600_000L }
        ?.let { add(Now.Missed(it, shortTime(it.date, now))) }
    data.threads.filter { it.unread }.take(2).forEach { add(Now.Unread(it)) }
    if (data.note.isNotBlank()) add(Now.Note(data.note))
    data.homeAddress?.let { add(Now.Home(it)) }
}

internal fun loadHomeData(context: Context): HomeData {
    val contacts = runCatching { ContactsRepository(context) }.getOrNull()
    val threads = runCatching { SmsRepository(context).conversations() }.getOrDefault(emptyList()).take(20).map {
        val name = runCatching { contacts?.nameFor(it.address) }.getOrNull() ?: it.address
        Thread(it.address, name, (if (it.fromMe) "You: " else "") + it.snippet, shortTime(it.date), it.date, it.unread > 0)
    }
    val saved = runCatching { SavedPlaces(context) }.getOrNull()
    val places = runCatching { listOfNotNull(saved?.home?.let { "Home" }, saved?.work?.let { "Work" }) + saved?.recents.orEmpty().map { it.title } }.getOrDefault(emptyList())
    val recents = runCatching { recentCalls(context, 30) }.getOrDefault(emptyList())
    val people = runCatching { contacts?.all().orEmpty().flatMap { c -> c.numbers.take(1).map { Person(c.name, it.number) } } }.getOrDefault(emptyList()) +
        recents.mapNotNull { r -> r.name?.let { Person(it, r.number) } }
    return HomeData(
        recents = recents,
        threads = threads,
        note = context.getSharedPreferences("notes", Context.MODE_PRIVATE).getString("text", "") ?: "",
        places = places,
        homeAddress = runCatching { saved?.home?.let { it.address.ifBlank { it.title } } }.getOrNull(),
        people = people.distinctBy { it.number },
    )
}

/** Classic home or the Together prototype, switched in Settings → Layout. */
object TogetherLayout {
    private const val PREFS = "layout"
    var on by mutableStateOf(false)
        private set
    /** True while a word is open or something is typed, so the halo stays dark and back collapses it. */
    var focused by mutableStateOf(false)
    var needsYou by mutableStateOf(false)
    /** Collapses an open word or clears the say-it line; returns false if there was nothing to undo. */
    var collapse: (() -> Boolean)? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        on = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("together", false)
    }

    fun setOn(context: Context, value: Boolean) {
        on = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("together", value).apply()
    }
}
