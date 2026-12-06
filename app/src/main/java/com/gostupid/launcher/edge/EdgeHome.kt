package com.gostupid.launcher.edge

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Geist
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Screen
import com.gostupid.launcher.Status
import com.gostupid.launcher.camera.CameraScreen
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.maps.SavedPlaces
import com.gostupid.launcher.messages.SmsEvents
import com.gostupid.launcher.messages.SmsRepository
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.phone.recentCalls
import com.gostupid.launcher.ui.ContactActionSheet
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Ink = Color.White
private val Muted = Color(0xFF8A8A8A)
private val Faint = Color(0xFF3A3A3A)
private val Track = Color(0xFF1A1A1A)

/** Loads what the stages show: recent calls, threads, the note and saved places. */
@Composable
private fun rememberEdgeData(context: Context, noteVersion: Int): EdgeData {
    val sms = SmsEvents.version
    val data by produceState(EdgeData(), sms, noteVersion) {
        value = withContext(Dispatchers.IO) { loadEdgeData(context) }
    }
    return data
}

internal fun loadEdgeData(context: Context): EdgeData {
    val contacts = runCatching { ContactsRepository(context) }.getOrNull()
    val threads = runCatching { SmsRepository(context).conversations() }.getOrDefault(emptyList()).take(20).map {
        val name = runCatching { contacts?.nameFor(it.address) }.getOrNull() ?: it.address
        EdgeThread(it.address, name, (if (it.fromMe) "You: " else "") + it.snippet, shortTime(it.date), it.unread > 0)
    }
    val places = runCatching {
        val saved = SavedPlaces(context)
        listOfNotNull(saved.home?.let { "Home" }, saved.work?.let { "Work" }) + saved.recents.map { it.title }
    }.getOrDefault(emptyList())
    return EdgeData(
        recents = runCatching { recentCalls(context, 20) }.getOrDefault(emptyList()),
        threads = threads,
        note = context.getSharedPreferences("notes", Context.MODE_PRIVATE).getString("text", "") ?: "",
        places = places,
    )
}

/**
 * The edge scrubber home: a rail on the thumb edge picks one of five tools, and the stage shows it.
 * Drag along the rail and each detent ticks, the stage sweeps to the new tool and a cue flashes
 * next to the thumb with a live clue (last caller, unread count, note lines…).
 */
@Composable
fun EdgeHome(status: Status, open: (Screen) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { EdgeLayout.load(context) }
    var noteVersion by remember { mutableIntStateOf(0) }
    val data = rememberEdgeData(context, noteVersion)
    val tool = EdgeLayout.tool
    val right = EdgeLayout.rightHand
    var previous by remember { mutableStateOf<EdgeTool?>(null) }
    var cueUntil by remember { mutableStateOf(0L) }
    var scrubbing by remember { mutableStateOf(false) }

    EdgeStage(
        status = status,
        tool = tool,
        rightHand = right,
        data = data,
        previous = previous,
        scrubbing = scrubbing,
        cueUntil = cueUntil,
        onSelect = { if (it != tool) { previous = tool; EdgeLayout.select(context, it) } },
        onScrub = { active -> scrubbing = active; if (!active) cueUntil = System.currentTimeMillis() + 900 },
        onFlip = { EdgeLayout.flipHand(context) },
        onNoteChanged = { noteVersion++ },
        open = open,
    )
}

/** The stateless edge layout, so tests can draw any tool and either hand. */
@Composable
fun EdgeStage(
    status: Status,
    tool: EdgeTool,
    rightHand: Boolean,
    data: EdgeData,
    previous: EdgeTool? = null,
    scrubbing: Boolean = false,
    cueUntil: Long = 0L,
    onSelect: (EdgeTool) -> Unit = {},
    onScrub: (Boolean) -> Unit = {},
    onFlip: () -> Unit = {},
    onNoteChanged: () -> Unit = {},
    open: (Screen) -> Unit = {},
) {
    val camera = tool == EdgeTool.Camera
    val railSide = if (rightHand) Alignment.End else Alignment.Start
    val stagePadStart = if (rightHand) 24.dp else 64.dp
    val stagePadEnd = if (rightHand) 64.dp else 24.dp

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedContent(
            targetState = tool,
            transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 14 }) togetherWith fadeOut(tween(140))
            },
            label = "edge-stage",
        ) { shown ->
            if (shown == EdgeTool.Camera) {
                CameraScreen(secure = false, onExit = { onSelect(previous?.takeIf { it != EdgeTool.Camera } ?: EdgeTool.Phone) })
            } else {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                        .padding(start = stagePadStart, end = stagePadEnd, top = 96.dp, bottom = 48.dp),
                    horizontalAlignment = railSide.opposite(),
                ) {
                    when (shown) {
                        EdgeTool.Phone -> PhoneStage(data, rightHand)
                        EdgeTool.Messages -> MessagesStage(data, rightHand)
                        EdgeTool.Notes -> NotesStage(previous, rightHand, onNoteChanged)
                        EdgeTool.Maps -> MapsStage(data, rightHand) { open(Screen.Maps) }
                        EdgeTool.Camera -> Unit
                    }
                }
            }
        }

        if (!camera) EdgeHeader(status, rightHand, onFlip)
        if (!camera) EdgeFooter(status, rightHand) { open(Screen.Tools) }

        EdgeRail(
            tool = tool,
            rightHand = rightHand,
            data = data,
            previous = previous,
            scrubbing = scrubbing,
            cueUntil = cueUntil,
            bottomInset = if (camera) 170.dp else 110.dp,
            topInset = if (camera) 120.dp else 110.dp,
            onSelect = onSelect,
            onScrub = onScrub,
        )
    }
}

private fun Alignment.Horizontal.opposite() = if (this == Alignment.End) Alignment.Start else Alignment.End

@Composable
private fun EdgeHeader(status: Status, rightHand: Boolean, onFlip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(status.time, style = TextStyle(fontFamily = Grotesk, fontSize = 32.sp, color = Ink))
        Spacer(Modifier.weight(1f))
        Text(
            if (rightHand) "R" else "L",
            style = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted),
            modifier = Modifier.clickable(onClick = onFlip).padding(12.dp),
        )
    }
}

@Composable
private fun EdgeFooter(status: Status, rightHand: Boolean, onAll: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 14.dp), contentAlignment = Alignment.BottomStart) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!rightHand) Spacer(Modifier.weight(1f))
            Text(status.battery, style = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = Muted))
            Spacer(Modifier.width(20.dp))
            Text(
                "ALL TOOLS",
                style = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = Muted, letterSpacing = 1.sp),
                modifier = Modifier.clickable(onClick = onAll).padding(vertical = 8.dp),
            )
            if (rightHand) Spacer(Modifier.weight(1f))
        }
    }
}

/** The rail: a dark track on the thumb edge, a white thumb on the current tool, and the flash cue. */
@Composable
private fun EdgeRail(
    tool: EdgeTool,
    rightHand: Boolean,
    data: EdgeData,
    previous: EdgeTool?,
    scrubbing: Boolean,
    cueUntil: Long,
    topInset: Dp,
    bottomInset: Dp,
    onSelect: (EdgeTool) -> Unit,
    onScrub: (Boolean) -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val count = EdgeTool.entries.size
    var cueVisible by remember { mutableStateOf(false) }
    LaunchedEffect(scrubbing, cueUntil, tool) {
        if (scrubbing) { cueVisible = true; return@LaunchedEffect }
        val wait = cueUntil - System.currentTimeMillis()
        if (wait > 0) { cueVisible = true; delay(wait) }
        cueVisible = false
    }
    val cueAlpha by animateFloatAsState(if (cueVisible) 1f else 0f, tween(if (cueVisible) 120 else 300), label = "cue")

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(top = topInset, bottom = bottomInset)) {
        val heightPx = constraints.maxHeight.toFloat()
        val slot = heightPx / count
        val thumbPx = with(density) { 64.dp.toPx() }
        val target = slot * tool.ordinal + slot / 2 - thumbPx / 2
        val thumbY by animateFloatAsState(target, tween(160), label = "thumb")
        val trailY = previous?.let { slot * it.ordinal + slot / 2 - thumbPx / 2 }
        val align = if (rightHand) Alignment.TopEnd else Alignment.TopStart

        // Touch area: a 44dp strip on the edge, drag up and down to scrub.
        Box(
            Modifier.align(align).width(44.dp).fillMaxHeight()
                .pointerInput(rightHand) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        onScrub(true)
                        var last = detentAt(down.position.y, size.height.toFloat(), count)
                        if (last != tool.ordinal) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSelect(EdgeTool.entries[last])
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val now = detentAt(change.position.y, size.height.toFloat(), count)
                            if (now != last) {
                                last = now
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelect(EdgeTool.entries[now])
                            }
                        }
                        onScrub(false)
                    }
                },
        ) {
            val railX = if (rightHand) Modifier.align(Alignment.TopEnd).padding(end = 10.dp) else Modifier.align(Alignment.TopStart).padding(start = 10.dp)
            Box(railX.width(14.dp).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Track))
            if (trailY != null) {
                Box(railX.offset { IntOffset(0, trailY.roundToInt()) }.width(14.dp).height(64.dp).clip(RoundedCornerShape(7.dp)).background(Color.White.copy(alpha = 0.08f)))
            }
            Box(
                railX.offset { IntOffset(0, thumbY.roundToInt()) }.width(14.dp).height(64.dp)
                    .shadow(if (scrubbing) 18.dp else 10.dp, RoundedCornerShape(7.dp), ambientColor = Color.White, spotColor = Color.White)
                    .clip(RoundedCornerShape(7.dp)).background(Ink),
            )
        }

        // The cue: icon, tool name and its live clue, flashed beside the thumb.
        Row(
            Modifier.align(align)
                .offset { IntOffset(0, (thumbY + thumbPx / 2 - with(density) { 22.dp.toPx() }).roundToInt()) }
                .padding(start = if (rightHand) 0.dp else 52.dp, end = if (rightHand) 52.dp else 0.dp)
                .alpha(cueAlpha)
                .clip(RoundedCornerShape(22.dp)).background(Color(0xE6000000))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(tool.icon, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(tool.title, style = TextStyle(fontFamily = Geist, fontSize = 15.sp, color = Ink))
            Spacer(Modifier.width(10.dp))
            Text(clue(tool, data), style = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted))
        }
    }
}

// ---------- Stages ----------

private val TitleStyle = TextStyle(fontFamily = Grotesk, fontSize = 40.sp, color = Ink)
private val RowStyle = TextStyle(fontFamily = Geist, fontSize = 20.sp, color = Ink)
private val MetaStyle = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted)
private val ActionStyle = TextStyle(fontFamily = Mono, fontSize = 13.sp, color = Ink, letterSpacing = 1.sp)

private fun align(rightHand: Boolean) = if (rightHand) TextAlign.Start else TextAlign.End

@Composable
private fun StageTitle(text: String, rightHand: Boolean) {
    Text(text, style = TitleStyle, textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp))
}

@Composable
private fun StageAction(text: String, rightHand: Boolean, onClick: () -> Unit) {
    Text(
        text, style = ActionStyle, textAlign = align(rightHand),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
private fun StageRow(title: String, meta: String, rightHand: Boolean, dot: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (rightHand) Arrangement.Start else Arrangement.End,
    ) {
        if (dot && rightHand) { Box(Modifier.size(6.dp).clip(CircleShape).background(Ink)); Spacer(Modifier.width(10.dp)) }
        Column(horizontalAlignment = if (rightHand) Alignment.Start else Alignment.End, modifier = Modifier.weight(1f, fill = false)) {
            Text(title, style = RowStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = MetaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (dot && !rightHand) { Spacer(Modifier.width(10.dp)); Box(Modifier.size(6.dp).clip(CircleShape).background(Ink)) }
    }
}

@Composable
private fun PhoneStage(data: EdgeData, rightHand: Boolean) {
    val context = LocalContext.current
    var dialing by remember { mutableStateOf(false) }
    var number by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<Pair<String, String>?>(null) }

    StageTitle("Phone", rightHand)
    if (dialing) {
        Text(number.ifEmpty { "—" }, style = TextStyle(fontFamily = Mono, fontSize = 30.sp, color = Ink), textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Text(
                        key.toString(),
                        style = TextStyle(fontFamily = Grotesk, fontSize = 28.sp, color = Ink, textAlign = TextAlign.Center),
                        modifier = Modifier.weight(1f).clickable { if (number.length < 16) number += key }.padding(vertical = 14.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("BACK", style = ActionStyle.copy(color = Muted), modifier = Modifier.clickable {
                if (number.isEmpty()) dialing = false else number = number.dropLast(1)
            }.padding(vertical = 12.dp))
            Spacer(Modifier.weight(1f))
            Text("CALL →", style = ActionStyle, modifier = Modifier.clickable { if (number.isNotEmpty()) placeCall(context, number) }.padding(vertical = 12.dp))
        }
    } else {
        StageAction("+ NEW CALL", rightHand) { dialing = true }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(data.recents.distinctBy { it.number }.take(12)) { call ->
                val kind = when (call.kind) { CallKind.Missed -> "missed"; CallKind.Incoming -> "in"; CallKind.Outgoing -> "out" }
                StageRow(call.name ?: call.number, "$kind · ${shortTime(call.date)}", rightHand) {
                    sheet = (call.name ?: call.number) to call.number
                }
            }
            if (data.recents.isEmpty()) item { Text("No recent calls", style = MetaStyle, textAlign = align(rightHand), modifier = Modifier.fillMaxWidth()) }
        }
    }
    sheet?.let { (name, num) ->
        ContactActionSheet(
            name = name, number = num,
            onCall = { sheet = null; placeCall(context, num) },
            onMessage = { sheet = null; com.gostupid.launcher.ui.Router.go(com.gostupid.launcher.ui.Route.Conversation(num)) },
            onDismiss = { sheet = null },
        )
    }
}

@Composable
private fun MessagesStage(data: EdgeData, rightHand: Boolean) {
    val context = LocalContext.current
    var replyTo by remember { mutableStateOf<EdgeThread?>(null) }
    var composing by remember { mutableStateOf(false) }
    var to by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }

    val thread = replyTo
    if (thread != null || composing) {
        StageTitle(thread?.name ?: "New message", rightHand)
        if (thread != null) Text(thread.snippet, style = RowStyle.copy(color = Muted), textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp))
        else InlineField(to, "To", rightHand) { to = it }
        InlineField(body, "Write…", rightHand) { body = it; sent = false }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("BACK", style = ActionStyle.copy(color = Muted), modifier = Modifier.clickable { replyTo = null; composing = false; body = ""; to = "" }.padding(vertical = 12.dp))
            Spacer(Modifier.weight(1f))
            Text(if (sent) "SENT" else "SEND →", style = ActionStyle, modifier = Modifier.clickable {
                val address = thread?.address ?: to.trim()
                if (address.isNotEmpty() && body.isNotBlank() && SmsRepository(context).send(address, body.trim())) {
                    body = ""; sent = true
                }
            }.padding(vertical = 12.dp))
        }
    } else {
        StageTitle("Messages", rightHand)
        StageAction("+ NEW MESSAGE", rightHand) { composing = true }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(data.threads) { t ->
                StageRow(t.name, "${t.time} · ${t.snippet}", rightHand, dot = t.unread) { replyTo = t; sent = false }
            }
            if (data.threads.isEmpty()) item { Text("No messages", style = MetaStyle, textAlign = align(rightHand), modifier = Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun InlineField(value: String, hint: String, rightHand: Boolean, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val style = RowStyle.copy(textAlign = align(rightHand))
        if (value.isEmpty()) Text(hint, style = style.copy(color = Faint), modifier = Modifier.fillMaxWidth())
        BasicTextField(value, onChange, textStyle = style, cursorBrush = SolidColor(Ink), modifier = Modifier.fillMaxWidth())
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Track))
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.NotesStage(previous: EdgeTool?, rightHand: Boolean, onChanged: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("notes", Context.MODE_PRIVATE)
    var text by remember { mutableStateOf(prefs.getString("text", "") ?: "") }
    var editing by remember { mutableStateOf(false) }
    fun save(value: String) { text = value; prefs.edit().putString("text", value).apply(); onChanged() }

    // A ghost of the tool you came from, fading behind the note's title.
    previous?.takeIf { it != EdgeTool.Notes }?.let {
        Text(it.title, style = TitleStyle.copy(color = Color.White.copy(alpha = 0.12f)), textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().height(0.dp).offset(y = (-44).dp))
    }
    if (editing) {
        StageTitle("Notes", rightHand)
        BasicTextField(
            text, ::save,
            textStyle = RowStyle.copy(textAlign = align(rightHand)),
            cursorBrush = SolidColor(Ink),
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        StageAction("DONE", rightHand) { editing = false }
    } else {
        StageTitle(noteTitle(text), rightHand)
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(noteLines(text)) { line ->
                Text(line, style = RowStyle, textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().clickable { editing = true }.padding(vertical = 8.dp))
            }
        }
        StageAction("NEW LINE +", rightHand) {
            save(if (text.isEmpty() || text.endsWith("\n")) text else text + "\n")
            editing = true
        }
        if (text.isBlank()) Text("Tap to write", style = MetaStyle, textAlign = align(rightHand), modifier = Modifier.fillMaxWidth().clickable { editing = true })
    }
}

@Composable
private fun MapsStage(data: EdgeData, rightHand: Boolean, onOpen: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        // Faint street grid behind the places.
        Canvas(Modifier.matchParentSize()) {
            val step = 56.dp.toPx()
            var x = 0f
            while (x < size.width) { drawLine(Color.White.copy(alpha = 0.04f), Offset(x, 0f), Offset(x, size.height)); x += step }
            var y = 0f
            while (y < size.height) { drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y)); y += step }
        }
        Column {
            StageTitle("Where to?", rightHand)
            data.places.take(6).forEach { place ->
                StageRow(place, if (place == "Home" || place == "Work") "saved" else "recent", rightHand, onClick = onOpen)
            }
            StageAction("OPEN MAP →", rightHand, onOpen)
        }
    }
}
