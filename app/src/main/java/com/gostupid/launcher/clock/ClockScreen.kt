package com.gostupid.launcher.clock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.LightOSComponents.PillButton
import com.gostupid.launcher.LightOSComponents.ProgressRing
import com.gostupid.launcher.LightOSComponents.Toggle
import com.gostupid.launcher.LightOSComponents.ToggleStyle
import com.gostupid.launcher.ScreenShells.MobileBlankShell
import com.gostupid.launcher.ScreenShells.MobileStackShell
import com.gostupid.launcher.ScreenShells.ScreenTitle
import com.gostupid.launcher.ScreenShells.InnerBack
import com.gostupid.launcher.ScreenShells.Section
import com.gostupid.launcher.ScreenShells.Switch
import com.gostupid.launcher.ui.PillButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter

enum class ClockTab(val label: String) { Alarm("Alarm"), Timer("Timer"), Stopwatch("Stopwatch") }

private val field = Color(0xFF1B1C1C)

@Composable
fun ClockScreen() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(ClockTab.Alarm) }
    var editing by remember { mutableStateOf<Alarm?>(null) }
    LaunchedEffect(Unit) { TimerState.load(context); Stopwatch.load(context) }

    MobileBlankShell(
        content = {
            Column(Modifier.fillMaxSize()) {
                if (editing == null) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        ClockTab.entries.forEach { t ->
                            Toggle(
                                label = t.label,
                                checked = t == tab,
                                onCheckedChange = { tab = t },
                                style = ToggleStyle.Chip,
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        ClockTab.Alarm -> AlarmsTab(editing) { editing = it }
                        ClockTab.Timer -> TimerTab()
                        ClockTab.Stopwatch -> StopwatchTab()
                    }
                }
            }
        },
    )
}

// ---------- Alarms ----------

@Composable
private fun AlarmsTab(editing: Alarm?, onEdit: (Alarm?) -> Unit) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    val version = ClockEvents.version
    val alarms = remember(version) { store.alarms }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }

    InnerBack(editing != null) { onEdit(null) }
    if (editing != null) {
        MobileStackShell(
            title = if (alarms.any { it.id == editing.id }) "Edit alarm" else "New alarm",
            onBack = { onEdit(null) },
            content = {
                AlarmEditor(
                    alarm = editing,
                    isNew = alarms.none { it.id == editing.id },
                    onSave = { store.save(it.copy(enabled = true)); onEdit(null) },
                    onDelete = { store.delete(editing); onEdit(null) },
                )
            },
        )
    } else {
        AlarmList(
            alarms = alarms,
            now = now,
            onToggle = { store.save(it.copy(enabled = !it.enabled)) },
            onOpen = onEdit,
            onNew = { onEdit(Alarm(store.newId(), 7, 0)) },
        )
    }
}

@Composable
fun AlarmList(alarms: List<Alarm>, now: Long, onToggle: (Alarm) -> Unit, onOpen: (Alarm) -> Unit, onNew: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        val next = alarms.filter { it.enabled }.mapNotNull { a -> nextTrigger(a, now)?.let { a to it } }.minByOrNull { it.second }
        Text(
            next?.let { "NEXT ALARM ${describeUntil(it.second, now).uppercase()}" } ?: "NO ALARMS SET",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        )
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            items(alarms, key = { it.id }) { a ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(a) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.time, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp, lineHeight = 46.sp, color = if (a.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant))
                        Text(listOfNotNull(a.label.ifBlank { null }?.uppercase(), describeDays(a.days)).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = if (a.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant))
                    }
                    Box(Modifier.clickable { onToggle(a) }.padding(8.dp)) {
                        Toggle(
                            checked = a.enabled,
                            onCheckedChange = { onToggle(a) },
                            style = ToggleStyle.Switch,
                        )
                    }
                }
            }
        }
        PillButton("New alarm", Icons.Filled.Add, onNew, filled = true, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

@Composable
fun AlarmEditor(alarm: Alarm, isNew: Boolean, onSave: (Alarm) -> Unit, onDelete: () -> Unit) {
    var hour by remember { mutableIntStateOf(alarm.hour) }
    var minute by remember { mutableIntStateOf(alarm.minute) }
    var days by remember { mutableStateOf(alarm.days) }
    var label by remember { mutableStateOf(alarm.label) }

    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberWheel(24, hour, { hour = it })
            Text(":", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 52.sp), modifier = Modifier.padding(horizontal = 6.dp))
            NumberWheel(60, minute, { minute = it })
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weekOrder.forEach { d ->
                val on = d in days
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.onSurface else field).clickable { days = if (on) days - d else days + d },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("MTWTFSS"[weekOrder.indexOf(d)].toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, color = if (on) Color.Black else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(describeDays(days), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(field).padding(14.dp)) {
            if (label.isEmpty()) Text("Label (optional)", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.outlineVariant))
            BasicTextField(label, { label = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium, cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.weight(1f))
        PillButton("Save", null, { onSave(alarm.copy(hour = hour, minute = minute, days = days, label = label.trim())) }, filled = true,
            modifier = Modifier.fillMaxWidth())
        if (!isNew) {
            Text("DELETE ALARM", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), modifier = Modifier.clickable(onClick = onDelete).padding(16.dp))
        } else Spacer(Modifier.height(16.dp))
    }
}

// ---------- Timer ----------

private val presets = listOf(1, 3, 5, 10, 15, 30)

@Composable
private fun TimerTab() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val phase = TimerState.phase
    LaunchedEffect(phase) {
        while (phase == TimerPhase.Running) { now = System.currentTimeMillis(); delay(200) }
        now = System.currentTimeMillis()
    }
    if (phase == TimerPhase.Idle) {
        TimerSetup(initialMs = TimerState.totalMs, onStart = { TimerState.start(context, it) })
    } else {
        TimerRunning(
            remainingMs = TimerState.remaining(now),
            totalMs = TimerState.totalMs,
            phase = phase,
            onPauseResume = { if (phase == TimerPhase.Running) TimerState.pause(context) else TimerState.resume(context) },
            onReset = { TimerState.reset(context) },
            onAddMinute = { TimerState.addMinute(context) },
        )
    }
}

@Composable
fun TimerSetup(initialMs: Long, onStart: (Long) -> Unit) {
    val initial = (initialMs / 1000).toInt().takeIf { it > 0 } ?: 300
    var h by remember { mutableIntStateOf(initial / 3600) }
    var m by remember { mutableIntStateOf((initial % 3600) / 60) }
    var s by remember { mutableIntStateOf(initial % 60) }
    var version by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        androidx.compose.runtime.key(version) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberWheel(24, h, { h = it }, width = 84.dp)
                Text(":", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp), modifier = Modifier.padding(horizontal = 2.dp))
                NumberWheel(60, m, { m = it }, width = 84.dp)
                Text(":", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp), modifier = Modifier.padding(horizontal = 2.dp))
                NumberWheel(60, s, { s = it }, width = 84.dp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("HRS", "MIN", "SEC").forEach { Text(it, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { p ->
                Text("$p MIN", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(field).clickable { h = 0; m = p; s = 0; version++ }
                        .padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        PillButton("Start", null, { onStart((h * 3600L + m * 60L + s) * 1000L) }, filled = true, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

@Composable
fun TimerRunning(remainingMs: Long, totalMs: Long, phase: TimerPhase, onPauseResume: () -> Unit, onReset: () -> Unit, onAddMinute: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                val fraction = if (totalMs > 0) remainingMs.toFloat() / totalMs else 0f
                drawArc(MaterialTheme.colorScheme.onSurface, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatCountdown(remainingMs), style = MaterialTheme.typography.displayLarge.copy(fontSize = if (remainingMs >= 3_600_000) 46.sp else 58.sp))
                Text(when (phase) {
                    TimerPhase.Paused -> "PAUSED"
                    TimerPhase.Done -> "TIME'S UP"
                    else -> "OF ${formatCountdown(totalMs)}"
                }, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            PillButton("Cancel", null, onReset, filled = false)
            PillButton("+1 min", null, onAddMinute, filled = false)
            if (phase != TimerPhase.Done) PillButton(if (phase == TimerPhase.Running) "Pause" else "Resume", null, onPauseResume, filled = true)
        }
    }
}

// ---------- Stopwatch ----------

@Composable
private fun StopwatchTab() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = Stopwatch.running
    LaunchedEffect(running) {
        while (running) { now = System.currentTimeMillis(); delay(31) }
        now = System.currentTimeMillis()
    }
    StopwatchView(
        elapsedMs = Stopwatch.elapsed(now),
        running = running,
        laps = Stopwatch.laps,
        onToggle = { Stopwatch.toggle(context) },
        onLapReset = { Stopwatch.lapOrReset(context) },
    )
}

@Composable
fun StopwatchView(elapsedMs: Long, running: Boolean, laps: List<Long>, onToggle: () -> Unit, onLapReset: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        Text(formatStopwatch(elapsedMs), style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(laps) { i, total ->
                val previous = laps.getOrNull(i + 1) ?: 0L
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text("LAP ${laps.size - i}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text(formatStopwatch(total - previous), style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface), modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text(formatStopwatch(total), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            PillButton(if (running) "Lap" else "Reset", null, onLapReset, filled = false)
            PillButton(if (running) "Stop" else "Start", null, onToggle, filled = true)
        }
    }
}

// ---------- Wheel picker ----------

private val itemHeight = 60.dp
private const val LOOPS = 400

/** A looping scroll wheel of 0 until [count]; the centre row is the value. */
@Composable
fun NumberWheel(count: Int, value: Int, onValue: (Int) -> Unit, width: Dp = 110.dp) {
    val start = remember { (LOOPS / 2) * count + value - 1 }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val halfItemPx = with(LocalDensity.current) { itemHeight.toPx() / 2 }
    val centre by remember {
        derivedStateOf { (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > halfItemPx) 2 else 1) % count }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.filter { !it }.collect {
            onValue((state.firstVisibleItemIndex + 1) % count)
        }
    }

    Box(Modifier.width(width).height(itemHeight * 3), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(itemHeight).clip(RoundedCornerShape(10.dp)).background(field))
        LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state), modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            items(count * LOOPS) { index ->
                val v = index % count
                Box(Modifier.height(itemHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("%02d".format(v), style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (v == centre) 48.sp else 34.sp, lineHeight = 50.sp,
                        color = if (v == centre) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant))
                }
            }
        }
    }
}