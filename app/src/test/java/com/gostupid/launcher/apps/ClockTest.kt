package com.gostupid.launcher.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.Colors
import com.gostupid.launcher.clock.Alarm
import com.gostupid.launcher.clock.AlarmEditor
import com.gostupid.launcher.clock.AlarmList
import com.gostupid.launcher.clock.AlarmStore
import com.gostupid.launcher.clock.RingInfo
import com.gostupid.launcher.clock.RingKind
import com.gostupid.launcher.clock.RingScreen
import com.gostupid.launcher.clock.Stopwatch
import com.gostupid.launcher.clock.StopwatchView
import com.gostupid.launcher.clock.TimerPhase
import com.gostupid.launcher.clock.TimerRunning
import com.gostupid.launcher.clock.TimerSetup
import com.gostupid.launcher.clock.TimerState
import com.gostupid.launcher.clock.describeDays
import com.gostupid.launcher.clock.describeUntil
import com.gostupid.launcher.clock.formatCountdown
import com.gostupid.launcher.clock.formatStopwatch
import com.gostupid.launcher.clock.nextTrigger
import com.gostupid.launcher.ui.GoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ClockTest {
    @get:Rule
    val compose = createComposeRule()

    /** Saturday 28 November 2026, 22:14. */
    private val now = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28, 22, 14, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    private fun at(day: Int, hour: Int, minute: Int) =
        Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, day, hour, minute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    private val weekdays = setOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)

    @Test
    fun schedulesOnceAlarmsTodayOrTomorrow() {
        assertEquals(at(28, 23, 0), nextTrigger(Alarm(1, 23, 0), now))
        assertEquals(at(29, 7, 0), nextTrigger(Alarm(1, 7, 0), now))
        assertEquals(at(29, 22, 14), nextTrigger(Alarm(1, 22, 14), now))
    }

    @Test
    fun repeatingAlarmsSkipToTheNextChosenDay() {
        // Saturday night: a weekday alarm next rings on Monday the 30th.
        assertEquals(at(30, 6, 30), nextTrigger(Alarm(1, 6, 30, weekdays), now))
        // A Saturday-only alarm earlier today rolls to next Saturday.
        assertEquals(Calendar.getInstance().apply { timeInMillis = at(28, 9, 0); add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis,
            nextTrigger(Alarm(1, 9, 0, setOf(Calendar.SATURDAY)), now))
    }

    @Test
    fun describesDaysAndCountdowns() {
        assertEquals("WEEKDAYS", describeDays(weekdays))
        assertEquals("ONCE", describeDays(emptySet()))
        assertEquals("MON WED SUN", describeDays(setOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.WEDNESDAY)))
        assertEquals("in 8 h 16 min", describeUntil(at(29, 6, 30), now))
        assertEquals("05:09", formatCountdown(309_000))
        assertEquals("1:05:09", formatCountdown(3_909_000))
        assertEquals("01:02.34", formatStopwatch(62_345))
    }

    @Test
    fun storesAlarms() {
        val store = AlarmStore(ApplicationProvider.getApplicationContext())
        store.save(Alarm(store.newId(), 6, 30, weekdays, "Gym"))
        store.save(Alarm(store.newId(), 5, 45))
        val again = AlarmStore(ApplicationProvider.getApplicationContext())
        assertEquals(listOf("05:45", "06:30"), again.alarms.map { it.time })
        assertEquals("Gym", again.alarms[1].label)
        again.delete(again.alarms[0])
        assertEquals(1, AlarmStore(ApplicationProvider.getApplicationContext()).alarms.size)
    }

    @Test
    fun timerPausesResumesAndExtends() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        TimerState.start(context, 60_000)
        assertEquals(TimerPhase.Running, TimerState.phase)
        TimerState.pause(context)
        val paused = TimerState.remaining()
        TimerState.addMinute(context)
        assertEquals(paused + 60_000, TimerState.remaining())
        TimerState.resume(context)
        assertEquals(TimerPhase.Running, TimerState.phase)
        TimerState.reset(context)
        assertEquals(TimerPhase.Idle, TimerState.phase)
    }

    @Test
    fun stopwatchLapsAndResets() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Stopwatch.toggle(context, now = 1_000)
        Stopwatch.lapOrReset(context, now = 4_000)
        Stopwatch.toggle(context, now = 6_000)
        assertEquals(5_000L, Stopwatch.elapsed(now = 99_000))
        assertEquals(listOf(3_000L), Stopwatch.laps)
        Stopwatch.lapOrReset(context)
        assertEquals(0L, Stopwatch.elapsed())
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme { Box(Modifier.fillMaxSize().background(Colors.background).padding(horizontal = 24.dp, vertical = 16.dp)) { content() } }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun alarmListScreen() = render("40-clock-alarms") {
        AlarmList(
            listOf(Alarm(1, 6, 30, weekdays, "Gym"), Alarm(2, 8, 0, setOf(Calendar.SATURDAY, Calendar.SUNDAY)), Alarm(3, 22, 45, enabled = false)),
            now, {}, {}, {},
        )
    }

    @Test
    fun alarmEditorScreen() = render("41-clock-alarm-edit") { AlarmEditor(Alarm(1, 6, 30, weekdays, "Gym"), false, {}, {}) }

    @Test
    fun timerSetupScreen() = render("42-clock-timer") { TimerSetup(5 * 60_000L) {} }

    @Test
    fun timerRunningScreen() = render("43-clock-timer-running") { TimerRunning(3 * 60_000L + 12_000, 5 * 60_000L, TimerPhase.Running, {}, {}, {}) }

    @Test
    fun stopwatchScreen() = render("44-clock-stopwatch") { StopwatchView(83_450, true, listOf(61_200, 29_870), {}, {}) }

    @Test
    fun ringScreen() = render("45-clock-ringing") { RingScreen(RingInfo(1, RingKind.Alarm, "Gym"), "06:30", "Monday, November 30", {}, {}) }
}
