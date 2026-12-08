package com.gostupid.launcher.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Something in the calendar. Times are instants; an all-day event's are midnight to midnight in UTC, as Android stores them. */
data class Event(val id: Long, val title: String, val start: Long, val end: Long, val allDay: Boolean = false, val place: String = "", val calendar: String = "")

/** One day of the agenda: when it starts (local midnight), what to call it, and what's on. */
data class Day(val start: Long, val label: String, val events: List<Event>)

private const val DAY = 24 * 3_600_000L

private fun midnight(at: Long, zone: TimeZone): Long = Calendar.getInstance(zone).apply {
    timeInMillis = at
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** The local day an event belongs to. An all-day event is the calendar date it names, wherever you are. */
internal fun dayOf(event: Event, zone: TimeZone): Long {
    if (!event.allDay) return midnight(event.start, zone)
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = event.start }
    return Calendar.getInstance(zone).apply {
        clear(); set(utc[Calendar.YEAR], utc[Calendar.MONTH], utc[Calendar.DAY_OF_MONTH])
    }.timeInMillis
}

/** "TODAY · MON 8 DEC", "TOMORROW · TUE 9 DEC", then just "WED 10 DEC". */
fun dayLabel(dayStart: Long, now: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): String {
    val date = SimpleDateFormat("EEE d MMM", locale).apply { timeZone = zone }.format(Date(dayStart)).uppercase(locale)
    val today = midnight(now, zone)
    return when (midnight(dayStart + DAY / 2, zone)) {
        today -> "TODAY · $date"
        midnight(today + DAY + DAY / 2, zone) -> "TOMORROW · $date"
        else -> date
    }
}

/** "09:00 – 10:30", or "ALL DAY". */
fun whenLabel(event: Event, zone: TimeZone = TimeZone.getDefault()): String {
    if (event.allDay) return "ALL DAY"
    val f = SimpleDateFormat("HH:mm", Locale.ROOT).apply { timeZone = zone }
    return if (event.end > event.start) "${f.format(Date(event.start))} – ${f.format(Date(event.end))}" else f.format(Date(event.start))
}

/**
 * The agenda from today on: one entry per day that has something, in order, with today always there
 * (so an empty today says so). Something that started earlier and is still going is listed under today.
 * What's already over today is left out.
 */
fun agenda(events: List<Event>, now: Long, zone: TimeZone = TimeZone.getDefault(), days: Int = 14, locale: Locale = Locale.getDefault()): List<Day> {
    val today = midnight(now, zone)
    val last = today + days * DAY
    val byDay = events
        .filter { e -> if (e.allDay) dayOf(e, zone) + (e.end - e.start).coerceAtLeast(DAY) > today else e.end > now || e.start >= now }
        .groupBy { maxOf(dayOf(it, zone), today) }
        .filterKeys { it < last }
    val starts = (byDay.keys + today).sorted()
    return starts.map { start ->
        // All-day things first, then by the clock.
        Day(start, dayLabel(start, now, zone, locale), byDay[start].orEmpty().sortedWith(compareByDescending<Event> { it.allDay }.thenBy { it.start }))
    }
}

/** The next thing with a time on it, for a line like "next: 14:00 Dentist". */
fun nextUp(events: List<Event>, now: Long): Event? = events.filter { !it.allDay && it.start > now }.minByOrNull { it.start }

fun canReadCalendar(context: Context) = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

/**
 * What Android's calendar store holds for the next [days] days: whatever accounts the phone keeps in
 * step (your Google calendar among them). Read only, and nothing leaves the phone. Empty without permission.
 */
fun readEvents(context: Context, now: Long = System.currentTimeMillis(), days: Int = 14): List<Event> {
    if (!canReadCalendar(context)) return emptyList()
    val from = now - DAY
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let { ContentUris.appendId(it, from); ContentUris.appendId(it, now + (days + 1) * DAY); it.build() }
    val columns = arrayOf(
        CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
    )
    return runCatching {
        context.contentResolver.query(uri, columns, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            buildList {
                while (c.moveToNext()) add(Event(
                    id = c.getLong(0), title = c.getString(1).orEmpty().ifBlank { "(no title)" }, start = c.getLong(2), end = c.getLong(3),
                    allDay = c.getInt(4) == 1, place = c.getString(5).orEmpty(), calendar = c.getString(6).orEmpty(),
                ))
            }
        }
    }.getOrNull().orEmpty()
}
