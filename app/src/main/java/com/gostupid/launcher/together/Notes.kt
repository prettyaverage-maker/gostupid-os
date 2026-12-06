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

/** Typing these at the start of a plain line turns it into something else, like in Notion. */
fun shortcut(text: String): Pair<BlockType, String>? = when {
    text.startsWith("- ") || text.startsWith("* ") -> BlockType.Bullet to text.drop(2)
    text.startsWith("[] ") -> BlockType.Todo to text.drop(3)
    text.startsWith("[ ] ") -> BlockType.Todo to text.drop(4)
    text.startsWith("# ") -> BlockType.Heading to text.drop(2)
    else -> null
}

/** Pressing return: a list carries on as a list; an empty list line steps back out to plain text. */
fun afterReturn(block: Block, before: String, after: String, newId: Long): List<Block> = when {
    block.type != BlockType.Text && before.isEmpty() && after.isEmpty() -> listOf(block.copy(type = BlockType.Text, text = "", done = false))
    else -> listOf(
        block.copy(text = before),
        Block(newId, if (block.type == BlockType.Heading) BlockType.Text else block.type, after),
    )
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

    // The list and a note trade places with a slide: forward into a note, back out to the list.
    Flow(openId, forward = openId != null, modifier = Modifier.weight(1f).fillMaxWidth()) { id ->
        Column(Modifier.fillMaxSize()) {
            if (id == null) {
                Text("+ NEW NOTE", style = Label.copy(color = Ink), modifier = Modifier.clickable { openId = -1L }.padding(vertical = 12.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(notes, key = { it.id }) { n ->
                        Column(Modifier.fillMaxWidth().clickable { openId = n.id }.padding(vertical = 11.dp)) {
                            Text(n.name, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (n.pinned) "PINNED · " else "") + "${n.summary} · ${shortTime(n.updated)}", style = Label.copy(fontSize = 11.sp, letterSpacing = 0.sp))
                        }
                    }
                    if (notes.isEmpty()) item { Text("No notes yet", style = Label) }
                }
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

@Composable
private fun ColumnScope.NoteEditor(initial: Note, onSave: (Note) -> Unit, onBack: () -> Unit, onDelete: () -> Unit) {
    var note by remember { mutableStateOf(initial) }
    var focused by remember { mutableStateOf<Long?>(null) }
    var wantFocus by remember { mutableStateOf<Long?>(if (initial.title.isBlank() && initial.blocks.all { it.text.isBlank() }) 0L else null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var nextId by remember { mutableStateOf(System.currentTimeMillis()) }
    fun newId() = ++nextId
    fun change(n: Note) { note = n; onSave(n) }
    fun setBlock(b: Block) = change(note.copy(blocks = note.blocks.map { if (it.id == b.id) b else it }))

    // Back to the list, pin, delete
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("‹ NOTES", style = Label.copy(color = Ink), modifier = Modifier.clickable(onClick = onBack).padding(vertical = 10.dp))
        Spacer(Modifier.weight(1f))
        Text(if (note.pinned) "UNPIN" else "PIN", style = Label, modifier = Modifier.clickable { change(note.copy(pinned = !note.pinned)) }.padding(10.dp))
        Text(if (confirmDelete) "SURE?" else "DELETE", style = Label.copy(color = if (confirmDelete) Color(0xFFFF453A) else Muted),
            modifier = Modifier.clickable { if (confirmDelete) onDelete() else confirmDelete = true }.padding(start = 10.dp, top = 10.dp, bottom = 10.dp))
    }

    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        // Title
        val titleFocus = remember { FocusRequester() }
        LaunchedEffect(wantFocus) { if (wantFocus == 0L) { runCatching { titleFocus.requestFocus() }; wantFocus = null } }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp)) {
            val style = TextStyle(fontFamily = Outfit, fontSize = 30.sp, fontWeight = FontWeight.Medium, color = Ink)
            if (note.title.isEmpty()) Text("Untitled", style = style.copy(color = Ghost))
            BasicTextField(
                note.title, { v ->
                    if (v.contains('\n')) { change(note.copy(title = v.replace("\n", ""))); wantFocus = note.blocks.firstOrNull()?.id }
                    else change(note.copy(title = v))
                },
                textStyle = style, cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).testTag("note-title"),
            )
        }

        note.blocks.forEachIndexed { index, block ->
            val requester = remember(block.id) { FocusRequester() }
            LaunchedEffect(wantFocus) { if (wantFocus == block.id) { runCatching { requester.requestFocus() }; wantFocus = null } }
            val style = when (block.type) {
                BlockType.Heading -> TextStyle(fontFamily = Outfit, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Ink)
                else -> TextStyle(
                    fontFamily = Outfit, fontSize = 19.sp, color = if (block.done) Muted else Ink,
                    textDecoration = if (block.done) TextDecoration.LineThrough else null,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = if (block.type == BlockType.Heading) 8.dp else 5.dp), verticalAlignment = Alignment.Top) {
                when (block.type) {
                    BlockType.Todo -> Box(
                        Modifier.padding(top = 3.dp, end = 12.dp).size(20.dp).clip(CircleShape)
                            .then(if (block.done) Modifier.background(Ink) else Modifier.border(1.5.dp, Muted, CircleShape))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { setBlock(block.copy(done = !block.done)) }
                            .testTag("tick-${index}"),
                    )
                    BlockType.Bullet -> Text("•", style = style.copy(color = Muted), modifier = Modifier.width(22.dp))
                    else -> Unit
                }
                Box(Modifier.weight(1f)) {
                    if (block.text.isEmpty() && focused == block.id) Text(if (block.type == BlockType.Text) "Write, or start with -  []  #" else block.type.label.lowercase(), style = style.copy(color = Ghost, textDecoration = null))
                    BasicTextField(
                        block.text,
                        { v ->
                            val cut = v.indexOf('\n')
                            if (cut >= 0) {
                                // Return: split here and carry on in a new line of the same kind.
                                val made = afterReturn(block, v.substring(0, cut), v.substring(cut + 1).replace("\n", " "), newId())
                                change(note.copy(blocks = note.blocks.flatMap { if (it.id == block.id) made else listOf(it) }))
                                wantFocus = made.last().id
                            } else {
                                val turned = if (block.type == BlockType.Text) shortcut(v) else null
                                setBlock(if (turned != null) block.copy(type = turned.first, text = turned.second) else block.copy(text = v))
                            }
                        },
                        textStyle = style, cursorBrush = SolidColor(Ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(requester)
                            .onFocusChanged { if (it.isFocused) focused = block.id }
                            // Backspace on an empty line: a list line becomes plain; a plain line is removed.
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && block.text.isEmpty()) {
                                    if (block.type != BlockType.Text) setBlock(block.copy(type = BlockType.Text, done = false))
                                    else if (note.blocks.size > 1) {
                                        wantFocus = note.blocks.getOrNull(index - 1)?.id ?: 0L
                                        change(note.copy(blocks = note.blocks.filter { it.id != block.id }))
                                    }
                                    true
                                } else false
                            }
                            .testTag("block-$index"),
                    )
                }
            }
        }
        // Tap the empty space under the note to keep writing.
        Box(Modifier.fillMaxWidth().height(120.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            val last = note.blocks.lastOrNull()
            if (last != null && last.text.isEmpty()) wantFocus = last.id
            else { val b = Block(newId()); change(note.copy(blocks = note.blocks + b)); wantFocus = b.id }
        })
    }

    // What kind of line this is
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        val current = note.blocks.firstOrNull { it.id == focused }
        BlockType.entries.forEach { t ->
            Text(t.label, style = Label.copy(color = if (current?.type == t) Ink else Muted),
                modifier = Modifier.clickable(enabled = current != null) { current?.let { setBlock(it.copy(type = t, done = it.done && t == BlockType.Todo)) } }.padding(vertical = 8.dp))
        }
    }
}
