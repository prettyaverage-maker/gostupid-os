package com.gostupid.launcher.lock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.GoThemeLockScreen
import com.gostupid.launcher.KeypadKey
import com.gostupid.launcher.KeypadKeyStyle
import com.gostupid.launcher.ProgressRing
import com.gostupid.launcher.ToolCard
import com.gostupid.launcher.Status
import com.gostupid.launcher.finance.MarketsStore
import com.gostupid.launcher.finance.Portfolio
import com.gostupid.launcher.finance.Quote
import com.gostupid.launcher.finance.formatMoney
import com.gostupid.launcher.finance.formatPercent
import com.gostupid.launcher.finance.formatPrice
import com.gostupid.launcher.finance.indexNames
import com.gostupid.launcher.finance.label
import com.gostupid.launcher.finance.portfolio
import com.gostupid.launcher.music.NowPlaying
import com.gostupid.launcher.music.SpotifyPlayer
import com.gostupid.launcher.settings.LockWidgets
import com.gostupid.launcher.system.Torch
import kotlinx.coroutines.delay

data class LockMarkets(val indices: List<Quote>, val watchlist: List<Quote>, val portfolio: Portfolio?, val headlines: List<String>)

@Composable
fun LockScreen(status: Status, onUnlock: () -> Unit) {
    val context = LocalContext.current
    val store = remember { MarketsStore(context) }
    var version by remember { mutableIntStateOf(0) }
    var weather by remember { mutableStateOf<Weather?>(null) }
    var unread by remember { mutableIntStateOf(0) }
    var torch by remember { mutableStateOf(Torch.isOn) }
    var nextAlarm by remember { mutableStateOf<String?>(null) }

    remember { LockWidgets.load(context) }
    val widgetSet = LockWidgetSet(LockWidgets.markets, LockWidgets.weather, LockWidgets.messages, LockWidgets.music)

    // Only fetch what's switched on: market data stays off the network until you turn it on.
    LaunchedEffect(widgetSet.markets, widgetSet.weather) {
        while (true) {
            unread = unreadMessages(context)
            nextAlarm = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.triggerTime?.let {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it))
            }
            if (widgetSet.markets) { runCatching { store.refresh() }; version++ }
            if (widgetSet.weather) weather = WeatherSource.current(context)
            delay(60_000)
        }
    }

    val markets = remember(version) {
        val quotes = store.quotes
        LockMarkets(
            indices = indexNames.keys.mapNotNull { quotes[it] },
            watchlist = store.watchlist.mapNotNull { quotes[it] },
            portfolio = portfolio(store.holdings, quotes),
            headlines = store.headlines,
        )
    }

    LockContent(
        status = status,
        weather = weather,
        markets = markets,
        unread = unread,
        nextAlarm = nextAlarm,
        torchOn = torch,
        onUnlock = onUnlock,
        onCamera = { LockState.camera = true },
        onTorch = { torch = Torch.toggle(context) },
        music = SpotifyPlayer.now?.takeIf { SpotifyPlayer.onPhone },
        onMusicToggle = { SpotifyPlayer.togglePlay(context) },
        onMusicNext = { SpotifyPlayer.next(context) },
        widgets = widgetSet,
    )
}

/** Which lock screen widgets are showing. */
data class LockWidgetSet(val markets: Boolean = true, val weather: Boolean = true, val messages: Boolean = true, val music: Boolean = true)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LockContent(
    status: Status,
    weather: Weather?,
    markets: LockMarkets,
    unread: Int,
    torchOn: Boolean,
    nextAlarm: String? = null,
    onUnlock: () -> Unit,
    onCamera: () -> Unit,
    onTorch: () -> Unit,
    music: NowPlaying? = null,
    onMusicToggle: () -> Unit = {},
    onMusicNext: () -> Unit = {},
    widgets: LockWidgetSet = LockWidgetSet(),
) {
    var drag by remember { mutableFloatStateOf(0f) }
    val colors = MaterialTheme.colorScheme
    val dim = colors.onSurface.copy(alpha = 0.4f)

    GoThemeLockScreen {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black) // True black for OLED
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (drag < -150) onUnlock(); drag = 0f },
                        onVerticalDrag = { _, dy -> drag += dy },
                    )
                }
                .safeDrawingPadding()
        ) {
            // Top row
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("GOSTUPID", style = MaterialTheme.typography.labelSmall.copy(color = dim), modifier = Modifier.weight(1f))
                nextAlarm?.let {
                    Icon(Icons.Filled.Alarm, "Next alarm", tint = dim, modifier = Modifier.size(11.dp))
                    Text(" $it", style = MaterialTheme.typography.labelSmall.copy(color = dim))
                    Spacer(Modifier.width(16.dp))
                }
                Text(status.battery, style = MaterialTheme.typography.labelSmall.copy(color = dim))
            }

            Column(
                Modifier.fillMaxWidth().padding(top = 96.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(status.time, style = MaterialTheme.typography.displayLarge.copy(fontSize = 80.sp, lineHeight = 80.sp), maxLines = 1)
                Spacer(Modifier.height(10.dp))
                Text(
                    listOfNotNull(status.date, weather?.takeIf { widgets.weather }?.let { "${it.celsius}° ${it.label}".trim() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceVariant, letterSpacing = 0.02.em),
                    textAlign = TextAlign.Center,
                )
                if (widgets.messages && unread > 0) {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "$unread ${if (unread == 1) "MESSAGE" else "MESSAGES"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurface.copy(alpha = 0.7f)),
                    )
                }

                if (widgets.markets) {
                    Spacer(Modifier.height(44.dp))
                    markets.indices.forEach { q ->
                        Text(
                            "${label(q.symbol)}  ${formatPrice(q.price)}  ${formatPercent(q.changePercent)}",
                            style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface.copy(alpha = 0.8f)),
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    if (markets.watchlist.isNotEmpty()) {
                        Text(
                            markets.watchlist.joinToString("   ") { "${label(it.symbol)} ${formatPercent(it.changePercent)}" },
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                        )
                    }
                    markets.portfolio?.let { p ->
                        Text(
                            "PORTFOLIO  ${formatMoney(p.value)}",
                            style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                        Text(
                            "${if (p.dayChange >= 0) "+" else ""}${formatMoney(p.dayChange)} (${formatPercent(p.dayChangePercent)}) today",
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
                            maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                        )
                    }
                    if (markets.headlines.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(
                                markets.headlines.joinToString("   •   ").uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant.copy(alpha = 0.7f), letterSpacing = 0.12.em),
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, velocity = 40.dp),
                            )
                            EdgeFade(Modifier.align(Alignment.CenterStart), left = true)
                            EdgeFade(Modifier.align(Alignment.CenterEnd), left = false)
                        }
                    }
                }
            }

            // Now playing, above the bottom controls
            music?.takeIf { widgets.music }?.let { m ->
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 148.dp).padding(horizontal = 32.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${m.title} · ${m.artist}".uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant.copy(alpha = 0.8f)),
                        maxLines = 1,
                        modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2_000),
                    )
                    Icon(
                        if (m.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        if (m.paused) "Play" else "Pause",
                        tint = colors.onSurface,
                        modifier = Modifier.padding(start = 10.dp).size(40.dp).clip(CircleShape).clickable(onClick = onMusicToggle).padding(8.dp),
                    )
                    Icon(
                        Icons.Filled.SkipNext, "Next", tint = colors.onSurface,
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onMusicNext).padding(8.dp),
                    )
                }
            }

            // Bottom: torch on the left, camera on the right, unlock in the middle
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 32.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Bubble(Icons.Filled.FlashlightOn, "Torch", on = torchOn, onClick = onTorch)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Fingerprint, "Unlock",
                        tint = colors.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onUnlock).padding(10.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("SWIPE UP TO UNLOCK", style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurface.copy(alpha = 0.3f), fontSize = 9.sp), maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.outlineVariant))
                }
                Bubble(Icons.Filled.PhotoCamera, "Camera", on = false, onClick = onCamera)
            }
        }
    }
}

/** A round shortcut on the lock screen. Lit white while on. */
@Composable
private fun Bubble(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (on) colors.onSurface else Color.Black)
            .border(1.dp, if (on) colors.onSurface else colors.outlineVariant, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (on) Color.Black else colors.onSurface, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun IndexText(q: Quote) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${label(q.symbol)} ", style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)))
        Text(formatPrice(q.price), style = MaterialTheme.typography.labelMedium)
        Text(" ${formatPercent(q.changePercent)}", style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)))
    }
}

@Composable
private fun EdgeFade(modifier: Modifier, left: Boolean) {
    val colors = if (left) listOf(Color.Black, Color.Transparent) else listOf(Color.Transparent, Color.Black)
    Box(modifier.width(32.dp).height(16.dp).background(Brush.horizontalGradient(colors)).fillMaxHeight())
}