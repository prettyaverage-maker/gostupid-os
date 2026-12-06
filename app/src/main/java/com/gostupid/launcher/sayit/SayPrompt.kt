package com.gostupid.launcher.sayit

import com.gostupid.launcher.Screen
import com.gostupid.launcher.together.Act
import com.gostupid.launcher.together.Control
import com.gostupid.launcher.together.Match
import com.gostupid.launcher.together.Person
import com.gostupid.launcher.together.Word
import com.gostupid.launcher.together.sayDuration
import com.gostupid.launcher.together.sayTime
import com.gostupid.launcher.together.spokenClock
import com.gostupid.launcher.together.spokenDuration

/**
 * What the model is told and how its answer is read. The model never does anything itself: it picks
 * one action from a fixed list (the grammar allows nothing else), and what it picked is checked here
 * and turned into the same suggestion a rule would make. Anything that doesn't hold up is dropped.
 */
object SayPrompt {
    /** The instructions with this phone's contacts and lists filled in. Kept short: every name is read by the model. */
    fun system(template: String, people: List<String>, notes: List<String>): String {
        val names = people.map { clean(it) }.filter { it.isNotBlank() }.distinct().take(40)
        val lists = notes.map { clean(it) }.filter { it.isNotBlank() }.distinct().take(20)
        return template.trim()
            .replace("{{people}}", names.joinToString(", ").ifEmpty { "(none)" })
            .replace("{{notes}}", lists.joinToString(", ").ifEmpty { "(none)" })
            .replace("{{first_person}}", names.firstOrNull() ?: "sam")
            .replace("{{first_note}}", lists.firstOrNull() ?: "shopping")
    }

    /** The part read once and kept: Qwen's chat format, system turn. */
    fun prefix(system: String) = "<|im_start|>system\n$system<|im_end|>\n"

    /** One sentence, with thinking switched off so the answer starts straight away. */
    fun turn(text: String) = "<|im_start|>user\n${clean(text)}<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"

    /** Nothing typed or stored can break out of its place in the prompt. */
    fun clean(s: String) = s.replace(Regex("<\\|[^|]*\\|>"), " ").replace(Regex("[\\r\\n\\t]+"), " ").replace(Regex("[{}\"]"), "").trim().take(160)

    private val FIELD = Regex("\"(\\w+)\":(?:\"((?:[^\"\\\\]|\\\\.)*)\"|(true|false|\\d+))")

    /** The fields of the model's one flat object. */
    fun fields(json: String): Map<String, String> =
        FIELD.findAll(json).associate { it.groupValues[1] to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }

    private fun person(name: String, people: List<Person>): Person? {
        val n = name.trim().lowercase()
        if (n.isEmpty()) return null
        return people.firstOrNull { it.name.lowercase() == n } ?: people.firstOrNull { it.first == n }
            ?: people.firstOrNull { it.name.lowercase().startsWith(n) }
    }

    private val TOOLS = mapOf(
        "phone" to Word.Phone, "messages" to Word.Messages, "camera" to Word.Camera, "notes" to Word.Notes, "maps" to Word.Maps, "music" to Word.Music,
    )
    private val SCREENS = mapOf(
        "clock" to Screen.Clock, "contacts" to Screen.Contacts, "calculator" to Screen.Calculator, "markets" to Screen.Markets, "settings" to Screen.Settings,
    )

    /**
     * The model's answer as a suggestion, or null if it chose nothing or what it chose doesn't hold
     * up: a contact that isn't one, a time that isn't a time, an empty message.
     */
    fun read(json: String, people: List<Person>, notes: List<String>, now: Long = System.currentTimeMillis()): Match? {
        val f = fields(json)
        fun text(key: String) = f[key]?.replace("\\\"", "\"")?.replace("\\\\", "\\")?.trim().orEmpty()
        return when (f["do"]) {
            "alarm" -> spokenClock(text("time"), now)?.let { (h, m) -> Match("alarm ${sayTime(h, m)}", act = Act.Alarm(h, m), hint = "alarm") }
            "timer" -> spokenDuration(text("for"))?.let { Match("timer ${sayDuration(it)}", act = Act.Timer(it), hint = "starts now") }
            "note" -> text("text").takeIf { it.length >= 2 }?.let { line ->
                val list = notes.firstOrNull { it.equals(text("list"), ignoreCase = true) }
                Match(if (list != null) "add $line" else "note: $line", act = Act.Note(line, list), hint = list?.let { "to ${it.lowercase()}" } ?: "quick notes")
            }
            "directions" -> text("to").takeIf { it.length >= 2 }?.let { Match("directions to $it", act = Act.Directions(it), hint = "maps") }
            "text" -> person(text("to"), people)?.let { p ->
                text("message").takeIf { it.isNotBlank() }?.let { body -> Match("text ${p.first}: $body", act = Act.Text(p, body), hint = p.name) }
            }
            "call" -> person(text("to"), people)?.let { Match("call ${it.first}", word = Word.Phone, person = it, verb = "call") }
            "switch" -> Control.entries.firstOrNull { it.name.equals(f["what"], ignoreCase = true) }?.let { c ->
                val on = f["on"] == "true"
                Match("${c.label} ${if (on) "on" else "off"}", act = Act.Switch(c, on))
            }
            "ringer" -> f["mode"]?.takeIf { it in listOf("ring", "vibrate", "silent") }?.let { Match(it, act = Act.Ringer(it), hint = "ringer") }
            "brightness" -> f["percent"]?.toIntOrNull()?.takeIf { it in 0..100 }?.let { Match("brightness $it%", act = Act.Brightness(it.coerceAtLeast(1))) }
            "open" -> TOOLS[f["tool"]]?.let { Match(it.label, word = it) } ?: SCREENS[f["tool"]]?.let { Match(it.title.lowercase(), screen = it) }
            else -> null
        }
    }
}
