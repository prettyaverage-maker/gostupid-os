package com.gostupid.launcher.clock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.gostupid.launcher.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** [days] uses Calendar.DAY_OF_WEEK values (Sunday = 1 … Saturday = 7); empty means "once". */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Set<Int> = emptySet(),
    val label: String = "",
    val enabled: Boolean = true,
) {
    val time get() = "%02d:%02d".format(hour, minute)
}

/** Next time [alarm] should ring after [now], or null if it can never ring. */
fun nextTrigger(alarm: Alarm, now: Long): Long? {
    val cal = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, alarm.hour)
        set(Calendar.MINUTE, alarm.minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    repeat(8) {
        if (cal.timeInMillis > now && (alarm.days.isEmpty() || cal.get(Calendar.DAY_OF_WEEK) in alarm.days)) return cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return null
}

private val dayNames = mapOf(
    Calendar.MONDAY to "MON", Calendar.TUESDAY to "TUE", Calendar.WEDNESDAY to "WED", Calendar.THURSDAY to "THU",
    Calendar.FRIDAY to "FRI", Calendar.SATURDAY to "SAT", Calendar.SUNDAY to "SUN",
)
val weekOrder = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)

fun describeDays(days: Set<Int>): String = when {
    days.isEmpty() -> "ONCE"
    days.size == 7 -> "EVERY DAY"
    days == setOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY) -> "WEEKDAYS"
    days == setOf(Calendar.SATURDAY, Calendar.SUNDAY) -> "WEEKENDS"
    else -> weekOrder.filter { it in days }.joinToString(" ") { dayNames.getValue(it) }
}

/** "in 7 h 12 min" until the next ring. */
fun describeUntil(trigger: Long, now: Long): String {
    val minutes = ((trigger - now + 59_999) / 60_000).toInt()
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h >= 24 -> "in ${h / 24} d ${h % 24} h"
        h > 0 -> "in $h h $m min"
        else -> "in $m min"
    }
}

/** Bumped when alarms or the timer change, so open screens refresh. */
object ClockEvents {
    var version by mutableIntStateOf(0)
}

class AlarmStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("clock", Context.MODE_PRIVATE)

    var alarms: List<Alarm>
        get() = prefs.getString("alarms", null)?.let { raw ->
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val days = o.getJSONArray("days").let { d -> (0 until d.length()).map(d::getInt).toSet() }
                Alarm(o.getInt("id"), o.getInt("h"), o.getInt("m"), days, o.optString("label"), o.getBoolean("on"))
            }
        }.orEmpty().sortedWith(compareBy({ it.hour }, { it.minute }))
        private set(value) {
            prefs.edit().putString("alarms", JSONArray(value.map {
                JSONObject().put("id", it.id).put("h", it.hour).put("m", it.minute).put("days", JSONArray(it.days.toList()))
                    .put("label", it.label).put("on", it.enabled)
            }).toString()).apply()
            ClockEvents.version++
        }

    fun save(alarm: Alarm) {
        alarms = alarms.filter { it.id != alarm.id } + alarm
        schedule(app, alarm)
    }

    fun delete(alarm: Alarm) {
        alarms = alarms.filter { it.id != alarm.id }
        cancel(app, alarm.id)
    }

    fun newId() = (alarms.maxOfOrNull { it.id } ?: 0) + 1

    fun find(id: Int) = alarms.firstOrNull { it.id == id }

    fun rescheduleAll() = alarms.forEach { schedule(app, it) }
}

const val EXTRA_ALARM_ID = "alarm_id"
const val EXTRA_KIND = "kind"
const val TIMER_ID = -1
private const val SNOOZE_OFFSET = 100_000

private fun operation(context: Context, requestCode: Int, alarmId: Int, kind: RingKind) = PendingIntent.getBroadcast(
    context, requestCode,
    Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_ALARM_ID, alarmId).putExtra(EXTRA_KIND, kind.name),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

private fun show(context: Context) = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
)

/** Uses setAlarmClock: exact, survives Doze, and shows as the system's "next alarm". */
fun ringAt(context: Context, requestCode: Int, alarmId: Int, kind: RingKind, at: Long) {
    val am = context.getSystemService(AlarmManager::class.java)
    runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show(context)), operation(context, requestCode, alarmId, kind)) }
}

fun cancel(context: Context, requestCode: Int) {
    val am = context.getSystemService(AlarmManager::class.java)
    am.cancel(operation(context, requestCode, requestCode, RingKind.Alarm))
    am.cancel(operation(context, requestCode + SNOOZE_OFFSET, requestCode, RingKind.Alarm))
}

fun schedule(context: Context, alarm: Alarm) {
    cancel(context, alarm.id)
    if (!alarm.enabled) return
    nextTrigger(alarm, System.currentTimeMillis())?.let { ringAt(context, alarm.id, alarm.id, RingKind.Alarm, it) }
}

fun snooze(context: Context, alarmId: Int, minutes: Int = 10) =
    ringAt(context, alarmId + SNOOZE_OFFSET, alarmId, RingKind.Alarm, System.currentTimeMillis() + minutes * 60_000L)

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ALARM_ID, 0)
        val kind = runCatching { RingKind.valueOf(intent.getStringExtra(EXTRA_KIND).orEmpty()) }.getOrDefault(RingKind.Alarm)
        val store = AlarmStore(context)
        val label = when (kind) {
            RingKind.Timer -> { TimerState.finished(context); "Timer" }
            RingKind.Alarm -> {
                val alarm = store.find(id)
                // One-off alarms switch themselves off; repeating ones book their next day.
                alarm?.let { if (it.days.isEmpty()) store.save(it.copy(enabled = false)) else schedule(context, it) }
                alarm?.label?.ifBlank { null } ?: "Alarm"
            }
        }
        ContextCompat.startForegroundService(context, RingService.start(context, id, kind, label))
    }
}

/** Alarms are forgotten by Android on reboot or clock changes, so book them again. */
class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmStore(context).rescheduleAll()
        TimerState.reschedule(context)
    }
}
