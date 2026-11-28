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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.gostupid.launcher.Colors
import com.gostupid.launcher.Type
import com.gostupid.launcher.contacts.ContactsBrowser
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PhoneTab(val label: String) { Recents("Recents"), Contacts("Contacts"), Keypad("Keypad") }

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

    Column(Modifier.fillMaxSize()) {
        if (!remember { isDefaultDialer(context) }) DefaultAppHint("phone", "android.app.role.DIALER")
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            PhoneTab.entries.forEach { t ->
                Text(
                    t.label.uppercase(),
                    style = Type.label.copy(fontSize = 11.sp, color = if (t == tab) Colors.text else Colors.faint),
                    modifier = Modifier.clickable { tab = t }.padding(vertical = 8.dp),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                PhoneTab.Recents -> RecentsList(recents, call)
                PhoneTab.Contacts -> ContactsBrowser(onCall = call, onMessage = { Router.go(Route.Conversation(it)) })
                PhoneTab.Keypad -> Keypad(number, { number = it }, { call(number) })
            }
        }
    }
}

@Composable
fun DefaultAppHint(what: String, role: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
        .background(Color(0xFF1B1C1C)).padding(12.dp)) {
        Text("Make GoStupid your $what app once, from your PC:", style = Type.value.copy(fontSize = 12.sp, color = Colors.secondary))
        Spacer(Modifier.height(4.dp))
        Text("adb shell cmd role add-role-holder $role com.gostupid.launcher", style = Type.value.copy(fontSize = 11.sp, color = Colors.text))
    }
}

@Composable
fun RecentsList(recents: List<RecentCall>, onCall: (String) -> Unit) {
    if (recents.isEmpty()) {
        Text("No recent calls", style = Type.value, modifier = Modifier.padding(top = 16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(recents) { r ->
            Row(
                Modifier.fillMaxWidth().clickable { onCall(r.number) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (r.kind) {
                        CallKind.Incoming -> Icons.AutoMirrored.Filled.CallReceived
                        CallKind.Outgoing -> Icons.AutoMirrored.Filled.CallMade
                        CallKind.Missed -> Icons.AutoMirrored.Filled.CallMissed
                    },
                    r.kind.name, tint = if (r.kind == CallKind.Missed) Colors.text else Colors.faint, modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name ?: r.number.ifBlank { "Unknown" }, style = Type.row.copy(fontSize = 19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(r.name?.let { r.number }, if (r.kind == CallKind.Missed) "Missed" else null).joinToString(" · ").uppercase(),
                        style = Type.label.copy(fontSize = 10.sp),
                    )
                }
                Text(shortTime(r.date), style = Type.value.copy(fontSize = 12.sp))
            }
        }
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
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(
            number.ifEmpty { " " },
            style = Type.big.copy(fontSize = if (number.length > 11) 30.sp else 40.sp),
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (digit, letters) ->
                    Column(
                        Modifier.width(88.dp)
                            .combinedClickable(
                                onClick = { onNumber(number + digit) },
                                onLongClick = { onNumber(number + if (digit == '0') '+' else digit) },
                            )
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(digit.toString(), style = Type.big.copy(fontSize = 32.sp))
                        Text(letters, style = Type.label.copy(fontSize = 9.sp))
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(56.dp))
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(Colors.text).clickable(enabled = number.isNotEmpty(), onClick = onCall),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Call, "Call", tint = Color.Black, modifier = Modifier.size(28.dp)) }
            Box(
                Modifier.size(56.dp).combinedClickable(onClick = { onNumber(number.dropLast(1)) }, onLongClick = { onNumber("") }),
                contentAlignment = Alignment.Center,
            ) {
                if (number.isNotEmpty()) Icon(Icons.AutoMirrored.Filled.Backspace, "Delete", tint = Colors.secondary, modifier = Modifier.size(22.dp))
            }
        }
    }
}
