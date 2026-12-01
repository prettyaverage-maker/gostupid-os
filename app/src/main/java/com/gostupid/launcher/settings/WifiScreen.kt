package com.gostupid.launcher.settings

import android.net.wifi.WifiManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.LightOSComponents.Toggle
import com.gostupid.launcher.LightOSComponents.ToggleStyle
import com.gostupid.launcher.ScreenShells.MobileStackShell
import com.gostupid.launcher.ScreenShells.Section
import com.gostupid.launcher.ScreenShells.SignalBars
import com.gostupid.launcher.system.Security
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.system.WifiNetwork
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

@Composable
fun PasswordSheet(network: WifiNetwork, onJoin: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Text("Join", style = MaterialTheme.typography.labelSmall)
            Text(network.ssid, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp))
            Spacer(Modifier.height(28.dp))
            Text("PASSWORD", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)).padding(14.dp)) {
                BasicTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextAction(if (show) "Hide" else "Show", { show = !show })
                Spacer(Modifier.weight(1f))
                TextAction("Cancel", onCancel)
                TextAction("Join", { if (password.length >= 8) onJoin(password) })
            }
            if (password.isNotEmpty() && password.length < 8) {
                Spacer(Modifier.height(10.dp))
                Text("Wi-Fi passwords are at least 8 characters", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp))
            }
        }
    }
}