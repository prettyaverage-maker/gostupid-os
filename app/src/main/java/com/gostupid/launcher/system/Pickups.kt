package com.gostupid.launcher.system

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

/**
 * How often the phone is picked up: one for every unlock. The times are kept for eight days in a file
 * on this phone that Android's backup leaves out. They go nowhere else.
 */
object Pickups {
    const val KEEP_MS = 8 * 24 * 3_600_000L

    /** Bumped when a pick-up is counted, so the home screen redraws its week. */
    var version by mutableIntStateOf(0)
        private set

    private fun file(context: Context) = File(context.noBackupFilesDir, "pickups")
    private fun lines(context: Context) = runCatching { file(context).readLines() }.getOrDefault(emptyList())

    /** When counting began, or null if nothing has been counted yet. */
    fun since(context: Context): Long? = synchronized(this) { lines(context).firstOrNull()?.removePrefix("since ")?.toLongOrNull() }

    /** The pick-ups of the last eight days, oldest first. */
    fun all(context: Context, now: Long = System.currentTimeMillis()): List<Long> =
        synchronized(this) { kept(lines(context).drop(1).mapNotNull { it.toLongOrNull() }, now) }

    /** Counts one pick-up, and lets go of any older than eight days. */
    fun note(context: Context, now: Long = System.currentTimeMillis()) {
        synchronized(this) {
            val began = since(context) ?: now
            runCatching { file(context).writeText((listOf("since $began") + kept(all(context, now) + now, now)).joinToString("\n")) }
        }
        version++
    }

    /** What the home screen shows: the last seven days, as far as they have been counted. */
    fun week(context: Context, now: Long = System.currentTimeMillis()): Week = week(all(context, now), since(context), now)
}

/** What is kept: the last eight days, in order. A time from the future (the clock was wrong then) is dropped. */
fun kept(stamps: List<Long>, now: Long): List<Long> = stamps.filter { it > now - Pickups.KEEP_MS && it <= now + 60_000 }.sorted()

/** One day of a [Week]. [hours] has a count for each hour, or -1 where nothing was being counted yet or the hour hasn't come. */
data class WeekDay(val name: String, val hours: List<Int>) {
    val letter get() = name.take(1).uppercase()
    val total get() = hours.sumOf { it.coerceAtLeast(0) }
}

/** The last seven days of pick-ups, hour by hour, today last. */
data class Week(val days: List<WeekDay> = emptyList()) {
    val total = days.sumOf { it.total }
    /** The most pick-ups in any one hour. */
    val max = days.maxOfOrNull { it.hours.max() }?.coerceAtLeast(0) ?: 0
    /** The busiest hour, as day and hour; the latest one if several tie. Null if there were none. */
    val peak: Pair<Int, Int>? = if (max == 0) null else days.indices.flatMap { d -> (0..23).map { d to it } }.last { (d, h) -> days[d].hours[h] == max }
    /** The weekday with the most pick-ups; the latest if several tie. Empty if there were none. */
    val busiest: String = if (total == 0) "" else days.last { it.total == days.maxOf { d -> d.total } }.name
}

/**
 * Sorts pick-ups into the hours of the last seven days where the phone is: [now]'s day last. Hours
 * before [since] (when counting began) and hours still to come are marked -1: not empty, not known.
 */
fun week(stamps: List<Long>, since: Long?, now: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): Week {
    val names = SimpleDateFormat("EEEE", locale).apply { timeZone = zone }
    fun hourOf(time: Long): Pair<Pair<Int, Int>, Int> = Calendar.getInstance(zone).run { timeInMillis = time; (get(Calendar.YEAR) to get(Calendar.DAY_OF_YEAR)) to get(Calendar.HOUR_OF_DAY) }
    val counts = stamps.groupingBy(::hourOf).eachCount()
    val day = Calendar.getInstance(zone).apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -6)
    }
    return Week((0..6).map {
        val key = day.get(Calendar.YEAR) to day.get(Calendar.DAY_OF_YEAR)
        val hours = (0..23).map { h ->
            // The hour's first and last moments on this day. (On the day the clocks change, an hour can be missing or come twice; the count still lands on its number.)
            val starts = (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, h) }.timeInMillis
            if (since == null || starts + 3_600_000 <= since || starts > now) -1 else counts[key to h] ?: 0
        }
        WeekDay(names.format(Date(day.timeInMillis + 12 * 3_600_000)), hours).also { day.add(Calendar.DAY_OF_YEAR, 1) }
    })
}

/** How strongly an hour is drawn, 1 to 4, against the busiest hour of the week; 0 for none. A quiet week doesn't shout. */
fun strength(count: Int, max: Int): Int = if (count <= 0) 0 else ceil(4.0 * count / maxOf(max, 4)).toInt().coerceIn(1, 4)
