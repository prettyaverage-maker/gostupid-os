package com.gostupid.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Cross-app jumps: "message this contact", "open this conversation", a dial request from another app. */
sealed interface Route {
    /** Open a conversation; [draft] is text to put in the writing field, unsent. */
    data class Conversation(val address: String, val draft: String = "") : Route
    data class Dial(val number: String) : Route
    data object Camera : Route
}

object Router {
    var pending by mutableStateOf<Route?>(null)

    fun go(route: Route) { pending = route }

    /** Returns and clears the pending route if it matches [T]. */
    inline fun <reified T : Route> take(): T? = (pending as? T)?.also { pending = null }
}
