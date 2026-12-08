package com.gostupid.launcher.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Calendar: the next two weeks as one list, today first. It shows what Android already keeps in step
 * with your accounts; GoStupid reads it and sends it nowhere. Making or changing an event is handed to
 * the phone's own calendar, which is where the accounts live.
 */
@Composable
fun CalendarScreen() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(canReadCalendar(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val now = remember(LockState.wakes) { System.currentTimeMillis() }
    val events by produceState(emptyList<Event>(), allowed, LockState.wakes) {
        value = withContext(Dispatchers.IO) { readEvents(context) }
    }
    Agenda(
        days = remember(events, now) { agenda(events, now) },
        allowed = allowed,
        onAllow = { ask.launch(Manifest.permission.READ_CALENDAR) },
        onNew = {
            runCatching { context.startActivity(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Notice.show("No calendar app on this phone to make an event in") }
        },
        onEdit = { e ->
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { Notice.show("No calendar app on this phone to change it in") }
        },
    )
}

/** The agenda itself, without the phone behind it, so tests can show it. */
@Composable
fun Agenda(days: List<Day>, allowed: Boolean = true, onAllow: () -> Unit = {}, onNew: () -> Unit = {}, onEdit: (Event) -> Unit = {}) {
    var open by remember { mutableStateOf<Pair<Long, Long>?>(null) }   // event id and start: a repeating event has many starts
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 6.dp)) {
        if (!allowed) {
            Text("GoStupid can show the calendar this phone already keeps. It only reads it.", style = Look.Meta.copy(fontSize = 12.sp, lineHeight = 17.sp), modifier = Modifier.padding(top = 8.dp))
            WordAction("ALLOW THE CALENDAR →", underlined = true, onClick = onAllow)
            Spacer(Modifier.weight(1f))
            return@Column
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            days.forEach { day ->
                item(key = "day-${day.start}") { Text(day.label, style = Look.Meta.copy(letterSpacing = 1.5.sp), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                if (day.events.isEmpty()) item(key = "none-${day.start}") { Text("Nothing on", style = Look.Name.copy(color = Look.Ghost), modifier = Modifier.padding(vertical = 8.dp)) }
                day.events.forEach { e ->
                    item(key = "e-${e.id}-${e.start}") {
                        val isOpen = open == e.id to e.start
                        Column(
                            Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = if (isOpen) null else e.id to e.start }
                                .padding(vertical = 9.dp).testTag("event-${e.title}"),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(e.title, style = Look.Name, maxLines = if (isOpen) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(whenLabel(e), style = Look.Meta, modifier = Modifier.padding(start = 12.dp))
                            }
                            if (e.place.isNotBlank()) Text(e.place, style = Look.Meta, maxLines = if (isOpen) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                            if (isOpen) Row(verticalAlignment = Alignment.CenterVertically) {
                                WordAction("CHANGE IT →", underlined = true) { onEdit(e) }
                                if (e.calendar.isNotBlank()) Text(e.calendar.uppercase(), style = Look.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 18.dp))
                            }
                        }
                    }
                }
            }
        }
        WordAction("+ NEW EVENT", onClick = onNew, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp).testTag("new-event"))
    }
}
