package com.gostupid.launcher.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A note as one page of text: its lines keep their kind, and typing behaves like a list editor. */
class NoteTextTest {
    private val H = NoteText.HEADING; private val B = NoteText.BULLET; private val T = NoteText.TODO; private val D = NoteText.DONE
    private fun typed(old: String, new: String, cursor: Int) = NoteText.typed(old, new, cursor)

    @Test
    fun linesSurviveTheRoundTrip() {
        val blocks = listOf(
            Block(11, BlockType.Heading, "Trip"), Block(12, BlockType.Text, "Leave early"), Block(13, BlockType.Text, ""),
            Block(14, BlockType.Todo, "passport", done = true), Block(15, BlockType.Todo, "tickets"), Block(16, BlockType.Bullet, "snacks"),
        )
        val text = NoteText.toText(blocks)
        assertEquals("${H}Trip\nLeave early\n\n${D}passport\n${T}tickets\n${B}snacks", text)
        assertEquals(blocks, NoteText.toBlocks(text, 11))
        // A pasted list arrives as a list.
        assertEquals(listOf(BlockType.Bullet, BlockType.Todo, BlockType.Todo), NoteText.toBlocks("- a\n[ ] b\n[x] c", 1).map { it.type })
        assertEquals(true, NoteText.toBlocks("[x] c", 1).single().done)
    }

    @Test
    fun returnCarriesAListOn() {
        // Return at the end of a to-do starts another, unticked even after a ticked one.
        assertEquals(NoteText.Edit("${D}milk\n$T", 9), typed("${D}milk", "${D}milk\n", 7))
        assertEquals(NoteText.Edit("${B}milk\n$B", 9), typed("${B}milk", "${B}milk\n", 7))
        // In the middle of an item the rest moves to the new item.
        assertEquals(NoteText.Edit("${B}oat\n${B}milk", 8), typed("${B}oatmilk", "${B}oat\nmilk", 6))
        // Return on an empty item steps out of the list instead of adding another.
        assertEquals(NoteText.Edit("${B}milk\n", 7), typed("${B}milk\n$B", "${B}milk\n$B\n", 10))
        // After a heading, and in plain text, return is just return.
        assertNull(typed("${H}Trip", "${H}Trip\n", 7))
        assertNull(typed("hello", "hello\n", 6))
    }

    @Test
    fun shortcutsTurnALineIntoItsKind() {
        assertEquals(NoteText.Edit("${B}", 2), typed("-", "- ", 2))
        assertEquals(NoteText.Edit("one\n${T}", 6), typed("one\n[]", "one\n[] ", 7))
        assertEquals(NoteText.Edit("${T}", 2), typed("[ ]", "[ ] ", 4))
        // "# " is already the heading's marker.
        assertNull(typed("#", "# ", 2))
        assertEquals(BlockType.Heading, NoteText.kindOf("# Trip"))
        assertNull(typed("plai", "plain", 5))
    }

    @Test
    fun oneBackspaceMakesALinePlain() {
        // Backspace just after a marker deletes its space; the rest of the marker goes with it.
        assertEquals(NoteText.Edit("milk", 0), typed("${B}milk", "•milk", 1))
        assertEquals(NoteText.Edit("one\nTrip", 4), typed("one\n${H}Trip", "one\n#Trip", 5))
        // Backspace before a marker joins the line to the one above, without leaving the marker mid-line.
        assertEquals(NoteText.Edit("${B}onetwo", 5), typed("${B}one\n${B}two", "${B}one${B}two", 5))
        // Ordinary deleting is left alone.
        assertNull(typed("${B}milk", "${B}mil", 5))
    }

    @Test
    fun kindsAndTicks() {
        assertEquals(NoteText.Edit("${T}milk\neggs", 4), NoteText.setKind("milk\neggs", 2, BlockType.Todo))
        assertEquals(NoteText.Edit("milk\n${H}eggs", 9), NoteText.setKind("milk\neggs", 7, BlockType.Heading))
        assertEquals(NoteText.Edit("milk", 2), NoteText.setKind("${B}milk", 4, BlockType.Text))
        // A ticked to-do stays ticked when it's made a to-do again, and loses the tick as anything else.
        assertEquals("${D}milk", NoteText.setKind("${D}milk", 3, BlockType.Todo).text)
        assertEquals("${B}milk", NoteText.setKind("${D}milk", 3, BlockType.Bullet).text)
        assertEquals("${D}milk\n${T}eggs", NoteText.toggle("${T}milk\n${T}eggs", 0))
        assertEquals("${T}milk\n${T}eggs", NoteText.toggle("${D}milk\n${T}eggs", 0))
        assertEquals("milk", NoteText.toggle("milk", 0))
    }

    @Test
    fun theToDosAreFoundInOrderWithTheirTicks() {
        val text = "${H}Trip\n${D}passport\nLeave early\n${T}tickets\n${B}snacks\n$T"
        // Where each to-do's line starts, and whether it is ticked; an empty one is still a to-do.
        assertEquals(
            listOf(text.indexOf(D) to true, text.indexOf("${T}tickets") to false, text.lastIndexOf(T) to false),
            NoteText.todos(text),
        )
        assertEquals(emptyList<Pair<Int, Boolean>>(), NoteText.todos("plain\n${B}list"))
    }

    @Test
    fun theCursorStaysOutOfMarkers() {
        val text = "one\n${B}two"
        assertEquals(6, NoteText.snap(text, 9, 4))     // tapped on the marker: lands after it
        assertEquals(6, NoteText.snap(text, 9, 5))
        assertEquals(3, NoteText.snap(text, 6, 5))     // stepped left from the line's start: end of the line above
        assertEquals(8, NoteText.snap(text, 6, 8))     // anywhere else is left alone
        assertEquals(2, NoteText.snap(text, 0, 2))
    }
}
