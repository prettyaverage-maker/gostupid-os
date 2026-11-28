package com.gostupid.launcher

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Bumps every [periodMs] (and on demand) so screens re-read system values. */
@Composable
private fun rememberRefresh(periodMs: Long = 2_000): Pair<Int, () -> Unit> {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(periodMs)
            tick++
        }
    }
    return tick to { tick++ }
}

@Composable
fun SettingsScreen(open: (Screen) -> Unit) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()

    Column(Modifier.fillMaxSize().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(Space.rowGap)) {
        key(tick) {
            SettingRow("Wi-Fi & Bluetooth", connectivitySummary(context)) {
                if (!toggleWifi(context)) {
                    Toast.makeText(context, "Wi-Fi control needs the lockdown to be active", Toast.LENGTH_SHORT).show()
                }
                refresh()
            }
            SettingRow("Display & Brightness", brightnessSummary(context)) { open(Screen.Display) }
            SettingRow("Sound & Haptics", ringerSummary(context)) {
                cycleRinger(context)
                refresh()
            }
            SettingRow("Storage", storageSummary())
            SettingRow("Device Info", deviceSummary(context))
        }
    }
}

@Composable
private fun SettingRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.row)
        Text(value, style = Type.value)
    }
}

private fun connectivitySummary(context: Context): String {
    val wifi = context.getSystemService(WifiManager::class.java)
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val onWifi = cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val wifiText = when {
        onWifi -> "Connected"
        wifi.isWifiEnabled -> "Wi-Fi on"
        else -> "Wi-Fi off"
    }
    val bt = try {
        context.getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true
    } catch (e: SecurityException) {
        false
    }
    return if (bt) "$wifiText · BT" else wifiText
}

@Suppress("DEPRECATION")
private fun toggleWifi(context: Context): Boolean {
    val wifi = context.getSystemService(WifiManager::class.java)
    return wifi.setWifiEnabled(!wifi.isWifiEnabled)
}

private fun brightnessSummary(context: Context): String {
    val resolver = context.contentResolver
    val auto = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    return if (auto) "Auto" else "${brightnessPercent(context)}%"
}

private fun brightnessPercent(context: Context): Int =
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255

private fun ringerSummary(context: Context): String =
    when (context.getSystemService(AudioManager::class.java).ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> "Silent"
        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
        else -> "Ring"
    }

private fun cycleRinger(context: Context) {
    val audio = context.getSystemService(AudioManager::class.java)
    val canSilence = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    audio.ringerMode = when (audio.ringerMode) {
        AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
        AudioManager.RINGER_MODE_VIBRATE -> if (canSilence) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
        else -> AudioManager.RINGER_MODE_NORMAL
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

    if (!Settings.System.canWrite(context)) {
        Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
            Text("Brightness control needs a one-time permission. Run this from your PC:", style = Type.body)
            Spacer(Modifier.height(20.dp))
            Text("adb shell appops set com.gostupid.launcher WRITE_SETTINGS allow", style = Type.value.copy(color = Colors.text))
        }
        return
    }

    val resolver = context.contentResolver
    key(tick) {
        val auto = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val percent = brightnessPercent(context)

        fun setPercent(value: Int) {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(2, 100) * 255 / 100)
            refresh()
        }

        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Text(if (auto) "AUTO" else "$percent%", style = Type.big)
            Spacer(Modifier.height(40.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StepButton("−") { setPercent(percent - 10) }
                StepButton("+") { setPercent(percent + 10) }
            }
            Spacer(Modifier.weight(1f))
            SettingRow("Automatic brightness", if (auto) "On" else "Off") {
                Settings.System.putInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                )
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
