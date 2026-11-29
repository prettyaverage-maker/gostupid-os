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
import com.gostupid.launcher.Type
import com.gostupid.launcher.system.Airplane
import com.gostupid.launcher.system.MobileData
import com.gostupid.launcher.system.MobileInfo
import com.gostupid.launcher.system.mobileInfo

@Composable
fun MobileScreen() {
    val context = LocalContext.current
    val (tick, _) = rememberRefresh(3_000)
    key(tick) {
        val canSwitch = Airplane.canSet(context) && MobileData.canSet(context)
        MobileDetails(
            mobileInfo(context),
            airplane = Airplane.isOn(context),
            canSwitch = canSwitch,
            onAirplane = { Airplane.set(context, it) },
            onData = { MobileData.set(context, it) },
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
            Text("Signal", style = Type.row, modifier = Modifier.weight(1f))
            SignalBars(info.bars)
        }
        if (canSwitch) {
            ToggleRow("Airplane mode", airplane, onToggle = onAirplane)
            ToggleRow("Mobile data", info.dataOn, onToggle = onData)
        } else {
            SettingRow("Airplane mode", if (airplane) "On" else "Off")
            SettingRow("Mobile data", if (info.dataOn) "On" else "Off")
        }
        SettingRow("Roaming", if (info.roaming) "Yes" else "No")
        if (!canSwitch) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Airplane mode and mobile data switch from here on GoStupidOS, where GoStupid is part of the system.",
                style = Type.value.copy(fontSize = 12.sp),
            )
        }
    }
}
