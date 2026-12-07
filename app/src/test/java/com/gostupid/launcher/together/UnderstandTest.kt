package com.gostupid.launcher.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UnderstandTest {
    private fun at(hour: Int, minute: Int = 0) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 6, hour, minute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val night = at(22, 14)
    private val people = listOf(Person("Maya Chen", "+61400000001"), Person("Dad", "+61400000002"))
    private val notes = listOf("Groceries", "Gift ideas for Mum", "Quick notes")
    private fun act(text: String, now: Long = night) = understand(text, people, notes, now)?.act
    private fun label(text: String, now: Long = night) = understand(text, people, notes, now)?.label

    @Test
    fun alarms() {
        assertEquals(Act.Alarm(6, 40), act("wake me at 6:40"))
        assertEquals(Act.Alarm(7, 0), act("alarm 7"))                       // at night, "7" is the morning
        assertEquals(Act.Alarm(19, 0), act("alarm 7", at(10)))              // mid-morning, the next 7 is this evening
        assertEquals(Act.Alarm(19, 30), act("set an alarm for 7.30pm"))
        assertEquals(Act.Alarm(0, 0), act("alarm midnight"))
        assertEquals(Act.Alarm(12, 0), act("alarm noon"))
        assertEquals(Act.Alarm(22, 44), act("alarm in 30 min"))
        assertEquals("alarm 6:40 am", label("Wake me up at 6:40, please."))
        assertEquals("in 8 h 26 min", understand("wake me at 6:40", now = night)?.hint)
        assertNull(act("alarm 25"))
        assertNull(act("alarm soon"))
    }

    @Test
    fun timers() {
        assertEquals(Act.Timer(600), act("timer 10 min"))
        assertEquals(Act.Timer(600), act("10 minute timer"))
        assertEquals(Act.Timer(5400), act("set a timer for 1h 30m"))
        assertEquals(Act.Timer(90), act("timer 90 sec"))
        assertEquals(Act.Timer(90), act("timer 1:30"))
        assertEquals(Act.Timer(300), act("timer 5"))                        // a bare number is minutes
        assertEquals("timer 1 h 30 min", label("timer 90 min"))
        assertNull(act("timer banana"))
    }

    @Test
    fun switchesAndRinger() {
        assertEquals(Act.Switch(Control.Torch, true), act("torch on"))
        assertEquals(Act.Switch(Control.Torch, false), act("turn off the flashlight"))
        assertEquals(Act.Switch(Control.Wifi, false), act("wifi off"))
        assertEquals(Act.Switch(Control.Airplane, true), act("turn airplane mode on"))
        assertEquals(Act.Switch(Control.Data, false), act("switch off mobile data"))
        assertEquals(Act.Ringer("silent"), act("silent"))
        assertEquals(Act.Ringer("vibrate"), act("vibrate"))
        assertEquals(Act.Brightness(40), act("brightness 40%"))
        assertEquals(Act.Brightness(100), act("set brightness to 250"))
        assertNull(act("radio on"))
    }

    @Test
    fun textsAreWrittenNotSent() {
        assertEquals(Act.Text(people[0], "Running ten late"), act("text maya running ten late"))
        assertEquals(Act.Text(people[1], "I'll call tonight"), act("tell dad that i'll call tonight"))
        // Still typing the name: this is a lookup, handled by the name matches, not a message.
        assertNull(act("text ma"))
        assertNull(act("text sam hello"))                                   // nobody called Sam
        // Elsewhere in the say-it line, the name lookup still works as before.
        assertEquals("text maya", matches("text ma", people).first().label)
    }

    @Test
    fun notes() {
        assertEquals(Act.Note("oat milk", "Groceries"), act("add oat milk to groceries"))
        assertEquals(Act.Note("a scarf", "Gift ideas for Mum"), act("add a scarf to my gift ideas list"))
        assertEquals(Act.Note("call the vet"), act("note call the vet"))
        assertEquals(Act.Note("rego is due the 14th"), act("remember that rego is due the 14th"))
        assertNull(act("add milk to the fridge"))                          // no such note
        // A to-do list stays a to-do list; a new page is made when there's nowhere to put it.
        val list = Note(1, "Groceries", listOf(Block(2, BlockType.Todo, "milk", done = true)), 10)
        val added = addLine(listOf(list), "oat milk", "Groceries", 500)
        assertEquals(listOf(BlockType.Todo, BlockType.Todo), added.blocks.map { it.type })
        assertEquals("Oat milk", added.blocks.last().text)
        assertTrue(!added.blocks.last().done)
        val quick = addLine(emptyList(), "call the vet", null, 500)
        assertEquals("Quick notes", quick.title)
        assertEquals(listOf("Call the vet"), quick.blocks.map { it.text })
    }

    @Test
    fun directions() {
        assertEquals(Act.Directions("home"), act("go home"))
        assertEquals(Act.Directions("airport"), act("directions to the airport"))
        assertEquals(Act.Directions("bondi beach"), act("take me to bondi beach"))
        assertEquals(Act.Directions("petrol station", nearby = true), act("where is the nearest petrol station"))
    }

    @Test
    fun sums() {
        assertEquals(Act.Answer("48"), act("12*4"))
        assertEquals(Act.Answer("12"), act("15% of 80"))
        assertEquals(Act.Answer("3.5"), act("what's 7 / 2"))
        assertEquals(Act.Answer("14"), act("2 + 3 x 4"))
        assertEquals(Act.Answer("20"), act("(2+3) * 4"))
        assertNull(act("42"))                                               // a number alone isn't a sum
        assertNull(act("7/0"))
    }

    @Test
    fun plainWordsStillOpenTools() {
        // Nothing here is a sentence to act on; the tool matches carry on as before.
        listOf("phone", "ca", "notes", "maps", "music", "settings", "maya").forEach { assertNull(it, act(it)) }
        assertEquals(Word.Notes, matches("no", people).first().word)
        // An understood sentence leads the suggestions.
        assertEquals(Act.Timer(600), matches("timer 10 min", people).first().act)
        assertEquals("starts now", matches("timer 10 min", people).first().hint)
    }

    /** The ways people actually ask, from the build notes: "not smart enough like searching directions or asking it to text someone". */
    @Test
    fun textingHoweverItIsAsked() {
        val maya = people[0]; val dad = people[1]
        assertEquals(Act.Text(maya, "Im running late"), act("tell maya im running late"))
        assertEquals(Act.Text(dad, "Dinner is at eight"), act("let dad know dinner is at eight"))
        assertEquals(Act.Text(dad, "Dinner is at eight"), act("let dad know that dinner is at eight"))
        assertEquals(Act.Text(maya, "Happy birthday"), act("send maya a text saying happy birthday"))
        assertEquals(Act.Text(maya, "Happy birthday"), act("send a message to maya happy birthday"))
        assertEquals(Act.Text(maya, "On my way"), act("message maya chen on my way"))
        assertEquals(Act.Text(maya, "Ok see you then"), act("reply to maya ok see you then"))
        assertEquals(Act.Text(maya, "Are you free saturday?"), act("ask maya if she is free saturday"))
        assertEquals(Act.Text(dad, "Can you pick me up?"), act("ask dad if he can pick me up"))
        assertEquals(Act.Text(dad, "What time is dinner?"), act("ask dad what time is dinner"))
        assertEquals(Act.Text(maya, "Reminder: bring the keys"), act("remind maya to bring the keys"))
        // A name typed nearly right, once there's a message after it.
        assertEquals(Act.Text(maya, "Running late"), act("text mya running late"))
        assertEquals(Act.Text(maya, "Running late"), act("text may running late"))
        // Not people: these stay what they were.
        assertEquals(Act.Note("the car rego is due"), act("remind me the car rego is due"))
        assertNull(act("tell me a joke"))
        assertNull("still looking someone up", act("text maya"))
    }

    @Test
    fun callingHoweverItIsAsked() {
        assertEquals(Act.Call(people[0]), act("ring maya"))
        assertEquals(Act.Call(people[1]), act("give dad a call"))
        assertEquals(Act.Call(people[0]), act("phone maya chen"))
        assertNull(act("give me a break"))
        assertNull(act("ring the bank"))
    }

    @Test
    fun directionsHoweverTheyAreAsked() {
        assertEquals(Act.Directions("central station"), act("how do i get to central station"))
        assertEquals(Act.Directions("central station"), act("navigate to central station"))
        assertEquals(Act.Directions("central station"), act("central station directions"))
        assertEquals(Act.Directions("airport"), act("drive to the airport"))
        assertEquals(Act.Directions("home"), act("take me home"))
        assertEquals(Act.Directions("work"), act("directions to work please"))
        assertEquals(Act.Directions("12 ocean st bondi"), act("find 12 ocean st bondi"))
        // A kind of place is looked for around you instead of routed to.
        assertEquals(Act.Directions("coffee", nearby = true), act("coffee near me"))
        assertEquals(Act.Directions("chemist", nearby = true), act("nearest chemist"))
        assertEquals(Act.Directions("petrol station", nearby = true), act("find a petrol station nearby"))
        assertEquals("coffee nearby", understand("coffee near me", people)?.label)
        // Things that only sound like going somewhere.
        assertNull(act("walk the dog"))
        assertNull(act("get milk"))
    }
}
