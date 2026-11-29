package com.gostupid.launcher.lock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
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
import com.gostupid.launcher.Colors
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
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

private val surface = Color(0xFF121414)
private val tertiary = Color(0xFFC8C6C5)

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
    Box(
        Modifier
            .fillMaxSize()
            .background(surface)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (drag < -150) onUnlock(); drag = 0f },
                    onVerticalDrag = { _, dy -> drag += dy },
                )
            }
            .safeDrawingPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("GOSTUPID", style = mono(9.sp, tertiary.copy(alpha = 0.6f)), modifier = Modifier.weight(1f))
            nextAlarm?.let {
                Icon(Icons.Filled.Alarm, "Next alarm", tint = tertiary.copy(alpha = 0.6f), modifier = Modifier.size(11.dp))
                Text(" $it    ", style = mono(9.sp, tertiary.copy(alpha = 0.6f)))
            }
            Text(status.battery, style = mono(9.sp, tertiary.copy(alpha = 0.6f)))
        }

        Column(Modifier.fillMaxWidth().padding(top = 92.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                status.time,
                style = androidx.compose.ui.text.TextStyle(fontFamily = Grotesk, fontSize = 72.sp, lineHeight = 72.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em, color = Colors.text),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                listOfNotNull(status.date, weather?.let { "${it.celsius}° ${it.label}".trim() }).joinToString(" · "),
                style = androidx.compose.ui.text.TextStyle(fontFamily = Grotesk, fontSize = 14.sp, color = tertiary.copy(alpha = 0.8f), letterSpacing = 0.02.em),
            )

            Spacer(Modifier.height(72.dp))
            markets.indices.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp)) {
                    pair.forEachIndexed { i, q ->
                        if (i > 0) Text("|", style = mono(11.sp, tertiary.copy(alpha = 0.3f)))
                        IndexText(q)
                    }
                }
            }
            if (markets.watchlist.isNotEmpty()) {
                Text(
                    markets.watchlist.joinToString("  •  ") { "${label(it.symbol)} ${formatPercent(it.changePercent)}" },
                    style = mono(9.sp, tertiary.copy(alpha = 0.7f), letterSpacing = 0.12),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
            }
            markets.portfolio?.let { p ->
                Text(
                    "PORTFOLIO ${formatMoney(p.value)}   ${if (p.dayChange >= 0) "+" else ""}${formatMoney(p.dayChange)} (${formatPercent(p.dayChangePercent)})",
                    style = mono(10.sp, Colors.text, weight = FontWeight.SemiBold),
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (markets.headlines.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        markets.headlines.joinToString("   •   ").uppercase(),
                        style = mono(9.sp, tertiary.copy(alpha = 0.6f), letterSpacing = 0.12),
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, velocity = 40.dp),
                    )
                    EdgeFade(Modifier.align(Alignment.CenterStart), left = true)
                    EdgeFade(Modifier.align(Alignment.CenterEnd), left = false)
                }
            }
            if (unread > 0) {
                Spacer(Modifier.height(28.dp))
                Text("$unread ${if (unread == 1) "MESSAGE" else "MESSAGES"}", style = mono(9.sp, tertiary.copy(alpha = 0.6f)))
            }
        }

        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.KeyboardArrowUp, null, tint = tertiary.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (torchOn) Colors.text else Color(0xFF181A1A))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    .combinedClickable(onClick = onCamera, onLongClick = onTorch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.PhotoCamera, "Camera, hold for torch",
                    tint = if (torchOn) surface else Colors.text, modifier = Modifier.size(19.dp))
            }
        }

        music?.let { m ->
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp).width(240.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${m.title} · ${m.artist}".uppercase(),
                    style = mono(9.sp, tertiary.copy(alpha = 0.7f)),
                    maxLines = 1,
                    modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2_000),
                )
                Icon(if (m.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (m.paused) "Play" else "Pause", tint = Colors.text,
                    modifier = Modifier.padding(start = 10.dp).size(36.dp).clip(CircleShape).combinedClickable(onClick = onMusicToggle).padding(8.dp))
                Icon(Icons.Filled.SkipNext, "Next", tint = Colors.text,
                    modifier = Modifier.size(36.dp).clip(CircleShape).combinedClickable(onClick = onMusicNext).padding(8.dp))
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SWIPE UP TO UNLOCK", style = mono(8.sp, tertiary.copy(alpha = 0.35f)))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF929090).copy(alpha = 0.4f)))
        }
    }
}

@Composable
private fun IndexText(q: Quote) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${label(q.symbol)} ", style = mono(11.sp, Colors.text.copy(alpha = 0.6f)))
        Text(formatPrice(q.price), style = mono(11.sp, Colors.text))
        Text(" ${formatPercent(q.changePercent)}", style = mono(11.sp, Colors.text.copy(alpha = 0.75f)))
    }
}

@Composable
private fun EdgeFade(modifier: Modifier, left: Boolean) {
    val colors = if (left) listOf(surface, Color.Transparent) else listOf(Color.Transparent, surface)
    Box(modifier.width(32.dp).height(16.dp).background(Brush.horizontalGradient(colors)).fillMaxHeight())
}

private fun mono(size: androidx.compose.ui.unit.TextUnit, color: Color, letterSpacing: Double = 0.08, weight: FontWeight = FontWeight.Medium) =
    androidx.compose.ui.text.TextStyle(fontFamily = Mono, fontSize = size, color = color, letterSpacing = letterSpacing.em, fontWeight = weight)
