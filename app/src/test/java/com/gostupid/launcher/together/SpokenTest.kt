package com.gostupid.launcher.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class SpokenTest {
    /** 21:14 on a Sunday evening. */
    private val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 6, 21, 14, 0) }.timeInMillis

    @Test
    fun numbersAsWords() {
        assertEquals("25 to 6", numberWords("twenty-five to six"))
        assertEquals("20 minutes", numberWords("twenty minutes"))
        assertEquals("quarter to 7", numberWords("quarter to seven"))
        assertEquals("11 mins", numberWords("11 mins"))
    }

    @Test
    fun clockTimesAsSaid() {
        assertEquals(6 to 45, spokenClock("quarter to seven", now))
        assertEquals(6 to 45, spokenClock("quarter to seven tomorrow", now))
        assertEquals(21 to 30, spokenClock("half past nine tonight", now))
        assertEquals(7 to 50, spokenClock("ten to eight", now))
        assertEquals(18 to 0, spokenClock("6 in the evening", now))
        assertEquals(5 to 30, spokenClock("5 30", now))
        assertEquals(5 to 30, spokenClock("five thirty in the morning", now))
        assertEquals(6 to 20, spokenClock("twenty past six", now))
        assertEquals(19 to 0, spokenClock("7pm", now))
        assertEquals(12 to 0, spokenClock("noon", now))
        assertEquals(0 to 0, spokenClock("midnight", now))
        // No morning or evening said: the next time it comes round. It's 21:14, so "5" is 5 am and "10" is 10 pm.
        assertEquals(5 to 0, spokenClock("5", now))
        assertEquals(22 to 0, spokenClock("ten o'clock", now))
        assertNull(spokenClock("whenever", now))
        assertNull(spokenClock("quarter to ninety", now))
    }

    @Test
    fun lengthsOfTimeAsSaid() {
        assertEquals(75 * 60L, spokenDuration("an hour and a quarter"))
        assertEquals(75 * 60L, spokenDuration("hour and a quarter"))
        assertEquals(90 * 60L, spokenDuration("an hour and a half"))
        assertEquals(390L, spokenDuration("six and a half minutes"))
        assertEquals(20 * 60L, spokenDuration("twenty minutes"))
        assertEquals(40 * 60L, spokenDuration("40 mins"))
        assertEquals(11 * 60L, spokenDuration("11 mins"))
        assertEquals(30 * 60L, spokenDuration("half an hour"))
        assertEquals(15 * 60L, spokenDuration("a quarter of an hour"))
        assertEquals(2 * 3600L, spokenDuration("a couple of hours"))
        assertEquals(60L, spokenDuration("a minute"))
        assertEquals(90L, spokenDuration("ninety seconds"))
        assertNull(spokenDuration("a while"))
    }
}
