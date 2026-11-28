package com.gostupid.launcher.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.RoundaboutLeft
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Grotesk
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Status

/** Palette from the mockups, without their orange accent: the map stays black and white. */
object Ink {
    val surface = Color(0xFF121414)
    val raised = Color(0xFF292A2A)
    val text = Color(0xFFE3E2E2)
    val secondary = Color(0xFFC8C6C5)
    val muted = Color(0xFF8A8A8A)
    val faint = Color(0xFF5A5A5A)
}

object MapType {
    fun mono(size: TextUnit = 11.sp, color: Color = Ink.secondary, weight: FontWeight = FontWeight.Medium) =
        TextStyle(fontFamily = Mono, fontSize = size, letterSpacing = 0.1.em, fontWeight = weight, color = color)

    val headline = TextStyle(fontFamily = Grotesk, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.01).em, color = Ink.text)
    val title = TextStyle(fontFamily = Grotesk, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = Ink.text)
    val body = TextStyle(fontFamily = Grotesk, fontSize = 15.sp, lineHeight = 21.sp, color = Ink.text)
    val stat = TextStyle(fontFamily = Grotesk, fontSize = 26.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = Ink.text)
}

fun Modifier.panel(alpha: Float = 0.92f, radius: Dp = 8.dp) =
    clip(RoundedCornerShape(radius)).background(Ink.surface.copy(alpha = alpha))

@Composable
fun IconSquare(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    active: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) Ink.text else Ink.surface.copy(alpha = 0.75f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (active) Ink.surface else Ink.text, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun Chip(text: String, icon: ImageVector?, onClick: () -> Unit, selected: Boolean = false) {
    Row(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) Ink.text else Ink.surface.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (selected) Ink.surface else Ink.text
        icon?.let {
            Icon(it, null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text.uppercase(), style = MapType.mono(color = tint, weight = FontWeight.SemiBold))
    }
}

@Composable
fun PrimaryButton(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Ink.text)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let {
            Icon(it, null, tint = Ink.surface, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), style = MapType.mono(12.sp, Ink.surface, FontWeight.Bold), maxLines = 1, softWrap = false)
    }
}

/** Icon-over-label button, as in the mockup's STEPS / RE-ROUTE row. */
@Composable
fun ActionButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, inverted: Boolean = false) {
    val fg = if (inverted) Ink.surface else Ink.text
    Column(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (inverted) Ink.text else Ink.raised.copy(alpha = 0.8f))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(text.uppercase(), style = MapType.mono(9.sp, fg, FontWeight.SemiBold), maxLines = 1)
    }
}

/** 5G · WI-FI   22:14   84% — the telemetry line on top of every Maps screen. */
@Composable
fun StatusStrip(status: Status, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(status.network.uppercase(), style = MapType.mono(10.sp, Ink.secondary), modifier = Modifier.weight(1f), maxLines = 1)
        Text(status.time, style = MapType.mono(11.sp, Ink.text, FontWeight.SemiBold))
        Text(status.battery, style = MapType.mono(10.sp, Ink.secondary), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
fun SheetHandle() {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.raised))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = MapType.mono(10.sp, Ink.muted), modifier = modifier)

@Composable
fun PlaceRow(title: String, detail: String, onClick: () -> Unit, icon: ImageVector? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let {
            Icon(it, null, tint = Ink.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MapType.body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(detail, style = MapType.mono(11.sp, Ink.muted, FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun Turn.icon(): ImageVector = when (this) {
    Turn.Straight -> Icons.Filled.Straight
    Turn.SlightLeft -> Icons.Filled.TurnSlightLeft
    Turn.Left -> Icons.Filled.TurnLeft
    Turn.SharpLeft -> Icons.Filled.TurnSharpLeft
    Turn.SlightRight -> Icons.Filled.TurnSlightRight
    Turn.Right -> Icons.Filled.TurnRight
    Turn.SharpRight -> Icons.Filled.TurnSharpRight
    Turn.UTurn -> Icons.Filled.UTurnLeft
    Turn.Roundabout -> Icons.Filled.RoundaboutLeft
    Turn.Arrive -> Icons.Filled.Flag
}

fun compassLabel(bearing: Float): String {
    val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val normalized = ((bearing % 360) + 360) % 360
    return "${names[((normalized + 22.5f) / 45f).toInt() % 8]} ${normalized.toInt()}°"
}
