package com.gostupid.launcher.together

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.ui.shortTime
import org.json.JSONArray
import org.json.JSONObject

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

private val BodyStyle = TextStyle(fontFamily = Outfit, fontSize = 19.sp, lineHeight = 29.sp, color = Ink)

/**
 * How a note's text looks: the markers at the start of lines are styled away (a heading's is shrunk
 * to nothing, a to-do's is drawn over as a ring) and the line takes its kind's style. The characters
 * and their positions are untouched, so the cursor, selection and select-all behave as on plain text.
 */
internal fun styleNote(text: String, todoGap: androidx.compose.ui.unit.TextUnit): androidx.compose.ui.text.AnnotatedString {
    val b = androidx.compose.ui.text.AnnotatedString.Builder(text)
    // A to-do's marker is invisible and padded out to the ring's width, whatever the font makes of the character.
    val gone = androidx.compose.ui.text.SpanStyle(color = Color.Transparent, letterSpacing = todoGap)
    NoteText.lines(text).forEach { (start, line) ->
        val end = start + line.length
        when (NoteText.markerOf(line)) {
            NoteText.HEADING -> {
                b.addStyle(androidx.compose.ui.text.SpanStyle(color = Color.Transparent, fontSize = 1.sp), start, start + 2)
                b.addStyle(androidx.compose.ui.text.SpanStyle(fontSize = 25.sp, fontWeight = FontWeight.Medium), start + 2, end)
            }
            NoteText.BULLET -> {
                b.addStyle(androidx.compose.ui.text.SpanStyle(color = Muted), start, start + 1)
            }
            NoteText.TODO -> {
                b.addStyle(gone, start, start + 1)
            }
            NoteText.DONE -> {
                b.addStyle(gone, start, start + 1)
                b.addStyle(androidx.compose.ui.text.SpanStyle(color = Muted, textDecoration = TextDecoration.LineThrough), start + 2, end)
            }
        }
    }
    return b.toAnnotatedString()
}

/**
 * One note: a title and one page of text. The page is a single field, so selecting, select-all,
 * moving the cursor and scrolling work across the whole note, and the line being typed is kept
 * above the keyboard. Everything you press is at the bottom, by the thumb.
 */
@Composable
private fun ColumnScope.NoteEditor(initial: Note, onSave: (Note) -> Unit, onBack: () -> Unit, onDelete: () -> Unit) {
    var note by remember { mutableStateOf(initial) }
    var body by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(NoteText.toText(initial.blocks))) }
    var confirmDelete by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // A to-do's marker is made 30dp wide, room for its ring. (Paragraph styles would give wrapped list
    // lines a hanging indent, but inside a text field each styled paragraph gains an empty line.)
    val todoGap = remember(density) { with(density) { (30.dp.toPx() - measurer.measure(NoteText.TODO, BodyStyle).size.width).coerceAtLeast(0f).toSp() } }

    fun save(n: Note) { note = n; onSave(n) }
    fun setBody(text: String, cursor: Int) {
        body = androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(cursor.coerceIn(0, text.length)))
        save(note.copy(blocks = NoteText.toBlocks(text, note.id + 1)))
    }
    // A new, empty note opens with the cursor in its title.
    LaunchedEffect(Unit) { if (initial.title.isBlank() && initial.blocks.all { it.text.isBlank() }) runCatching { titleFocus.requestFocus() } }

    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp)) {
            val style = TextStyle(fontFamily = Outfit, fontSize = 30.sp, fontWeight = FontWeight.Medium, color = Ink)
            if (note.title.isEmpty()) Text("Untitled", style = style.copy(color = Ghost))
            BasicTextField(
                note.title, { v ->
                    // Return in the title moves down into the page.
                    if (v.contains('\n')) { save(note.copy(title = v.replace("\n", ""))); runCatching { bodyFocus.requestFocus() } }
                    else save(note.copy(title = v))
                },
                textStyle = style, cursorBrush = SolidColor(Ink),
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
                        body = if (at == v.selection.start) v else v.copy(selection = androidx.compose.ui.text.TextRange(at))
                    } else body = v
                },
                textStyle = BodyStyle, cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                visualTransformation = { t -> androidx.compose.ui.text.input.TransformedText(styleNote(t.text, todoGap), androidx.compose.ui.text.input.OffsetMapping.Identity) },
                onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).focusRequester(bodyFocus)
                    .onFocusChanged { bodyFocused = it.isFocused }
                    // A tap on a to-do's ring ticks it, before the field sees the tap.
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val l = layout ?: return@awaitEachGesture
                            val text = body.text
                            val hit = NoteText.lines(text).firstOrNull { (start, line) ->
                                NoteText.kindOf(line) == BlockType.Todo && start < l.layoutInput.text.length &&
                                    runCatching { l.getBoundingBox(start).inflate(10.dp.toPx()).contains(down.position) }.getOrDefault(false)
                            } ?: return@awaitEachGesture
                            down.consume()
                            val up = waitForUpOrCancellation(androidx.compose.ui.input.pointer.PointerEventPass.Initial) ?: return@awaitEachGesture
                            up.consume()
                            setBody(NoteText.toggle(text, hit.first), body.selection.start)
                        }
                    }
                    // The rings are drawn where each to-do's marker sits.
                    .drawBehind {
                        val l = layout ?: return@drawBehind
                        NoteText.lines(body.text).forEach { (start, line) ->
                            val marker = NoteText.markerOf(line)
                            if ((marker == NoteText.TODO || marker == NoteText.DONE) && start < l.layoutInput.text.length) runCatching {
                                val box = l.getBoundingBox(start)
                                val r = 8.5.dp.toPx()
                                val c = Offset(box.left + r + 1.dp.toPx(), box.center.y)
                                if (marker == NoteText.DONE) drawCircle(Ink, r, c)
                                else drawCircle(Muted, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                            }
                        }
                    }
                    .testTag("note-body"),
            )
        }
        // Tap the empty space under the note to keep writing at its end.
        Box(Modifier.fillMaxWidth().height(160.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            runCatching { bodyFocus.requestFocus() }
            body = body.copy(selection = androidx.compose.ui.text.TextRange(body.text.length))
        })
    }

    // By the thumb: back to the list, what kind of line this is, pin, delete.
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹ NOTES", style = Label.copy(color = Ink), modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onBack).padding(top = 12.dp, bottom = 12.dp, end = 10.dp))
        val current = if (bodyFocused) NoteText.kindOf(body.text.substring(NoteText.lineStart(body.text, body.selection.start), NoteText.lineEnd(body.text, body.selection.start))) else null
        BlockType.entries.forEach { kind ->
            KindIcon(kind, lit = current == kind) {
                if (!bodyFocused) runCatching { bodyFocus.requestFocus() }
                NoteText.setKind(body.text, body.selection.start, kind).let { setBody(it.text, it.cursor) }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(if (note.pinned) "UNPIN" else "PIN", style = Label, modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { save(note.copy(pinned = !note.pinned)) }.padding(horizontal = 8.dp, vertical = 12.dp))
        Text(if (confirmDelete) "SURE?" else "DELETE", style = Label.copy(color = if (confirmDelete) Color(0xFFFF453A) else Muted),
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (confirmDelete) onDelete() else confirmDelete = true }.padding(start = 8.dp, top = 12.dp, bottom = 12.dp))
    }
}

/** What kind of line this is, as a picture: plain text, a heading, a to-do's ring, a bullet's dot. */
@Composable
private fun KindIcon(kind: BlockType, lit: Boolean, onClick: () -> Unit) {
    val color = if (lit) Ink else Muted
    Box(
        Modifier.size(40.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { contentDescription = kind.label.lowercase() }.testTag("kind-${kind.name}"),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            BlockType.Text -> androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                // Three lines of writing.
                listOf(.25f to 1f, .5f to 1f, .75f to .6f).forEach { (y, w) -> drawLine(color, Offset(0f, size.height * y), Offset(size.width * w, size.height * y), 1.6.dp.toPx()) }
            }
            BlockType.Heading -> Text("H", style = TextStyle(fontFamily = Outfit, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = color))
            BlockType.Todo -> androidx.compose.foundation.Canvas(Modifier.size(18.dp)) { drawCircle(color, size.minDimension / 2 - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())) }
            BlockType.Bullet -> androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                drawCircle(color, 2.6.dp.toPx(), Offset(3.dp.toPx(), size.height / 2))
                drawLine(color, Offset(9.dp.toPx(), size.height / 2), Offset(size.width, size.height / 2), 1.6.dp.toPx())
            }
        }
    }
}
