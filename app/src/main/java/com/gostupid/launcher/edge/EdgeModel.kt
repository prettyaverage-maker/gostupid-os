package com.gostupid.launcher.edge

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.gostupid.launcher.phone.RecentCall

/** The five tools on the edge rail, top to bottom. */
enum class EdgeTool(val title: String, val icon: ImageVector) {
    Phone("Phone", Icons.Filled.Call),
    Messages("Messages", Icons.Filled.ChatBubble),
    Camera("Camera", Icons.Filled.PhotoCamera),
    Notes("Notes", Icons.Filled.EditNote),
    Maps("Maps", Icons.Filled.NearMe),
}

/** Which detent a touch [y] pixels down a rail of [height] selects. */
fun detentAt(y: Float, height: Float, count: Int): Int {
    if (height <= 0f || count <= 0) return 0
    return ((y / height).coerceIn(0f, 0.999f) * count).toInt()
}

/** A message thread as the edge home shows it. */
data class EdgeThread(val address: String, val name: String, val snippet: String, val time: String, val unread: Boolean)

/** Everything the stages and the rail's clues read. */
data class EdgeData(
    val recents: List<RecentCall> = emptyList(),
    val threads: List<EdgeThread> = emptyList(),
    val note: String = "",
    val places: List<String> = emptyList(),
    val zoom: String = "1x",
)

/** The short live hint flashed next to the rail thumb, e.g. "maya", "1 new", "4 lines". */
fun clue(tool: EdgeTool, data: EdgeData): String = when (tool) {
    EdgeTool.Phone -> data.recents.firstOrNull()?.let { (it.name ?: it.number).trim().substringBefore(' ').lowercase() }?.ifBlank { null } ?: "call"
    EdgeTool.Messages -> data.threads.count { it.unread }.let { if (it > 0) "$it new" else "inbox" }
    EdgeTool.Camera -> data.zoom
    EdgeTool.Notes -> data.note.lines().count { it.isNotBlank() }.let { if (it == 1) "1 line" else "$it lines" }
    EdgeTool.Maps -> data.places.size.let { if (it > 0) "$it saved" else "go" }
}

/** The note's title is its first line; the rest are its lines. */
fun noteTitle(note: String) = note.lines().firstOrNull { it.isNotBlank() }?.trim() ?: "Notes"
fun noteLines(note: String): List<String> {
    val all = note.lines()
    val first = all.indexOfFirst { it.isNotBlank() }
    return if (first < 0) emptyList() else all.drop(first + 1).filter { it.isNotBlank() }
}

/** Classic layout or the edge scrubber prototype, switched in Settings → Layout. */
object EdgeLayout {
    private const val PREFS = "layout"
    var on by mutableStateOf(false)
        private set
    var rightHand by mutableStateOf(true)
        private set
    var tool by mutableStateOf(EdgeTool.Phone)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        on = p.getBoolean("edge", false)
        rightHand = p.getBoolean("right_hand", true)
        tool = EdgeTool.entries.getOrElse(p.getInt("tool", 0)) { EdgeTool.Phone }
    }

    private fun save(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putBoolean("edge", on).putBoolean("right_hand", rightHand).putInt("tool", tool.ordinal).apply()

    fun setOn(context: Context, value: Boolean) { on = value; save(context) }
    fun flipHand(context: Context) { rightHand = !rightHand; save(context) }
    fun select(context: Context, value: EdgeTool) { tool = value; save(context) }
}
