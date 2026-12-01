package com.gostupid.launcher.settings

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.LightOSComponents.Toggle
import com.gostupid.launcher.LightOSComponents.ToggleStyle
import com.gostupid.launcher.ScreenShells.MobileStackShell
import com.gostupid.launcher.ScreenShells.Section
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Bluetooth.Companion.toBt
import com.gostupid.launcher.system.BtDevice

@Composable
fun BluetoothScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val bt = remember { Bluetooth(context) }
    val (tick, refresh) = rememberRefresh(3_000)
    var found by remember { mutableStateOf(emptyList<BtDevice>()) }
    var scanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) { onDispose { bt.stopDiscovery(); bt.close() } }
    SystemBroadcast(
        BluetoothDevice.ACTION_FOUND,
        BluetoothDevice.ACTION_BOND_STATE_CHANGED,
        BluetoothAdapter.ACTION_STATE_CHANGED,
        BluetoothAdapter.ACTION_DISCOVERY_FINISHED,
    ) { intent ->
        when (intent.action) {
            BluetoothDevice.ACTION_FOUND -> {
                val device = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                device?.toBt(paired = false)?.let { d ->
                    if (d.name != d.address && found.none { it.address == d.address }) found = found + d
                }
            }
            BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> scanning = false
        }
        refresh()
    }

    key(tick) {
        val paired = if (bt.enabled) bt.paired() else emptyList()
        MobileStackShell(
            title = "Bluetooth",
            onBack = onBack,
            content = {
                BluetoothList(
                    available = bt.available,
                    enabled = bt.enabled,
                    paired = paired,
                    found = found.filter { f -> paired.none { it.address == f.address } },
                    scanning = scanning,
                    message = message,
                    onToggle = { on ->
                        if (!bt.setEnabled(on)) message = "Bluetooth control needs the lockdown (device owner) to be active."
                        refresh()
                    },
                    onScan = { found = emptyList(); scanning = true; bt.startDiscovery() },
                    onPair = { d ->
                        bt.stopDiscovery()
                        message = if (bt.pair(d.address)) "Pairing with ${d.name}… confirm on the device if asked." else "Couldn't pair with ${d.name}"
                    },
                )
            },
        )
    }
}

@Composable
fun BluetoothList(
    available: Boolean,
    enabled: Boolean,
    paired: List<BtDevice>,
    found: List<BtDevice>,
    scanning: Boolean,
    message: String?,
    onToggle: (Boolean) -> Unit,
    onScan: () -> Unit,
    onPair: (BtDevice) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        if (!available) {
            Text("This phone has no Bluetooth.", style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Toggle(
            label = "Bluetooth",
            checked = enabled,
            onCheckedChange = onToggle,
            style = ToggleStyle.Switch,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), modifier = Modifier.padding(vertical = 6.dp)) }
        if (!enabled) return@Column

        if (paired.isNotEmpty()) Section("Paired devices")
        paired.forEach { DeviceRow(it, null) }

        Row(verticalAlignment = Alignment.Bottom) {
            Section(if (scanning) "Searching…" else "Other devices")
            Spacer(Modifier.weight(1f))
            if (!scanning) TextAction("Scan", onScan, Modifier.padding(bottom = 4.dp))
        }
        found.forEach { d -> DeviceRow(d) { onPair(d) } }
        if (found.isEmpty() && !scanning) {
            Text("Put your headphones or speaker in pairing mode, then tap SCAN.", style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}

@Composable
private fun DeviceRow(device: BtDevice, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(device.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(device.kind.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            when {
                device.connected -> "Connected"
                device.paired -> "Paired"
                else -> "Pair"
            },
            style = MaterialTheme.typography.bodySmall.copy(color = if (device.connected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}