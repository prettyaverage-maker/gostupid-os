package com.gostupid.launcher.settings

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.delay
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle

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

private val RowInk = androidx.compose.ui.graphics.Color(0xFFF4F4F4)
private val RowMuted = androidx.compose.ui.graphics.Color(0xFF8C8C8C)
private val RowLabel = androidx.compose.ui.text.TextStyle(fontFamily = com.gostupid.launcher.Outfit, fontSize = 21.sp, color = RowInk)
private val RowSmall = androidx.compose.ui.text.TextStyle(fontFamily = com.gostupid.launcher.Mono, fontSize = 11.sp, color = RowMuted)

/** A setting: its name, an optional line of explanation, and its current state as a word on the right. */
@Composable
fun SettingRow(
    label: String,
    value: String,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = RowLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = RowSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
        }
        if (value.isNotEmpty()) {
            androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
            Text(value.uppercase(), style = RowSmall.copy(color = RowInk, letterSpacing = 1.sp), maxLines = 1)
        }
    }
}

/** A setting that's on or off: the state is a word, lit when on. */
@Composable
fun ToggleRow(
    label: String,
    on: Boolean,
    detail: String? = null,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onToggle(!on) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = RowLabel.copy(color = if (on) RowInk else androidx.compose.ui.graphics.Color(0xFF9A9A9A)))
            detail?.let { Text(it, style = RowSmall, modifier = Modifier.padding(top = 2.dp)) }
        }
        Text(if (on) "ON" else "OFF", style = RowSmall.copy(color = if (on) RowInk else RowMuted, letterSpacing = 1.sp))
    }
}

/** A small typewriter label over a group of settings. */
@Composable
fun Section(text: String) {
    Text(
        text.uppercase(),
        style = RowSmall.copy(letterSpacing = 1.4.sp),
        modifier = Modifier.padding(top = 22.dp, bottom = 4.dp),
    )
}

/** Four ascending bars, filled up to [level] (0–4). */
@Composable
fun SignalBars(level: Int) {
    val colors = MaterialTheme.colorScheme

    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        (1..4).forEach { bar ->
            Box(
                Modifier.width(3.dp).height((3 + bar * 3).dp).clip(RoundedCornerShape(1.dp))
                    .background(if (bar <= level) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f))
            )
        }
    }
}

/** A small action in words, like RESCAN or FORGET. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = RowSmall.copy(color = RowInk, fontSize = 12.sp, letterSpacing = 1.2.sp),
        modifier = modifier
            .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
    )
}
