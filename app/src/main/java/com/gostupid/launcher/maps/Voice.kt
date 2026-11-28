package com.gostupid.launcher.maps

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Spoken turn prompts. Silently does nothing if the phone has no text-to-speech engine. */
class Voice(context: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech
    var muted = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) tts.language = Locale.getDefault()
        }
    }

    fun say(text: String) {
        if (ready && !muted) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    fun shutdown() = tts.shutdown()
}

/** Decides when to announce each maneuver: once far out, once close, once at the turn. */
class VoiceGuide(mode: Mode) {
    private val stages = if (mode == Mode.Drive) listOf(800, 300, 40) else listOf(120, 20)
    private val spoken = mutableSetOf<Pair<Int, Int>>()
    private var arrivedSpoken = false

    fun prompt(progress: Progress, route: Route, destination: String): String? {
        if (progress.arrived) {
            if (arrivedSpoken) return null
            arrivedSpoken = true
            return "You have arrived at $destination"
        }
        val maneuver = progress.next(route) ?: return null
        val stage = stages.indexOfLast { progress.metersToNext <= it }
        if (stage < 0) return null
        if (!spoken.add(progress.nextIndex to stage)) return null
        (0 until stage).forEach { spoken += progress.nextIndex to it }

        val headline = maneuver.headline(destination)
        return if (stage == stages.lastIndex) headline
        else "In ${spokenDistance(progress.metersToNext)}, ${headline.replaceFirstChar { it.lowercase() }}"
    }

    private fun spokenDistance(meters: Int): String = when {
        meters >= 1000 -> String.format(Locale.getDefault(), "%.1f kilometres", meters / 1000.0)
        else -> "${((meters + 25) / 50) * 50} metres"
    }
}
