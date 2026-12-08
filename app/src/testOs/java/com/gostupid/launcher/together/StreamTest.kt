package com.gostupid.launcher.together

import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The type-first home: what is in the stream, and what the chip row offers. */
class StreamTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val words = listOf(Word.Phone, Word.Messages, Word.Camera, Word.Notes, Word.Maps, Word.Music)
    private val maya = Thread("+61400000001", "Maya Chen", "see you at 7?", "21:40", now - 10 * 60_000, unread = true)
    private val dad = Thread("+61400000002", "Dad", "You: on my way", "Sat", now - 30 * hour, unread = false)
    private val missed = RecentCall("+61400000003", "Sam", CallKind.Missed, now - 2 * hour, 0)
    private val data = HomeData(recents = listOf(missed), threads = listOf(maya, dad))

    @Test
    fun theNewestIsLowest() {
        val s = stream(data, now)
        assertEquals(listOf("Dad", "Sam", "Maya Chen"), s.map { it.title })
        assertEquals(listOf(Via.Sms, Via.Call, Via.Sms), s.map { it.via })
        assertEquals("missed call", s[1].text)
        // What is waiting carries the dot; what has been looked at doesn't.
        assertEquals(listOf(false, true, true), s.map { it.waiting })
        assertEquals(listOf(false, false, false), stream(data.copy(seenCalls = now, seenMessages = now), now).map { it.waiting })
        // A running timer is always the lowest thing; a finished one isn't there.
        assertEquals("Timer", stream(data, now, timerLeftMs = 372_000).last().title)
        assertEquals("6 min 12 sec left", stream(data, now, timerLeftMs = 372_000).last().text)
        assertEquals(3, stream(data, now, timerLeftMs = 0).size)
        // Yesterday's missed call has had its day.
        assertEquals(2, stream(data.copy(recents = listOf(missed.copy(date = now - 30 * hour))), now).size)
    }

    @Test
    fun theMomentLeadsThenTheToolsInTheirOrder() {
        val row = chipRow("", emptyList(), words, data, now)
        // A waiting text: its answers, and a call to whoever sent it. Then the tools, then everything else.
        assertEquals(listOf("Okay", "On my way", "call maya", "phone", "messages", "camera", "notes", "maps", "music", "more"), row.map { it.label })
        assertEquals(listOf(true, true, true), row.take(3).map { it.moment })
        assertTrue(row.drop(3).none { it.moment })
        // The tools carry the dot when something is waiting in them.
        assertTrue(row.first { it.label == "messages" }.waiting)
        // Whatever the moment, the tools are in the same order.
        val quiet = chipRow("", emptyList(), words, HomeData(), now)
        assertEquals(listOf("phone", "messages", "camera", "notes", "maps", "music", "more"), quiet.map { it.label })
        assertEquals(row.filter { !it.moment }.map { it.label }, quiet.map { it.label })
    }

    @Test
    fun otherMoments() {
        // A missed call with no text waiting: ring back, or write.
        val seenTexts = data.copy(seenMessages = now)
        assertEquals(listOf("call sam", "text sam"), momentChips(seenTexts, now).map { it.label })
        assertEquals(ChipDo.Call("+61400000003"), momentChips(seenTexts, now).first().does)
        // No connection, and a timer running.
        assertEquals(listOf("turn on wi-fi", "stop timer"), momentChips(HomeData(), now, offline = true, timerLeftMs = 60_000).map { it.label })
        // A text from a number that isn't a contact isn't offered as "call +614…".
        val stranger = HomeData(threads = listOf(maya.copy(name = maya.address)))
        assertEquals(listOf("Okay", "On my way"), momentChips(stranger, now).map { it.label })
        assertTrue(momentChips(HomeData(), now).isEmpty())
    }

    /** The standing rule: nothing is sent from the home screen. A quick answer only ever opens a draft. */
    @Test
    fun nothingOnTheRowSends() {
        val all = chipRow("", emptyList(), words, data, now) + momentChips(data.copy(seenMessages = now), now, offline = true, timerLeftMs = 1)
        assertEquals(ChipDo.Draft("+61400000001", "Okay"), all.first().does)
        all.forEach { chip ->
            assertTrue(chip.label, chip.does is ChipDo.Draft || chip.does is ChipDo.Call || chip.does is ChipDo.Tool || chip.does == ChipDo.More || chip.does == ChipDo.Wifi || chip.does == ChipDo.StopTimer)
        }
    }

    @Test
    fun typingTurnsTheRowIntoWhatYouMightMean() {
        val people = listOf(Person("Maya Chen", "+61400000001"), Person("Marcus Vance", "+61400000005"))
        val found = matches("call m", people)
        val row = chipRow("call m", found, words, data, now)
        assertEquals(listOf("call maya", "call marcus"), row.map { it.label })
        assertEquals(listOf(true, false), row.map { it.first })
        assertFalse(row.any { it.moment })
        // A sum is an answer, not something to run.
        assertTrue(chipRow("2+2", matches("2+2", people), words, data, now).isEmpty())
    }
}
