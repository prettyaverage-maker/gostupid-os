package com.gostupid.launcher.system

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gostupid.launcher.lock.LockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private const val DAY = 24 * 3_600_000L

class PickupsLogicTest {
    private val sydney = TimeZone.getTimeZone("Australia/Sydney")
    private fun at(day: Int, h: Int, m: Int = 0, month: Int = Calendar.DECEMBER, zone: TimeZone = sydney) =
        Calendar.getInstance(zone).apply { clear(); set(2026, month, day, h, m) }.timeInMillis
    /** A Monday afternoon. */
    private val now = at(14, 14, 10)
    private fun week(stamps: List<Long>, since: Long? = at(1, 0), now: Long = this.now, zone: TimeZone = sydney) = week(stamps, since, now, zone, Locale.ENGLISH)

    @Test
    fun everyPickUpLandsInItsHourOfItsDay() {
        val monday = listOf(at(14, 0, 0), at(14, 8, 15), at(14, 8, 45), at(14, 13, 5))
        val friday = listOf(at(11, 18, 10), at(11, 19, 30), at(11, 19, 31), at(11, 19, 59), at(11, 20, 5))
        val w = week(monday + friday + at(13, 23, 59))
        // The last seven days, today last.
        assertEquals(listOf("Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday", "Monday"), w.days.map { it.name })
        assertEquals("TWTFSSM", w.days.joinToString("") { it.letter })
        assertEquals(2, w.days[6].hours[8])
        assertEquals(1, w.days[6].hours[13])
        assertEquals(3, w.days[3].hours[19])
        // A minute before midnight is yesterday's last hour; midnight is today's first.
        assertEquals(1, w.days[5].hours[23])
        assertEquals(1, w.days[6].hours[0])
        assertEquals(10, w.total)
        assertEquals(3, w.max)
        assertEquals(3 to 19, w.peak)
        assertEquals("Friday", w.busiest)
        // What happened before the seven days shown isn't in them.
        assertEquals(10, week(monday + friday + at(13, 23, 59) + at(7, 12)).total)
    }

    @Test
    fun anHourNotYetCountedOrNotYetComeIsNotAnEmptyOne() {
        // Counting began on Saturday at twenty past nine.
        val w = week(listOf(at(12, 9, 30), at(14, 9, 0)), since = at(12, 9, 20))
        (0..3).forEach { d -> assertTrue(w.days[d].hours.all { it == -1 }) }
        assertEquals(List(9) { -1 }, w.days[4].hours.take(9))
        assertEquals(1, w.days[4].hours[9])                       // the hour it began in is counted
        assertEquals(List(14) { 0 }, w.days[4].hours.drop(10))    // and after that an empty hour is truly empty
        // Today: up to this hour is known, the rest of the day hasn't happened.
        assertEquals(0, w.days[6].hours[14])
        assertEquals(List(9) { -1 }, w.days[6].hours.drop(15))
        assertEquals(2, w.total)
        // Nothing counted at all: nothing is known, and nothing is claimed.
        val none = week(emptyList(), since = null)
        assertTrue(none.days.all { d -> d.hours.all { it == -1 } })
        assertEquals(0, none.total)
        assertNull(none.peak)
        assertEquals("", none.busiest)
        assertEquals(0, Week().total)
    }

    @Test
    fun aTieGoesToTheLatest() {
        val w = week(listOf(at(10, 7), at(10, 7, 30), at(13, 21), at(13, 21, 30)))
        assertEquals(5 to 21, w.peak)
        assertEquals("Sunday", w.busiest)
    }

    @Test
    fun whereThePhoneIsDecidesTheHour() {
        val adelaide = TimeZone.getTimeZone("Australia/Adelaide")   // half an hour behind Sydney
        val stamp = at(14, 10, 50, zone = adelaide)
        assertEquals(1, week(listOf(stamp), zone = adelaide).days[6].hours[10])
        assertEquals(1, week(listOf(stamp)).days[6].hours[11])
    }

    @Test
    fun theDayTheClocksGoForwardKeepsItsHours() {
        // Sydney, Sunday 4 October 2026: two in the morning becomes three.
        val w = week(listOf(at(4, 1, 30, Calendar.OCTOBER), at(4, 3, 30, Calendar.OCTOBER)), since = at(1, 0, 0, Calendar.SEPTEMBER), now = at(5, 12, 0, Calendar.OCTOBER))
        assertEquals("Sunday", w.days[5].name)
        assertEquals(listOf(0, 1, 0, 1, 0), w.days[5].hours.take(5))
        assertEquals(2, w.total)
        assertEquals(7, w.days.size)
    }

    @Test
    fun fourStrengthsAgainstTheBusiestHour() {
        assertEquals(0, strength(0, 9))
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 4, 4), (1..8).map { strength(it, 8) })
        assertEquals(4, strength(100, 100))
        assertEquals(2, strength(26, 100))
        assertEquals(1, strength(1, 100))
        // A quiet week doesn't shout: one pick-up in its busiest hour is the faintest dot, not the brightest.
        assertEquals(1, strength(1, 1))
        assertEquals(3, strength(3, 3))
    }

    @Test
    fun onlyEightDaysAreKept() {
        assertEquals(listOf(now - 7 * DAY, now - 1, now + 30_000), kept(listOf(now + 30_000, now - 9 * DAY, now - 1, now - 7 * DAY, now + 3_600_000), now))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PickupsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun nothingIsCountedUntilTheFirstUnlock() {
        assertNull(Pickups.since(context))
        assertTrue(Pickups.all(context).isEmpty())
        assertEquals(0, Pickups.week(context).total)
    }

    @Test
    fun pickUpsStayOnThePhoneForEightDays() {
        val now = System.currentTimeMillis()
        val before = Pickups.version
        Pickups.note(context, now - 9 * DAY)
        Pickups.note(context, now - 2 * DAY)
        Pickups.note(context, now)
        assertEquals(listOf(now - 2 * DAY, now), Pickups.all(context, now))
        assertEquals("when counting began is remembered", now - 9 * DAY, Pickups.since(context))
        assertEquals(2, Pickups.week(context, now).total)
        assertEquals(before + 3, Pickups.version)
        // They are in the part of the app's storage that Android's backup leaves on the phone, and nowhere else.
        assertTrue(File(context.noBackupFilesDir, "pickups").exists())
        val prefs = File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
        assertTrue(prefs.none { it.readText().contains(now.toString()) })
    }

    /** GoStupidOS has its own lock: a pick-up is that lock stepping aside, counted once. */
    @Test
    fun anUnlockIsOnePickUp() {
        LockState.lock(); LockState.release(); LockState.unlocked(); LockState.left()
        assertEquals(1, Pickups.all(context).size)
        // Nothing more for a phone that is already open, or for Android announcing the same unlock.
        LockState.unlocked()
        context.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, Pickups.all(context).size)
        // Unlocking from the lock screen's camera is an unlock too.
        LockState.lock(); LockState.camera = true; LockState.release()
        assertEquals(2, Pickups.all(context).size)
        assertTrue(!LockState.locked)
    }
}
