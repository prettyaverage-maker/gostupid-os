package com.gostupid.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.music.NowPlaying
import com.gostupid.launcher.music.SpotifyPlayer
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Airplane
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.MobileData
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.Torch
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.together.TogetherLayout
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.launch

/** One control: its name, its current state in a word, whether it's on, a tap and a hold. */
data class Tile(val label: String, val detail: String, val icon: ImageVector? = null, val on: Boolean, val tap: () -> Unit, val hold: () -> Unit)

private val Ink = Color(0xFFF4F4F4)
private val Muted = Color(0xFF8C8C8C)
private val Off = Color(0xFF5E5E5E)
private val Faint = Color(0xFF2B2B2B)
private val Label = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.4.sp, color = Muted)

/**
 * Pull down on the home screen and it gives way: the card and the tool names slide down and fade as
 * the controls come in on plain black, following your finger. Let go past halfway and it stays;
 * swipe up, go back or go home to bring the tools back.
 */
@Composable
fun QuickPanelHost(
    enabled: Boolean,
    anywhere: Boolean,
    status: Status,
    open: (Screen) -> Unit,
    content: @Composable () -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val travel = with(density) { 380.dp.toPx() }

    fun settle(velocity: Float) {
        val target = when {
            velocity > 900 -> 1f
            velocity < -900 -> 0f
            progress.value > 0.4f -> 1f
            else -> 0f
        }
        scope.launch {
            progress.animateTo(target, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow), initialVelocity = velocity / travel)
        }
    }

    val drag = rememberDraggableState { delta ->
        scope.launch { progress.snapTo((progress.value + delta / travel).coerceIn(0f, 1f)) }
    }
    val close = { scope.launch { progress.animateTo(0f, tween(220)) }; Unit }

    BackHandler(enabled = progress.value > 0f) { close() }
    // GoStupid's own back and home gestures close it too.
    DisposableEffect(Unit) {
        TogetherLayout.closePanel = { if (progress.value > 0f) { close(); true } else false }
        onDispose { TogetherLayout.closePanel = null }
    }

    // The screen itself, swept down and out as the controls arrive.
    Box(
        Modifier.fillMaxSize()
            .then(if (enabled && anywhere) Modifier.draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) }) else Modifier)
            .graphicsLayer {
                val p = progress.value
                translationY = p * 150.dp.toPx()
                alpha = (1f - p * 1.5f).coerceIn(0f, 1f)
            }
    ) { content() }

    // With a tool open, only a thin strip at the very top pulls the controls down.
    if (enabled && !anywhere) {
        Box(Modifier.fillMaxWidth().height(28.dp).draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) }))
    }

    val p = progress.value
    if (p <= 0f) return
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                alpha = ((p - .2f) / .8f).coerceIn(0f, 1f)
                translationY = (p - 1f) * 70.dp.toPx()
            }
            .draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag("controls")
    ) {
        QuickPanel(status, onClose = close, open = open)
    }
}

/** The controls with their live state. */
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
            Tile("wi-fi", if (wifi.enabled) wifi.connectedSsid ?: "on" else "off", on = wifi.enabled,
                tap = { if (!wifi.setEnabled(!wifi.enabled)) needsOwner(); refresh() }, hold = { go(Screen.Wifi) }),
            Tile("bluetooth", if (bluetooth.enabled) "on" else "off", on = bluetooth.enabled,
                tap = { if (!bluetooth.setEnabled(!bluetooth.enabled)) needsOwner(); refresh() }, hold = { go(Screen.Bluetooth) }),
            Tile("mobile data", if (MobileData.isOn(context)) "on" else "off", on = MobileData.isOn(context),
                tap = { if (!MobileData.set(context, !MobileData.isOn(context))) needsOs(); refresh() }, hold = { go(Screen.Mobile) }),
            Tile("airplane", if (Airplane.isOn(context)) "on" else "off", on = Airplane.isOn(context),
                tap = { if (!Airplane.set(context, !Airplane.isOn(context))) needsOs(); refresh() }, hold = { go(Screen.Mobile) }),
            Tile("torch", if (Torch.isOn) "on" else "off", on = Torch.isOn, tap = { Torch.toggle(context); refresh() }, hold = {}),
            Tile("sound", sound.label.lowercase(), on = sound == com.gostupid.launcher.system.SoundMode.Ring, tap = { Sound.cycle(context); refresh() }, hold = { go(Screen.Settings) }),
            Tile("auto brightness", if (Brightness.auto(context)) "on" else "off", on = Brightness.auto(context),
                tap = { Brightness.setAuto(context, !Brightness.auto(context)); refresh() }, hold = { go(Screen.Display) }),
        )
        QuickPanelContent(
            status = status,
            tiles = tiles,
            music = SpotifyPlayer.now,
            onMusicToggle = { SpotifyPlayer.togglePlay(context) },
            onMusicNext = { SpotifyPlayer.next(context) },
            onMusicPrevious = { SpotifyPlayer.previous(context) },
            onMusicOpen = { go(Screen.Music) },
            brightness = if (Brightness.canWrite(context)) Brightness.percent(context) / 100f else null,
            onBrightness = { Brightness.setPercent(context, (it * 100).toInt()) },
            more = listOf(Screen.Clock, Screen.Calculator, Screen.Contacts, Screen.Markets).map { it.title.lowercase() to { go(it) } },
            onSettings = { go(Screen.Settings) },
            onClose = onClose,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    more: List<Pair<String, () -> Unit>> = emptyList(),
    onSettings: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Color.Black).underTopLine()) {
        TopLine("controls", onClose)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(status.date.uppercase(), style = Label, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))

            // Each control: its name, lit when on, and its state in a word. Tap to switch, hold for its page.
            tiles.forEach { tile ->
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                            onClick = tile.tap, onLongClick = tile.hold,
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tile.label, style = TextStyle(fontFamily = Outfit, fontSize = 27.sp, letterSpacing = (-.4).sp, color = if (tile.on) Ink else Off), modifier = Modifier.weight(1f))
                    Text(tile.detail.uppercase(), style = Label.copy(color = if (tile.on) Ink else Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            brightness?.let { level ->
                var value by remember(level) { mutableFloatStateOf(level) }
                Text("BRIGHTNESS", style = Label, modifier = Modifier.padding(top = 18.dp))
                // A plain bar: drag or tap anywhere along it.
                Box(
                    Modifier.fillMaxWidth().height(36.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { o -> value = (o.x / size.width).coerceIn(.02f, 1f); onBrightness(value) }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ -> value = (change.position.x / size.width).coerceIn(.02f, 1f); onBrightness(value) }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Faint))
                    Box(Modifier.fillMaxWidth(value).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink))
                }
            }

            music?.let { m ->
                Text("PLAYING", style = Label, modifier = Modifier.padding(top = 14.dp))
                Row(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onMusicOpen).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.title, style = TextStyle(fontFamily = Outfit, fontSize = 20.sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(m.artist, style = Label.copy(letterSpacing = 0.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PanelIcon(Icons.Filled.SkipPrevious, "Previous", onMusicPrevious)
                    PanelIcon(if (m.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (m.paused) "Play" else "Pause", onMusicToggle)
                    PanelIcon(Icons.Filled.SkipNext, "Next", onMusicNext)
                }
            }

            // The tools that don't live on the home screen.
            if (more.isNotEmpty()) {
                Text("MORE", style = Label, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    more.forEach { (name, go) ->
                        Text(name, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink),
                            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = go).padding(vertical = 8.dp))
                    }
                }
            }
            Text("ALL SETTINGS →", style = Label.copy(color = Ink, fontSize = 13.sp),
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSettings).padding(vertical = 18.dp))
            Spacer(Modifier.height(8.dp))
        }
        // A small grip: swipe up to put the tools back.
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Faint))
        }
    }
}

@Composable
private fun PanelIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Ink, modifier = Modifier.size(24.dp))
    }
}
