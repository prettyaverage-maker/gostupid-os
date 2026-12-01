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

/** Setting row with label, value, optional detail, and chevron for navigation. */
@Composable
fun SettingRow(
    label: String,
    value: String,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                androidx.compose.foundation.layout.Spacer(Modifier.height(2.dp))
                Text(it, style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        if (onClick != null) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Setting row with a toggle switch. */
@Composable
fun ToggleRow(
    label: String,
    on: Boolean,
    detail: String? = null,
    onToggle: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onToggle(!on) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant)) }
        }
        Toggle(
            checked = on,
            onCheckedChange = onToggle,
            style = ToggleStyle.Switch,
        )
    }
}

/** Section header. */
@Composable
fun Section(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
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

/** Text action button. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge.copy(color = colors.primary, fontSize = 11.sp),
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(colors.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Settings → Lock screen & widgets: choose what the lock screen shows. */
@Composable
fun LockWidgetsScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { LockWidgets.load(context) }
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
    ) {
        ToggleRow("Live market data", LockWidgets.markets, detail = "Index levels, your watchlist and portfolio") { LockWidgets.set(context, "markets", it) }
        ToggleRow("Weather", LockWidgets.weather, detail = "Temperature next to the date") { LockWidgets.set(context, "weather", it) }
        ToggleRow("Unread messages", LockWidgets.messages, detail = "A count under the clock") { LockWidgets.set(context, "messages", it) }
        ToggleRow("Now playing", LockWidgets.music, detail = "Song and play controls") { LockWidgets.set(context, "music", it) }
    }
}
