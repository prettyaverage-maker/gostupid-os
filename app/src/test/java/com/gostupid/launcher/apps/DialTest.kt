package com.gostupid.launcher.apps

import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.PhoneNumber
import com.gostupid.launcher.messages.Message
import com.gostupid.launcher.messages.Delivery
import com.gostupid.launcher.messages.startsNewStretch
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.phone.callTarget
import com.gostupid.launcher.phone.dialMatches
import com.gostupid.launcher.phone.t9
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phone C: the keypad dials and searches at once. */
class DialTest {
    private val now = 1_800_000_000_000L
    private val people = listOf(
        Contact(1, "Maya Chen", listOf(PhoneNumber("+61 412 555 019", "Mobile"))),
        Contact(2, "Mum", listOf(PhoneNumber("0412 000 111", "Mobile"))),
        Contact(3, "Dad", listOf(PhoneNumber("0400 000 002", "Mobile"), PhoneNumber("02 9555 0100", "Home"))),
        Contact(4, "Anna-Lee O'Brien", listOf(PhoneNumber("0433 222 111", "Mobile"))),
    )
    private val calls = listOf(
        RecentCall("+61412555019", "Maya Chen", CallKind.Missed, now - 60_000, 0),
        RecentCall("0298765432", null, CallKind.Incoming, now - 120_000, 30),
        RecentCall("+61412555019", "Maya Chen", CallKind.Outgoing, now - 180_000, 12),
    )

    @Test
    fun namesAreSpelledOnTheKeys() {
        assertEquals("6292 2436", t9("Maya Chen"))
        assertEquals("686", t9("Mum"))
        assertEquals("2662 533 6 27436", t9("Anna-Lee O'Brien"))
        assertEquals("", t9("…"))
    }

    @Test
    fun nothingTypedShowsRecentsOncePerPerson() {
        val shown = dialMatches("", people, calls, now)
        assertEquals(listOf("Maya Chen", "0298765432"), shown.map { it.name })
        assertTrue("the missed call is marked", shown[0].missed)
        assertTrue(shown[0].meta.startsWith("MISSED"))
        assertFalse(shown[1].missed)
    }

    @Test
    fun digitsSpellNames() {
        assertEquals("Maya Chen", dialMatches("629", people, calls, now).first().name)
        // First names come first; the O of O'Brien is a 6 too, so she follows.
        assertEquals(listOf("Maya Chen", "Mum", "Anna-Lee O'Brien"), dialMatches("6", people, calls, now).map { it.name })
        // A later word of the name counts too: 2436 is "Chen".
        assertEquals("Maya Chen", dialMatches("2436", people, calls, now).first().name)
        assertEquals("Dad", dialMatches("323", people, calls, now).first().name)
    }

    @Test
    fun digitsFindNumbersToo() {
        // Part of a contact's number, and a number that only ever rang.
        assertEquals("Mum", dialMatches("0412000", people, calls, now).first().name)
        assertEquals("0298765432", dialMatches("98765", people, calls, now).first().name)
        // The same person is never listed twice for one number.
        assertEquals(1, dialMatches("555019", people, calls, now).size)
    }

    @Test
    fun callSaysWhoItWillRing() {
        val maya = dialMatches("629", people, calls, now)
        assertEquals("+61 412 555 019", callTarget("629", maya)?.number)
        assertTrue(callTarget("629", maya)!!.byName)
        // A full number is dialled as typed, whoever it happens to spell.
        val full = dialMatches("0412000111", people, calls, now)
        assertEquals("0412000111", callTarget("0412000111", full)?.number)
        // Emergency and short numbers that spell nobody go straight through.
        assertEquals("000", callTarget("000", dialMatches("000", people, calls, now))?.number)
        assertNull(callTarget("", dialMatches("", people, calls, now)))
    }

    @Test
    fun aTimeIsSaidOncePerStretch() {
        fun at(minute: Long) = Message(minute, "hi", now + minute * 60_000, false, Delivery.Received)
        assertTrue(startsNewStretch(null, at(0)))
        assertFalse(startsNewStretch(at(0), at(5)))
        assertTrue(startsNewStretch(at(5), at(30)))
    }
}
