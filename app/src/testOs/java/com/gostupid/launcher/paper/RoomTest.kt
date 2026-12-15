package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

class DotFaceTest {
    private val names = listOf("Marcus Vance", "Toni McNally", "You", "Maya Chen", "Mum", "Dad", "+61 412 555 019", "")

    @Test
    fun theSameNameAlwaysHasTheSameFace() {
        names.forEach { assertArrayEquals(it, faceDots(it), faceDots(it)) }
        // It is the face the board draws for that name, dot for dot.
        assertEquals(
            "000646000" + "044424440" + "028444820" + "626282626" + "882686288" + "626444626" + "064222460" + "022444220" + "000262000",
            faceDots("Toni McNally").joinToString(""),
        )
    }

    @Test
    fun differentNamesHaveDifferentFaces() {
        val faces = names.map { faceDots(it).joinToString("") }
        assertEquals(names.size, faces.toSet().size)
        // One letter is enough to change it.
        assertFalse(faceDots("Maya Chen").contentEquals(faceDots("Maya Chan")))
    }

    @Test
    fun aFaceIsTheSameLeftToRight() {
        names.forEach { name ->
            val face = faceDots(name)
            for (row in 0 until FACE) for (column in 0 until FACE) assertEquals("$name at $column, $row", face[row * FACE + column], face[row * FACE + FACE - 1 - column])
        }
    }

    @Test
    fun aFaceStaysInsideItsDisc() {
        names.forEach { name ->
            val face = faceDots(name)
            assertEquals(81, face.size)
            for (row in 0 until FACE) for (column in 0 until FACE) {
                val dot = face[row * FACE + column]
                val out = hypot(column - 4.0, row - 4.0) > 4.4
                // Outside the disc there is nothing, and inside it every cell has a dot of one of four sizes.
                if (out) assertEquals("$name at $column, $row", 0, dot) else assertTrue("$name at $column, $row", dot in listOf(2, 4, 6, 8))
                // No dot reaches past the edge of the square the face is drawn in: a cell is 10 across.
                assertTrue(column * 10 + 5 - dot / 2 >= 0 && column * 10 + 5 + dot / 2 <= 90)
            }
            // The corners are empty, and the disc is 61 dots.
            listOf(0, 8, 72, 80).forEach { assertEquals(0, face[it]) }
            assertEquals(61, face.count { it > 0 })
        }
    }

    @Test
    fun aRippleSwellsAndComesBack() {
        assertEquals(0f, ripple(0f), .001f)
        assertEquals(1f, ripple(.5f), .001f)
        assertEquals(0f, ripple(1f), .001f)
        // It eases both ways, and goes down as it came up.
        assertEquals(.5f, ripple(.25f), .001f)
        assertTrue(ripple(.1f) < .2f)
        assertEquals(ripple(.2f), ripple(.8f), .001f)
    }

    @Test
    fun underAFaceIsAFirstNameOrTheEndOfANumber() {
        assertEquals("Marcus", Guest("Marcus Vance").label)
        assertEquals("You", Guest("You").label)
        assertEquals("…5019", Guest("+61 412 555 019").label)
        assertEquals("000", Guest("000").label)
        assertEquals("Unknown", Guest("Unknown").label)
    }
}

class RoomModelTest {
    private val marcus = Guest("Marcus Vance")
    private val toni = Guest("Toni McNally")
    private val you = Guest("You")
    private fun RoomModel.seat(guest: Guest) = seats.first { it.id == guest.id }
    private fun RoomModel.settle(): Int { var frames = 0; while (tick(.016f)) frames++; return frames }

    @Test
    fun twoStandSideBySideAndThreeCloserAndSmaller() {
        val room = RoomModel()
        assertFalse("the first people in are simply there", room.set(listOf(marcus, you), 318f))
        assertEquals(listOf(-62f, 62f), room.seats.map { it.x })
        assertTrue(room.seats.all { it.scale == 1f && it.alpha == 1f && it.shade == 1f })
        assertFalse(room.tick(.016f))
        // The board's three: 102 apart, at 0.86.
        val three = RoomModel().apply { set(listOf(marcus, toni, you), 318f) }
        assertEquals(listOf(-102f, 0f, 102f), three.seats.map { it.x })
        assertTrue(three.seats.all { it.scale == .86f })
        // One person stands in the middle.
        assertEquals(listOf(0f), RoomModel().apply { set(listOf(you), 318f) }.seats.map { it.x })
    }

    @Test
    fun howeverManyThereAreTheyFitTheRoom() {
        (1..8).forEach { count ->
            listOf(240f, 318f, 340f).forEach { width ->
                val room = RoomModel().apply { set((1..count).map { Guest("Person $it") }, width) }
                val half = 48f * room.seats.first().scale
                assertTrue("$count in $width", room.seats.first().x - half >= -width / 2f && room.seats.last().x + half <= width / 2f)
                // And nobody stands on anybody.
                room.seats.zipWithNext().forEach { (a, b) -> assertTrue(b.x - a.x >= 90f * a.scale) }
            }
        }
    }

    @Test
    fun someoneJoiningGrowsInWhileTheOthersMoveOver() {
        val room = RoomModel().apply { set(listOf(marcus, you), 318f) }
        assertTrue(room.set(listOf(marcus, toni, you), 318f))
        // Toni is in her place from the start, small and not yet seen. Nobody else has moved yet.
        assertEquals(listOf("Marcus Vance", "Toni McNally", "You"), room.seats.map { it.guest.name })
        assertEquals(0f, room.seat(toni).x)
        assertEquals(.4f, room.seat(toni).scale)
        assertEquals(0f, room.seat(toni).alpha)
        assertEquals(-62f, room.seat(marcus).x)
        // A tenth of a second on, everyone is on the way.
        repeat(6) { assertTrue(room.tick(.016f)) }
        assertTrue(room.seat(marcus).x < -62f && room.seat(you).x > 62f)
        assertTrue(room.seat(toni).scale > .4f)
        assertTrue(room.seat(toni).alpha in .4f..(.6f))
        // It is a spring: the others go a little past their places and come back.
        var furthest = 0f
        var biggest = 0f
        var frames = 6
        while (room.tick(.016f)) { frames++; furthest = minOf(furthest, room.seat(marcus).x); biggest = maxOf(biggest, room.seat(toni).scale) }
        assertTrue("past -102: $furthest", furthest < -103f && furthest > -118f)
        assertTrue("past 0.86: $biggest", biggest > .9f)
        assertTrue("settled in about a second: $frames frames", frames in 20..90)
        assertEquals(listOf(-102f, 0f, 102f), room.seats.map { it.x })
        assertTrue(room.seats.all { it.scale == .86f && it.alpha == 1f })
    }

    @Test
    fun someoneLeavingShrinksAwayAndTheGapCloses() {
        val room = RoomModel().apply { set(listOf(marcus, toni, you), 318f) }
        assertTrue(room.set(listOf(marcus, you), 318f))
        // She is still drawn, where she was, on her way out.
        assertEquals(3, room.seats.size)
        assertFalse(room.seat(toni).here)
        repeat(5) { room.tick(.016f) }
        assertTrue(room.seat(toni).alpha in .4f..(.6f))
        assertTrue(room.seat(toni).scale in .55f..(.75f))
        assertEquals(0f, room.seat(toni).x)
        // Gone within a sixth of a second, small as she came.
        repeat(6) { room.tick(.016f) }
        assertEquals(listOf("Marcus Vance", "You"), room.seats.map { it.guest.name })
        room.settle()
        assertEquals(listOf(-62f, 62f), room.seats.map { it.x })
        assertTrue(room.seats.all { it.scale == 1f })
        assertFalse(room.tick(.016f))
    }

    @Test
    fun someoneWhoComesStraightBackIsNotDrawnTwice() {
        val room = RoomModel().apply { set(listOf(marcus, toni, you), 318f) }
        room.set(listOf(marcus, you), 318f)
        repeat(3) { room.tick(.016f) }
        room.set(listOf(marcus, toni, you), 318f)
        assertEquals(3, room.seats.size)
        room.settle()
        assertEquals(listOf(-102f, 0f, 102f), room.seats.map { it.x })
        assertTrue(room.seats.all { it.here && it.alpha == 1f && it.scale == .86f })
    }

    @Test
    fun dimmingTakesAFifthOfASecond() {
        val room = RoomModel().apply { set(listOf(marcus, you), 318f) }
        assertTrue(room.set(listOf(marcus, you.copy(dim = true)), 318f))
        room.tick(.05f); room.tick(.05f)
        assertEquals(.725f, room.seat(you).shade, .001f)
        assertEquals(1f, room.seat(marcus).shade)
        room.settle()
        assertEquals(.45f, room.seat(you).shade)
        // Nobody moved for it.
        assertEquals(listOf(-62f, 62f), room.seats.map { it.x })
        // Someone who is already dimmed when they arrive is simply dim.
        assertEquals(.45f, RoomModel().apply { set(listOf(marcus.copy(dim = true), you), 318f) }.seats.first().shade)
    }

    @Test
    fun withNoAnimationsEveryoneIsInPlaceAtOnce() {
        val room = RoomModel().apply { set(listOf(marcus, toni, you), 318f) }
        room.set(listOf(marcus.copy(dim = true), you), 318f)
        room.rest()
        assertEquals(listOf(-62f, 62f), room.seats.map { it.x })
        assertEquals(listOf(.45f, 1f), room.seats.map { it.shade })
        assertFalse(room.tick(.016f))
    }

    @Test
    fun aStalledFrameNeverThrowsAnyoneAcrossTheRoom() {
        val room = RoomModel().apply { set(listOf(marcus, you), 318f) }
        room.set(listOf(marcus, toni, you), 318f)
        room.tick(5f)
        assertTrue(room.seat(marcus).x in -118f..(-62f))
        assertTrue(room.seat(toni).scale in .4f..(1.1f))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RoomTest {
    @get:Rule
    val compose = createComposeRule()

    private var people by mutableStateOf(listOf(Guest("Marcus Vance"), Guest("You")))

    private fun show() = compose.setContent {
        GoTheme { Column(Modifier.background(Paper.Ground).padding(16.dp)) { PaperCard { Room(people) } } }
    }

    private fun left(who: String) = compose.onNodeWithContentDescription(who).fetchSemanticsNode().boundsInRoot.left
    /** The clock held, and moved on a frame at a time as a phone's is, each frame finished before the next. */
    private fun frames(count: Int) = repeat(count) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }

    @Test
    fun everyoneInTheCallIsDrawnInDotsWithTheirNameUnder() {
        people = listOf(Guest("Marcus Vance", note = "on hold", dim = true), Guest("Toni McNally"), Guest("You"))
        show()
        // A screen reader hears each person once, by their whole name, with what there is to say of them.
        compose.onNodeWithContentDescription("Marcus Vance, on hold").assertExists()
        compose.onNodeWithContentDescription("Toni McNally").assertExists()
        compose.onNodeWithContentDescription("You").assertExists()
        assertTrue(left("Marcus Vance, on hold") < left("Toni McNally") && left("Toni McNally") < left("You"))
        // Three stand 102dp apart.
        assertEquals(102f * 3, left("You") - left("Toni McNally"), 1f)
        compose.onRoot().captureRoboImage("screenshots/paper/04-room.png")
    }

    @Test
    fun someoneJoiningIsTheOthersMovingOver() {
        compose.mainClock.autoAdvance = false
        show()
        frames(4)
        val marcus = left("Marcus Vance")
        val you = left("You")
        assertEquals(124f * 3, you - marcus, 1f)
        compose.runOnIdle { people = listOf(Guest("Marcus Vance"), Guest("Toni McNally"), Guest("You")) }
        // It starts within a frame or two, not some while later: the join is feedback, not a wait.
        frames(4)
        assertTrue(left("Marcus Vance") < marcus)
        frames(3)
        // Part of the way: Marcus and You have begun to move apart, and Toni is growing in between them.
        assertTrue(left("Marcus Vance") < marcus && left("You") > you)
        compose.onNodeWithContentDescription("Toni McNally").assertExists()
        compose.onRoot().captureRoboImage("screenshots/paper/04a-room-joining.png")
        frames(120)
        assertEquals(204f * 3, left("You") - left("Marcus Vance"), 1f)
        // And when she goes, the room closes up again behind her.
        compose.runOnIdle { people = listOf(Guest("Marcus Vance"), Guest("You")) }
        frames(120)
        compose.onAllNodes(hasContentDescription("Toni McNally")).assertCountEquals(0)
        assertEquals(124f * 3, left("You") - left("Marcus Vance"), 1f)
        assertEquals(marcus, left("Marcus Vance"), 1f)
    }

    @Test
    fun aFaceRipplesOnlyWhileItIsToldTo() {
        compose.mainClock.autoAdvance = false
        people = listOf(Guest("Toni McNally", ringing = true), Guest("You"))
        show()
        frames(44)
        compose.onRoot().captureRoboImage("screenshots/paper/04b-room-ringing.png")
        // Once the call connects the face is still: nothing in the app moves it from sound.
        compose.runOnIdle { people = listOf(Guest("Toni McNally"), Guest("You")) }
        frames(44)
        compose.onRoot().captureRoboImage("screenshots/paper/04c-room-still.png")
    }
}
