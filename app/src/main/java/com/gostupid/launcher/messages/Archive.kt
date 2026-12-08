package com.gostupid.launcher.messages

import android.content.Context

/**
 * Conversations you've put away. Nothing is removed from the phone: GoStupid just remembers which
 * ones, and when. A conversation comes back to the inbox by itself as soon as a newer message
 * arrives in it, so putting one away can never hide something new.
 */
object Archive {
    /** How many conversations the inbox shows before SHOW MORE. */
    const val SHOWN = 10

    private const val PREFS = "messages"
    private const val KEY = "archived"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Thread id to the time of its newest message when it was put away. */
    fun load(context: Context): Map<Long, Long> =
        prefs(context).getStringSet(KEY, emptySet()).orEmpty().mapNotNull { entry ->
            val (id, date) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            (id.toLongOrNull() ?: return@mapNotNull null) to (date.toLongOrNull() ?: return@mapNotNull null)
        }.toMap()

    private fun save(context: Context, away: Map<Long, Long>) =
        prefs(context).edit().putStringSet(KEY, away.map { "${it.key}:${it.value}" }.toSet()).apply()

    fun put(context: Context, c: Conversation): Map<Long, Long> = (load(context) + (c.threadId to c.date)).also { save(context, it) }

    fun take(context: Context, threadId: Long): Map<Long, Long> = (load(context) - threadId).also { save(context, it) }

    /** Put away, and nothing newer has arrived since. */
    fun isAway(c: Conversation, away: Map<Long, Long>): Boolean = away[c.threadId].let { it != null && it >= c.date }
}

/** The inbox's two piles: what's live, and what's been put away. */
fun <T> sortAway(conversations: List<Pair<Conversation, T>>, away: Map<Long, Long>): Pair<List<Pair<Conversation, T>>, List<Pair<Conversation, T>>> =
    conversations.partition { !Archive.isAway(it.first, away) }
