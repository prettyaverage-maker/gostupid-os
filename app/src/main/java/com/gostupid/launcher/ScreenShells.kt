@file:JvmName("ScreenShells")
package com.gostupid.launcher

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellular4Bar
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SignalCellularConnectedNoInternet4Bar
import androidx.compose.material.icons.filled.SignalCellularNull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.ui.LocalChrome
import com.gostupid.launcher.ui.ScreenChrome
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.shortTime
import kotlinx.coroutines.delay


/**
 * True inside an app screen (Phone, Messages, Music…) that MainActivity already gives a back-and-title bar.
 * Shells inside it hand their title and back action to that bar instead of drawing a second one.
 */
val LocalAppBar = staticCompositionLocalOf { false }

// ============================================================================
// MOBILE STACK SHELL — Settings sub-screens, Notes detail, Clock alarm editor
// Top: SubScreenBar (back + title + battery), Content
// ============================================================================

@Composable
fun MobileStackShell(
    title: String,
    batteryLevel: Int = 85,
    isCharging: Boolean = false,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    if (LocalAppBar.current) {
        // Inside an app screen: the shared bar shows this title; the screen's InnerBack handles back.
        com.gostupid.launcher.ui.ScreenTitle(title)
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) { content() }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .underTopLine()
    ) {
        TopLine(title, onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            content()
        }
    }
}

// ============================================================================
// MOBILE BLANK SHELL — Phone, Maps, Camera, Lock, QS, Music, Calculator, Clock, Markets
// Full-screen, custom header (or none), immersive
// ============================================================================

@Composable
fun MobileBlankShell(
    header: (@Composable () -> Unit)? = null,
    immersive: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    if (LocalAppBar.current) {
        Column(Modifier.fillMaxSize()) {
            header?.invoke()
            Column(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        if (immersive) {
            // Full-screen immersive content
            Column(modifier = Modifier.fillMaxSize()) {
                header?.invoke()
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        } else {
            // With safe drawing padding
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                header?.invoke()
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

// ============================================================================
// STATUS BAR — Live clock, battery, signal
// ============================================================================

@Composable
fun StatusBar(status: Status) {
    val colors = MaterialTheme.colorScheme
    var time by remember { mutableStateOf(java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Time
        Text(
            text = time,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = colors.onSurface,
        )

        // Battery + signal indicators
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Signal strength (placeholder)
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(12.dp)
                    .background(colors.onSurface.copy(alpha = 0.3f))
                    .clip(RoundedCornerShape(2.dp))
            )

            // Battery
            BatteryIcon(level = status.battery.removeSuffix("%").toIntOrNull() ?: 85, charging = false)
        }
    }
}

// ============================================================================
// TOP LINE — the one line at the top of every screen
// ============================================================================

/** Kept for the screens that still call it: draws the shared [TopLine]. */
@Composable
fun SubScreenBar(
    title: String,
    batteryLevel: Int = 85,
    isCharging: Boolean = false,
    onBack: () -> Unit,
) = TopLine(title, onBack)

/**
 * The one line at the top of every screen, exactly where the home screen's say-it line sits:
 * just right of the camera hole and level with it. A screen's name appears here and nowhere else.
 * The little arrow goes back; so do the left-edge swipe and the swipe up from the bottom. A screen with
 * nowhere to go back to (a call) has no arrow.
 */
@Composable
fun TopLine(title: String, onBack: (() -> Unit)?, status: Status = rememberStatus()) {
    val hole = com.gostupid.launcher.together.rememberHole()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val start = with(density) { (hole.center.x + hole.radius).toDp() } + com.gostupid.launcher.together.BesideHole
    val top = (with(density) { hole.center.y.toDp() } - 17.dp).coerceAtLeast(8.dp)
    val muted = androidx.compose.ui.graphics.Color(0xFF8C8C8C)
    val meta = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = muted)
    val back = Modifier
        .then(if (onBack != null) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onBack) else Modifier)
        .semantics { contentDescription = "Back" }
    val name = TextStyle(fontFamily = Outfit, fontSize = 22.sp, color = androidx.compose.ui.graphics.Color(0xFFF4F4F4))

    // A hole in the middle: the clock and battery sit either side of it, and the title is centred under it.
    val phoneBars = com.gostupid.launcher.system.LocalPhoneBars.current
    if (com.gostupid.launcher.together.holeIsCentred(hole) || phoneBars) {
        Column(Modifier.fillMaxWidth().padding(top = top, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!phoneBars) Text(status.time, style = meta)
                Spacer(Modifier.weight(1f))
                if (!phoneBars) Text(status.battery, style = meta)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                if (onBack != null) Text("‹", style = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = muted), modifier = back.align(Alignment.CenterStart).padding(end = 12.dp))
                Text(title.lowercase(), style = name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 30.dp))
            }
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = start, top = top, end = 24.dp, bottom = 10.dp).height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) Text("‹", style = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = muted), modifier = back.padding(end = 12.dp))
        Text(title.lowercase(), style = name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${status.time} · ${status.battery}", style = meta)
    }
}

/** Padding for a screen that starts with [TopLine]: sides and bottom keep clear of the edges; the top line places itself. */
@Composable
fun Modifier.underTopLine(): Modifier = this.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))

// ============================================================================
// BATTERY ICON
// ============================================================================

@Composable
fun BatteryIcon(
    level: Int = 85,
    charging: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val icon = if (charging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryFull

    Box(
        modifier = modifier
            .width(24.dp)
            .height(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Battery $level%",
            tint = colors.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

// ============================================================================
// SWITCH — Simple toggle for lists (Alarms, Settings)
// ============================================================================

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val trackWidth = 48.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp

    Box(
        modifier
            .size(trackWidth, trackHeight)
            .clip(RoundedCornerShape(trackHeight / 2))
            .background(if (checked) colors.primary else colors.outlineVariant.copy(alpha = 0.3f))
            .then(if (enabled) Modifier.clickable(onClick = { onCheckedChange(!checked) }) else Modifier)
            .then(modifier)
    ) {
        Box(
            modifier = Modifier
                .size(thumbSize)
                .background(if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.4f))
                .clip(CircleShape)
                .offset(x = if (checked) (trackWidth - thumbSize) else 0.dp, y = 3.dp)
        )
    }
}

// ============================================================================
// SIGNAL BARS — Cellular signal strength indicator
// ============================================================================

@Composable
fun SignalBars(level: Int) {
    val colors = MaterialTheme.colorScheme
    val icons = listOf(
        Icons.Filled.SignalCellularNull,
        Icons.Filled.SignalCellularAlt,
        Icons.Filled.SignalCellularConnectedNoInternet4Bar,
        Icons.Filled.SignalCellular4Bar,
    )
    Row(Modifier.padding(start = 8.dp)) {
        icons.forEachIndexed { i, icon ->
            val active = i < level
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) colors.onSurface else colors.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(14.dp).padding(end = 2.dp),
            )
        }
    }
}

// ============================================================================
// SECTION — Section header
// ============================================================================

@Composable
fun Section(text: String) =
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.padding(top = 24.dp, bottom = 6.dp)
    )

// ============================================================================
// TEXT ACTION — Clickable text for secondary actions
// ============================================================================

@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.primary),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

// ============================================================================
// SETTING ROW — Key-value row for settings
// ============================================================================

@Composable
fun SettingRow(key: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .then(modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = key, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

