package com.gostupid.launcher.settings

import android.net.wifi.WifiManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.MobileStackShell
import com.gostupid.launcher.Section
import com.gostupid.launcher.SignalBars
import com.gostupid.launcher.TopLine
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.paper.Hairline
import com.gostupid.launcher.paper.LabelField
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.PaperCard
import com.gostupid.launcher.paper.Table
import com.gostupid.launcher.system.Security
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.system.WifiNetwork
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.underTopLine
import kotlinx.coroutines.delay

@Composable
fun WifiScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val wifi = remember { Wifi(context) }
    val (tick, refresh) = rememberRefresh(3_000)
    var joining by remember { mutableStateOf<WifiNetwork?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    SystemBroadcast(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION) { refresh() }
    LaunchedEffect(Unit) {
        while (true) {
            wifi.scan()
            delay(20_000)
        }
    }

    fun join(network: WifiNetwork, password: String?) {
        message = if (wifi.connect(network, password)) "Connecting to ${network.ssid}…"
        else "Couldn't join ${network.ssid}. Joining networks needs the lockdown (device owner) to be active."
        joining = null
        refresh()
    }

    key(tick) {
        MobileStackShell(
            title = "Wi-Fi",
            onBack = onBack,
            content = {
                WifiList(
                    enabled = wifi.enabled,
                    networks = if (wifi.enabled) wifi.networks() else emptyList(),
                    message = message,
                    onToggle = { on ->
                        if (!wifi.setEnabled(on)) message = "Wi-Fi control needs the lockdown (device owner) to be active."
                        refresh()
                    },
                    onJoin = { n -> if (n.saved || n.security == Security.Open) join(n, null) else joining = n },
                    onForget = { n -> wifi.forget(n.ssid); message = "Forgot ${n.ssid}"; refresh() },
                )
            },
        )
    }
    joining?.let { network ->
        PasswordSheet(network, onJoin = { join(network, it) }, onCancel = { joining = null })
    }
}

@Composable
fun WifiList(
    enabled: Boolean,
    networks: List<WifiNetwork>,
    message: String?,
    onToggle: (Boolean) -> Unit,
    onJoin: (WifiNetwork) -> Unit,
    onForget: (WifiNetwork) -> Unit,
) {
    var expanded by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Toggle(
            label = "Wi-Fi",
            checked = enabled,
            onCheckedChange = onToggle,
            style = ToggleStyle.Switch,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), modifier = Modifier.padding(vertical = 6.dp)) }
        if (!enabled) return@Column
        val (known, other) = networks.partition { it.saved || it.connected }
        if (known.isNotEmpty()) Section("Saved")
        known.forEach { n ->
            NetworkRow(n, n.ssid == expanded) { expanded = if (expanded == n.ssid) null else n.ssid }
            if (n.ssid == expanded) {
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!n.connected) TextAction("Connect", { onJoin(n) })
                    TextAction("Forget", { onForget(n); expanded = null })
                }
            }
        }
        Section(if (networks.isEmpty()) "Searching for networks…" else "Available")
        other.forEach { n -> NetworkRow(n, false) { onJoin(n) } }
    }
}

@Composable
private fun NetworkRow(network: WifiNetwork, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignalBars(network.level)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(network.ssid, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (network.connected) Text("CONNECTED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface))
            else if (network.security == Security.Enterprise) Text("ENTERPRISE · NOT SUPPORTED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
        }
        if (network.security != Security.Open) Icon(Icons.Filled.Lock, "Secured", tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(14.dp))
    }
}

/** What a network's security is called on its card. */
fun securityWords(security: Security): String = when (security) {
    Security.Open -> "open"
    Security.Wpa -> "WPA"
    Security.Wpa3 -> "WPA3"
    Security.Enterprise -> "enterprise"
}

/** How strong a signal of [level] (0 to 4 bars) is, in a word. */
fun signalWords(level: Int): String = when (level.coerceIn(0, 4)) {
    4 -> "strong"
    3 -> "good"
    2 -> "fair"
    1 -> "weak"
    else -> "very weak"
}

/**
 * Joining a network that needs a password: a card with its name and what is truly known of it (its
 * security, and its signal in bars and a word; the phone's list does not say its band, so neither does
 * this), the password in a field whose label lifts into its edge, and JOIN and CANCEL. JOIN joins only with
 * a password of eight or more, as before. The password goes to [onJoin] and nowhere else.
 */
@Composable
fun PasswordSheet(network: WifiNetwork, onJoin: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val ready = password.length >= 8
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { onCancel() }

    Column(Modifier.fillMaxSize().background(Paper.Ground).underTopLine().imePadding().verticalScroll(rememberScrollState())) {
        TopLine("wi-fi", onCancel)
        PaperCard(Modifier.padding(horizontal = 16.dp)) {
            CardHeader("wi-fi", "new network")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(network.ssid, style = Paper.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("needs a password", style = Paper.Sub)
            }
            Hairline()
            Table(
                listOf(
                    Field("security", securityWords(network.security)),
                    Field("signal") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Bars(network.level)
                            Text(signalWords(network.level).uppercase(), style = Paper.Cell)
                        }
                    },
                ),
            )
        }
        LabelField(
            password, { password = it }, "Password", Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp), secret = true, focus = focus,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (ready) onJoin(password) }),
        )
        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            WordAction("JOIN", color = if (ready) Paper.Ink else Paper.Grey, underlined = true) { if (ready) onJoin(password) }
            WordAction("CANCEL", underlined = true, onClick = onCancel)
        }
        if (password.isNotEmpty() && !ready) {
            Text("Wi-Fi passwords are at least 8 characters", style = Paper.Sub.copy(fontSize = 13.sp, lineHeight = 18.sp), modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp))
        }
    }
}

/** A signal as four bars, 5 to 14 high, solid up to [level] and faint after. */
@Composable
private fun Bars(level: Int) {
    Canvas(Modifier.size(width = 21.dp, height = 14.dp)) {
        for (i in 0 until 4) {
            val h = (5 + 3 * i).dp.toPx()
            val x = (i * 6).dp.toPx()
            drawRoundRect(Paper.Ink.copy(alpha = if (i < level) 1f else .3f), Offset(x, size.height - h), Size(3.dp.toPx(), h), CornerRadius(1.5.dp.toPx()))
        }
    }
}
