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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Colors
import com.gostupid.launcher.Type
import kotlinx.coroutines.delay

/** Pure greyscale Material theme: no accent colour can leak into cursors, ripples, sliders or selections. */
private val mono = darkColorScheme(
    primary = Colors.text, onPrimary = Color.Black,
    primaryContainer = Color(0xFF292A2A), onPrimaryContainer = Colors.text,
    secondary = Colors.secondary, onSecondary = Color.Black,
    secondaryContainer = Color(0xFF292A2A), onSecondaryContainer = Colors.text,
    tertiary = Colors.secondary, onTertiary = Color.Black,
    background = Colors.background, onBackground = Colors.text,
    surface = Color(0xFF121414), onSurface = Colors.text,
    surfaceVariant = Color(0xFF292A2A), onSurfaceVariant = Colors.secondary,
    surfaceTint = Color.Transparent,
    outline = Color(0xFF5A5A5A), outlineVariant = Color(0xFF343535),
    error = Colors.text, onError = Color.Black,
)

@Composable
fun GoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = mono) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(handleColor = Colors.text, backgroundColor = Colors.text.copy(alpha = 0.3f)),
            content = content,
        )
    }
}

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
                style = Type.value.copy(color = Color.Black, fontSize = 12.sp),
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Colors.text).clickable { Notice.clear() }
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

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text) {
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1B1C1C)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = Colors.faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, style = Type.body.copy(fontSize = 15.sp, color = Colors.faint))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = Type.body.copy(fontSize = 15.sp),
                cursorBrush = SolidColor(Colors.text),
                keyboardOptions = KeyboardOptions(keyboardType = type),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Round icon with a mono label underneath, as in the in-call mockup. */
@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, size: Dp = 56.dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(if (active) Colors.text else Color(0xFF1B1C1C)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (active) Color.Black else Colors.text, modifier = Modifier.size(size * 0.43f))
        }
        Spacer(Modifier.height(6.dp))
        Text(label.uppercase(), style = Type.label.copy(fontSize = 10.sp, color = if (active) Colors.text else Colors.secondary))
    }
}

@Composable
fun PillButton(text: String, icon: ImageVector?, onClick: () -> Unit, filled: Boolean, modifier: Modifier = Modifier) {
    val fg = if (filled) Color.Black else Colors.text
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .then(if (filled) Modifier.background(Colors.text) else Modifier.border(1.dp, Colors.text.copy(alpha = 0.4f), RoundedCornerShape(50)))
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let {
            Icon(it, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), style = Type.label.copy(fontSize = 12.sp, color = fg, fontWeight = FontWeight.SemiBold))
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

