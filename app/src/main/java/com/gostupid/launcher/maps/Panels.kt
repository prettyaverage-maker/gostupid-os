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
import com.gostupid.launcher.Status

data class QuickChip(val label: String, val icon: ImageVector, val query: String?)

private val edge = Modifier.safeDrawingPadding()

@Composable
fun ExploreOverlay(
    status: Status,
    chips: List<QuickChip>,
    bearing: Float,
    following: Boolean,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onChip: (QuickChip) -> Unit,
    onCompass: () -> Unit,
    onMyLocation: () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(edge)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            StatusStrip(status, Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconSquare(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 48.dp)
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.weight(1f).height(48.dp).panel().clickable(onClick = onSearch).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = Ink.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Search here", style = MapType.body.copy(color = Ink.muted))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { chip -> Chip(chip.label, chip.icon, { onChip(chip) }) }
            }
        }

        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (bearing !in -1f..1f && bearing !in 359f..361f) {
                IconSquare(Icons.Filled.Navigation, "North up", onCompass, size = 44.dp,
                    modifier = Modifier.rotate(-bearing))
            }
            IconSquare(Icons.Filled.MyLocation, "My location", onMyLocation, size = 52.dp, active = following)
        }

        Text(
            "© OpenStreetMap · OpenFreeMap · HERE",
            style = MapType.mono(8.sp, Ink.faint, FontWeight.Normal),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 8.dp),
        )
    }
}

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
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(Ink.surface).then(edge).imePadding().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(30.dp))
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(8.dp)).background(Ink.raised.copy(alpha = 0.6f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink.text,
                modifier = Modifier.clickable(onClick = onBack).padding(14.dp).size(22.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search for a place or address", style = MapType.body.copy(color = Ink.muted))
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MapType.body.copy(fontSize = 17.sp),
                    cursorBrush = SolidColor(Ink.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) {
                Icon(Icons.Filled.Close, "Clear", tint = Ink.secondary,
                    modifier = Modifier.clickable { onQuery("") }.padding(14.dp).size(20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        message?.let { Text(it, style = MapType.mono(11.sp, Ink.muted), modifier = Modifier.padding(8.dp)) }

        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
            if (query.isBlank()) {
                SavedRow(Icons.Filled.Home, "Home", home, distanceTo, onPick)
                SavedRow(Icons.Filled.Work, "Work", work, distanceTo, onPick)
                if (recents.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    SectionLabel("Recent")
                    recents.forEach { place -> PlaceRow(place.title, detail(place, distanceTo(place)), { onPick(place) }, Icons.Filled.History) }
                }
            } else {
                suggestions.forEach { suggestion ->
                    when (suggestion) {
                        is Suggestion.Query -> PlaceRow(suggestion.title, "Search nearby", { onQueryPick(suggestion.title) }, Icons.Filled.Search)
                        is Suggestion.Result -> PlaceRow(
                            suggestion.place.title,
                            detail(suggestion.place, suggestion.place.distanceMeters ?: distanceTo(suggestion.place)),
                            { onPick(suggestion.place) },
                            Icons.Filled.Place,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRow(icon: ImageVector, label: String, place: Place?, distanceTo: (Place) -> Int?, onPick: (Place) -> Unit) {
    if (place == null) {
        PlaceRow(label, "Search for an address, then tap SAVE", {}, icon)
    } else {
        PlaceRow(label, detail(place, distanceTo(place)), { onPick(place) }, icon)
    }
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
                        PrimaryButton("Start", Icons.Filled.Navigation, onStart, Modifier.weight(2.4f))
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
