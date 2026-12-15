package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.paper.AddMenu
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Check
import com.gostupid.launcher.paper.Checklist
import com.gostupid.launcher.paper.MenuItem
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.checkBox
import com.gostupid.launcher.paper.closesAddMenu
import com.gostupid.launcher.paper.grid
import com.gostupid.launcher.paper.rememberAddMenuState
import com.gostupid.launcher.paper.rememberStill
import com.gostupid.launcher.paper.ruleThrough
import com.gostupid.launcher.ui.shortTime
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class BlockType(val label: String) { Text("TEXT"), Heading("HEADING"), Todo("TO-DO"), Bullet("BULLET") }

/** One line of a note. A to-do can be ticked. */
data class Block(val id: Long, val type: BlockType = BlockType.Text, val text: String = "", val done: Boolean = false)

data class Note(val id: Long, val title: String = "", val blocks: List<Block> = emptyList(), val updated: Long = 0, val pinned: Boolean = false) {
    val name get() = title.ifBlank { blocks.firstOrNull { it.text.isNotBlank() }?.text ?: "Untitled" }
    /** "3 lines · 1 of 2 done" */
    val summary: String get() {
        val lines = blocks.count { it.text.isNotBlank() }
        val todos = blocks.filter { it.type == BlockType.Todo && it.text.isNotBlank() }
        return (if (lines == 1) "1 line" else "$lines lines") + if (todos.isNotEmpty()) " · ${todos.count { it.done }} of ${todos.size} done" else ""
    }
    /** Plain text, title first: what the home card and lock screen read. */
    fun asText() = (listOf(name) + blocks.filter { it.text.isNotBlank() && !(title.isBlank() && it.text == name) }.map { it.text }).joinToString("\n")
}

fun notesToJson(notes: List<Note>): String = JSONArray(notes.map { n ->
    JSONObject().put("id", n.id).put("title", n.title).put("updated", n.updated).put("pinned", n.pinned)
        .put("blocks", JSONArray(n.blocks.map { b -> JSONObject().put("id", b.id).put("type", b.type.name).put("text", b.text).put("done", b.done) }))
}).toString()

fun notesFromJson(raw: String): List<Note> = runCatching {
    val a = JSONArray(raw)
    (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val bs = o.getJSONArray("blocks")
        Note(
            id = o.getLong("id"), title = o.optString("title"), updated = o.optLong("updated"), pinned = o.optBoolean("pinned"),
            blocks = (0 until bs.length()).map { j ->
                val b = bs.getJSONObject(j)
                Block(b.getLong("id"), runCatching { BlockType.valueOf(b.getString("type")) }.getOrDefault(BlockType.Text), b.optString("text"), b.optBoolean("done"))
            },
        )
    }
}.getOrDefault(emptyList())

/** The old single page becomes the first note: its first line the title, the rest plain lines. */
fun migrateNote(text: String, now: Long): List<Note> {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return emptyList()
    return listOf(Note(now, lines.first(), lines.drop(1).mapIndexed { i, l -> Block(now + 1 + i, BlockType.Text, l) }, now))
}

/** Pinned notes first, then the most recently edited. */
fun sortNotes(notes: List<Note>) = notes.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })

class NotesStore(context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    fun all(): List<Note> {
        val raw = prefs.getString("v2", null)
        if (raw != null) return sortNotes(notesFromJson(raw))
        val moved = migrateNote(prefs.getString("text", "") ?: "", System.currentTimeMillis())
        write(moved)
        return moved
    }

    private fun write(notes: List<Note>) = prefs.edit().putString("v2", notesToJson(notes)).apply()

    fun save(note: Note) = write(all().filter { it.id != note.id } + note.copy(updated = System.currentTimeMillis()))
    fun delete(id: Long) = write(all().filter { it.id != id })
}

// ---------- The tool ----------

private val Ink = Color(0xFFF4F4F4)
private val Muted = Color(0xFF8C8C8C)
private val Ghost = Color(0xFF3A3A3A)
private val Label = TextStyle(fontFamily = Mono, fontSize = 12.sp, letterSpacing = 1.2.sp, color = Muted)

/** How Notes should open: on the list, straight into the latest note, or on a fresh one. */
enum class NotesStart { List, Latest, New }

@Composable
fun ColumnScope.NotesStage(start: NotesStart, onChanged: () -> Unit) {
    val context = LocalContext.current
    val store = remember { NotesStore(context) }
    var notes by remember { mutableStateOf(store.all()) }
    var openId by remember(start) {
        mutableStateOf(when (start) {
            NotesStart.List -> null
            NotesStart.Latest -> notes.firstOrNull()?.id
            NotesStart.New -> -1L
        })
    }
    fun reload() { notes = store.all(); onChanged() }
    fun fresh(): Note { val now = System.currentTimeMillis(); return Note(now, "", listOf(Block(now + 1)), now) }
    // Back (the gesture, or ‹) steps out of a note to the list before it leaves the tool.
    com.gostupid.launcher.ui.InnerBack(openId != null) { openId = null; reload() }

    // The list and a note trade places with a slide: forward into a note, back out to the list.
    Flow(openId, forward = openId != null, modifier = Modifier.weight(1f).fillMaxWidth()) { id ->
        Column(Modifier.fillMaxSize()) {
            if (id == null) {
                // Everything stacks up from the thumb: the newest note lowest, + NEW NOTE under it.
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
                    items(notes, key = { it.id }) { n ->
                        Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { openId = n.id }.padding(vertical = 11.dp)) {
                            Text(n.name, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (n.pinned) "PINNED · " else "") + "${n.summary} · ${shortTime(n.updated)}", style = Label.copy(fontSize = 11.sp, letterSpacing = 0.sp))
                        }
                    }
                    if (notes.isEmpty()) item { Text("No notes yet", style = Label, modifier = Modifier.padding(vertical = 12.dp)) }
                }
                Text("+ NEW NOTE", style = Label.copy(color = Ink), modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { openId = -1L }.padding(top = 14.dp, bottom = 18.dp).testTag("new-note"))
            } else {
                val initial = remember(id) { notes.firstOrNull { it.id == id } ?: fresh() }
                NoteEditor(
                    initial = initial,
                    onSave = { store.save(it) },
                    onBack = { openId = null; reload() },
                    onDelete = { store.delete(initial.id); openId = null; reload() },
                )
            }
        }
    }
}

private val BodyStyle = TextStyle(fontFamily = Outfit, fontSize = 18.sp, lineHeight = 28.sp, color = Ink)

/** A to-do's box is 20dp across, and its words start 34dp in: the box and the board's 14 after it. */
private val BoxSide = 20.dp
private val TodoIndent = 34.dp

/**
 * How a note's text looks: the markers at the start of lines are styled away (a heading's is shrunk
 * to nothing, a to-do's is made as wide as its box, which is drawn over it) and the line takes its
 * kind's style. The characters and their positions are untouched, so the cursor, selection and select-all
 * behave as on plain text. A ticked to-do's words are left as an open one's: the rule through them and
 * their fade are drawn, so they can move with the tick.
 */
internal fun styleNote(text: String, todoGap: TextUnit, doneGap: TextUnit = todoGap): AnnotatedString {
    val b = AnnotatedString.Builder(text)
    NoteText.lines(text).forEach { (start, line) ->
        val end = start + line.length
        when (NoteText.markerOf(line)) {
            NoteText.HEADING -> {
                b.addStyle(SpanStyle(color = Color.Transparent, fontSize = 1.sp), start, start + 2)
                b.addStyle(SpanStyle(fontSize = 25.sp, fontWeight = FontWeight.Medium), start + 2, end)
            }
            NoteText.BULLET -> b.addStyle(SpanStyle(color = Muted), start, start + 1)
            // Invisible, and padded out to the box's room whatever the font makes of the character.
            NoteText.TODO -> b.addStyle(SpanStyle(color = Color.Transparent, letterSpacing = todoGap), start, start + 1)
            NoteText.DONE -> b.addStyle(SpanStyle(color = Color.Transparent, letterSpacing = doneGap), start, start + 1)
        }
    }
    return b.toAnnotatedString()
}

/**
 * A to-do as the text has laid it out: where its line starts, whether it is ticked, the middle of its box,
 * its words as pieces of line (more than one if they wrap), and the height the rule crosses each piece at.
 */
private class TodoAt(val start: Int, val done: Boolean, val box: Offset, val words: List<Rect>, val rule: List<Rect>)

/** Every to-do in the laid-out note, measured from the layout itself, so what is drawn is where the text is. */
private fun Density.todosIn(l: TextLayoutResult): List<TodoAt> {
    val text = l.layoutInput.text.text
    // From the baseline, in Outfit's own proportions: the box's middle is the middle of the line of words,
    // 0.37 of the type's size up, and the rule goes through the middle of the capitals, 0.353 up, as on the board.
    val em = BodyStyle.fontSize.toPx()
    return NoteText.todos(text).map { (start, done) ->
        val end = NoteText.lineEnd(text, start)
        val first = l.getLineForOffset(start)
        val box = Offset(l.getHorizontalPosition(start, true) + BoxSide.toPx() / 2f, l.getLineBaseline(first) - .37f * em)
        val words = mutableListOf<Rect>()
        val rule = mutableListOf<Rect>()
        if (end > start + 2) for (line in l.getLineForOffset(start + 2)..l.getLineForOffset(end)) {
            val left = if (line == first) l.getHorizontalPosition(start + 2, true) else l.getLineLeft(line)
            val right = l.getLineRight(line)
            if (right <= left) continue
            words += Rect(left, l.getLineTop(line), right, l.getLineBottom(line))
            val middle = l.getLineBaseline(line) - .353f * em
            rule += Rect(left, middle, right, middle)
        }
        TodoAt(start, done, box, words, rule)
    }
}

/** The to-do whose box is under [at]: within half a thumb (22dp) of its middle each way, the nearest if two lines' are. */
private fun Density.todoAt(l: TextLayoutResult, at: Offset): TodoAt? {
    val reach = Paper.Press.toPx() / 2f
    return todosIn(l).filter { abs(it.box.x - at.x) <= reach && abs(it.box.y - at.y) <= reach }.minByOrNull { (it.box - at).getDistance() }
}

// What a to-do looks like before the checklist has heard of it: at rest, open or ticked.
private val Open = Check(false)
private val Ticked = Check(true)

/** What the add menu offers: the four kinds of line, in [BlockType]'s order, each with its mark. */
private val Kinds = listOf(
    MenuItem("Text", "kind-Text") { grid(it, 2f, 4f, 7f, 20f, 7f, 4f, 12f, 20f, 12f, 4f, 17f, 14f, 17f) },
    MenuItem("Heading", "kind-Heading") { grid(it, 2.4f, 6f, 5f, 6f, 19f, 18f, 5f, 18f, 19f, 6f, 12f, 18f, 12f) },
    MenuItem("To-do", "kind-Todo") {
        val u = size.minDimension / 24f
        drawRoundRect(it, Offset(4f * u, 4f * u), Size(16f * u, 16f * u), CornerRadius(5f * u), style = Stroke(2f * u))
        grid(it, 2f, 8.5f, 12.3f, 10.9f, 14.7f, 10.9f, 14.7f, 15.5f, 9.5f)
    },
    MenuItem("Bullet", "kind-Bullet") {
        drawCircle(it, 2.6f * size.minDimension / 24f, Offset(5.5f * size.width / 24f, size.height / 2f))
        grid(it, 2f, 11f, 12f, 20f, 12f)
    },
)

/**
 * One note: a title and one page of text. The page is a single field, so selecting, select-all,
 * moving the cursor and scrolling work across the whole note, and the line being typed is kept
 * above the keyboard. Its to-dos are drawn over it from the text's own layout: a box that fills and
 * ticks, a rule through the words and their fade, all from one number per to-do. Everything you press
 * is at the bottom, by the thumb.
 */
@Composable
private fun ColumnScope.NoteEditor(initial: Note, onSave: (Note) -> Unit, onBack: () -> Unit, onDelete: () -> Unit) {
    var note by remember { mutableStateOf(initial) }
    var body by remember { mutableStateOf(TextFieldValue(NoteText.toText(initial.blocks))) }
    var confirmDelete by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // A to-do's marker is made as wide as the box and its gap, the open and the ticked one each.
    // (Paragraph styles would give wrapped list lines a hanging indent, but inside a text field each styled
    // paragraph gains an empty line.)
    val gaps = remember(density) {
        with(density) { listOf(NoteText.TODO, NoteText.DONE).map { (TodoIndent.toPx() - measurer.measure(it, BodyStyle).size.width).coerceAtLeast(0f).toSp() } }
    }
    val menu = rememberAddMenuState()
    val still = rememberStill()
    // One number per to-do. The boxes, the rules and the fades change on every frame of a tick, so they are
    // drawn straight from it: [frame] only says "draw again", and the loop that bumps it runs only while one moves.
    val checks = remember { Checklist() }
    var frame by remember { mutableIntStateOf(0) }
    val ticks = remember(body.text) { NoteText.todos(body.text).map { it.second } }
    LaunchedEffect(ticks) {
        var live = checks.set(ticks)
        if (still) { checks.rest(); live = false }
        frame++
        var last = 0L
        while (live) {
            live = withFrameNanos { now ->
                // The first frame has none before it to measure from: it counts as an ordinary one.
                val seconds = if (last == 0L) .016f else (now - last) / 1e9f
                last = now
                checks.tick(seconds)
            }
            frame++
        }
    }

    fun save(n: Note) { note = n; onSave(n) }
    fun setBody(text: String, cursor: Int) {
        body = TextFieldValue(text, TextRange(cursor.coerceIn(0, text.length)))
        save(note.copy(blocks = NoteText.toBlocks(text, note.id + 1)))
    }
    // A new, empty note opens with the cursor in its title.
    LaunchedEffect(Unit) { if (initial.title.isBlank() && initial.blocks.all { it.text.isBlank() }) runCatching { titleFocus.requestFocus() } }

    // While the add menu is open, a press anywhere else here only closes it.
    Column(Modifier.weight(1f).fillMaxWidth().closesAddMenu(menu)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            // The note's kind, and how many of its to-dos are done when it has any.
            val todos = note.blocks.filter { it.type == BlockType.Todo && it.text.isNotBlank() }
            CardHeader("note", if (todos.isEmpty()) "" else "${todos.count { it.done }} / ${todos.size} done", Modifier.padding(top = 6.dp))
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
                if (note.title.isEmpty()) Text("Untitled", style = Paper.Title.copy(color = Ghost))
                BasicTextField(
                    note.title, { v ->
                        // Return in the title moves down into the page.
                        if (v.contains('\n')) { save(note.copy(title = v.replace("\n", ""))); runCatching { bodyFocus.requestFocus() } }
                        else save(note.copy(title = v))
                    },
                    textStyle = Paper.Title, cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).testTag("note-title"),
                )
            }

            Box(Modifier.fillMaxWidth()) {
                if (body.text.isEmpty()) Text("Write. Start a line with -  []  # for a list, a to-do or a heading", style = BodyStyle.copy(color = Ghost))
                BasicTextField(
                    value = body,
                    onValueChange = { v ->
                        if (v.text != body.text) {
                            val tidy = NoteText.typed(body.text, v.text, v.selection.start)
                            if (tidy != null) setBody(tidy.text, tidy.cursor)
                            else { body = v; save(note.copy(blocks = NoteText.toBlocks(v.text, note.id + 1))) }
                        } else if (v.selection.collapsed) {
                            // Only the cursor moved: keep it out of the markers.
                            val at = NoteText.snap(v.text, body.selection.start, v.selection.start)
                            body = if (at == v.selection.start) v else v.copy(selection = TextRange(at))
                        } else body = v
                    },
                    textStyle = BodyStyle, cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    visualTransformation = { t -> TransformedText(styleNote(t.text, gaps[0], gaps[1]), OffsetMapping.Identity) },
                    onTextLayout = { layout = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).focusRequester(bodyFocus)
                        .onFocusChanged { bodyFocused = it.isFocused }
                        // A tap on a to-do's box ticks it, before the field sees the tap.
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                // A press that closed the add menu is spent already.
                                if (down.isConsumed) return@awaitEachGesture
                                val l = layout ?: return@awaitEachGesture
                                if (l.layoutInput.text.text != body.text) return@awaitEachGesture
                                val hit = todoAt(l, down.position) ?: return@awaitEachGesture
                                down.consume()
                                val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                                up.consume()
                                setBody(NoteText.toggle(body.text, hit.start), body.selection.start)
                            }
                        }
                        // Each to-do's box, and its words' fade and rule, over the text where the text has put it. Where
                        // they are is worked out again only when the text is laid out again, not on every frame of a tick.
                        .drawWithCache {
                            val todos = layout?.let { todosIn(it) }.orEmpty()
                            onDrawWithContent {
                                drawContent()
                                frame.let { }
                                val all = checks.checks.takeIf { it.size == todos.size }
                                todos.forEachIndexed { i, todo ->
                                    val check = all?.get(i) ?: if (todo.done) Ticked else Open
                                    // The words are the field's own, in full ink. A veil of the black ground over them is
                                    // the same thing as fading them, and it needs no new layout on every frame of a tick.
                                    val veil = 1f - check.ink
                                    if (veil > 0f) todo.words.forEach { drawRect(Paper.Ground.copy(alpha = veil), it.topLeft, it.size) }
                                    checkBox(check, todo.box, BoxSide.toPx())
                                    ruleThrough(check, todo.rule)
                                }
                            }
                        }
                        // A screen reader ticks a to-do by name.
                        .semantics {
                            customActions = NoteText.todos(body.text).map { (start, done) ->
                                val words = body.text.substring(start + 2, NoteText.lineEnd(body.text, start)).ifBlank { "to-do" }
                                CustomAccessibilityAction(if (done) "Untick $words" else "Tick $words") {
                                    setBody(NoteText.toggle(body.text, start), body.selection.start)
                                    true
                                }
                            }
                        }
                        .testTag("note-body"),
                )
            }
            // Tap the empty space under the note to keep writing at its end.
            Box(Modifier.fillMaxWidth().height(160.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                runCatching { bodyFocus.requestFocus() }
                body = body.copy(selection = TextRange(body.text.length))
            })
        }

        // By the thumb: back to the list, what kind of line this is, pin, delete.
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            WordAction("‹ NOTES", onClick = onBack)
            Spacer(Modifier.width(14.dp))
            val current = if (bodyFocused) NoteText.kindOf(body.text.substring(NoteText.lineStart(body.text, body.selection.start), NoteText.lineEnd(body.text, body.selection.start))) else null
            // Two dp lower than the words beside it, as on the board, so its word sits level with theirs.
            AddMenu(Kinds, menu, marked = current?.ordinal ?: -1, modifier = Modifier.offset(y = 2.dp).testTag("add"), onChoose = { i ->
                // What each kind's icon did: make the line the cursor is on that kind.
                if (!bodyFocused) runCatching { bodyFocus.requestFocus() }
                NoteText.setKind(body.text, body.selection.start, BlockType.entries[i]).let { setBody(it.text, it.cursor) }
            })
            Spacer(Modifier.weight(1f))
            WordAction(if (note.pinned) "UNPIN" else "PIN", underlined = true) { save(note.copy(pinned = !note.pinned)) }
            WordAction(if (confirmDelete) "SURE?" else "DELETE", underlined = true, modifier = Modifier.padding(start = 24.dp)) {
                if (confirmDelete) onDelete() else confirmDelete = true
            }
        }
    }
}
