package com.gostupid.launcher.notify

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gostupid.launcher.Product
import com.gostupid.launcher.apps.AppInfo
import com.gostupid.launcher.apps.AppShelf
import com.gostupid.launcher.apps.rememberResumes
import com.gostupid.launcher.messages.SwipeRow
import com.gostupid.launcher.together.ListRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ui.InnerBack
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Notifications: what was put away while the filter was on, and the filter itself. Until Android has
 * given GoStupid notification access this says how to give it, and nothing else.
 */
@Composable
fun NotificationsScreen() {
    val context = LocalContext.current
    val resumes = rememberResumes()
    val allowed = remember(resumes) { Filter.allowed(context) }
    val settings = Filter.version
    val heldVersion = Held.version
    val on = remember(settings) { Filter.on(context) }
    val chats = remember(settings, Chats.version) { Chats.on(context) }
    val chosen = remember(settings) { Filter.chosen(context) }
    val held = remember(heldVersion) { Held.all(context) }
    var picking by remember { mutableStateOf(false) }
    InnerBack(picking) { picking = false }
    ScreenTitle(if (picking) "let through" else null)

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        when {
            !allowed -> NeedsAccess(onAllow = { Filter.openAccess(context) })
            picking -> {
                var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
                LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { AppShelf.load(context).sortedBy { it.label.lowercase() } } }
                Picker(apps, chosen, always = remember(settings) { Filter.through(context) - chosen }, onToggle = { Filter.setThrough(context, it, it !in chosen) }, onBack = { picking = false })
            }
            else -> HeldList(
                held, on = on, chats = chats, through = chosen.size,
                onOpen = { Held.open(context, it); Held.clear(context, it.key) },
                onClear = { Held.clear(context, it.key) },
                onThrough = { Filter.setThrough(context, it.app, true); Held.clearApp(context, it.app) },
                onClearAll = { Held.clearAll(context) },
                onFilter = { Filter.setOn(context, !on) },
                onChats = { Chats.setOn(context, !chats) },
                onPick = { picking = true },
            )
        }
    }
}

@Composable
private fun NeedsAccess(onAllow: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom) {
        Text("GoStupid can hold back the notifications that can wait, and bring WhatsApp, Telegram and other chats into Messages.", style = Look.Name, modifier = Modifier.padding(bottom = 10.dp))
        Text("For that Android has to let it see your notifications. Nothing it sees leaves the phone.", style = Look.Meta.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified), modifier = Modifier.padding(bottom = 6.dp))
        if (!Product.WHOLE_PHONE) Text(
            "If Android says the setting is restricted: open GoStupid's app page, tap the three dots, and choose Allow restricted settings. Then come back and allow access.",
            style = Look.Meta, modifier = Modifier.padding(bottom = 6.dp),
        )
        WordAction("ALLOW NOTIFICATION ACCESS →", underlined = true, modifier = Modifier.testTag("allow-access"), onClick = onAllow)
        if (!Product.WHOLE_PHONE) WordAction("OPEN GOSTUPID'S APP PAGE →", color = Look.Muted) { AppShelf.info(context, context.packageName) }
        Spacer(Modifier.padding(bottom = 8.dp))
    }
}

/** The quiet list, newest lowest, with the filter's switches under it by the thumb. */
@Composable
fun HeldList(
    held: List<HeldNotice>, on: Boolean, chats: Boolean, through: Int,
    onOpen: (HeldNotice) -> Unit = {}, onClear: (HeldNotice) -> Unit = {}, onThrough: (HeldNotice) -> Unit = {}, onClearAll: () -> Unit = {},
    onFilter: () -> Unit = {}, onChats: () -> Unit = {}, onPick: () -> Unit = {},
) {
    var open by remember { mutableStateOf<String?>(null) }
    val plain = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(held, key = { it.key }) { h ->
                SwipeRow(
                    open = open == h.key, onOpen = { open = if (it) h.key else null }, modifier = Modifier.testTag("held-${h.key}"),
                    actions = {
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(h.label, style = Look.Name.copy(color = Look.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clickable(interactionSource = plain, indication = null) { open = null })
                            WordAction("LET THROUGH", modifier = Modifier.padding(start = 16.dp).testTag("let-through")) { open = null; onThrough(h) }
                            WordAction("CLEAR", modifier = Modifier.padding(start = 20.dp).testTag("clear")) { open = null; onClear(h) }
                        }
                    },
                ) {
                    ListRow(
                        h.title.ifBlank { h.label }, listOf(h.label.uppercase().takeIf { h.title.isNotBlank() }, h.text.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "),
                        trailing = shortTime(h.time), onHold = { open = h.key },
                    ) { open = null; onOpen(h) }
                }
            }
            if (held.isEmpty()) item {
                Text(
                    if (on) "Nothing held. Notifications from apps you haven't let through will wait here." else "The filter is off: every notification reaches you as usual.",
                    style = Look.Meta, modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            WordAction(if (on) "FILTER  ON" else "FILTER  OFF", underlined = on, onClick = onFilter, modifier = Modifier.testTag("filter"))
            Spacer(Modifier.weight(1f))
            WordAction("LET THROUGH  $through", color = Look.Muted, onClick = onPick, modifier = Modifier.testTag("pick"))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WordAction(if (chats) "CHATS IN MESSAGES  ON" else "CHATS IN MESSAGES  OFF", color = Look.Muted, onClick = onChats, modifier = Modifier.testTag("chats"))
            Spacer(Modifier.weight(1f))
            if (held.isNotEmpty()) WordAction("CLEAR ALL", color = Look.Muted, onClick = onClearAll, modifier = Modifier.testTag("clear-all"))
        }
    }
}

/** Which apps reach you. Calls, alarms and the phone's own texting app always do. */
@Composable
fun Picker(apps: List<AppInfo>, chosen: Set<String>, always: Set<String>, onToggle: (String) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item { Text("Tap an app to let its notifications through. Calls and alarms always get through.", style = Look.Meta, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)) }
            items(apps.sortedByDescending { it.packageName in chosen || it.packageName in always }, key = { it.packageName }) { app ->
                val fixed = app.packageName in always
                val through = fixed || app.packageName in chosen
                Row(
                    Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !fixed) { onToggle(app.packageName) }
                        .padding(vertical = 9.dp).testTag("pick-${app.packageName}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(app.label.lowercase(), style = Look.Name.copy(color = if (through) Look.Ink else Look.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(if (fixed) "ALWAYS" else if (through) "THROUGH" else "HELD", style = Look.Meta, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
        WordAction("‹ NOTIFICATIONS", onClick = onBack, modifier = Modifier.padding(bottom = 8.dp))
    }
}
