package com.gostupid.launcher.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Which widgets the lock screen shows. Live market data is off until you turn it on. */
object LockWidgets {
    private const val PREFS = "lock_widgets"
    var markets by mutableStateOf(false)
        private set
    var weather by mutableStateOf(true)
        private set
    var messages by mutableStateOf(true)
        private set
    var music by mutableStateOf(true)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        markets = p.getBoolean("markets", false)
        weather = p.getBoolean("weather", true)
        messages = p.getBoolean("messages", true)
        music = p.getBoolean("music", true)
    }

    fun set(context: Context, name: String, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(name, on).apply()
        when (name) {
            "markets" -> markets = on
            "weather" -> weather = on
            "messages" -> messages = on
            "music" -> music = on
        }
    }
}
