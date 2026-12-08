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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.BoxWithConstraints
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
 * The home screen gives way in two directions, following your finger.
 * Pull down: the card and tool names slide down and fade as the controls come in from above.
 * Push up: they slide up and fade as the rest of the tools rise from below.
 * Let go past a third of the way and it stays; the opposite swipe, back, or home puts the tools back.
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
    // -1 = other tools fully up, 0 = home, +1 = controls fully down. Set directly while dragging, so it
    // never trails the finger; a spring carries it the rest of the way on release.
    var progress by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val travel = with(density) { 360.dp.toPx() }

    fun glide(target: Float, velocity: Float = 0f) {
        settling?.cancel()
        settling = scope.launch {
            androidx.compose.animation.core.animate(progress, target, velocity / travel, spring(dampingRatio = 1f, stiffness = 280f)) { v, _ -> progress = v }
        }
    }
    // Where the current drag began: -1 in the other tools, 0 on home, +1 in the controls. A drag that
    // begins in a panel can only take you back to home, never straight through into the other panel.
    var origin by remember { mutableFloatStateOf(0f) }
    fun dragBy(delta: Float) {
        settling?.cancel()
        if (progress == 0f || kotlin.math.abs(progress) == 1f) origin = progress
        val (low, high) = panelRange(origin)
        progress = (progress + delta / travel).coerceIn(low, high)
    }
    fun settle(velocity: Float) = glide(panelTarget(origin, progress, velocity), velocity)
    val drag = rememberDraggableState { delta -> dragBy(delta) }
    // The panels hold scrolling lists. Whatever part of a swipe a list can't use (it's already at its
    // end) moves the panel instead, and once the panel is moving it keeps the swipe.
    val handOff = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val moving = progress != 0f && kotlin.math.abs(progress) != 1f
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || !moving) return androidx.compose.ui.geometry.Offset.Zero
                dragBy(available.y); return available
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                dragBy(available.y); return available
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (progress == 0f || kotlin.math.abs(progress) == 1f) return androidx.compose.ui.unit.Velocity.Zero
                settle(available.y); return available
            }
        }
    }
    val close = { glide(0f) }

    BackHandler(enabled = progress != 0f) { close() }
    // GoStupid's own back and home gestures close it too; home on the home screen raises the other tools.
    DisposableEffect(enabled) {
        TogetherLayout.closePanel = { if (progress != 0f) { close(); true } else false }
        TogetherLayout.openDrawer = { if (enabled) glide(-1f) }
        onDispose { TogetherLayout.closePanel = null; TogetherLayout.openDrawer = null }
    }
    // While the controls or the drawer cover the home screen, it lets its keyboard go.
    androidx.compose.runtime.SideEffect { TogetherLayout.covered = progress != 0f }

    // The screen itself, carried along with the drag.
    Box(
        Modifier.fillMaxSize()
            .then(if (enabled && anywhere) Modifier.draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) }) else Modifier)
            .graphicsLayer {
                translationY = progress * 140.dp.toPx()
                alpha = (1f - kotlin.math.abs(progress) * 1.6f).coerceIn(0f, 1f)
            }
    ) { content() }

    // With a tool open, only a thin strip at the very top pulls the controls down.
    if (enabled && !anywhere) {
        Box(Modifier.fillMaxWidth().height(28.dp).draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) }))
    }

    val amount = kotlin.math.abs(progress)
    if (amount <= 0f) return
    val down = progress > 0f
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                alpha = ((amount - .15f) / .85f).coerceIn(0f, 1f)
                translationY = (if (down) -1f else 1f) * (1f - amount) * 90.dp.toPx()
            }
            .nestedScroll(handOff)
            .draggable(drag, Orientation.Vertical, onDragStopped = { settle(it) })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag(if (down) "controls" else "more-tools")
    ) {
        if (down) QuickPanel(status, onClose = close, open = open)
        else MoreTools(onClose = close, open = { close(); open(it) })
    }
}

/** How far a drag may take the panels, given where it began (-1 other tools, 0 home, +1 controls). */
fun panelRange(origin: Float): Pair<Float, Float> = when {
    origin <= -.5f -> -1f to 0f
    origin >= .5f -> 0f to 1f
    else -> -1f to 1f
}

/**
 * Where the panels come to rest when you let go. A flick wins; otherwise it's a third of the way.
 * From a panel the only places to rest are that panel or home.
 */
fun panelTarget(origin: Float, progress: Float, velocity: Float): Float {
    val (low, high) = panelRange(origin)
    val target = when {
        origin <= -.5f -> if (velocity > 900 || (velocity > -900 && progress > -.67f)) 0f else -1f
        origin >= .5f -> if (velocity < -900 || (velocity < 900 && progress < .67f)) 0f else 1f
        velocity > 900 -> 1f
        velocity < -900 -> -1f
        progress > .33f -> 1f
        progress < -.33f -> -1f
        else -> 0f
    }
    return target.coerceIn(low, high)
}

/** Everything that isn't one of the home screen's tools: the built-in extras, then any other apps on the phone. */
@Composable
fun MoreTools(onClose: () -> Unit, open: (Screen) -> Unit, apps: List<com.gostupid.launcher.together.AppEntry>? = null) {
    val context = LocalContext.current
    val installed = apps ?: remember { com.gostupid.launcher.together.installedApps(context) }
    val plain = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().background(Color.Black).underTopLine()) {
        TopLine("more", onClose)
        // The built-in extras first, starting part-way down where a thumb reaches, then other apps
        // below; the list scrolls up. At rest a downward swipe has nothing to scroll, so it goes back.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val lead = maxHeight * .28f
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(lead))
                listOf(Screen.Contacts, Screen.Clock, Screen.Calculator, Screen.Markets, Screen.Settings).forEach { s ->
                    Row(Modifier.fillMaxWidth().height(66.dp).clickable(interactionSource = plain, indication = null) { open(s) }, verticalAlignment = Alignment.CenterVertically) {
                        Text(s.title.lowercase(), style = TextStyle(fontFamily = Outfit, fontSize = 34.sp, letterSpacing = (-.5).sp, color = Ink))
                    }
                }
                if (installed.isNotEmpty()) {
                    Text("APPS", style = Label, modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
                    installed.forEach { app ->
                        Text(app.label.lowercase(), style = TextStyle(fontFamily = Outfit, fontSize = 22.sp, color = Muted), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable(interactionSource = plain, indication = null) {
                                onClose()
                                runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    .onFailure { Notice.show("Can't open ${app.label} here") }
                            }.padding(vertical = 9.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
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
    // Where GoStupid can't flip a switch itself (an ordinary install on another phone), Android's own switch opens instead.
    fun orAndroid(what: String, ok: Boolean, otherwise: () -> Unit) {
        if (!ok && !com.gostupid.launcher.system.Privilege.open(context, com.gostupid.launcher.system.Privilege.switchFor(what))) otherwise()
    }
    fun go(screen: Screen) { onClose(); open(screen) }

    key(tick) {
        val sound = Sound.mode(context)
        val tiles = listOf(
            Tile("wi-fi", if (wifi.enabled) wifi.connectedSsid ?: "on" else "off", on = wifi.enabled,
                tap = { orAndroid("wifi", wifi.setEnabled(!wifi.enabled)) { needsOwner() }; refresh() }, hold = { go(Screen.Wifi) }),
            Tile("bluetooth", if (bluetooth.enabled) "on" else "off", on = bluetooth.enabled,
                tap = { orAndroid("bluetooth", bluetooth.setEnabled(!bluetooth.enabled)) { needsOwner() }; refresh() }, hold = { go(Screen.Bluetooth) }),
            Tile("mobile data", if (MobileData.isOn(context)) "on" else "off", on = MobileData.isOn(context),
                tap = { orAndroid("data", MobileData.set(context, !MobileData.isOn(context))) { needsOs() }; refresh() }, hold = { go(Screen.Mobile) }),
            Tile("airplane", if (Airplane.isOn(context)) "on" else "off", on = Airplane.isOn(context),
                tap = { orAndroid("airplane", Airplane.set(context, !Airplane.isOn(context))) { needsOs() }; refresh() }, hold = { go(Screen.Mobile) }),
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
