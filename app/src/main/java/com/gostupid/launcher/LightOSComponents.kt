package com.gostupid.launcher

import androidx.compose.animation.animateFloatAsState
import androidx.compose.animation.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.onDragStart
import androidx.compose.foundation.gestures.onDragStop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawArc
import androidx.compose.ui.graphics.drawscope.drawLine
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hapticfeedback.HapticFeedbackConstants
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

    Box(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (pressed) bgColor.copy(alpha = 0.7f) else bgColor)
            .clickable(
                onClick = {
                    // Light haptic on click
                    LocalContext.current.let { ctx ->
                        try {
                            val haptic = ctx.getSystemService(androidx.core.content.ContextCompat.getSystemService(ctx, android.view.HapticFeedbackConstants::class.java))
                            haptic?.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        } catch (e: Exception) { }
                    }
                    onClick()
                },
                onPressIn = { setPressed(true) },
                onPressOut = { setPressed(false) },
                onCancelPress = { setPressed(false) }
            )
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .then(modifier)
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
    val (pressed, setPressed) = remember { mutableStateOf(false) }

    val (bgColor, fgColor, iconColor) = when (style) {
        KeypadKeyStyle.Default -> colors.surfaceContainer to colors.onSurface to colors.onSurfaceVariant
        KeypadKeyStyle.Accent -> colors.primary to colors.onPrimary to colors.onPrimary
        KeypadKeyStyle.Delete -> colors.errorContainer to colors.onErrorContainer to colors.onErrorContainer
    }

    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (pressed) bgColor.copy(alpha = 0.7f) else bgColor)
            .clickable(
                onClick = {
                    haptic(HapticFeedbackConstants.VIRTUAL_KEY)
                    onClick()
                },
                onLongClick = {
                    onLongClick?.invoke()
                    haptic(HapticFeedbackConstants.LONG_PRESS)
                    true
                },
                onPressIn = { setPressed(true) },
                onPressOut = { setPressed(false) },
                onCancelPress = { setPressed(false) }
            )
            .then(modifier)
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

private fun haptic(constant: Int) {
    try {
        val ctx = LocalContext.current
        val haptic = ctx.getSystemService(android.view.HapticFeedbackConstants::class.java)
        haptic?.performHapticFeedback(constant)
    } catch (e: Exception) { }
}

// ============================================================================
// SCRUBBER — Horizontal drag + tap-to-seek (Music, volume, brightness)
// ============================================================================

@Composable
fun Scrubber(
    progress: Float, // 0..1
    onProgressChange: (Float) -> Unit,
    onSeekStart: () -> Unit = {},
    onSeekEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
    thumbSize: Dp = 20.dp,
    trackHeight: Dp = 4.dp,
) {
    val colors = MaterialTheme.colorScheme
    val (dragging, setDragging) = remember { mutableStateOf(false) }
    val progressState = remember { mutableStateOf(progress.coerceIn(0f, 1f)) }

    // Sync with external progress
    androidx.compose.runtime.LaunchedEffect(progress) {
        if (!dragging) progressState.value = progress.coerceIn(0f, 1f)
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp) // Generous touch target
            .then(modifier)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val fraction = (offset.x / modifier.width.value).coerceIn(0f, 1f)
                        onSeekStart()
                        progressState.value = fraction
                        onProgressChange(fraction)
                        onSeekEnd()
                    }
                )
            }
    ) {
        // Track background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .align(Alignment.CenterVertically)
                .background(colors.outlineVariant)
                .clip(RoundedCornerShape(trackHeight / 2))
        )

        // Progress fill
        Box(
            modifier = Modifier
                .width(progressState.value * 100f, Modifier.percentWidth(1f))
                .height(trackHeight)
                .align(Alignment.CenterVertically)
                .background(colors.primary)
                .clip(RoundedCornerShape(trackHeight / 2))
        )

        // Thumb
        val thumbOffsetX = (progressState.value * (modifier.width.value - thumbSize.value)).toFloat()
        Box(
            modifier = Modifier
                .size(thumbSize)
                .graphicsLayer { translationX = thumbOffsetX }
                .background(colors.primary)
                .clip(CircleShape)
                .offset { IntOffset(thumbOffsetX.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            setDragging(true)
                            onSeekStart()
                        },
                        onDrag = { change, _ ->
                            val newProgress = (progressState.value + change.positionChange().x / (modifier.width.value - thumbSize.value)).coerceIn(0f, 1f)
                            progressState.value = newProgress
                            onProgressChange(newProgress)
                        },
                        onDragEnd = {
                            setDragging(false)
                            onSeekEnd()
                        }
                    )
                },
        ) {
            // Inner dot for better visibility
            Box(
                modifier = Modifier
                    .size(thumbSize * 0.5f)
                    .align(Alignment.Center)
                    .background(colors.onPrimary)
                    .clip(CircleShape)
            )
        }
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
    val animatedChecked = remember { mutableStateOf(checked) }

    androidx.compose.runtime.LaunchedEffect(checked) {
        animatedChecked.value = checked
    }

    when (style) {
        ToggleStyle.Switch -> SwitchToggle(
            checked = animatedChecked.value,
            onCheckedChange = { onCheckedChange(it); haptic(HapticFeedbackConstants.VIRTUAL_KEY) },
            modifier = modifier,
            enabled = enabled,
        )
        ToggleStyle.Checkbox -> CheckboxToggle(
            checked = animatedChecked.value,
            onCheckedChange = { onCheckedChange(it); haptic(HapticFeedbackConstants.VIRTUAL_KEY) },
            modifier = modifier,
            enabled = enabled,
            label = label,
        )
        ToggleStyle.Chip -> ChipToggle(
            checked = animatedChecked.value,
            onCheckedChange = { onCheckedChange(it); haptic(HapticFeedbackConstants.VIRTUAL_KEY) },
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
    val animatedProgress = remember { mutableStateOf(if (checked) 1f else 0f) }

    androidx.compose.runtime.LaunchedEffect(checked) {
        animatedProgress.animateTo(if (checked) 1f else 0f, animationSpec = androidx.compose.animation.tween(200))
    }

    val trackWidth = 48.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp
    val thumbOffset = animatedProgress.value * (trackWidth.value - thumbSize.value)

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
                .graphicsLayer { translationX = thumbOffset }
                .background(if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.4f))
                .clip(CircleShape)
                .offset { IntOffset(thumbOffset.roundToInt(), 3.dp.roundToPx()) }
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
    val size = 24.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = { onCheckedChange(!checked) })
            .padding(vertical = 12.dp),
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

    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (checked) colors.primaryContainer else colors.surfaceContainer)
            .then(if (enabled) Modifier.clickable(onClick = { onCheckedChange(!checked) }) else Modifier)
            .then(modifier)
            .padding(horizontal = 16.dp)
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

    Box(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .then(if (enabled) Modifier.clickable(onClick = { onClick(); haptic(HapticFeedbackConstants.VIRTUAL_KEY) }) else Modifier)
            .then(modifier)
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
            )
        }
    }
}

// ============================================================================
// PROGRESS RING — Circular progress (Lock markets, Clock timer/stopwatch)
// ============================================================================

@Composable
fun ProgressRing(
    progress: Float, // 0..1
    strokeWidth: Dp = 4.dp,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant,
    progressColor: Color = MaterialTheme.colorScheme.primary,
    gapDegrees: Float = 10f, // Gap at top for "breathing" look
) {
    val sweepAngle = 360f * progress - gapDegrees
    val startAngle = -90f + gapDegrees / 2

    androidx.compose.ui.graphics.Canvas(
        modifier
            .size(size)
            .then(modifier)
    ) {
        val radius = (size.value - strokeWidth.value) / 2f
        val center = Size(size.value / 2f, size.value / 2f)

        // Track
        drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = 360f - gapDegrees,
            useCenter = false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(strokeWidth.value, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = androidx.compose.ui.graphics.drawscope.Offset(0f, 0f),
            size = androidx.compose.ui.graphics.drawscope.Size(size.value, size.value),
        )

        // Progress
        if (progress > 0f) {
            drawArc(
                color = progressColor,
                startAngle = startAngle,
                sweepAngle = maxOf(sweepAngle, 0.1f), // Minimum visible
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(strokeWidth.value, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                topLeft = androidx.compose.ui.graphics.drawscope.Offset(0f, 0f),
                size = androidx.compose.ui.graphics.drawscope.Size(size.value, size.value),
            )
        }
    }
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

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(bottom = 16.dp), // Nav bar inset handled by parent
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
                        .fillMaxHeight()
                        .clickable(onClick = { onItemClick(index); haptic(HapticFeedbackConstants.VIRTUAL_KEY) })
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

@androidx.compose.ui.tooling.preview.Preview(name = "ToolCard", showBackground = true, backgroundColor = 0xFF131313)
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

@androidx.compose.ui.tooling.preview.Preview(name = "KeypadKey", showBackground = true, backgroundColor = 0xFF131313)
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

@androidx.compose.ui.tooling.preview.Preview(name = "Scrubber", showBackground = true, backgroundColor = 0xFF131313)
@Composable
fun ScrubberPreview() {
    GoTheme {
        var progress by remember { mutableStateOf(0.45f) }
        Scrubber(progress = progress, onProgressChange = { progress = it })
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Toggle", showBackground = true, backgroundColor = 0xFF131313)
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

@androidx.compose.ui.tooling.preview.Preview(name = "Chip", showBackground = true, backgroundColor = 0xFF131313)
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

@androidx.compose.ui.tooling.preview.Preview(name = "ProgressRing", showBackground = true, backgroundColor = 0xFF131313)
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

@androidx.compose.ui.tooling.preview.Preview(name = "BottomNav", showBackground = true, backgroundColor = 0xFF131313)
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