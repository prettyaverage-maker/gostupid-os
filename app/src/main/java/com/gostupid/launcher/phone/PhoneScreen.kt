package com.gostupid.launcher.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.together.ListRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.TogetherLayout
import com.gostupid.launcher.together.Word
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phone, keypad first. The pad dials and searches at once: digits also spell names, so 6-2-9 finds
 * Maya. The best matches sit just above the pad; with nothing typed they are your recent calls.
 */
@Composable
fun PhoneScreen() {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf("") }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }

    LaunchedEffect(Router.pending) { Router.take<Route.Dial>()?.let { number = it.number } }
    // Again whenever a call starts or ends, so the one you just made is on top.
    LaunchedEffect(CallManager.version) { recents = withContext(Dispatchers.IO) { runCatching { recentCalls(context, 60) }.getOrDefault(emptyList()) } }
    LaunchedEffect(Unit) { contacts = withContext(Dispatchers.IO) { runCatching { ContactsRepository(context).all() }.getOrDefault(emptyList()) } }

    PhonePad(
        number = number,
        onNumber = { number = it },
        matches = remember(number, recents, contacts) { dialMatches(number, contacts, recents) },
        onCall = { placeCall(context, it); number = "" },
        onText = { Router.go(Route.Conversation(it)); TogetherLayout.wanted = Word.Messages },
        hint = { if (!remember { isDefaultDialer(context) }) DefaultAppHint("phone", "android.app.role.DIALER") },
    )
}

private val keys = listOf(
    listOf('1' to "", '2' to "ABC", '3' to "DEF"),
    listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
    listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
    listOf('*' to "", '0' to "+", '#' to ""),
)

/** The keypad and what it has found, without the phone behind it, so tests can show it. */
@Composable
fun PhonePad(
    number: String, onNumber: (String) -> Unit, matches: List<DialMatch>,
    onCall: (String) -> Unit, onText: (String) -> Unit = {}, hint: @Composable () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val target = callTarget(number, matches)
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 6.dp)) {
        hint()
        // Nearest the pad is the best match, so it's the shortest reach.
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(matches, key = { it.number + it.name }) { m ->
                ListRow(m.name, m.meta, dot = m.missed, onHold = { onText(m.number) }, modifier = Modifier.testTag("match-${m.name}")) { onCall(m.number) }
            }
            if (matches.isEmpty() && number.isEmpty()) item { Text("No calls yet", style = Look.Meta, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        Text(
            number.ifEmpty { " " }, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = if (number.length > 14) 26.sp else 34.sp, letterSpacing = .6.sp, color = Look.Ink),
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 6.dp).testTag("dialled"),
        )
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (digit, letters) ->
                    PadKey(digit, letters, Modifier.weight(1f),
                        onHold = { if (digit == '0') { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onNumber("$number+") } },
                    ) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onNumber(number + digit) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            DeleteWord(enabled = number.isNotEmpty(), onDelete = { onNumber(number.dropLast(1)) }, onClear = { onNumber("") })
            Spacer(Modifier.weight(1f))
            val label = when {
                target != null && target.byName -> "CALL ${target.name.substringBefore(' ').uppercase()} →"
                else -> "CALL →"
            }
            WordAction(label, color = if (target == null) Look.Ghost else Look.Ink, underlined = target != null, enabled = target != null, modifier = Modifier.testTag("call")) {
                target?.let { onCall(it.number) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PadKey(digit: Char, letters: String, modifier: Modifier, onHold: () -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Column(
        modifier.height(60.dp).combinedClickable(interactionSource = source, indication = null, onLongClick = onHold, onClick = onClick).testTag("key-$digit"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$digit", style = TextStyle(fontFamily = Outfit, fontSize = 28.sp, color = if (pressed) Look.Muted else Look.Ink), modifier = Modifier.padding(top = 5.dp))
        Text(letters, style = TextStyle(fontFamily = Mono, fontSize = 9.sp, letterSpacing = 1.8.sp, color = Look.Muted))
    }
}

/** DELETE takes one digit; held, it clears the lot. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeleteWord(enabled: Boolean, onDelete: () -> Unit, onClear: () -> Unit) {
    Box(
        Modifier.combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onLongClick = onClear, onClick = onDelete)
            .padding(vertical = 10.dp).testTag("delete"),
    ) { Text("DELETE", style = Look.Action.copy(color = if (enabled) Look.Muted else Look.Ghost)) }
}

/**
 * One quiet line, shown only until GoStupid is the phone's phone (or messaging) app. Android refuses
 * these roles to an app that didn't come from an app store until its owner allows it by hand, so after a
 * refusal the line says where that switch is.
 */
@Composable
fun DefaultAppHint(what: String, role: String) {
    val context = LocalContext.current
    var held by remember { mutableStateOf(com.gostupid.launcher.system.Roles.held(context, role)) }
    var refused by remember { mutableStateOf(false) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        held = com.gostupid.launcher.system.Roles.held(context, role)
        refused = !held
    }
    if (held) return
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text("GoStupid isn't your $what app yet, so it can't show everything here.", style = Look.Meta.copy(fontSize = 12.sp, lineHeight = 17.sp))
        WordAction("MAKE IT THE $what APP →".uppercase(), underlined = true) {
            runCatching { ask.launch(context.getSystemService(android.app.role.RoleManager::class.java).createRequestRoleIntent(role)) }
        }
        if (refused && !com.gostupid.launcher.Product.WHOLE_PHONE) {
            Text("If Android said no: it holds this back from apps that didn't come from a store. In GoStupid's app page tap ⋮ at the top right, then Allow restricted settings, and try again.",
                style = Look.Meta.copy(fontSize = 12.sp, lineHeight = 17.sp), modifier = Modifier.padding(top = 4.dp))
            WordAction("OPEN GOSTUPID'S APP PAGE →", color = Look.Muted, modifier = Modifier.testTag("app-page")) {
                runCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }
}
