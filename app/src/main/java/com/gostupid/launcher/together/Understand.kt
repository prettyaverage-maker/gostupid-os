package com.gostupid.launcher.together

import java.util.Calendar

/** Something the say-it line can do, beyond opening a tool. */
sealed interface Act {
    data class Alarm(val hour: Int, val minute: Int) : Act
    data class Timer(val seconds: Long) : Act
    /** A new line for a note: [into] is an existing note's name, or null for the quick-notes page. */
    data class Note(val text: String, val into: String? = null) : Act
    data class Directions(val to: String) : Act
    /** A text opened with its words written, ready to send. */
    data class Text(val person: Person, val body: String) : Act
    data class Switch(val what: Control, val on: Boolean) : Act
    data class Ringer(val mode: String) : Act          // "ring", "vibrate", "silent"
    data class Brightness(val percent: Int) : Act
    /** Just an answer, like a sum. Nothing to do. */
    data class Answer(val text: String) : Act
}

enum class Control(val label: String, val words: List<String>) {
    Wifi("wi-fi", listOf("wifi", "wi-fi", "wi fi")),
    Bluetooth("bluetooth", listOf("bluetooth")),
    Torch("torch", listOf("torch", "flashlight", "light")),
    Airplane("airplane", listOf("airplane", "airplane mode", "aeroplane", "flight mode")),
    Data("mobile data", listOf("mobile data", "data")),
}

/** A sentence understood: what to show on the suggestion row, a hint beside it, and what Go does. */
data class Understood(val label: String, val hint: String, val act: Act)

private val FILLER = Regex("^(?:please |can you |could you |hey |ok |okay )+")
private val TRAILER = Regex(",? (?:please|thanks|thank you|for me)$")

/**
 * Reads a sentence and, if it's one of the things the phone can simply do, says what. Pure rules:
 * instant, and the same answer every time. Returns null for anything it doesn't recognise, which
 * is the point where a model would be asked instead.
 */
fun understand(text: String, people: List<Person> = emptyList(), notes: List<String> = emptyList(), now: Long = System.currentTimeMillis()): Understood? {
    val q = text.trim().lowercase().replace(FILLER, "").trimEnd('.', '!', '?', ' ').replace(TRAILER, "").trim()
    if (q.isEmpty()) return null
    return alarm(q, now) ?: timer(q) ?: switch(q) ?: ringer(q) ?: brightness(q) ?: textTo(q, people) ?: addTo(q, notes) ?: note(q) ?: directions(q) ?: sum(q)
}

// ---------- Alarm ----------

private val ALARM = Regex("^(?:set (?:an? |the )?)?(?:alarm|wake me(?: up)?|get me up)(?: (?:for|at|in))? (.+)$")

private fun alarm(q: String, now: Long): Understood? {
    val rest = ALARM.find(q)?.groupValues?.get(1) ?: return null
    // "alarm in 30 min" is a time from now.
    val at = if (q.contains(" in ")) duration(rest)?.let { Calendar.getInstance().apply { timeInMillis = now + it * 1000 } }?.let { it[Calendar.HOUR_OF_DAY] to it[Calendar.MINUTE] }
    else clockTime(rest, now)
    val (h, m) = at ?: return null
    return Understood("alarm ${sayTime(h, m)}", "in ${until(h, m, now)}", Act.Alarm(h, m))
}

private val CLOCK = Regex("^(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|a|p)?$")

/** "7", "7am", "6:40", "6.40 pm", "noon", "midnight". Without am/pm, whichever comes round next. */
fun clockTime(s: String, now: Long): Pair<Int, Int>? {
    val t = s.trim()
    if (t == "noon" || t == "midday") return 12 to 0
    if (t == "midnight") return 0 to 0
    val m = CLOCK.find(t) ?: return null
    val hour = m.groupValues[1].toInt()
    val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
    val half = m.groupValues[3].take(1)
    if (minute > 59 || hour > 23) return null
    return when {
        half == "a" -> if (hour in 1..12) hour % 12 to minute else null
        half == "p" -> if (hour in 1..12) hour % 12 + 12 to minute else null
        hour == 0 || hour > 12 -> hour to minute
        // "7" could be morning or evening: take the one that comes next.
        else -> listOf(hour % 12, hour % 12 + 12).minByOrNull { minutesUntil(it, minute, now) }!! to minute
    }
}

internal fun minutesUntil(h: Int, m: Int, now: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = now }
    val diff = (h * 60 + m) - (c[Calendar.HOUR_OF_DAY] * 60 + c[Calendar.MINUTE])
    return if (diff > 0) diff else diff + 24 * 60
}

private fun until(h: Int, m: Int, now: Long): String {
    val mins = minutesUntil(h, m, now)
    return when {
        mins < 60 -> "$mins min"
        mins % 60 == 0 -> "${mins / 60} h"
        else -> "${mins / 60} h ${mins % 60} min"
    }
}

fun sayTime(h: Int, m: Int): String = "${if (h % 12 == 0) 12 else h % 12}:${"%02d".format(m)} ${if (h < 12) "am" else "pm"}"

// ---------- Timer ----------

private val TIMER = Regex("^(?:(?:set|start) (?:a |the )?)?timer(?: for)? (.+)$")
private val TIMER_AFTER = Regex("^(.+?) timer$")
private val PART = Regex("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)?")

private fun timer(q: String): Understood? {
    val rest = TIMER.find(q)?.groupValues?.get(1) ?: TIMER_AFTER.find(q)?.groupValues?.get(1) ?: return null
    val seconds = duration(rest) ?: return null
    return Understood("timer ${sayDuration(seconds)}", "starts now", Act.Timer(seconds))
}

/** "10 min", "1h 30m", "90 sec", "1:30" (minutes and seconds), or a bare number of minutes. Seconds. */
fun duration(s: String): Long? {
    val t = s.trim().replace(" and ", " ").replace("a half", "30 min").replace("an hour", "1 hour").replace("a minute", "1 minute")
    Regex("^(\\d{1,3}):(\\d{2})$").find(t)?.let { return it.groupValues[1].toLong() * 60 + it.groupValues[2].toLong() }
    var total = 0.0
    var rest = t
    var any = false
    while (rest.isNotBlank()) {
        val m = PART.find(rest) ?: return null
        if (m.range.first != 0 && rest.substring(0, m.range.first).isNotBlank()) return null
        val n = m.groupValues[1].toDouble()
        total += when (m.groupValues[2].take(1)) { "h" -> n * 3600; "s" -> n; else -> n * 60 }
        any = true
        rest = rest.substring(m.range.last + 1).trim()
    }
    return if (any && total >= 1 && total <= 24 * 3600) total.toLong() else null
}

fun sayDuration(seconds: Long): String {
    val h = seconds / 3600; val m = seconds % 3600 / 60; val s = seconds % 60
    return listOfNotNull(if (h > 0) "$h h" else null, if (m > 0) "$m min" else null, if (s > 0) "$s sec" else null).joinToString(" ")
}

// ---------- Switches, ringer, brightness ----------

private fun control(words: String) = Control.entries.firstOrNull { words.trim().removePrefix("the ").removeSuffix(" mode").let { w -> w in it.words || "$w mode" in it.words } }

private fun switch(q: String): Understood? {
    val a = Regex("^(?:turn |switch |put )?(.+?) (on|off)$").find(q)
    val b = Regex("^(?:turn|switch|put) (on|off) (.+)$").find(q)
    val (name, state) = when {
        a != null -> a.groupValues[1] to a.groupValues[2]
        b != null -> b.groupValues[2] to b.groupValues[1]
        else -> return null
    }
    val c = control(name) ?: return null
    return Understood("${c.label} $state", "", Act.Switch(c, state == "on"))
}

private fun ringer(q: String): Understood? = when (q) {
    "silent", "silence", "mute", "quiet", "go silent" -> "silent"
    "vibrate", "vibrate only", "buzz" -> "vibrate"
    "ring", "sound on", "unmute", "loud", "ringer on" -> "ring"
    else -> null
}?.let { Understood(it, "ringer", Act.Ringer(it)) }

private fun brightness(q: String): Understood? {
    val m = Regex("^(?:set )?brightness(?: to)? (\\d{1,3})\\s*%?$").find(q) ?: return null
    val p = m.groupValues[1].toInt().coerceIn(1, 100)
    return Understood("brightness $p%", "", Act.Brightness(p))
}

// ---------- A text with its message ----------

private fun textTo(q: String, people: List<Person>): Understood? {
    val m = Regex("^(?:text|message|msg|sms|tell) (\\S+)(?: (?:that|saying|to say))? (.+)$").find(q) ?: return null
    // Only when the name is exact: "text ma" is still someone being looked up, not a message to Ma.
    val person = people.firstOrNull { it.first == m.groupValues[1] } ?: return null
    val body = m.groupValues[2].trim()
    return Understood("text ${person.first}: $body", person.name, Act.Text(person, body.replaceFirstChar { it.uppercase() }))
}

// ---------- Notes ----------

private fun addTo(q: String, notes: List<String>): Understood? {
    val m = Regex("^(?:add|put) (.+) (?:to|on|in|into|onto) (?:my |the )?(.+?)(?: list| note)?$").find(q) ?: return null
    val wanted = m.groupValues[2].trim()
    val note = notes.firstOrNull { it.lowercase() == wanted } ?: notes.firstOrNull { it.lowercase().startsWith(wanted) || wanted.startsWith(it.lowercase()) } ?: return null
    return Understood("add ${m.groupValues[1].trim()}", "to ${note.lowercase()}", Act.Note(m.groupValues[1].trim(), note))
}

private fun note(q: String): Understood? {
    val m = Regex("^(?:note|jot|write down|remember|remind me)(?: down| that| to)?[: ]+(.+)$").find(q) ?: return null
    return Understood("note: ${m.groupValues[1].trim()}", "quick notes", Act.Note(m.groupValues[1].trim()))
}

// ---------- Directions ----------

private fun directions(q: String): Understood? {
    val m = Regex("^(?:navigate|directions|direct me|take me|drive|walk|route|get me|how do i get)(?: to)? (.+)$").find(q)
        ?: Regex("^go (?:to )?(.+)$").find(q) ?: Regex("^(?:where is|where's|find) (.+)$").find(q) ?: return null
    val to = m.groupValues[1].trim().removePrefix("the ").trim()
    if (to.isEmpty()) return null
    return Understood("directions to $to", "maps", Act.Directions(to))
}

// ---------- A sum ----------

private fun sum(q: String): Understood? {
    val s = q.removePrefix("what's ").removePrefix("what is ").removePrefix("whats ").removePrefix("calculate ").trim()
    Regex("^(\\d+(?:\\.\\d+)?)\\s*% of (\\d+(?:\\.\\d+)?)$").find(s)?.let {
        return Understood("= ${tidy(it.groupValues[1].toDouble() / 100 * it.groupValues[2].toDouble())}", "", Act.Answer(tidy(it.groupValues[1].toDouble() / 100 * it.groupValues[2].toDouble())))
    }
    val expr = s.replace("×", "*").replace("x", "*").replace("÷", "/").replace("plus", "+").replace("minus", "-").replace("times", "*").replace("divided by", "/").replace("over", "/")
    if (!expr.matches(Regex("^[\\d\\s.+\\-*/()]+$")) || expr.none { it in "+-*/" } || expr.none(Char::isDigit)) return null
    val value = runCatching { Sum(expr.filterNot(Char::isWhitespace)).value() }.getOrNull() ?: return null
    if (value.isNaN() || value.isInfinite()) return null
    return Understood("= ${tidy(value)}", "", Act.Answer(tidy(value)))
}

private fun tidy(v: Double): String = if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else "%.4f".format(v).trimEnd('0').trimEnd('.')

/** A small arithmetic reader: + - * / and brackets, the usual order. */
private class Sum(private val s: String) {
    private var i = 0
    fun value(): Double = expr().also { require(i == s.length) }
    private fun expr(): Double { var v = term(); while (i < s.length && s[i] in "+-") { val op = s[i++]; val t = term(); v = if (op == '+') v + t else v - t }; return v }
    private fun term(): Double { var v = factor(); while (i < s.length && s[i] in "*/") { val op = s[i++]; val f = factor(); v = if (op == '*') v * f else v / f }; return v }
    private fun factor(): Double {
        if (i < s.length && s[i] == '-') { i++; return -factor() }
        if (i < s.length && s[i] == '(') { i++; val v = expr(); require(s[i] == ')'); i++; return v }
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return s.substring(start, i).toDouble()
    }
}
