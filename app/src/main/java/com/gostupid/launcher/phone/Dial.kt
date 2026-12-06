package com.gostupid.launcher.phone

import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.ui.shortTime

/** Someone the keypad has found, or a recent call when nothing is typed yet. */
data class DialMatch(val name: String, val number: String, val meta: String, val missed: Boolean = false, val byName: Boolean = false)

private fun keyFor(c: Char): Char? = when (c.lowercaseChar()) {
    in 'a'..'c' -> '2'; in 'd'..'f' -> '3'; in 'g'..'i' -> '4'; in 'j'..'l' -> '5'; in 'm'..'o' -> '6'
    in 'p'..'s' -> '7'; in 't'..'v' -> '8'; in 'w'..'z' -> '9'
    in '0'..'9' -> c
    ' ', '-', '.', '\'' -> ' '
    else -> null
}

/** A name as the keypad would spell it: "Maya Chen" is "6292 2436". */
fun t9(name: String): String = name.mapNotNull(::keyFor).joinToString("").trim().replace(Regex(" +"), " ")

private fun digits(s: String) = s.filter { it.isDigit() }

private fun RecentCall.says(now: Long) = when (kind) {
    CallKind.Missed -> "MISSED"
    CallKind.Outgoing -> "OUT"
    CallKind.Incoming -> "IN"
} + " · " + shortTime(date, now).uppercase()

/**
 * What the keypad shows above itself. Nothing typed: your recent calls, newest first. Digits typed:
 * people whose name the digits spell (629 finds Maya), then anyone whose number contains them.
 */
fun dialMatches(typed: String, contacts: List<Contact>, recents: List<RecentCall>, now: Long = System.currentTimeMillis(), limit: Int = 6): List<DialMatch> {
    val d = digits(typed)
    if (d.isEmpty()) {
        // One row per person, however many times they rang.
        return recents.filter { it.number.isNotBlank() }.distinctBy { digits(it.number).takeLast(9) }.take(limit * 2)
            .map { DialMatch(it.name ?: it.number, it.number, it.says(now), missed = it.kind == CallKind.Missed) }
    }
    val out = mutableListOf<DialMatch>()
    fun add(name: String, number: String, meta: String, byName: Boolean) {
        if (out.none { digits(it.number).takeLast(9) == digits(number).takeLast(9) }) out += DialMatch(name, number, meta, byName = byName)
    }
    val spelled = contacts.map { it to t9(it.name) }
    // The name starts with what's typed, then any later word of it does.
    spelled.filter { (_, s) -> s.replace(" ", "").startsWith(d) }
        .forEach { (c, _) -> c.numbers.firstOrNull()?.let { add(c.name, it.number, "${it.label} · ${it.number}".uppercase(), true) } }
    spelled.filter { (_, s) -> s.split(' ').drop(1).any { it.startsWith(d) } }
        .forEach { (c, _) -> c.numbers.firstOrNull()?.let { add(c.name, it.number, "${it.label} · ${it.number}".uppercase(), true) } }
    // Then numbers: in your contacts, and anyone who rang.
    if (d.length >= 2) {
        contacts.forEach { c -> c.numbers.filter { digits(it.number).contains(d) }.forEach { add(c.name, it.number, "${it.label} · ${it.number}".uppercase(), false) } }
        recents.filter { digits(it.number).contains(d) }.forEach { add(it.name ?: it.number, it.number, it.says(now), false) }
    }
    return out.take(limit)
}

/** What CALL does: dials the best name match while the digits are too few to be a number, else the digits. */
fun callTarget(typed: String, matches: List<DialMatch>): DialMatch? {
    val d = digits(typed)
    if (d.isEmpty() && !typed.contains('*') && !typed.contains('#')) return null
    val named = matches.firstOrNull()?.takeIf { it.byName && d.length in 2..6 && typed.all { c -> c.isDigit() } }
    return named ?: DialMatch(typed, typed, "")
}
