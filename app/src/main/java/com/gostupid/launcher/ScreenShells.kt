@file:JvmName("ScreenShells")
package com.gostupid.launcher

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

// ============================================================================
// MOBILE TAB SHELL — Home, Tools, Notes, Settings
// Top: StatusBar (optional), Content, Bottom: BottomNav
// ============================================================================

/**
 * True inside an app screen (Phone, Messages, Music…) that MainActivity already gives a back-and-title bar.
 * Shells inside it hand their title and back action to that bar instead of drawing a second one.
 */
val LocalAppBar = staticCompositionLocalOf { false }

@Composable
fun MobileTabShell(
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    status: Status,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
    ) {
        // Status bar area
        StatusBar(status)

        // Content area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            content()
        }

        // Bottom navigation
        BottomNav(
            items = listOf(
                BottomNavItem("Home", Icons.Filled.Home, Screen.Home),
                BottomNavItem("Tools", Icons.Filled.Build, Screen.Tools),
                BottomNavItem("Notes", Icons.Filled.Note, Screen.Notes),
                BottomNavItem("Settings", Icons.Filled.Settings, Screen.Settings),
            ),
            selectedIndex = currentTab.tabIndex ?: 0,
            onItemClick = { index ->
                val target = Screen.values().firstOrNull { it.tabIndex == index }
                target?.let { onTabSelect(it) }
            },
        )
    }
}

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
            .safeDrawingPadding()
    ) {
        SubScreenBar(
            title = title,
            batteryLevel = batteryLevel,
            isCharging = isCharging,
            onBack = onBack,
        )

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
// SUB SCREEN BAR — Back button + title + battery
// ============================================================================

@Composable
fun SubScreenBar(
    title: String,
    batteryLevel: Int = 85,
    isCharging: Boolean = false,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Back button
        Box(
            modifier = Modifier
                .size(44.dp)
                .clickable(onClick = onBack)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }

        // Title
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            color = colors.onSurface,
        )

        // Battery
        BatteryIcon(level = batteryLevel, charging = isCharging, modifier = Modifier.size(44.dp))
    }
}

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
// PREVIEWS
// ============================================================================

@androidx.compose.ui.tooling.preview.Preview(name = "MobileTabShell", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun MobileTabShellPreview() {
    GoTheme {
        MobileTabShell(
            currentTab = Screen.Home,
            onTabSelect = { },
            status = Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "85%"),
            content = {
                Column {
                    Text("Home Content", style = MaterialTheme.typography.displayMedium)
                }
            },
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "MobileStackShell", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun MobileStackShellPreview() {
    GoTheme {
        MobileStackShell(
            title = "Display",
            batteryLevel = 85,
            isCharging = false,
            onBack = { },
            content = {
                Column {
                    Text("Settings Content", style = MaterialTheme.typography.bodyLarge)
                }
            },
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

@androidx.compose.ui.tooling.preview.Preview(name = "MobileBlankShell", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun MobileBlankShellPreview() {
    GoTheme {
        MobileBlankShell(
            immersive = true,
            content = {
                Column {
                    Text("Immersive Content", style = MaterialTheme.typography.displayMedium)
                }
            },
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "StatusBar", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun StatusBarPreview() {
    GoTheme {
        StatusBar(Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "85%"))
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "SubScreenBar", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun SubScreenBarPreview() {
    GoTheme {
        SubScreenBar(
            title = "Display",
            batteryLevel = 85,
            isCharging = false,
            onBack = { },
        )
    }
}