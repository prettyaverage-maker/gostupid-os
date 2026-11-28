package com.gostupid.launcher.clock

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

enum class TimerPhase { Idle, Running, Paused, Done }

/** The single countdown timer. Wall-clock based, so it is right even after the app was closed. */
object TimerState {
    var phase by mutableStateOf(TimerPhase.Idle)
        private set
    var totalMs by mutableLongStateOf(0L)
        private set
    var endAt by mutableLongStateOf(0L)
        private set
    var pausedRemainingMs by mutableLongStateOf(0L)
        private set
    private var loaded = false

    fun remaining(now: Long = System.currentTimeMillis()): Long = when (phase) {
        TimerPhase.Running -> (endAt - now).coerceAtLeast(0)
        TimerPhase.Paused -> pausedRemainingMs
        TimerPhase.Idle -> totalMs
        TimerPhase.Done -> 0
    }

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        phase = runCatching { TimerPhase.valueOf(p.getString("phase", "Idle")!!) }.getOrDefault(TimerPhase.Idle)
        totalMs = p.getLong("total", 0)
        endAt = p.getLong("end", 0)
        pausedRemainingMs = p.getLong("paused", 0)
        if (phase == TimerPhase.Running && endAt <= System.currentTimeMillis()) phase = TimerPhase.Done
    }

    fun start(context: Context, durationMs: Long) {
        if (durationMs <= 0) return
        totalMs = durationMs
        endAt = System.currentTimeMillis() + durationMs
        phase = TimerPhase.Running
        ringAt(context, TIMER_ID, TIMER_ID, RingKind.Timer, endAt)
        save(context)
    }

    fun pause(context: Context) {
        if (phase != TimerPhase.Running) return
        pausedRemainingMs = remaining()
        phase = TimerPhase.Paused
        cancel(context, TIMER_ID)
        save(context)
    }

    fun resume(context: Context) {
        if (phase != TimerPhase.Paused) return
        endAt = System.currentTimeMillis() + pausedRemainingMs
        phase = TimerPhase.Running
        ringAt(context, TIMER_ID, TIMER_ID, RingKind.Timer, endAt)
        save(context)
    }

    fun reset(context: Context) {
        phase = TimerPhase.Idle
        cancel(context, TIMER_ID)
        save(context)
    }

    fun addMinute(context: Context) {
        when (phase) {
            TimerPhase.Running -> {
                endAt += 60_000; totalMs += 60_000
                ringAt(context, TIMER_ID, TIMER_ID, RingKind.Timer, endAt)
                save(context)
            }
            TimerPhase.Paused -> { pausedRemainingMs += 60_000; totalMs += 60_000; save(context) }
            else -> start(context, 60_000)
        }
    }

    internal fun finished(context: Context) {
        load(context)
        phase = TimerPhase.Done
        save(context)
    }

    internal fun reschedule(context: Context) {
        load(context)
        if (phase == TimerPhase.Running) ringAt(context, TIMER_ID, TIMER_ID, RingKind.Timer, endAt.coerceAtLeast(System.currentTimeMillis() + 1_000))
    }

    private fun prefs(context: Context) = context.getSharedPreferences("timer", Context.MODE_PRIVATE)

    private fun save(context: Context) {
        prefs(context).edit().putString("phase", phase.name).putLong("total", totalMs).putLong("end", endAt).putLong("paused", pausedRemainingMs).apply()
        ClockEvents.version++
    }
}

/** Stopwatch with laps. Keeps running while you use other tools. */
object Stopwatch {
    var running by mutableStateOf(false)
        private set
    /** Wall-clock time the current run started; elapsed = [banked] + (now - startedAt). */
    private var startedAt by mutableLongStateOf(0L)
    private var banked by mutableLongStateOf(0L)
    var laps by mutableStateOf(emptyList<Long>())
        private set
    private var loaded = false

    fun elapsed(now: Long = System.currentTimeMillis()) = banked + if (running) now - startedAt else 0

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        running = p.getBoolean("running", false)
        startedAt = p.getLong("started", 0)
        banked = p.getLong("banked", 0)
        laps = p.getString("laps", null)?.let { raw -> JSONArray(raw).let { a -> (0 until a.length()).map(a::getLong) } }.orEmpty()
    }

    fun toggle(context: Context, now: Long = System.currentTimeMillis()) {
        if (running) { banked += now - startedAt; running = false } else { startedAt = now; running = true }
        save(context)
    }

    /** Lap while running, reset while stopped. */
    fun lapOrReset(context: Context, now: Long = System.currentTimeMillis()) {
        if (running) laps = listOf(elapsed(now)) + laps
        else { banked = 0; laps = emptyList() }
        save(context)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("stopwatch", Context.MODE_PRIVATE)

    private fun save(context: Context) = prefs(context).edit().putBoolean("running", running).putLong("started", startedAt)
        .putLong("banked", banked).putString("laps", JSONArray(laps).toString()).apply()
}

/** 1:05:09 or 05:09 for timers. */
fun formatCountdown(ms: Long): String {
    val total = (ms + 999) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** 05:09.27 for the stopwatch (hours added when needed). */
fun formatStopwatch(ms: Long): String {
    val h = ms / 3_600_000
    val m = (ms % 3_600_000) / 60_000
    val s = (ms % 60_000) / 1000
    val cs = (ms % 1000) / 10
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
}
