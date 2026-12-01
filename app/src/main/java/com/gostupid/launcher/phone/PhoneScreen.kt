package com.gostupid.launcher.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.gostupid.launcher.ui.PillButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Chip
import com.gostupid.launcher.KeypadKey
import com.gostupid.launcher.KeypadKeyStyle
import com.gostupid.launcher.ToolCard
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.contacts.ContactsBrowser
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PhoneTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Recents("Recents", Icons.Filled.History),
    Contacts("Contacts", Icons.Filled.Person),
    Keypad("Keypad", Icons.Filled.Dialpad),
}

@Composable
fun PhoneScreen(startTab: PhoneTab = PhoneTab.Recents) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var number by rememberSaveable { mutableStateOf("") }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    val call = { n: String -> placeCall(context, n) }

    LaunchedEffect(Router.pending) {
        Router.take<Route.Dial>()?.let { number = it.number; tab = PhoneTab.Keypad }
    }
    LaunchedEffect(tab) { if (tab == PhoneTab.Recents) recents = withContext(Dispatchers.IO) { recentCalls(context) } }

    MobileBlankShell(
        immersive = true,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!remember { isDefaultDialer(context) }) DefaultAppHint("phone", "android.app.role.DIALER")

                // Tab bar using Chip component
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhoneTab.entries.forEach { t ->
                        Chip(
                            label = t.label,
                            icon = t.icon,
                            selected = t == tab,
                            onClick = { tab = t },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Tab content
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        PhoneTab.Recents -> RecentsList(recents, call, onMessage = { Router.go(Route.Conversation(it)) })
                        PhoneTab.Contacts -> ContactsBrowser(onCall = call, onMessage = { Router.go(Route.Conversation(it)) })
                        PhoneTab.Keypad -> Keypad(number, { number = it }, { call(number) })
                    }
                }
            }
        },
    )
}

@Composable
fun DefaultAppHint(what: String, role: String) {
    val colors = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    var held by remember { androidx.compose.runtime.mutableStateOf(com.gostupid.launcher.system.Roles.held(context, role)) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        held = com.gostupid.launcher.system.Roles.held(context, role)
    }
    if (held) return

    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainer)
            .padding(16.dp)
    ) {
        Text(
            "GoStupid isn't your $what app yet, so calls and texts can't show their screens.",
            style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant, fontSize = 13.sp),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        PillButton("Make default", null, {
            runCatching {
                val rm = context.getSystemService(android.app.role.RoleManager::class.java)
                ask.launch(rm.createRequestRoleIntent(role))
            }
        }, filled = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun RecentsList(recents: List<RecentCall>, onCall: (String) -> Unit, onMessage: (String) -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    var asking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<RecentCall?>(null) }

    if (recents.isEmpty()) {
        Text("No recent calls", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(recents) { r ->
            ToolCard(
                label = r.name ?: r.number.ifBlank { "Unknown" },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            when (r.kind) {
                                CallKind.Incoming -> Icons.AutoMirrored.Filled.CallReceived
                                CallKind.Outgoing -> Icons.AutoMirrored.Filled.CallMade
                                CallKind.Missed -> Icons.AutoMirrored.Filled.CallMissed
                            },
                            r.kind.name,
                            tint = if (r.kind == CallKind.Missed) colors.onSurface else colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Text(shortTime(r.date), style = MaterialTheme.typography.bodySmall)
                    }
                },
                onClick = { if (r.number.isNotBlank()) asking = r },
            )
        }
    }
    asking?.let { r ->
        com.gostupid.launcher.ui.ContactActionSheet(
            name = r.name ?: r.number, number = r.number,
            onCall = { onCall(r.number) }, onMessage = { onMessage(r.number) },
            onDismiss = { asking = null },
        )
    }
}

private val keys = listOf(
    listOf('1' to "", '2' to "ABC", '3' to "DEF"),
    listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
    listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
    listOf('*' to "", '0' to "+", '#' to ""),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Keypad(number: String, onNumber: (String) -> Unit, onCall: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

        // Number display
        Text(
            text = number.ifEmpty { " " },
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = if (number.length > 11) 36.sp else 48.sp,
            ),
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        // Keypad grid
        keys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                row.forEach { (digit, letters) ->
                    KeypadKey(
                        digit = digit,
                        letters = letters,
                        onClick = { onNumber(number + digit) },
                        onLongClick = { onNumber(number + if (digit == '0') '+' else digit) },
                        style = KeypadKeyStyle.Default,
                        size = 72.dp,
                    )
                }
            }
        }

        // Call / Delete row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Empty spacer
            Box(Modifier.size(72.dp))

            // Call button
            KeypadKey(
                digit = '☎',
                onClick = onCall,
                style = KeypadKeyStyle.Accent,
                size = 72.dp,
            )

            // Delete button
            KeypadKey(
                digit = '⌫',
                onClick = { onNumber(number.dropLast(1)) },
                onLongClick = { onNumber("") },
                style = KeypadKeyStyle.Delete,
                size = 60.dp,
            )
        }
    }
}