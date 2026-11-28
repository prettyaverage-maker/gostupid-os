package com.gostupid.launcher.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.gostupid.launcher.Colors
import com.gostupid.launcher.Type
import kotlinx.coroutines.delay

/** Bumps every [periodMs] (and on demand) so screens re-read system values. */
@Composable
fun rememberRefresh(periodMs: Long = 2_000): Pair<Int, () -> Unit> {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(periodMs)
            tick++
        }
    }
    return tick to { tick++ }
}

/** Listens for system broadcasts while the calling screen is visible. */
@Composable
fun SystemBroadcast(vararg actions: String, onReceive: (Intent) -> Unit) {
    val context = LocalContext.current
    val handler by rememberUpdatedState(onReceive)
    DisposableEffect(*actions) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = handler(intent)
        }
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
}

@Composable
fun SettingRow(label: String, value: String, detail: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Spacer(Modifier.height(2.dp))
                Text(it, style = Type.value.copy(fontSize = 11.sp, color = Colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = Type.value, maxLines = 1)
    }
}

@Composable
fun ToggleRow(label: String, on: Boolean, detail: String? = null, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle(!on) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.row)
            detail?.let { Text(it, style = Type.value.copy(fontSize = 11.sp, color = Colors.faint)) }
        }
        Switch(on)
    }
}

@Composable
fun Switch(on: Boolean) {
    Box(
        Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) Colors.text else Colors.faint.copy(alpha = 0.5f))
            .padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(if (on) Colors.background else Colors.text))
    }
}

@Composable
fun Section(text: String) {
    Text(text.uppercase(), style = Type.label.copy(fontSize = 10.sp), modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
}

/** Four ascending bars, filled up to [level] (0–4). */
@Composable
fun SignalBars(level: Int) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        (1..4).forEach { bar ->
            Box(
                Modifier.width(3.dp).height((3 + bar * 3).dp).clip(RoundedCornerShape(1.dp))
                    .background(if (bar <= level) Colors.text else Colors.faint.copy(alpha = 0.4f))
            )
        }
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = Type.label.copy(color = Colors.text, fontSize = 11.sp),
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(Colors.faint.copy(alpha = 0.25f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
