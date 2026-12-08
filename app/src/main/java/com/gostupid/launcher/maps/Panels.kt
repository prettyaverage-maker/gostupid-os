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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import com.gostupid.launcher.together.ListRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.Status

data class QuickChip(val label: String, val icon: ImageVector, val query: String?)

private val edge = Modifier.safeDrawingPadding()

/** A saved place on the map: its name, and how long the drive is once that's known. */
data class PlaceChip(val label: String, val detail: String?)

/**
 * Explore: the map, and almost nothing on it. Home and Work sit top-left with their travel times;
 * "Where to?" is at the bottom, by the thumb. The strip it sits on rounds off the map above it.
 */
@Composable
fun ExploreOverlay(
    places: List<PlaceChip>,
    bearing: Float,
    following: Boolean,
    onSearch: () -> Unit,
    onPlace: (String) -> Unit,
    onCompass: () -> Unit,
    onMyLocation: () -> Unit,
    attribution: String = "© OpenStreetMap · OpenFreeMap · HERE",
) {
    Box(Modifier.fillMaxSize().then(edge)) {
        Row(Modifier.align(Alignment.TopStart).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            places.forEach { chip ->
                Text(
                    listOfNotNull(chip.label, chip.detail).joinToString(" · "),
                    style = Look.Name.copy(fontSize = 15.sp),
                    modifier = Modifier.clip(CircleShape).background(Color.Black).border(1.dp, Look.Faint, CircleShape)
                        .clickable { onPlace(chip.label) }.padding(horizontal = 13.dp, vertical = 7.dp).testTag("chip-${chip.label}"),
                )
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                // Google's map draws its own mark, so there is nothing to add for it.
                Text(attribution, style = MapType.mono(8.sp, Ink.faint, FontWeight.Normal))
                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End) {
                    if (bearing !in -1f..1f && bearing !in 359f..361f) RoundControl(Icons.Filled.Navigation, "North up", onCompass, Modifier.rotate(-bearing))
                    RoundControl(Icons.Filled.MyLocation, "My location", onMyLocation, active = following)
                }
            }
            MapFoot()
            Box(
                Modifier.fillMaxWidth().background(Color.Black)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSearch)
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp).testTag("where-to"),
            ) { Text("Where to?", style = Look.Field20.copy(color = Look.Muted)) }
        }
    }
}

/** Rounds off the bottom of the map where the black strip under it begins. */
@Composable
private fun MapFoot() {
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val r = size.height
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, size.width, size.height))
            addRoundRect(RoundRect(Rect(0f, -r, size.width, size.height), CornerRadius(r, r)))
        }
        // Only inside the cap itself: the rounded shape reaches above it.
        clipRect { drawPath(path, Color.Black) }
    }
}

@Composable
private fun RoundControl(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(if (active) Look.Ink else Color.Black).border(1.dp, Look.Faint, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = if (active) Color.Black else Look.Ink, modifier = Modifier.size(20.dp)) }
}

/**
 * Searching: the field stays at the bottom where "Where to?" was, the keyboard comes up under it,
 * and what's found stacks upward from it, so the likeliest answer is the shortest reach.
 */
@Composable
fun SearchOverlay(
    query: String,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    suggestions: List<Suggestion>,
    recents: List<Place>,
    home: Place?,
    work: Place?,
    message: String?,
    distanceTo: (Place) -> Int?,
    onPick: (Place) -> Unit,
    onQueryPick: (String) -> Unit,
    nearby: List<QuickChip> = emptyList(),
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(Color.Black).then(edge).imePadding().padding(horizontal = 14.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            if (query.isBlank()) {
                item { SavedRow("Home", home, distanceTo, onPick) }
                item { SavedRow("Work", work, distanceTo, onPick) }
                items(recents.size) { i -> val place = recents[i]; ListRow(place.title, detail(place, distanceTo(place)).uppercase(), trailing = "RECENT") { onPick(place) } }
            } else {
                items(suggestions.size) { i ->
                    when (val suggestion = suggestions[i]) {
                        is Suggestion.Query -> ListRow(suggestion.title, "SEARCH NEARBY") { onQueryPick(suggestion.title) }
                        is Suggestion.Result -> ListRow(
                            suggestion.place.title,
                            detail(suggestion.place, suggestion.place.distanceMeters ?: distanceTo(suggestion.place)).uppercase(),
                        ) { onPick(suggestion.place) }
                    }
                }
            }
        }
        message?.let { Text(it.uppercase(), style = Look.Meta, modifier = Modifier.padding(vertical = 6.dp)) }
        if (query.isBlank() && nearby.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            nearby.forEach { chip -> WordAction(chip.label.uppercase(), color = Look.Muted) { onQueryPick(chip.query ?: chip.label) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Where to?", style = Look.Field20.copy(color = Look.Ghost))
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = Look.Field20,
                    cursorBrush = SolidColor(Look.Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("map-search"),
                )
            }
            if (query.isNotEmpty()) Text("CLEAR", style = Look.Action.copy(color = Look.Muted),
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onQuery("") }.padding(start = 12.dp))
            else Text("‹ MAP", style = Look.Action.copy(color = Look.Muted),
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onBack).padding(start = 12.dp))
        }
    }
}

@Composable
private fun SavedRow(label: String, place: Place?, distanceTo: (Place) -> Int?, onPick: (Place) -> Unit) {
    if (place == null) ListRow(label, "FIND THE ADDRESS, THEN SAVE IT AS ${label.uppercase()}") {}
    else ListRow(label, detail(place, distanceTo(place)).uppercase()) { onPick(place) }
}

private fun detail(place: Place, distance: Int?): String =
    listOfNotNull(distance?.let(::formatDistance), place.address.ifBlank { null }).joinToString(" · ")

@Composable
fun ResultsOverlay(
    query: String,
    places: List<Place>,
    message: String?,
    distanceTo: (Place) -> Int?,
    onPick: (Place) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(edge)) {
        Row(
            Modifier.padding(12.dp).padding(top = 24.dp).fillMaxWidth().height(48.dp).panel().clickable(onClick = onSearch),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = Ink.secondary, modifier = Modifier.padding(start = 14.dp, end = 12.dp).size(20.dp))
            Text(query, style = MapType.body, modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Filled.Close, "Close", tint = Ink.secondary,
                modifier = Modifier.clickable(onClick = onClose).padding(14.dp).size(20.dp))
        }
        BottomSheet(Modifier.align(Alignment.BottomCenter)) {
            SectionLabel(message ?: "$query · ${places.size} results")
            Spacer(Modifier.height(6.dp))
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                places.forEach { place -> PlaceRow(place.title, detail(place, place.distanceMeters ?: distanceTo(place)), { onPick(place) }) }
            }
        }
    }
}

@Composable
fun PlaceSheetOverlay(
    place: Place,
    details: PlaceDetails?,
    distance: Int?,
    isHome: Boolean,
    isWork: Boolean,
    onDirections: () -> Unit,
    onCall: (String) -> Unit,
    onSaveHome: () -> Unit,
    onSaveWork: () -> Unit,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(edge)) {
        IconSquare(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClose, size = 48.dp,
            modifier = Modifier.padding(12.dp).padding(top = 24.dp))
        BottomSheet(Modifier.align(Alignment.BottomCenter)) {
            Text(place.title, style = MapType.headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            val meta = listOfNotNull(
                (details?.categories?.firstOrNull() ?: place.category)?.uppercase(),
                distance?.let(::formatDistance)?.uppercase(),
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) Text(meta, style = MapType.mono(10.sp, Ink.muted))
            if (place.address.isNotBlank() && place.address != place.title) {
                Spacer(Modifier.height(8.dp))
                Text(place.address, style = MapType.body.copy(color = Ink.secondary))
            }
            details?.let { d ->
                if (d.openNow != null || d.hours.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, null, tint = Ink.secondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        d.openNow?.let {
                            Text(if (it) "OPEN NOW" else "CLOSED", style = MapType.mono(10.sp, Ink.text, FontWeight.Bold))
                            Spacer(Modifier.width(10.dp))
                        }
                        d.hours.firstOrNull()?.let { Text(it, style = MapType.mono(10.sp, Ink.muted), maxLines = 1) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Directions", Icons.Filled.Directions, onDirections, Modifier.weight(2.3f))
                details?.phone?.let { phone ->
                    ActionButton("Call", Icons.Filled.Call, { onCall(phone) }, Modifier.weight(1f))
                }
                ActionButton(if (isHome) "Home ✓" else "Home", Icons.Filled.Home, onSaveHome, Modifier.weight(1f))
                ActionButton(if (isWork) "Work ✓" else "Work", Icons.Filled.Work, onSaveWork, Modifier.weight(1f))
            }
        }
    }
}

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

@Composable
fun RoutePreviewOverlay(
    status: Status,
    destination: Place,
    stops: List<Place>,
    mode: Mode,
    routes: Loadable<List<Route>>,
    selected: Int,
    onMode: (Mode) -> Unit,
    transit: Loadable<List<TransitRoute>> = Loadable.Loading,
    onSelect: (Int) -> Unit,
    onSteps: () -> Unit,
    onStart: () -> Unit,
    startLabel: String = "Start",
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(edge)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            StatusStrip(status, Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(6.dp))
            Column(Modifier.fillMaxWidth().panel().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconSquare(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("FROM  YOUR LOCATION", style = MapType.mono(10.sp, Ink.muted))
                        stops.forEach { Text("VIA  ${it.title.uppercase()}", style = MapType.mono(10.sp, Ink.muted), maxLines = 1) }
                        Text(destination.title, style = MapType.title.copy(fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mode.entries.forEach { m ->
                        val icon = when (m) {
                            Mode.Drive -> Icons.Filled.DirectionsCar
                            Mode.Walk -> Icons.AutoMirrored.Filled.DirectionsWalk
                            Mode.Bike -> Icons.AutoMirrored.Filled.DirectionsBike
                            Mode.Transit -> Icons.Filled.DirectionsTransit
                        }
                        Chip(m.label, icon, { onMode(m) }, selected = m == mode)
                    }
                }
            }
        }

        BottomSheet(Modifier.align(Alignment.BottomCenter)) {
            if (mode == Mode.Transit) {
                TransitOptions(transit, selected, onSelect, onSteps)
                return@BottomSheet
            }
            when (routes) {
                Loadable.Loading -> Text("Finding the best routes…", style = MapType.mono(11.sp, Ink.muted), modifier = Modifier.padding(vertical = 16.dp))
                is Loadable.Failed -> Text(routes.message, style = MapType.body.copy(color = Ink.secondary), modifier = Modifier.padding(vertical = 16.dp))
                is Loadable.Ready -> {
                    routes.value.forEachIndexed { i, route ->
                        RouteRow(route, i == selected, i == 0) { onSelect(i) }
                        Spacer(Modifier.height(6.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Steps", Icons.Filled.FormatListNumbered, onSteps, Modifier.weight(1f))
                        PrimaryButton(startLabel, Icons.Filled.Navigation, onStart, Modifier.weight(2.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitOptions(transit: Loadable<List<TransitRoute>>, selected: Int, onSelect: (Int) -> Unit, onItinerary: () -> Unit) {
    when (transit) {
        Loadable.Loading -> Text("Finding buses, trains and ferries…", style = MapType.mono(11.sp, Ink.muted), modifier = Modifier.padding(vertical = 16.dp))
        is Loadable.Failed -> Text(transit.message, style = MapType.body.copy(color = Ink.secondary), modifier = Modifier.padding(vertical = 16.dp))
        is Loadable.Ready -> {
            if (transit.value.isEmpty()) {
                Text("No public transport found for this trip.", style = MapType.body.copy(color = Ink.secondary), modifier = Modifier.padding(vertical = 16.dp))
                return
            }
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                transit.value.forEachIndexed { i, route ->
                    TransitRow(route, i == selected) { onSelect(i) }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Itinerary", Icons.Filled.FormatListNumbered, onItinerary, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RouteRow(route: Route, selected: Boolean, fastest: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Ink.raised else Ink.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(formatDuration(route.durationSeconds), style = MapType.stat.copy(fontSize = 21.sp, color = if (selected) Ink.text else Ink.secondary))
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(formatDistance(route.lengthMeters), route.via?.let { "via $it" }).joinToString(" · "),
                style = MapType.mono(11.sp, Ink.muted, FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("ARRIVE ${formatEta(route.durationSeconds)}", style = MapType.mono(10.sp, Ink.text, FontWeight.SemiBold))
            if (fastest) Text("FASTEST", style = MapType.mono(9.sp, Ink.muted))
        }
    }
}

@Composable
fun BottomSheet(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(Ink.surface.copy(alpha = 0.97f))
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        SheetHandle()
        content()
    }
}

@Composable
fun StepsSheet(destination: String, route: Route, distances: List<Double>, alongMeters: Double, activeIndex: Int, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.surface.copy(alpha = 0.5f)).clickable(onClick = onClose)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Ink.surface)
                .clickable(enabled = false) {}
                .then(edge)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SheetHandle()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ROUTE STEPS", style = MapType.title.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
                IconSquare(Icons.Filled.Close, "Close", onClose, size = 34.dp)
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                route.maneuvers.forEachIndexed { i, m ->
                    val active = i == activeIndex
                    val ahead = (distances.getOrNull(i) ?: 0.0) - alongMeters
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                            .background(if (active) Ink.raised else Ink.surface).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("%02d".format(i + 1), style = MapType.mono(10.sp, if (active) Ink.text else Ink.muted, FontWeight.Bold))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.headline(destination), style = MapType.body.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Normal))
                            if (ahead > 0) Text("IN ${formatDistance(ahead.toInt()).uppercase()}", style = MapType.mono(10.sp, Ink.muted))
                        }
                        Icon(m.turn.icon(), null, tint = if (active) Ink.text else Ink.secondary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}
