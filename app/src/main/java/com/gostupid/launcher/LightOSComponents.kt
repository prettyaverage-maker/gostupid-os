@file:JvmName("LightOSComponents")
package com.gostupid.launcher

import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.max
import kotlinx.coroutines.delay

// ============================================================================
// TOOL CARD — Used in Home, Tools, Phone recents
// ============================================================================

enum class ToolCardStyle { Primary, Secondary, Accent }

@Composable
fun ToolCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    style: ToolCardStyle = ToolCardStyle.Primary,
    trailing: @Composable (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val (pressed, setPressed) = remember { mutableStateOf(false) }

    val bgColor = when (style) {
        ToolCardStyle.Primary -> colors.surfaceContainer
        ToolCardStyle.Secondary -> colors.surfaceVariant
        ToolCardStyle.Accent -> colors.primaryContainer
    }

    val fgColor = when (style) {
        ToolCardStyle.Accent -> colors.onPrimaryContainer
        else -> colors.onSurface
    }

    val baseModifier = Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .background(if (pressed) bgColor.copy(alpha = 0.7f) else bgColor)
        .padding(horizontal = 24.dp, vertical = 16.dp)

    Box(
        modifier = baseModifier
            .then(modifier)
            .clickable(
                onClick = {
                    haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                    onClick()
                }
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon?.let {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = fgColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp)
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = fgColor,
                )
            }
            trailing?.invoke()
        }
    }
}

// ============================================================================
// KEYPAD KEY — Circular key for Phone, Lock PIN, Calculator
// ============================================================================

enum class KeypadKeyStyle { Default, Accent, Delete }

@Composable
fun KeypadKey(
    digit: Char,
    letters: String = "",
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    style: KeypadKeyStyle = KeypadKeyStyle.Default,
    size: Dp = 72.dp,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val (pressed, setPressed) = remember { mutableStateOf(false) }

    val (bgColor, fgColor, iconColor) = when (style) {
        KeypadKeyStyle.Default -> Triple(colors.surfaceContainer, colors.onSurface, colors.onSurfaceVariant)
        KeypadKeyStyle.Accent -> Triple(colors.primary, colors.onPrimary, colors.onPrimary)
        // Black and white only: delete is a plain key with an icon.
        KeypadKeyStyle.Delete -> Triple(colors.surfaceContainer, colors.onSurface, colors.onSurface)
    }

    val baseModifier = Modifier
        .size(size)
        .clip(CircleShape)
        .background(if (pressed) bgColor.copy(alpha = 0.7f) else bgColor)

    val clickableModifier = baseModifier
        .then(modifier)
        .clickable(
            onClick = {
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onClick()
            }
        )

    Box(
        modifier = clickableModifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = digit.toString(),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                color = fgColor,
            )
            if (letters.isNotBlank() && style == KeypadKeyStyle.Default) {
                Text(
                    text = letters,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = fgColor.copy(alpha = 0.5f),
                )
            }
        }
    }
}

private fun haptic(constant: Int, ctx: android.content.Context) {
    try {
        val vibrator = ctx.getSystemService(Vibrator::class.java)
        vibrator?.vibrate(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (e: Exception) { }
}

// ============================================================================
// SCRUBBER — Simplified horizontal drag + tap-to-seek (Music, volume, brightness)
// ============================================================================

@Composable
fun Scrubber(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    onSeekStart: () -> Unit = {},
    onSeekEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
    thumbSize: Dp = 14.dp,
    trackHeight: Dp = 3.dp,
) {
    val colors = MaterialTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .then(modifier)
            .pointerInput(Unit) { detectTapGestures { onProgressChange((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; dragValue = (it.x / size.width).coerceIn(0f, 1f); onSeekStart() },
                    onDragEnd = { onProgressChange(dragValue); dragging = false; onSeekEnd() },
                    onDragCancel = { dragging = false },
                ) { change, _ -> dragValue = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(trackHeight / 2)).background(colors.outlineVariant))
        Box(Modifier.fillMaxWidth(shown).height(trackHeight).clip(RoundedCornerShape(trackHeight / 2)).background(colors.onSurface))
        Box(Modifier.offset(x = (maxWidth - thumbSize) * shown).size(thumbSize).clip(CircleShape).background(colors.onSurface))
    }
}

// ============================================================================
// TOGGLE — Animated switch/checkbox/chip (Quick Settings, Settings)
// ============================================================================

enum class ToggleStyle { Switch, Checkbox, Chip }

@Composable
fun Toggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    style: ToggleStyle = ToggleStyle.Switch,
    label: String? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    when (style) {
        ToggleStyle.Switch -> SwitchToggle(
            checked = checked,
            onCheckedChange = { newVal ->
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onCheckedChange(newVal)
            },
            modifier = modifier,
            enabled = enabled,
        )
        ToggleStyle.Checkbox -> CheckboxToggle(
            checked = checked,
            onCheckedChange = { newVal ->
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onCheckedChange(newVal)
            },
            modifier = modifier,
            enabled = enabled,
            label = label,
        )
        ToggleStyle.Chip -> ChipToggle(
            checked = checked,
            onCheckedChange = { newVal ->
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onCheckedChange(newVal)
            },
            modifier = modifier,
            enabled = enabled,
            label = label ?: "",
        )
    }
}

@Composable
private fun SwitchToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    val trackWidth = 48.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp

    val baseModifier = Modifier
        .size(trackWidth, trackHeight)
        .clip(RoundedCornerShape(trackHeight / 2))
        .background(if (checked) colors.primary else colors.outlineVariant.copy(alpha = 0.3f))

    Box(
        modifier = baseModifier
            .then(if (enabled) Modifier.clickable(onClick = {
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onCheckedChange(!checked)
            }) else Modifier)
            .then(modifier)
    ) {
        Box(
            modifier = Modifier
                .size(thumbSize)
                .background(if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.4f))
                .clip(CircleShape)
                .offset(x = 0.dp, y = 3.dp)
        )
    }
}

@Composable
private fun CheckboxToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    label: String?,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val size = 24.dp

    val rowModifier = modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp)
        .clickable(enabled = enabled, onClick = {
            haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
            onCheckedChange(!checked)
        })

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) colors.primary else Color.Transparent)
                .border(if (checked) 0.dp else 2.dp, if (checked) colors.primary else colors.outline, RoundedCornerShape(4.dp))
        ) {
            if (checked) {
                Icon(Icons.Filled.Check, null, tint = colors.onPrimary, modifier = Modifier.align(Alignment.Center))
            }
        }
        label?.let {
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            Text(text = it, style = MaterialTheme.typography.bodyLarge, color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun ChipToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    label: String,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    val baseModifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .clip(MaterialTheme.shapes.small)
        .background(if (checked) colors.primaryContainer else colors.surfaceContainer)
        .padding(horizontal = 16.dp)

    Box(
        modifier = baseModifier
            .then(if (enabled) Modifier.clickable(onClick = {
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onCheckedChange(!checked)
            }) else Modifier)
            .then(modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = if (checked) colors.onPrimaryContainer else colors.onSurface)
            if (checked) {
                Icon(Icons.Filled.Check, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ============================================================================
// CHIP — Icon + label, selected state (Maps, Music tabs, Settings)
// ============================================================================

@Composable
fun Chip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    val baseModifier = Modifier
        .clip(MaterialTheme.shapes.small)
        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)

    Box(
        modifier = modifier
            .then(baseModifier)
            .then(if (enabled) Modifier.clickable(onClick = {
                haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                onClick()
            }) else Modifier)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

// ============================================================================
// PROGRESS RING — Circular progress using Material3 CircularProgressIndicator
// ============================================================================

@Composable
fun ProgressRing(
    progress: Float,
    strokeWidth: Dp = 4.dp,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant,
    progressColor: Color = MaterialTheme.colorScheme.primary,
    gapDegrees: Float = 10f,
) {
    CircularProgressIndicator(
        progress = progress,
        modifier = modifier.size(size),
        strokeWidth = strokeWidth,
        color = progressColor,
        trackColor = trackColor,
    )
}

// ============================================================================
// BOTTOM NAV — 4 tabs (Home, Tools, Notes, Settings)
// ============================================================================

data class BottomNavItem(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val screen: com.gostupid.launcher.Screen,
)

@Composable
fun BottomNav(
    items: List<BottomNavItem>,
    selectedIndex: Int,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(bottom = 16.dp),
        color = colors.surface,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(72.dp)
                        .clickable(onClick = {
                            haptic(HapticFeedbackConstants.VIRTUAL_KEY, ctx)
                            onItemClick(index)
                        })
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (selected) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// PREVIEWS
// ============================================================================

@Preview(name = "ToolCard", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun ToolCardPreview() {
    GoTheme {
        Column {
            ToolCard(label = "Calculator", icon = Icons.Filled.Calculate, onClick = { })
            ToolCard(label = "Camera", icon = Icons.Filled.CameraAlt, onClick = { })
            ToolCard(label = "Notes", icon = Icons.Filled.Note, onClick = { }, style = ToolCardStyle.Secondary)
        }
    }
}

@Preview(name = "KeypadKey", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun KeypadKeyPreview() {
    GoTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            KeypadKey(digit = '1', letters = "", onClick = { })
            KeypadKey(digit = '2', letters = "ABC", onClick = { })
            KeypadKey(digit = '3', letters = "DEF", onClick = { })
            KeypadKey(digit = '⌫', letters = "", onClick = { }, style = KeypadKeyStyle.Delete)
        }
    }
}

@Preview(name = "Scrubber", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun ScrubberPreview() {
    GoTheme {
        var progress by remember { mutableStateOf(0.45f) }
        Scrubber(progress = progress, onProgressChange = { progress = it })
    }
}

@Preview(name = "Toggle", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun TogglePreview() {
    GoTheme {
        Column {
            var checked by remember { mutableStateOf(false) }
            Toggle(checked = checked, onCheckedChange = { checked = it }, label = "WiFi")
            var checked2 by remember { mutableStateOf(true) }
            Toggle(checked = checked2, onCheckedChange = { checked2 = it }, style = ToggleStyle.Chip, label = "Bluetooth")
            var checked3 by remember { mutableStateOf(false) }
            Toggle(checked = checked3, onCheckedChange = { checked3 = it }, style = ToggleStyle.Checkbox, label = "Airplane Mode")
        }
    }
}

@Preview(name = "Chip", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun ChipPreview() {
    GoTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(label = "Explore", icon = Icons.Filled.Explore, selected = true, onClick = { })
            Chip(label = "Along Route", icon = Icons.Filled.Directions, selected = false, onClick = { })
            Chip(label = "Saved", icon = Icons.Filled.Bookmark, selected = false, onClick = { })
        }
    }
}

@Preview(name = "ProgressRing", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun ProgressRingPreview() {
    GoTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            ProgressRing(progress = 0.3f, size = 64.dp)
            ProgressRing(progress = 0.7f, size = 64.dp, progressColor = MaterialTheme.colorScheme.error)
            ProgressRing(progress = 1f, size = 64.dp)
        }
    }
}

@Preview(name = "BottomNav", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun BottomNavPreview() {
    GoTheme {
        BottomNav(
            items = listOf(
                BottomNavItem("Home", Icons.Filled.Home, Screen.Home),
                BottomNavItem("Tools", Icons.Filled.Build, Screen.Tools),
                BottomNavItem("Notes", Icons.Filled.Note, Screen.Notes),
                BottomNavItem("Settings", Icons.Filled.Settings, Screen.Settings),
            ),
            selectedIndex = 0,
            onItemClick = { },
        )
    }
}