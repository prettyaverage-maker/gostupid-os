package com.gostupid.launcher.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsSubway
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale

enum class TransitKind { Walk, Bus, Train, Metro, Tram, Ferry, Other }

data class TransitLeg(
    val kind: TransitKind,
    val line: String?,
    val headsign: String?,
    val from: String,
    val to: String,
    val depart: Long,
    val arrive: Long,
    val stops: Int,
    val lengthMeters: Int,
    val path: List<LatLng>,
) {
    val walking get() = kind == TransitKind.Walk
    val label get() = if (walking) "Walk" else listOfNotNull(kind.name.uppercase(), line).joinToString(" ")
}

data class TransitRoute(val legs: List<TransitLeg>) {
    val depart get() = legs.firstOrNull()?.depart ?: 0L
    val arrive get() = legs.lastOrNull()?.arrive ?: 0L
    val durationSeconds get() = ((arrive - depart) / 1000).toInt()
    val walkMeters get() = legs.filter { it.walking }.sumOf { it.lengthMeters }
    val transfers get() = (legs.count { !it.walking } - 1).coerceAtLeast(0)
    val path get() = legs.flatMap { it.path }
}

/** Public transport routes from HERE's Public Transit API (same key as the rest of Maps). */
internal suspend fun HereClient.hereTransit(from: LatLng, to: LatLng): List<TransitRoute> = parseTransit(
    get(
        "https://transit.router.hereapi.com/v8/routes",
        "origin" to from.toString(),
        "destination" to to.toString(),
        "return" to "polyline,travelSummary,intermediate",
        "alternatives" to "3",
        "lang" to Locale.getDefault().toLanguageTag(),
    )
)

fun parseTransit(json: JSONObject): List<TransitRoute> {
    val routes = json.optJSONArray("routes") ?: return emptyList()
    return (0 until routes.length()).mapNotNull { r ->
        val sections = routes.getJSONObject(r).optJSONArray("sections") ?: return@mapNotNull null
        TransitRoute((0 until sections.length()).map { parseLeg(sections.getJSONObject(it)) }).takeIf { it.legs.isNotEmpty() }
    }
}

private fun parseLeg(s: JSONObject): TransitLeg {
    val transport = s.optJSONObject("transport")
    val departure = s.optJSONObject("departure")
    val arrival = s.optJSONObject("arrival")
    val mode = transport?.optString("mode").orEmpty()
    val kind = when {
        s.optString("type") == "pedestrian" || mode == "pedestrian" -> TransitKind.Walk
        mode == "bus" || mode == "busRapid" || mode == "privateBus" -> TransitKind.Bus
        mode == "subway" -> TransitKind.Metro
        mode == "lightRail" || mode == "tram" || mode == "monorail" -> TransitKind.Tram
        mode == "ferry" -> TransitKind.Ferry
        "Train" in mode || "train" in mode || mode == "highSpeedTrain" -> TransitKind.Train
        else -> TransitKind.Other
    }
    return TransitLeg(
        kind = kind,
        line = transport?.optString("name")?.ifBlank { null } ?: transport?.optString("shortName")?.ifBlank { null },
        headsign = transport?.optString("headsign")?.ifBlank { null },
        from = placeName(departure, "your location"),
        to = placeName(arrival, "destination"),
        depart = time(departure),
        arrive = time(arrival),
        stops = (s.optJSONArray("intermediateStops")?.length() ?: 0) + if (kind == TransitKind.Walk) 0 else 1,
        lengthMeters = s.optJSONObject("travelSummary")?.optInt("length") ?: 0,
        path = s.optString("polyline").takeIf { it.isNotEmpty() }?.let { runCatching { FlexiblePolyline.decode(it) }.getOrNull() }.orEmpty(),
    )
}

private fun placeName(point: JSONObject?, fallback: String): String {
    val place = point?.optJSONObject("place") ?: return fallback
    return place.optString("name").ifBlank { fallback }
}

private fun time(point: JSONObject?): Long =
    point?.optString("time")?.takeIf { it.isNotBlank() }?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

private val clock get() = SimpleDateFormat("HH:mm", Locale.getDefault())
fun formatClock(millis: Long): String = if (millis == 0L) "--:--" else clock.format(Date(millis))

fun TransitKind.icon(): ImageVector = when (this) {
    TransitKind.Walk -> Icons.AutoMirrored.Filled.DirectionsWalk
    TransitKind.Bus -> Icons.Filled.DirectionsBus
    TransitKind.Train -> Icons.Filled.Train
    TransitKind.Metro -> Icons.Filled.DirectionsSubway
    TransitKind.Tram -> Icons.Filled.Tram
    TransitKind.Ferry -> Icons.Filled.DirectionsBoat
    TransitKind.Other -> Icons.Filled.DirectionsTransit
}

@Composable
fun TransitRow(route: TransitRoute, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (selected) Ink.raised else Ink.surface)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${formatClock(route.depart)} → ${formatClock(route.arrive)}", style = MapType.stat.copy(fontSize = 19.sp, color = if (selected) Ink.text else Ink.secondary),
                modifier = Modifier.weight(1f))
            Text(formatDuration(route.durationSeconds).uppercase(), style = MapType.mono(10.sp, Ink.text, FontWeight.SemiBold))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            route.legs.filter { !it.walking || it.lengthMeters > 80 }.forEachIndexed { i, leg ->
                if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Ink.faint, modifier = Modifier.size(14.dp))
                Icon(leg.kind.icon(), null, tint = if (leg.walking) Ink.muted else Ink.text, modifier = Modifier.size(15.dp))
                leg.line?.takeIf { !leg.walking }?.let {
                    Spacer(Modifier.width(3.dp))
                    Text(it, style = MapType.mono(10.sp, Ink.text, FontWeight.Bold), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            listOf(
                if (route.transfers == 0) "DIRECT" else "${route.transfers} TRANSFER${if (route.transfers > 1) "S" else ""}",
                "WALK ${formatDistance(route.walkMeters).uppercase()}",
            ).joinToString(" · "),
            style = MapType.mono(9.sp, Ink.muted),
        )
    }
}

/** The whole trip as a timeline: when to leave, where to board, how many stops, where to get off. */
@Composable
fun TransitItinerary(destination: String, route: TransitRoute, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.surface.copy(alpha = 0.5f)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 680.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(Ink.surface)
                .clickable(enabled = false) {}.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SheetHandle()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ITINERARY", style = MapType.title.copy(fontSize = 18.sp))
                    Text("${formatClock(route.depart)} → ${formatClock(route.arrive)} · ${formatDuration(route.durationSeconds)}".uppercase(),
                        style = MapType.mono(10.sp, Ink.muted))
                }
                IconSquare(Icons.Filled.Close, "Close", onClose, size = 34.dp)
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                route.legs.forEach { leg -> LegRow(leg, destination) }
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatClock(route.arrive), style = MapType.mono(11.sp, Ink.text, FontWeight.Bold), modifier = Modifier.width(52.dp))
                    Text("Arrive at $destination", style = MapType.body.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@Composable
private fun LegRow(leg: TransitLeg, destination: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(if (leg.walking) Ink.surface else Ink.raised.copy(alpha = 0.6f)).padding(10.dp)) {
        Text(formatClock(leg.depart), style = MapType.mono(11.sp, Ink.text, FontWeight.Bold), modifier = Modifier.width(52.dp))
        Icon(leg.kind.icon(), null, tint = if (leg.walking) Ink.muted else Ink.text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (leg.walking) {
                val to = if (leg.to == "destination") destination else leg.to
                Text("Walk ${formatDistance(leg.lengthMeters)} to $to", style = MapType.body)
                Text(formatDuration(((leg.arrive - leg.depart) / 1000).toInt()).uppercase(), style = MapType.mono(9.sp, Ink.muted))
            } else {
                Text("Board ${leg.label}${leg.headsign?.let { " towards $it" }.orEmpty()}", style = MapType.body.copy(fontWeight = FontWeight.Medium))
                Text("FROM ${leg.from.uppercase()}", style = MapType.mono(9.sp, Ink.secondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${leg.stops} STOP${if (leg.stops == 1) "" else "S"} · GET OFF AT ${leg.to.uppercase()} · ${formatClock(leg.arrive)}",
                    style = MapType.mono(9.sp, Ink.muted))
            }
        }
    }
}
