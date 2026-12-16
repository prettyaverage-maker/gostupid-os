package com.gostupid.launcher.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Status
import com.gostupid.launcher.paper.Paper

/** Everything the navigation HUD shows, computed by the Maps screen on every GPS fix. */
data class NavUi(
    val turn: Turn?,
    val metersToNext: Int,
    val headline: String,
    val thenLine: String?,
    val legFraction: Float,
    val tripFraction: Float,
    val heading: Float,
    val speedKmh: Int?,
    val limitKmh: Int?,
    val remainingSeconds: Int,
    val remainingMeters: Int,
    val eta: String,
    val nextCue: String?,
    val note: String?,
    val arrived: Boolean,
    val destination: String,
    val voiceOn: Boolean,
    val following: Boolean,
    val tilted: Boolean,
)

@Composable
fun NavHud(
    ui: NavUi,
    status: Status,
    onBack: () -> Unit,
    onVoice: () -> Unit,
    onSearchAlong: () -> Unit,
    onOverview: () -> Unit,
    onRecenter: () -> Unit,
    onTilt: () -> Unit,
    onSteps: () -> Unit,
    onReroute: () -> Unit,
    onExit: () -> Unit,
) {
    val scrim = Ink.surface
    Box(Modifier.fillMaxSize()) {
        // Top: telemetry, app bar, maneuver card
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to scrim.copy(alpha = 0.96f), 0.7f to scrim.copy(alpha = 0.75f), 1f to Color.Transparent))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 14.dp, end = 14.dp, bottom = 26.dp)
        ) {
            StatusStrip(status)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconSquare(Icons.AutoMirrored.Filled.ArrowBack, "Back to route", onBack, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Text("NAVIGATION", style = MapType.title.copy(fontSize = 19.sp), modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconSquare(if (ui.voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, "Voice", onVoice, size = 36.dp)
                    IconSquare(Icons.Filled.Search, "Search along route", onSearchAlong, size = 36.dp)
                    IconSquare(Icons.Filled.Map, "Route overview", onOverview, size = 36.dp, active = !ui.following)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Paper.Card),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon((ui.turn ?: Turn.Straight).icon(), null, tint = Ink.text, modifier = Modifier.size(34.dp))
                    if (ui.turn != null && !ui.arrived) {
                        Text(formatDistance(ui.metersToNext).uppercase(), style = MapType.mono(9.sp, Ink.text, FontWeight.Medium))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(ui.headline, style = MapType.headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    ui.thenLine?.let {
                        Spacer(Modifier.height(3.dp))
                        Text(it.uppercase(), style = MapType.mono(10.sp, Ink.secondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    ui.note?.let {
                        Spacer(Modifier.height(3.dp))
                        Text(it.uppercase(), style = MapType.mono(10.sp, Ink.text, FontWeight.Medium))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            ProgressBar(ui.legFraction)
        }

        // Compass and speed pods
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 205.dp, start = 14.dp, end = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Row(Modifier.panel(0.92f, 14.dp).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Navigation, null, tint = Ink.text, modifier = Modifier.size(15.dp).rotate(ui.heading))
                Spacer(Modifier.width(6.dp))
                Text(compassLabel(ui.heading), style = MapType.mono(10.sp, Ink.text, FontWeight.Medium))
            }
            Spacer(Modifier.weight(1f))
            ui.speedKmh?.let { speed ->
                Column(Modifier.widthIn(min = 92.dp).panel(0.92f, 14.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$speed", style = MapType.stat.copy(fontSize = 36.sp, lineHeight = 36.sp))
                        Spacer(Modifier.width(4.dp))
                        Text("KM/H", style = MapType.mono(9.sp, Ink.secondary), modifier = Modifier.padding(bottom = 3.dp))
                    }
                    ui.limitKmh?.let { limit ->
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (speed > limit) Ink.text else Ink.faint))
                            Spacer(Modifier.width(5.dp))
                            Text("LIMIT $limit", style = MapType.mono(9.sp, if (speed > limit) Ink.text else Ink.secondary, FontWeight.Medium))
                        }
                    }
                }
            }
        }

        // Bottom dock
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.25f to scrim.copy(alpha = 0.85f), 1f to scrim))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 14.dp, end = 14.dp, top = 40.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.align(Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!ui.following) IconSquare(Icons.Filled.MyLocation, "Re-centre", onRecenter, size = 44.dp)
                IconSquare(Icons.Filled.ViewInAr, "3D view", onTilt, size = 44.dp, active = ui.tilted)
            }
            if (ui.arrived) {
                ArrivedCard(ui.destination, onExit)
                return@Column
            }
            ProgressBar(ui.tripFraction)
            Row(Modifier.fillMaxWidth().panel(0.92f).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val (time, timeUnit) = splitDuration(ui.remainingSeconds)
                val (dist, distUnit) = splitDistance(ui.remainingMeters)
                Stat(time, timeUnit, Modifier.weight(1f))
                Divider()
                Stat(dist, distUnit, Modifier.weight(1f))
                Divider()
                Stat(ui.eta, "ETA", Modifier.weight(1f))
            }
            ui.nextCue?.let { cue ->
                Row(Modifier.fillMaxWidth().panel(0.92f, 14.dp).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NearMe, null, tint = Ink.text, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(cue, style = MapType.body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatDistance(ui.metersToNext).uppercase(), style = MapType.mono(10.sp, Ink.text, FontWeight.Medium))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Steps", Icons.Filled.FormatListNumbered, onSteps, Modifier.weight(3f))
                ActionButton("Re-route", Icons.AutoMirrored.Filled.AltRoute, onReroute, Modifier.weight(5f))
                ActionButton("Exit", Icons.Filled.Close, onExit, Modifier.weight(4f), inverted = true)
            }
        }
    }
}

@Composable
private fun ArrivedCard(destination: String, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().panel(0.95f).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Flag, null, tint = Ink.text, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("You have arrived", style = MapType.headline)
        }
        Spacer(Modifier.height(4.dp))
        Text(destination, style = MapType.body.copy(color = Ink.secondary))
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Done", null, onDone, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.raised.copy(alpha = 0.6f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Ink.text))
    }
}

@Composable
private fun Stat(value: String, unit: String, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Text(value, style = MapType.stat)
        Spacer(Modifier.width(4.dp))
        Text(unit, style = MapType.mono(9.sp, Ink.secondary), modifier = Modifier.padding(bottom = 2.dp))
    }
}

@Composable
private fun Divider() = Box(Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.1f)))

fun splitDuration(seconds: Int): Pair<String, String> {
    val minutes = (seconds + 59) / 60
    return if (minutes < 60) "$minutes" to "MIN" else "${minutes / 60}:${"%02d".format(minutes % 60)}" to "HR"
}

fun splitDistance(meters: Int): Pair<String, String> = when {
    meters < 1000 -> "${(meters / 10) * 10}" to "M"
    meters < 100_000 -> "%.1f".format(meters / 1000.0) to "KM"
    else -> "${meters / 1000}" to "KM"
}
