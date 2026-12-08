package com.gostupid.launcher.system

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * The launcher's choice about the phone's own status bar. Hidden (the default), GoStupid draws its own
 * clock and battery and the phone's bar only appears when you swipe for it. Shown, the phone's bar stays
 * at the top like under any other launcher, and GoStupid leaves the clock to it.
 *
 * GoStupidOS doesn't use this: there GoStupid is the whole phone and there is no other bar.
 */
object Bars {
    /** Bumped when the choice changes, so the window is set up again at once. */
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("bars", Context.MODE_PRIVATE)

    /** True if the phone's own status bar is kept on screen. */
    fun phones(context: Context) = prefs(context).getBoolean("phones", false)

    fun setPhones(context: Context, on: Boolean) { prefs(context).edit().putBoolean("phones", on).apply(); version++ }

    /** How long the phone's bar stays after you swipe for it, before GoStupid's own clock comes back. */
    const val LINGER_MS = 2_500L

    /**
     * Whether the phone is driven by swipes (no back/home/recents buttons). With buttons, Android brings
     * hidden bars back on every touch unless they're hidden the old way, so the old way is kept there.
     */
    fun gestureNavigation(context: Context): Boolean = runCatching {
        val id = context.resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        id != 0 && context.resources.getInteger(id) == 2
    }.getOrDefault(false)
}

/** True while the phone's own status bar is on screen, so GoStupid doesn't draw a second clock under it. */
val LocalPhoneBars = compositionLocalOf { false }
