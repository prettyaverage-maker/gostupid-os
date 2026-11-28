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
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.system.mobileInfo

@Composable
fun SettingsScreen(open: (Screen) -> Unit) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()
    val wifi = remember { Wifi(context) }
    val bluetooth = remember { Bluetooth(context) }
    DisposableEffect(Unit) { onDispose { bluetooth.close() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 16.dp)) {
        key(tick) {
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
            SettingRow("Mobile network", if (mobile.simReady) "${mobile.carrier} · ${mobile.network}" else "No SIM") { open(Screen.Mobile) }
            SettingRow("Display & Brightness", if (Brightness.auto(context)) "Auto" else "${Brightness.percent(context)}%") {
                open(Screen.Display)
            }
            SettingRow("Sound & Haptics", Sound.mode(context).label, detail = "Tap to change") {
                Sound.cycle(context)
                refresh()
            }
            val markets = remember(tick) { MarketsStore(context) }
            SettingRow("Markets", "${markets.watchlist.size} watching · ${markets.holdings.size} held") { open(Screen.Markets) }
            SettingRow("Storage", storageSummary())
            SettingRow("Device Info", deviceSummary(context))
        }
    }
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
fun DisplayScreen() {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()

    if (!Brightness.canWrite(context)) {
        Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
            Text("Brightness control needs a one-time permission. Run this from your PC:", style = Type.body)
            Spacer(Modifier.height(20.dp))
            Text("adb shell appops set com.gostupid.launcher WRITE_SETTINGS allow", style = Type.value.copy(color = Colors.text))
        }
        return
    }

    key(tick) {
        val auto = Brightness.auto(context)
        val percent = Brightness.percent(context)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Text(if (auto) "AUTO" else "$percent%", style = Type.big)
            Spacer(Modifier.height(40.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StepButton("−") { Brightness.setPercent(context, percent - 10); refresh() }
                StepButton("+") { Brightness.setPercent(context, percent + 10); refresh() }
            }
            Spacer(Modifier.weight(1f))
            SettingRow("Automatic brightness", if (auto) "On" else "Off") {
                Brightness.setAuto(context, !auto)
                refresh()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = Type.big.copy(fontSize = 40.sp, color = Colors.secondary),
        textAlign = TextAlign.Center,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 32.dp, vertical = 8.dp),
    )
}
