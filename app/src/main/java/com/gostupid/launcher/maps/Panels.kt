package com.gostupid.launcher.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Field
import com.gostupid.launcher.paper.Hairline
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.PaperCard
import com.gostupid.launcher.paper.Seek
import com.gostupid.launcher.paper.Table
import com.gostupid.launcher.together.ListRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.WordAction

data class QuickChip(val label: String, val icon: ImageVector, val query: String?)

/** A saved place on the map: its name, and how long the drive is once that's known. */
data class PlaceChip(val label: String, val detail: String?)

/** How far the lens and the cards keep from the map's edges, and how high the lens stands off its foot. */
private val Side = 16.dp
private val LensFoot = 24.dp
private val Pill = RoundedCornerShape(14.dp)

/**
 * Explore: the map, and little on it. Its title block is in one corner and FOLD in the other; Home and
 * Work sit under the title with their travel times. The lens that searches is by the thumb (see
 * [MapLens]), and the way back to where you are is opposite it.
 */
@Composable
fun ExploreOverlay(
    places: List<PlaceChip>,
    bearing: Float,
    following: Boolean,
    onPlace: (String) -> Unit,
    onCompass: () -> Unit,
    onMyLocation: () -> Unit,
    title: MapTitle? = null,
    onFold: (() -> Unit)? = null,
    attribution: String = "© OpenStreetMap · OpenFreeMap · HERE",
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.TopStart)) {
            MapTop(title, bearing, onCompass, onFold)
            Row(Modifier.padding(start = Side), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                places.forEach { chip ->
                    Box(
                        Modifier.heightIn(min = Paper.Press).background(Paper.Card, Pill)
                            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onPlace(chip.label) }
                            .padding(horizontal = 14.dp).testTag("chip-${chip.label}"),
                        contentAlignment = Alignment.Center,
                    ) { Text(listOfNotNull(chip.label, chip.detail).joinToString(" · ").uppercase(), style = Paper.Cell, maxLines = 1) }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = Side, bottom = LensFoot), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(if (following) Paper.Ink else Paper.Well)
                    .clickable(role = Role.Button, onClick = onMyLocation).testTag("my-location"),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.MyLocation, "My location", tint = if (following) Paper.OnInk else Paper.Ink, modifier = Modifier.size(20.dp)) }
            // Google's map draws its own mark, so there is nothing to add for it.
            if (attribution.isNotEmpty()) Text(attribution.uppercase(), style = Paper.Mark.copy(fontSize = 8.sp), maxLines = 1, modifier = Modifier.background(Paper.Ground, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp).testTag("map-credit"))
        }
    }
}

/**
 * The lens by the thumb, over the map: pressed, it grows into the field that asks "Where to?" and the
 * keyboard comes up under it. [searching] says whether it should be open (it is also opened from elsewhere:
 * a saved place not yet set, or searching again from a list of results); [onSearching] hears each opening
 * and closing.
 */
@Composable
fun MapLens(query: String, onQuery: (String) -> Unit, searching: Boolean, onSearching: (Boolean) -> Unit, onSubmit: () -> Unit) {
    Box(Modifier.fillMaxSize().imePadding()) {
        Seek(
            query, onQuery, "Where to?",
            Modifier.align(Alignment.BottomStart).padding(start = Side, end = Side, bottom = LensFoot).fillMaxWidth(),
            label = "Search places", closeLabel = "Back to the map", onOpen = onSearching, onSearch = onSubmit, ask = searching,
        )
    }
}

/**
 * Searching: the field is the lens grown open, at the foot where it was; the keyboard comes up under it,
 * and what's found stacks upward from it, so the likeliest answer is the shortest reach.
 */
@Composable
fun SearchOverlay(
    query: String,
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
    // Black to the foot, and its rows clear of the lens standing there.
    Column(Modifier.fillMaxSize().background(Paper.Ground).imePadding().padding(start = Side + 4.dp, end = Side + 4.dp, bottom = LensFoot + 48.dp + 6.dp)) {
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
    }
}

@Composable
private fun SavedRow(label: String, place: Place?, distanceTo: (Place) -> Int?, onPick: (Place) -> Unit) {
    if (place == null) ListRow(label, "FIND THE ADDRESS, THEN SAVE IT AS ${label.uppercase()}") {}
    else ListRow(label, detail(place, distanceTo(place)).uppercase()) { onPick(place) }
}

private fun detail(place: Place, distance: Int?): String =
    listOfNotNull(distance?.let(::formatDistance), place.address.ifBlank { null }).joinToString(" · ")

/** A card at the foot of the map, clear of its edges. Pressing it never reaches the map under it. */
@Composable
fun MapCard(modifier: Modifier = Modifier, maxHeight: Dp = Dp.Unspecified, content: @Composable ColumnScope.() -> Unit) {
    PaperCard(
        modifier.padding(start = Side, end = Side, bottom = Side).heightIn(max = maxHeight).clip(RoundedCornerShape(Paper.Corner))
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = false) {},
        content = content,
    )
}

/** The words at the foot of a card: side by side, and onto a second line when there are too many for one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Words(content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) { content() }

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
    Box(Modifier.fillMaxSize()) {
        MapCard(Modifier.align(Alignment.BottomCenter).testTag("results")) {
            CardHeader("Results", if (message == null) "${places.size} found" else "")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(query, style = Paper.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                message?.let { Text(it, style = Paper.Sub) }
            }
            if (places.isNotEmpty()) {
                Hairline()
                Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
                    places.forEach { place -> PlaceRow(place.title, detail(place, place.distanceMeters ?: distanceTo(place)), { onPick(place) }) }
                }
            }
            Words {
                WordAction("SEARCH AGAIN", underlined = true, onClick = onSearch)
                WordAction("CLOSE", color = Paper.Grey, onClick = onClose)
            }
        }
    }
}

/** What the place card's table can truly say of a place: only the lines there is something for. */
fun placeFields(place: Place, details: PlaceDetails?): List<Field> = listOfNotNull(
    place.address.takeIf { it.isNotBlank() && it != place.title }?.let { Field("Address", it) },
    details?.let { d ->
        listOfNotNull(d.openNow?.let { if (it) "Open now" else "Closed" }, d.hours.firstOrNull()).takeIf { it.isNotEmpty() }?.let { Field("Hours", it.joinToString(" · ")) }
    },
    details?.phone?.takeIf { it.isNotBlank() }?.let { Field("Phone", it) },
)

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
    Box(Modifier.fillMaxSize()) {
        MapCard(Modifier.align(Alignment.BottomCenter).testTag("place-card")) {
            CardHeader("Place", (details?.categories?.firstOrNull() ?: place.category).orEmpty())
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(place.title, style = Paper.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                distance?.let { Text("${formatDistance(it)} from you", style = Paper.Sub) }
            }
            val fields = placeFields(place, details)
            if (fields.isNotEmpty()) {
                Hairline()
                Table(fields, keyWidth = 104.dp)
            }
            Words {
                WordAction("DIRECTIONS", underlined = true, onClick = onDirections)
                details?.phone?.let { phone -> WordAction("CALL", underlined = true) { onCall(phone) } }
                WordAction(if (isHome) "HOME ✓" else "HOME", underlined = true, onClick = onSaveHome)
                WordAction(if (isWork) "WORK ✓" else "WORK", underlined = true, onClick = onSaveWork)
                WordAction("CLOSE", color = Paper.Grey, onClick = onClose)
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
    now: Long = System.currentTimeMillis(),
) {
    Box(Modifier.fillMaxSize()) {
        MapCard(Modifier.align(Alignment.BottomCenter).testTag("route-card")) {
            CardHeader("Route", mode.label)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(destination.title, style = Paper.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((listOf("From where you are") + stops.map { "via ${it.title}" }).joinToString(", "), style = Paper.Sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Mode.entries.forEach { m -> WordAction(m.label.uppercase(), color = if (m == mode) Paper.Ink else Paper.Grey, underlined = m == mode) { onMode(m) } }
            }
            Hairline()
            if (mode == Mode.Transit) TransitOptions(transit, selected, onSelect)
            else when (routes) {
                Loadable.Loading -> Text("Finding the best routes…", style = Paper.Sub)
                is Loadable.Failed -> Text(routes.message, style = Paper.Sub)
                is Loadable.Ready -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    routes.value.forEachIndexed { i, route -> RouteRow(route, i == selected, i == 0, now) { onSelect(i) } }
                }
            }
            Words {
                if (mode == Mode.Transit) {
                    if ((transit as? Loadable.Ready)?.value?.isNotEmpty() == true) WordAction("ITINERARY", underlined = true, onClick = onSteps)
                } else if (routes is Loadable.Ready) {
                    WordAction(startLabel.uppercase(), underlined = true, onClick = onStart)
                    WordAction("STEPS", underlined = true, onClick = onSteps)
                }
                WordAction("BACK", color = Paper.Grey, onClick = onBack)
            }
        }
    }
}

@Composable
private fun TransitOptions(transit: Loadable<List<TransitRoute>>, selected: Int, onSelect: (Int) -> Unit) {
    when (transit) {
        Loadable.Loading -> Text("Finding buses, trains and ferries…", style = Paper.Sub)
        is Loadable.Failed -> Text(transit.message, style = Paper.Sub)
        is Loadable.Ready -> {
            if (transit.value.isEmpty()) {
                Text("No public transport found for this trip.", style = Paper.Sub)
                return
            }
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                transit.value.forEachIndexed { i, route -> TransitRow(route, i == selected) { onSelect(i) } }
            }
        }
    }
}

/** One way there. The one chosen stands in a well; the fastest says so. */
@Composable
private fun RouteRow(route: Route, selected: Boolean, fastest: Boolean, now: Long, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Pill).background(if (selected) Paper.WellHigh else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(formatDuration(route.durationSeconds), style = Paper.Figure.copy(color = if (selected) Paper.Ink else Paper.Grey))
            Text(
                listOfNotNull(formatDistance(route.lengthMeters), route.via?.let { "via $it" }).joinToString(" · ").uppercase(),
                style = Paper.Label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("ARRIVE ${formatEta(route.durationSeconds, now)}", style = Paper.Cell)
            if (fastest) Text("FASTEST", style = Paper.Mark)
        }
    }
}

/** A card of the map's that stands over it until it is closed: pressing outside it closes it. */
@Composable
fun MapSheet(onClose: () -> Unit, maxHeight: Dp = 640.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Paper.Ground.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)) {
        MapCard(Modifier.align(Alignment.BottomCenter), maxHeight, content)
    }
}

@Composable
fun StepsSheet(destination: String, route: Route, distances: List<Double>, alongMeters: Double, activeIndex: Int, onClose: () -> Unit) {
    MapSheet(onClose) {
        CardHeader("Route steps", formatDistance(route.lengthMeters))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            route.maneuvers.forEachIndexed { i, m ->
                val active = i == activeIndex
                val ahead = (distances.getOrNull(i) ?: 0.0) - alongMeters
                Row(
                    Modifier.fillMaxWidth().clip(Pill).background(if (active) Paper.WellHigh else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("%02d".format(i + 1), style = Paper.Cell.copy(color = if (active) Paper.Ink else Paper.Grey))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(m.headline(destination), style = Paper.Sub.copy(color = Paper.Ink))
                        if (ahead > 0) Text("IN ${formatDistance(ahead.toInt()).uppercase()}", style = Paper.Label)
                    }
                    Icon(m.turn.icon(), null, tint = if (active) Paper.Ink else Paper.Grey, modifier = Modifier.size(22.dp))
                }
            }
        }
        WordAction("CLOSE", underlined = true, onClick = onClose)
    }
}
