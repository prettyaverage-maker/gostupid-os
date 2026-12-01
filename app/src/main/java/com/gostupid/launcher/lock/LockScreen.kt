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

    LaunchedEffect(Unit) {
        while (true) {
            unread = unreadMessages(context)
            nextAlarm = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.triggerTime?.let {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it))
            }
            runCatching { store.refresh() }
            version++
            weather = WeatherSource.current(context)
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
    )
}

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
) {
    var drag by remember { mutableFloatStateOf(0f) }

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
            // Top status row
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "LIGHTOS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.weight(1f),
                )

                nextAlarm?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Alarm, "Next alarm", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), modifier = Modifier.size(11.dp))
                        androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)),
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
                    }
                }

                Text(
                    status.battery,
                    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)),
                )
            }

            Column(
                Modifier.fillMaxWidth().padding(top = 80.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Clock
                Text(
                    status.time,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp, lineHeight = 72.sp),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))

                // Date + Weather
                Text(
                    listOfNotNull(status.date, weather?.let { "${it.celsius}° ${it.label}".trim() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.02.em,
                    ),
                    textAlign = TextAlign.Center,
                )

                androidx.compose.foundation.layout.Spacer(Modifier.height(48.dp))

                // Markets with ProgressRing
                markets.indices.chunked(2).forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 10.dp).fillMaxWidth(),
                    ) {
                        pair.forEachIndexed { i, q ->
                            if (i > 0) {
                                Box(
                                    modifier = Modifier.width(1.dp).height(12.dp).background(MaterialTheme.colorScheme.outlineVariant),
                                )
                            }
                            IndexText(q)
                        }
                    }
                }

                if (markets.watchlist.isNotEmpty()) {
                    Text(
                        markets.watchlist.joinToString("  •  ") { "${label(it.symbol)} ${formatPercent(it.changePercent)}" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.12.em,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                }

                markets.portfolio?.let { p ->
                    ProgressRing(
                        progress = (p.dayChangePercent / 100.0).coerceIn(-1.0, 1.0).toFloat(),
                        size = 56.dp,
                        strokeWidth = 3.dp,
                        modifier = Modifier.padding(bottom = 8.dp),
                        progressColor = if (p.dayChange >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    Text(
                        "Portfolio ${formatMoney(p.value)}   ${if (p.dayChange >= 0) "+" else ""}${formatMoney(p.dayChange)} (${formatPercent(p.dayChangePercent)})",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                if (markets.headlines.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            markets.headlines.joinToString("   •   ").uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                letterSpacing = 0.12.em,
                            ),
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, velocity = 40.dp),
                        )
                        EdgeFade(Modifier.align(Alignment.CenterStart), left = true)
                        EdgeFade(Modifier.align(Alignment.CenterEnd), left = false)
                    }
                }

                if (unread > 0) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
                    Text(
                        "$unread ${if (unread == 1) "Message" else "Messages"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
                    )
                }
            }

            // Bottom left: Camera/Torch
            Column(
                Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), modifier = Modifier.size(14.dp))
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (torchOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .combinedClickable(onClick = onCamera, onLongClick = onTorch),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.PhotoCamera,
                        "Camera, hold for torch",
                        tint = if (torchOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Bottom center: Music
            music?.let { m ->
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp).width(280.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${m.title} · ${m.artist}".uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        ),
                        maxLines = 1,
                        modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2_000),
                    )
                    Icon(
                        if (m.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        if (m.paused) "Play" else "Pause",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onMusicToggle)
                            .padding(8.dp),
                    )
                    Icon(
                        Icons.Filled.SkipNext,
                        "Next",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onMusicNext)
                            .padding(8.dp),
                    )
                }
            }

            // Bottom center: Swipe indicator
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "SWIPE UP TO UNLOCK",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    ),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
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