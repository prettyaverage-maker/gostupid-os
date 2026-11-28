package com.gostupid.launcher

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.SoundMode
import com.gostupid.launcher.system.Torch
import com.gostupid.launcher.system.Wifi

data class Tile(val label: String, val detail: String, val icon: ImageVector, val on: Boolean, val tap: () -> Unit, val hold: () -> Unit)

/** The swipe-down menu: live tiles plus brightness. */
@Composable
fun QuickPanel(status: Status, onClose: () -> Unit, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val wifi = remember { Wifi(context) }
    val bluetooth = remember { Bluetooth(context) }
    DisposableEffect(Unit) { onDispose { bluetooth.close() } }
    val (tick, refresh) = rememberRefresh(1_500)
    fun needsOwner() = Toast.makeText(context, "Needs the lockdown (device owner) to be active", Toast.LENGTH_SHORT).show()
    fun go(screen: Screen) { onClose(); open(screen) }

    key(tick) {
        val sound = Sound.mode(context)
        val tiles = listOf(
            Tile("Wi-Fi", if (wifi.enabled) wifi.connectedSsid ?: "On" else "Off", Icons.Filled.Wifi, wifi.enabled,
                { if (!wifi.setEnabled(!wifi.enabled)) needsOwner(); refresh() }, { go(Screen.Wifi) }),
            Tile("Bluetooth", if (bluetooth.enabled) "On" else "Off", Icons.Filled.Bluetooth, bluetooth.enabled,
                { if (!bluetooth.setEnabled(!bluetooth.enabled)) needsOwner(); refresh() }, { go(Screen.Bluetooth) }),
            Tile("Torch", if (Torch.isOn) "On" else "Off", Icons.Filled.FlashlightOn, Torch.isOn, { Torch.toggle(context); refresh() }, {}),
            Tile("Sound", sound.label, when (sound) {
                SoundMode.Ring -> Icons.Filled.NotificationsActive
                SoundMode.Vibrate -> Icons.Filled.Vibration
                SoundMode.Silent -> Icons.AutoMirrored.Filled.VolumeOff
            }, sound == SoundMode.Ring, { Sound.cycle(context); refresh() }, { go(Screen.Settings) }),
            Tile("Auto brightness", if (Brightness.auto(context)) "On" else "Off", Icons.Filled.BrightnessAuto, Brightness.auto(context),
                { Brightness.setAuto(context, !Brightness.auto(context)); refresh() }, { go(Screen.Display) }),
            Tile("Settings", "All settings", Icons.Filled.Settings, false, { go(Screen.Settings) }, { go(Screen.Settings) }),
        )
        QuickPanelContent(
            status = status,
            tiles = tiles,
            brightness = if (Brightness.canWrite(context)) Brightness.percent(context) / 100f else null,
            onBrightness = { Brightness.setPercent(context, (it * 100).toInt()) },
            onClose = onClose,
        )
    }
}

@Composable
fun QuickPanelContent(status: Status, tiles: List<Tile>, brightness: Float?, onBrightness: (Float) -> Unit, onClose: () -> Unit) {
    var swipe by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxSize().background(Colors.background.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                .background(Color0)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (swipe < -60) onClose(); swipe = 0f },
                        onVerticalDrag = { _, dy -> swipe += dy },
                    )
                }
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(status.time, style = Type.clock.copy(fontSize = 44.sp, lineHeight = 44.sp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(status.battery, style = Type.label)
                    Text(status.network.uppercase(), style = Type.label.copy(fontSize = 10.sp))
                }
            }
            Text(status.date, style = Type.date)
            Spacer(Modifier.height(20.dp))
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { TileView(it, Modifier.weight(1f)) }
                }
            }
            brightness?.let { level ->
                var value by remember(level) { mutableFloatStateOf(level) }
                Spacer(Modifier.height(6.dp))
                Text("BRIGHTNESS", style = Type.label.copy(fontSize = 10.sp))
                Slider(
                    value = value,
                    onValueChange = { value = it; onBrightness(it) },
                    valueRange = 0.02f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Colors.text, activeTrackColor = Colors.text,
                        inactiveTrackColor = Colors.faint.copy(alpha = 0.4f),
                    ),
                )
            }
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Colors.faint))
            }
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFF121414)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileView(tile: Tile, modifier: Modifier) {
    val fg = if (tile.on) Colors.background else Colors.text
    Row(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (tile.on) Colors.text else androidx.compose.ui.graphics.Color(0xFF292A2A))
            .combinedClickable(onClick = tile.tap, onLongClick = tile.hold)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tile.icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(tile.label, style = Type.row.copy(fontSize = 14.sp, color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tile.detail.uppercase(), style = Type.label.copy(fontSize = 9.sp, color = fg.copy(alpha = 0.7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A strip along the top edge: dragging down from it opens the quick panel. */
@Composable
fun PullDownArea(modifier: Modifier, onOpen: () -> Unit) {
    var dragged by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .pointerInput(Unit) { detectTapGestures { onOpen() } }
            .pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = { if (dragged > 60) onOpen(); dragged = 0f },
                onVerticalDrag = { _, dy -> dragged += dy },
            )
        }
    )
}
