package com.gostupid.launcher

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.finance.MarketsStore
import com.gostupid.launcher.settings.SettingRow
import com.gostupid.launcher.settings.SystemPages
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.system.mobileInfo

@Composable
fun SettingsScreen(
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    status: Status,
    open: (Screen) -> Unit,
) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()
    val wifi = remember { Wifi(context) }
    val bluetooth = remember { Bluetooth(context) }
    DisposableEffect(Unit) { onDispose { bluetooth.close() } }

    MobileTabShell(
        currentTab = currentTab,
        onTabSelect = onTabSelect,
        status = status,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
            ) {
                key(tick) {
                    SettingsSection("Connectivity") {
                        SettingRow("Wi-Fi", when {
                            !wifi.enabled -> "Off"
                            else -> wifi.connectedSsid ?: "On"
                        }) { open(Screen.Wifi) }

                        SettingRow("Bluetooth", when {
                            !bluetooth.enabled -> "Off"
                            bluetooth.connectedCount() > 0 -> "${bluetooth.connectedCount()} connected"
                            else -> "On"
                        }) { open(Screen.Bluetooth) }

                        val mobile = mobileInfo(context)
                        SettingRow("Mobile Network", if (mobile.simReady) "${mobile.carrier} · ${mobile.network}" else "No SIM") { open(Screen.Mobile) }
                    }

                    SettingsSection("Network") {
                        SystemPages.network.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    SettingsSection("Layout") {
                        com.gostupid.launcher.together.TogetherLayout.load(context)
                        SettingRow(
                            "Home layout",
                            if (com.gostupid.launcher.together.TogetherLayout.on) "Together (prototype)" else "Classic",
                            detail = "Tap to switch. Together: say it, what needs you, and five words",
                        ) {
                            com.gostupid.launcher.together.TogetherLayout.setOn(context, !com.gostupid.launcher.together.TogetherLayout.on)
                        }
                    }

                    if (com.gostupid.launcher.together.TogetherLayout.on) SettingsSection("Unlock") {
                        com.gostupid.launcher.lock.DirectUnlock.load(context)
                        val direct = com.gostupid.launcher.lock.DirectUnlock
                        SettingRow(
                            "Fingerprint on the ring",
                            when { direct.unsafe -> "Off (safety)"; direct.enabled -> "Direct"; else -> "Android prompt" },
                            detail = when {
                                direct.unsafe -> "Turned itself off because the phone didn't lock. Tap to try again"
                                direct.enabled -> "Your finger on the ring unlocks straight away. Tap for Android's prompt instead"
                                else -> "Touching the ring brings up Android's fingerprint and PIN. Tap for direct"
                            },
                        ) { direct.setEnabled(context, direct.unsafe || !direct.enabled) }
                        if (direct.active) SettingRow("Direct unlock status", "", detail = direct.status(context)) { refresh() }
                        com.gostupid.launcher.lock.LiftToWake.load(context)
                        SettingRow(
                            "Lift to wake",
                            if (com.gostupid.launcher.lock.LiftToWake.enabled) "On" else "Off",
                            detail = com.gostupid.launcher.lock.LiftToWake.describe(context),
                        ) { com.gostupid.launcher.lock.LiftToWake.setEnabled(context, !com.gostupid.launcher.lock.LiftToWake.enabled) }
                    }

                    SettingsSection("Display & Sound") {
                        SettingRow("Display & Brightness", if (Brightness.auto(context)) "Auto" else "${Brightness.percent(context)}%") {
                            open(Screen.Display)
                        }

                        SettingRow("Sound & Haptics", Sound.mode(context).label, detail = "Tap to change") {
                            Sound.cycle(context)
                            refresh()
                        }
                        SystemPages.sound.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                        SettingRow("Lock screen & widgets", "", detail = "What shows when the phone is locked") { open(Screen.LockWidgets) }
                    }

                    SettingsSection("Security") {
                        SystemPages.security.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    SettingsSection("Phone") {
                        SystemPages.device.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    SettingsSection("System") {
                        SystemPages.system.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    SettingsSection("Data & Storage") {
                        val markets = remember(tick) { MarketsStore(context) }
                        SettingRow("Markets", "${markets.watchlist.size} watching · ${markets.holdings.size} held") { open(Screen.Markets) }
                        SettingRow("Free space", storageSummary())
                        SettingRow("GoStupid version", deviceSummary(context))
                    }
                }
            }
        },
    )
}

private fun storageSummary(): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    if (stat.totalBytes == 0L) return "—"
    return "${stat.availableBytes * 100 / stat.totalBytes}% Free"
}

private fun deviceSummary(context: Context): String {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    return "OS $version · A${Build.VERSION.RELEASE}"
}

@Composable
fun DisplayScreen(
    onBack: () -> Unit,
    status: Status,
) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()

    // Extract battery level from status string (e.g., "85%" -> 85)
    val batteryLevel = status.battery.removeSuffix("%").toIntOrNull() ?: 85

    if (!Brightness.canWrite(context)) {
        MobileStackShell(
            title = "Display & Brightness",
            batteryLevel = batteryLevel,
            isCharging = false,
            onBack = onBack,
            content = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Brightness control needs a one-time permission.", style = MaterialTheme.typography.bodyLarge)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                    Text(
                        "adb shell appops set com.gostupid.launcher WRITE_SETTINGS allow",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    )
                }
            },
        )
        return
    }

    key(tick) {
        val auto = Brightness.auto(context)
        val percent = Brightness.percent(context)

        MobileStackShell(
            title = "Display & Brightness",
            batteryLevel = batteryLevel,
            isCharging = false,
            onBack = onBack,
            content = {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

                    Text(
                        if (auto) "AUTO" else "$percent%",
                        style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StepButton("−") { Brightness.setPercent(context, percent - 10); refresh() }
                        StepButton("+") { Brightness.setPercent(context, percent + 10); refresh() }
                    }

                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

                    SettingRow("Automatic Brightness", if (auto) "On" else "Off") {
                        Brightness.setAuto(context, !auto)
                        refresh()
                    }

                    androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
                }
            },
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
        textAlign = TextAlign.Center,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 32.dp, vertical = 8.dp),
    )
}

@Composable
fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        content()
    }
}