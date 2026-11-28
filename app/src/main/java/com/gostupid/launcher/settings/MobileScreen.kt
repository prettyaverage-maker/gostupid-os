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
import com.gostupid.launcher.system.MobileInfo
import com.gostupid.launcher.system.mobileInfo

@Composable
fun MobileScreen() {
    val context = LocalContext.current
    val (tick, _) = rememberRefresh(3_000)
    key(tick) { MobileDetails(mobileInfo(context)) }
}

@Composable
fun MobileDetails(info: MobileInfo) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        SettingRow("Carrier", info.carrier)
        SettingRow("Network", info.network)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Signal", style = Type.row, modifier = Modifier.weight(1f))
            SignalBars(info.bars)
        }
        SettingRow("Mobile data", if (info.dataOn) "On" else "Off")
        SettingRow("Roaming", if (info.roaming) "Yes" else "No")
        Spacer(Modifier.height(24.dp))
        Text(
            "Android doesn't let apps switch mobile data or airplane mode, so these are shown here for reference.",
            style = Type.value.copy(fontSize = 12.sp),
        )
    }
}
