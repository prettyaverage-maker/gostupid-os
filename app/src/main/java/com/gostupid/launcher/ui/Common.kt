package com.gostupid.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.GoTheme
import kotlinx.coroutines.delay
import kotlin.Deprecated
import kotlin.ReplaceWith

/** In-app messages, used instead of system toasts (which would show the system's colours). */
object Notice {
    var text by mutableStateOf<String?>(null)
        private set
    private var serial = 0
    var id by mutableStateOf(0)
        private set

    fun show(message: String) {
        text = message
        id = ++serial
    }

    fun clear() { text = null }
}

@Composable
fun NoticeHost(modifier: Modifier = Modifier) {
    val message = Notice.text
    LaunchedEffect(Notice.id) {
        if (message != null) {
            delay(3_000)
            Notice.clear()
        }
    }
    Box(modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 80.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(message != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            Text(
                message.orEmpty(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.onSurface)
                    .clickable { Notice.clear() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** Lets a screen own the header: a custom title and a back arrow that steps back inside the screen. */
@Stable
class ScreenChrome {
    var title by mutableStateOf<String?>(null)
    var back by mutableStateOf<(() -> Unit)?>(null)
}

val LocalChrome = staticCompositionLocalOf { ScreenChrome() }

/** While [enabled], back (button or ←) runs [onBack] instead of leaving the screen. */
@Composable
fun InnerBack(enabled: Boolean, onBack: () -> Unit) {
    val chrome = LocalChrome.current
    val current by rememberUpdatedState(onBack)
    val handler = remember { { current() } }
    BackHandler(enabled) { current() }
    DisposableEffect(enabled) {
        if (enabled) chrome.back = handler
        onDispose { if (chrome.back === handler) chrome.back = null }
    }
}

@Composable
fun ScreenTitle(title: String?) {
    val chrome = LocalChrome.current
    DisposableEffect(title) {
        chrome.title = title
        onDispose { if (chrome.title == title) chrome.title = null }
    }
}

/**
 * Search field using design system tokens.
 * @param value Current text value
 * @param onChange Callback when text changes
 * @param hint Placeholder text
 * @param modifier Modifier for layout
 * @param type Keyboard type
 */
@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    type: KeyboardType = KeyboardType.Text,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(colors.surfaceVariant)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingIcon?.let {
            Icon(it, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        } ?: Icon(Icons.Filled.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))

        Spacer(Modifier.width(10.dp))

        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, color = colors.onSurfaceVariant))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = type),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        trailingIcon?.let {
            Spacer(Modifier.width(8.dp))
            Icon(it, null, tint = colors.onSurfaceVariant, modifier = Modifier
                .size(20.dp)
                .fillMaxHeight()
                .clickable(onClick = onTrailingClick ?: { })
                .padding(horizontal = 4.dp))
        }
    }
}

/**
 * @deprecated Use [KeypadKey] or [ToolCard] from LightOSComponents instead.
 * Migration: RoundAction(icon, label, onClick) → KeypadKey or ToolCard with icon
 */
@Deprecated(
    "Use KeypadKey or ToolCard from LightOSComponents",
    ReplaceWith("KeypadKey(digit = '1', onClick = { })")
)
@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, size: Dp = 56.dp) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(if (active) colors.primary else colors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (active) colors.onPrimary else colors.onSurface, modifier = Modifier.size(size * 0.43f))
        }
        Spacer(Modifier.height(6.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = if (active) colors.primary else colors.onSurfaceVariant))
    }
}

/**
 * Enhanced PillButton using design system tokens.
 * @param text Button text
 * @param icon Optional leading icon
 * @param onClick Click handler
 * @param filled Whether to use filled or outlined style
 * @param modifier Modifier for layout
 */
@Composable
fun PillButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    filled: Boolean = true,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val fg = if (filled) colors.onPrimary else colors.onSurface
    val bg = if (filled) colors.primary else Color.Transparent
    val borderColor = if (filled) Color.Transparent else colors.outline

    val filledModifier = if (filled) Modifier.background(bg) else Modifier.border(1.dp, borderColor, MaterialTheme.shapes.extraLarge)

    // Size first, then shape and fill, then the tap area, then the inner padding.
    Row(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(MaterialTheme.shapes.extraLarge)
            .then(filledModifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let {
            Icon(it, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = fg, fontWeight = FontWeight.SemiBold))
    }
}

/**
 * @deprecated Use [Toggle] from LightOSComponents instead.
 * Migration: TileView → Toggle(style = ToggleStyle.Chip) or Toggle(style = ToggleStyle.Switch)
 */
@Deprecated(
    "Use Toggle from LightOSComponents",
    ReplaceWith("Toggle(checked = false, onCheckedChange = { }, style = ToggleStyle.Chip)")
)
@Composable
fun TileView(
    label: String,
    icon: ImageVector? = null,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (active) colors.primaryContainer else colors.surfaceContainer)
            .clickable(onClick = onClick)
            .then(modifier)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon?.let {
                    Icon(it, null, tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Text(text = label, style = MaterialTheme.typography.bodyLarge, color = if (active) colors.onPrimaryContainer else colors.onSurface)
            }
            if (active) {
                Icon(Icons.Filled.Check, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Short time for lists: "12:35" today, "Tue" this week, "Jun 18" otherwise. */
fun shortTime(millis: Long, now: Long = System.currentTimeMillis()): String {
    val day = 24 * 60 * 60 * 1000L
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = now
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0); cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
    val startOfToday = cal.timeInMillis
    val pattern = when {
        millis >= startOfToday -> "HH:mm"
        millis >= startOfToday - 6 * day -> "EEE"
        else -> "MMM d"
    }
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(millis))
}

/**
 * Tap a contact or number anywhere and this asks what to do: call, message, or (optionally) open their card.
 * Draws over the whole screen with a dim backdrop; tapping outside closes it.
 */
@Composable
fun ContactActionSheet(
    name: String,
    number: String?,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onDismiss: () -> Unit,
    onView: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(Color.Black)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!number.isNullOrBlank() && number != name) Text(number, style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceVariant))
            Spacer(Modifier.height(4.dp))
            PillButton("Call", Icons.Filled.Call, { onDismiss(); onCall() }, filled = true, modifier = Modifier.fillMaxWidth())
            PillButton("Message", Icons.Filled.Message, { onDismiss(); onMessage() }, filled = false, modifier = Modifier.fillMaxWidth())
            onView?.let { PillButton("View contact", null, { onDismiss(); it() }, filled = false, modifier = Modifier.fillMaxWidth()) }
            Text(
                "CANCEL",
                style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(vertical = 14.dp),
            )
        }
    }
}
