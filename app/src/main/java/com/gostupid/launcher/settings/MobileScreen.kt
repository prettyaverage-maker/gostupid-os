package com.gostupid.launcher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.LightOSComponents.Toggle
import com.gostupid.launcher.LightOSComponents.ToggleStyle
import com.gostupid.launcher.ScreenShells.MobileStackShell
import com.gostupid.launcher.ScreenShells.Section
import com.gostupid.launcher.ScreenShells.SettingRow
import com.gostupid.launcher.ScreenShells.SignalBars
import com.gostupid.launcher.system.Airplane
import com.gostupid.launcher.system.MobileData
import com.gostupid.launcher.system.MobileInfo
import com.gostupid.launcher.system.mobileInfo

@Composable
fun MobileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val (tick, _) = rememberRefresh(3_000)
    key(tick) {
        val canSwitch = Airplane.canSet(context) && MobileData.canSet(context)
        MobileStackShell(
            title = "Mobile network",
            onBack = onBack,
            content = {
                MobileDetails(
                    mobileInfo(context),
                    airplane = Airplane.isOn(context),
                    canSwitch = canSwitch,
                    onAirplane = { Airplane.set(context, it) },
                    onData = { MobileData.set(context, it) },
                )
            },
        )
    }
}

@Composable
fun MobileDetails(
    info: MobileInfo,
    airplane: Boolean = false,
    canSwitch: Boolean = false,
    onAirplane: (Boolean) -> Unit = {},
    onData: (Boolean) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        SettingRow("Carrier", info.carrier)
        SettingRow("Network", info.network)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Signal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            SignalBars(info.bars)
        }
        if (canSwitch) {
            Toggle(
                label = "Airplane mode",
                checked = airplane,
                onCheckedChange = onAirplane,
                style = ToggleStyle.Switch,
            )
            Toggle(
                label = "Mobile data",
                checked = info.dataOn,
                onCheckedChange = onData,
                style = ToggleStyle.Switch,
            )
        } else {
            SettingRow("Airplane mode", if (airplane) "On" else "Off")
            SettingRow("Mobile data", if (info.dataOn) "On" else "Off")
        }
        SettingRow("Roaming", if (info.roaming) "Yes" else "No")
        if (!canSwitch) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Airplane mode and mobile data switch from here on GoStupidOS, where GoStupid is part of the system.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
        }
    }
}