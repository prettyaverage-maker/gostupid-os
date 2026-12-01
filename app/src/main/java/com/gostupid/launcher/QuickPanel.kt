package com.gostupid.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import com.gostupid.launcher.music.NowPlaying
import com.gostupid.launcher.music.SpotifyPlayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.ProgressRing
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.StatusBar
import com.gostupid.launcher.BatteryIcon
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.SoundMode
import com.gostupid.launcher.system.Torch
import com.gostupid.launcher.system.Airplane
import com.gostupid.launcher.system.MobileData
import com.gostupid.launcher.system.Wifi
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.SignalCellularAlt
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer

data class Tile(val label: String, val detail: String, val icon: ImageVector, val on: Boolean, val tap: () -> Unit, val hold: () -> Unit)

private val panelColor = Color(0xFF000000)
private val tileOff = Color(0xFF1C1C1C)

/**
 * The pull-down strip plus the quick menu. While dragging, the menu follows the finger;
 * on release it springs open or shut depending on how far and how fast it was pulled.
 */
@Composable
fun QuickPanelHost(
    stripHeight: Dp,
    stripEnabled: Boolean,
    status: Status,
    open: (Screen) -> Unit,
    swipeAnywhere: Boolean = false,
    content: @Composable () -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var panelHeight by remember { mutableFloatStateOf(with(density) { 560.dp.toPx() }) }

    fun settle(velocity: Float) {
        val target = when {
            velocity > 900 -> 1f
            velocity < -900 -> 0f
            progress.value > 0.4f -> 1f
            else -> 0f
        }
        scope.launch {
            progress.animateTo(target, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), initialVelocity = velocity / panelHeight)
        }
    }

    val drag = rememberDraggableState { delta ->
        scope.launch { progress.snapTo((progress.value + delta / panelHeight).coerceIn(0f, 1f)) }
    }
    val close = { scope.launch { progress.animateTo(0f, tween(220)) }; Unit }

    BackHandler(enabled = progress.value > 0f) { close() }

    // The screen itself, optionally pulling the menu down from a swipe anywhere (taps still reach what's underneath).
    Box(
        Modifier.fillMaxSize().then(
            if (stripEnabled && swipeAnywhere) Modifier.draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) }) else Modifier
        )
    ) { content() }

    if (stripEnabled && !swipeAnywhere) {
        Box(
            Modifier.fillMaxWidth().height(stripHeight)
                .draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) })
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { settle(2_000f) }
        )
    }

    val p = progress.value
    if (p <= 0f) return
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f * p))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
    ) {
        Box(
            Modifier
                .onSizeChanged { if (it.height > 0) panelHeight = it.height.toFloat() }
                .graphicsLayer { translationY = (p - 1f) * panelHeight }
                .draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) })
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            QuickPanel(status, onClose = close, open = open)
        }
    }
}

/** The menu's live tiles plus brightness. */
@Composable
fun QuickPanel(status: Status, onClose: () -> Unit, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val wifi = remember { Wifi(context) }
    val bluetooth = remember { Bluetooth(context) }
    DisposableEffect(Unit) { onDispose { bluetooth.close() } }
    val (tick, refresh) = rememberRefresh(1_500)
    fun needsOwner() = Notice.show("Needs the lockdown (device owner) to be active")
    fun needsOs() = Notice.show("Needs GoStupidOS, where GoStupid is part of the system")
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
            Tile("Airplane", if (Airplane.isOn(context)) "On" else "Off", Icons.Filled.AirplanemodeActive, Airplane.isOn(context),
                { if (!Airplane.set(context, !Airplane.isOn(context))) needsOs(); refresh() }, { go(Screen.Mobile) }),
            Tile("Mobile data", if (MobileData.isOn(context)) "On" else "Off", Icons.Filled.SignalCellularAlt, MobileData.isOn(context),
                { if (!MobileData.set(context, !MobileData.isOn(context))) needsOs(); refresh() }, { go(Screen.Mobile) }),
            Tile("Settings", "All settings", Icons.Filled.Settings, false, { go(Screen.Settings) }, { go(Screen.Settings) }),
        )
        val music = SpotifyPlayer.now
        QuickPanelContent(
            status = status,
            tiles = tiles,
            music = music,
            onMusicToggle = { SpotifyPlayer.togglePlay(context) },
            onMusicNext = { SpotifyPlayer.next(context) },
            onMusicPrevious = { SpotifyPlayer.previous(context) },
            onMusicOpen = { go(Screen.Music) },
            brightness = if (Brightness.canWrite(context)) Brightness.percent(context) / 100f else null,
            onBrightness = { Brightness.setPercent(context, (it * 100).toInt()) },
        )
    }
}

@Composable
private fun PanelIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun QuickPanelContent(
    status: Status,
    tiles: List<Tile>,
    brightness: Float?,
    onBrightness: (Float) -> Unit,
    music: NowPlaying? = null,
    onMusicToggle: () -> Unit = {},
    onMusicNext: () -> Unit = {},
    onMusicPrevious: () -> Unit = {},
    onMusicOpen: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            .background(panelColor)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        // Status bar area with time and battery
        StatusBar(status)

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(status.date, style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                row.forEach { tile ->
                    Toggle(
                        checked = tile.on,
                        onCheckedChange = { tile.tap() },
                        style = ToggleStyle.Chip,
                        label = tile.label,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                        enabled = true,
                    )
                }
            }
        }
        music?.let { m ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(onClick = onMusicOpen).padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(m.title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(m.artist.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                PanelIcon(Icons.Filled.SkipPrevious, "Previous", onMusicPrevious)
                PanelIcon(if (m.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (m.paused) "Play" else "Pause", onMusicToggle)
                PanelIcon(Icons.Filled.SkipNext, "Next", onMusicNext)
            }
        }
        brightness?.let { level ->
            var value by remember(level) { mutableFloatStateOf(level) }
            Spacer(Modifier.height(6.dp))
            Text("BRIGHTNESS", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
            Slider(
                value = value,
                onValueChange = { value = it; onBrightness(it) },
                valueRange = 0.02f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = MaterialTheme.colorScheme.onSurface,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                ),
            )
        }
        Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outlineVariant))
        }
    }
}