package com.gostupid.launcher.together

import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.ui.shortTime

/**
 * The type-first home: one stream of what has happened, and one row of chips above the keyboard.
 * Everything here is plain data in, plain data out; the screen only draws it.
 */

/** Where something in the stream came from, shown as a small mark on its row. */
enum class Via(val mark: String) { Sms("SMS"), Call("CALL"), Clock("CLOCK") }

/** One thing in the stream. [waiting] puts the red dot on it. [address] is who to write back to. */
data class StreamItem(
    val key: String, val title: String, val text: String, val via: Via, val time: String, val date: Long,
    val waiting: Boolean = false, val address: String? = null,
)

/**
 * What the home screen shows: recent texts, missed calls from the last day, and a running timer.
 * Oldest first, so the newest sits lowest, nearest the thumb.
 */
fun stream(data: HomeData, now: Long = System.currentTimeMillis(), timerLeftMs: Long? = null, limit: Int = 12): List<StreamItem> {
    val texts = data.threads.take(8).map {
        StreamItem("sms-${it.address}", it.name, it.snippet, Via.Sms, it.time, it.date, waiting = it.unread && it.date > data.seenMessages, address = it.address)
    }
    val calls = data.recents.filter { it.kind == CallKind.Missed && now - it.date < 24 * 3_600_000L && it.number.isNotBlank() }
        .distinctBy { it.number }.take(4).map {
            StreamItem("call-${it.number}", it.name ?: it.number, "missed call", Via.Call, shortTime(it.date, now), it.date, waiting = it.date > data.seenCalls, address = it.number)
        }
    val timer = timerLeftMs?.takeIf { it > 0 }?.let {
        // Dated now, so a running timer is always the lowest thing on the screen.
        StreamItem("timer", "Timer", "${sayDuration((it + 999) / 1000)} left", Via.Clock, "", now)
    }
    return (texts + calls + listOfNotNull(timer)).sortedBy { it.date }.takeLast(limit)
}

/** What tapping a chip does. Nothing here sends anything: a reply is written into the conversation for you to send. */
sealed interface ChipDo {
    /** Open the conversation with these words written. */
    data class Draft(val address: String, val body: String) : ChipDo
    data class Call(val number: String) : ChipDo
    data object Wifi : ChipDo
    data object StopTimer : ChipDo
    data class Tool(val word: Word) : ChipDo
    /** The drawer of everything else. */
    data object More : ChipDo
    /** What was typed could mean this. */
    data class Run(val match: Match) : ChipDo
}

/** A chip above the keyboard. [moment] chips are outlined bright; [first] is what return runs; [waiting] carries the dot. */
data class Chip(val label: String, val does: ChipDo, val moment: Boolean = false, val first: Boolean = false, val waiting: Boolean = false)

/**
 * What fits right now, likeliest first. A waiting text offers its short answers and a call; a missed
 * call offers the call back; no connection offers the wi-fi switch; a running timer offers to stop it.
 */
fun momentChips(data: HomeData, now: Long = System.currentTimeMillis(), offline: Boolean = false, timerLeftMs: Long? = null): List<Chip> = buildList {
    fun first(name: String) = name.trim().substringBefore(' ').lowercase()
    val text = data.threads.filter { it.unread && it.date > data.seenMessages }.maxByOrNull { it.date }
    val call = data.recents.firstOrNull()?.takeIf { it.kind == CallKind.Missed && now - it.date < 24 * 3_600_000L && it.date > data.seenCalls && it.number.isNotBlank() }
    if (text != null) {
        add(Chip("Okay", ChipDo.Draft(text.address, "Okay"), moment = true))
        add(Chip("On my way", ChipDo.Draft(text.address, "On my way"), moment = true))
        // Only someone with a name is offered as a call: a number as a chip is unreadable.
        if (text.name != text.address) add(Chip("call ${first(text.name)}", ChipDo.Call(text.address), moment = true))
    } else if (call != null) {
        val who = call.name?.let(::first) ?: "back"
        add(Chip("call $who", ChipDo.Call(call.number), moment = true))
        add(Chip(if (call.name != null) "text $who" else "text them", ChipDo.Draft(call.number, ""), moment = true))
    }
    if (offline) add(Chip("turn on wi-fi", ChipDo.Wifi, moment = true))
    if (timerLeftMs != null && timerLeftMs > 0) add(Chip("stop timer", ChipDo.StopTimer, moment = true))
}

/** The tools, always in the same order, so the thumb learns where each one is. Then the way to everything else. */
fun toolChips(words: List<Word>, data: HomeData, now: Long = System.currentTimeMillis()): List<Chip> =
    words.map { Chip(it.label, ChipDo.Tool(it), waiting = waiting(it, data, now)) } + Chip("more", ChipDo.More)

/**
 * The whole row. Nothing typed: the moment, then the tools. Something typed: what it could mean, the
 * first being what return runs.
 */
fun chipRow(typed: String, found: List<Match>, words: List<Word>, data: HomeData, now: Long = System.currentTimeMillis(), offline: Boolean = false, timerLeftMs: Long? = null): List<Chip> =
    if (typed.isNotBlank()) found.filter { it.act !is Act.Answer }.mapIndexed { i, m -> Chip(m.label, ChipDo.Run(m), first = i == 0) }
    else momentChips(data, now, offline, timerLeftMs) + toolChips(words, data, now)
