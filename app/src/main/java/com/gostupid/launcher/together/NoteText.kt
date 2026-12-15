package com.gostupid.launcher.together

/**
 * A note's body as one piece of text, so it selects, scrolls and edits as one page. Each line says
 * what it is with a two-character marker at its start; the editor styles the markers rather than
 * showing them. Everything here is plain text in, plain text out.
 */
object NoteText {
    const val HEADING = "# "
    const val BULLET = "• "
    const val TODO = "○ "
    const val DONE = "● "
    private val MARKERS = listOf(HEADING, BULLET, TODO, DONE)

    /** The cursor's new place after an edit was tidied up. */
    data class Edit(val text: String, val cursor: Int)

    fun markerOf(line: String): String = MARKERS.firstOrNull { line.startsWith(it) } ?: ""

    fun kindOf(line: String): BlockType = when (markerOf(line)) {
        HEADING -> BlockType.Heading
        BULLET -> BlockType.Bullet
        TODO, DONE -> BlockType.Todo
        else -> BlockType.Text
    }

    private fun markerFor(kind: BlockType, done: Boolean = false) = when (kind) {
        BlockType.Heading -> HEADING
        BlockType.Bullet -> BULLET
        BlockType.Todo -> if (done) DONE else TODO
        BlockType.Text -> ""
    }

    fun lineStart(text: String, at: Int): Int = text.lastIndexOf('\n', (at - 1).coerceIn(-1, text.length - 1)) + 1
    fun lineEnd(text: String, at: Int): Int = text.indexOf('\n', at.coerceIn(0, text.length)).let { if (it < 0) text.length else it }

    /** Stored lines as the one text the editor shows. */
    fun toText(blocks: List<Block>): String = blocks.joinToString("\n") { markerFor(it.type, it.done) + it.text.replace('\n', ' ') }

    /** The editor's text as stored lines. Markdown-style starts ("- ", "[ ] ", "[x] ") are understood too, for pasted lists. */
    fun toBlocks(text: String, firstId: Long): List<Block> = text.split('\n').mapIndexed { i, raw ->
        val line = plainStart(raw) ?: raw
        val marker = markerOf(line)
        Block(firstId + i, kindOf(line), line.removePrefix(marker), done = marker == DONE)
    }

    /** A line that starts the way people type lists, with its marker in place of that. Null if it doesn't. */
    private fun plainStart(line: String): String? = when {
        line.startsWith("- ") || line.startsWith("* ") -> BULLET + line.drop(2)
        line.startsWith("[] ") -> TODO + line.drop(3)
        line.startsWith("[ ] ") -> TODO + line.drop(4)
        line.startsWith("[x] ") || line.startsWith("[X] ") -> DONE + line.drop(4)
        else -> null
    }

    /**
     * Tidies up after something was typed, given the text before and after and where the cursor now is:
     *  - return on a list line carries the list on; return on an empty list line steps out of the list
     *  - "- ", "[] " or "# " at the start of a line turns it into that kind of line
     *  - deleting into a marker removes the whole marker, so one backspace makes the line plain
     *  - joining a line onto the one before drops the joined line's marker
     * Returns null when there was nothing to tidy.
     */
    fun typed(old: String, new: String, cursor: Int): Edit? {
        val at = cursor.coerceIn(0, new.length)

        // Return pressed.
        if (new.length == old.length + 1 && at > 0 && new[at - 1] == '\n' && new.removeRange(at - 1, at) == old) {
            val start = lineStart(new, at - 1)
            val before = new.substring(start, at - 1)
            val marker = markerOf(before)
            val restEmpty = lineEnd(new, at) == at
            if (marker.isNotEmpty() && marker != HEADING) {
                // An empty item: leave the list instead of adding another empty item.
                if (before == marker && restEmpty) return Edit(new.removeRange(start, at), start)
                val next = if (marker == DONE) TODO else marker
                return Edit(new.substring(0, at) + next + new.substring(at), at + next.length)
            }
            return null
        }

        // A line was joined onto the one before it: its marker goes.
        if (new.length == old.length - 1 && at < old.length && old[at] == '\n' && old.removeRange(at, at + 1) == new) {
            val marker = markerOf(new.substring(at))
            if (marker.isNotEmpty() && at > lineStart(new, at)) return Edit(new.removeRange(at, at + marker.length), at)
            return null
        }

        val start = lineStart(new, at)
        val line = new.substring(start, lineEnd(new, at))

        // Deleted into a marker: take the rest of the marker too. The line starts where it did before.
        if (new.length < old.length && markerOf(line).isEmpty() && line.isNotEmpty() && start <= old.length) {
            val was = markerOf(old.substring(start, lineEnd(old, start)))
            if (was.isNotEmpty() && was[0] == line[0]) return Edit(new.removeRange(start, start + 1), (at - 1).coerceAtLeast(start))
        }

        // A typed shortcut.
        plainStart(line)?.let { turned ->
            val shorter = line.length - turned.length
            return Edit(new.substring(0, start) + turned + new.substring(start + line.length), (at - shorter).coerceAtLeast(start + 2))
        }
        return null
    }

    /** Makes the line the cursor is on a heading, bullet, to-do or plain text. A done to-do stays done only as a to-do. */
    fun setKind(text: String, cursor: Int, kind: BlockType): Edit {
        val start = lineStart(text, cursor)
        val line = text.substring(start, lineEnd(text, cursor))
        val old = markerOf(line)
        val marker = if (kind == BlockType.Todo && old == DONE) DONE else markerFor(kind)
        val moved = (cursor - start - old.length).coerceAtLeast(0)
        return Edit(text.substring(0, start) + marker + line.removePrefix(old) + text.substring(start + line.length), start + marker.length + moved)
    }

    /** Ticks or unticks the to-do whose line starts at [start]. */
    fun toggle(text: String, start: Int): String {
        val line = text.substring(start, lineEnd(text, start))
        return when (markerOf(line)) {
            TODO -> text.replaceRange(start, start + 2, DONE)
            DONE -> text.replaceRange(start, start + 2, TODO)
            else -> text
        }
    }

    /**
     * Keeps the cursor out of a marker. Landing inside one moves it to just after; stepping left
     * from just after one goes to the end of the line above, as if the marker weren't there.
     */
    fun snap(text: String, from: Int, to: Int): Int {
        val start = lineStart(text, to)
        val marker = markerOf(text.substring(start, lineEnd(text, to)))
        if (marker.isEmpty() || to >= start + marker.length) return to
        return if (from == start + marker.length && start > 0) start - 1 else start + marker.length
    }

    /** The to-dos, in order: where each line starts, and whether it is ticked. */
    fun todos(text: String): List<Pair<Int, Boolean>> =
        lines(text).filter { (_, line) -> markerOf(line).let { it == TODO || it == DONE } }.map { (start, line) -> start to (markerOf(line) == DONE) }

    /** Where each line starts, with what kind of line it is: what the editor styles and draws from. */
    fun lines(text: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        var start = 0
        while (start <= text.length) {
            val end = lineEnd(text, start)
            out += start to text.substring(start, end)
            start = end + 1
        }
        return out
    }
}
