package com.gostupid.launcher.directions

import android.Manifest
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gostupid.launcher.Colors
import com.gostupid.launcher.Type
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline

sealed interface Status {
    data object Idle : Status
    data object Loading : Status
    data class Message(val text: String) : Status
}

@Composable
fun DirectionsScreen() {
    val context = LocalContext.current
    var keyVersion by remember { mutableIntStateOf(0) }
    val apiKey = remember(keyVersion) { HereKey.get(context) }

    if (apiKey == null) {
        NoKey(onRetry = { keyVersion++ })
        return
    }
    val client = remember(apiKey) { HereClient(apiKey) }

    var hasPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    if (!hasPermission) {
        Prompt("Directions needs your location to search nearby and plan routes.", "ALLOW LOCATION") {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return
    }

    var origin by remember { mutableStateOf<LatLng?>(null) }
    var locating by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        origin = context.currentLocation()
        locating = false
    }

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var searchStatus by remember { mutableStateOf<Status>(Status.Idle) }
    var selected by remember { mutableStateOf<Place?>(null) }
    var mode by rememberSaveable { mutableStateOf(Mode.Walk) }
    var route by remember { mutableStateOf<Route?>(null) }
    var routeStatus by remember { mutableStateOf<Status>(Status.Idle) }
    var showMap by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(query, origin) {
        val near = origin
        if (query.trim().length < 2 || near == null) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(400)
        searchStatus = Status.Loading
        searchStatus = try {
            results = client.search(query.trim(), near)
            if (results.isEmpty()) Status.Message("No places found") else Status.Idle
        } catch (e: Exception) {
            Status.Message(e.message ?: "Search failed")
        }
    }

    LaunchedEffect(selected, mode, origin) {
        val place = selected ?: return@LaunchedEffect
        val from = origin ?: return@LaunchedEffect
        route = null
        routeStatus = Status.Loading
        routeStatus = try {
            route = client.route(from, place.position, mode)
            Status.Idle
        } catch (e: Exception) {
            Status.Message(e.message ?: "Couldn't plan a route")
        }
    }

    BackHandler(enabled = selected != null) {
        selected = null
        showMap = false
    }

    val place = selected
    if (place == null) {
        val status = when {
            origin == null && locating -> Status.Message("Finding your location…")
            origin == null -> Status.Message("Couldn't get your location. Is location turned on?")
            else -> searchStatus
        }
        SearchView(query, { query = it }, results, status) { selected = it }
    } else {
        RouteView(place, mode, { mode = it }, route, routeStatus, showMap, { showMap = it }) {
            HereMap(client, route?.path.orEmpty())
        }
    }
}

@Composable
fun SearchView(
    query: String,
    onQuery: (String) -> Unit,
    results: List<Place>,
    status: Status,
    onPick: (Place) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
        Box {
            if (query.isEmpty()) Text("Where to?", style = Type.title.copy(color = Colors.faint))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = Type.title,
                cursorBrush = SolidColor(Colors.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.height(12.dp))
        StatusLine(status)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(top = 12.dp)) {
            items(results) { place ->
                Column(Modifier.fillMaxWidth().clickable { onPick(place) }.padding(vertical = 4.dp)) {
                    Text(place.title, style = Type.row)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        listOfNotNull(place.distanceMeters?.let(::formatDistance), place.address.ifBlank { null })
                            .joinToString(" · "),
                        style = Type.value,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun RouteView(
    place: Place,
    mode: Mode,
    onMode: (Mode) -> Unit,
    route: Route?,
    status: Status,
    showMap: Boolean,
    onShowMap: (Boolean) -> Unit,
    map: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Text(place.title, style = Type.title, maxLines = 2)
        if (place.address.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(place.address, style = Type.date, maxLines = 1)
        }
        Spacer(Modifier.height(24.dp))
        Choice(Mode.entries.map { it.label }, mode.label) { label -> onMode(Mode.entries.first { it.label == label }) }
        Spacer(Modifier.height(24.dp))

        if (route == null) {
            StatusLine(if (status == Status.Idle) Status.Loading else status)
            return@Column
        }
        Text(
            "${formatDuration(route.durationSeconds)} · ${formatDistance(route.lengthMeters)}",
            style = Type.big.copy(fontSize = 30.sp),
        )
        Spacer(Modifier.height(20.dp))
        Choice(listOf("Steps", "Map"), if (showMap) "Map" else "Steps") { onShowMap(it == "Map") }
        Spacer(Modifier.height(16.dp))
        if (showMap) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp)) { map() }
        } else {
            Steps(route.steps)
        }
    }
}

@Composable
private fun ColumnScope.Steps(steps: List<Step>) {
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        items(steps) { step ->
            Row(verticalAlignment = Alignment.Top) {
                Text(step.instruction, style = Type.row, modifier = Modifier.weight(1f))
                if (step.lengthMeters > 0) {
                    Spacer(Modifier.width(16.dp))
                    Text(formatDistance(step.lengthMeters), style = Type.value)
                }
            }
        }
    }
}

@Composable
private fun Choice(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        options.forEach { option ->
            Text(
                option.uppercase(),
                style = Type.label.copy(fontSize = 12.sp, color = if (option == selected) Colors.text else Colors.faint),
                modifier = Modifier.clickable { onSelect(option) }.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun StatusLine(status: Status) {
    val text = when (status) {
        Status.Idle -> return
        Status.Loading -> "Loading…"
        is Status.Message -> status.text
    }
    Text(text, style = Type.value)
}

@Composable
private fun NoKey(onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Text("Directions needs your HERE API key. Send it from your PC once:", style = Type.body)
        Spacer(Modifier.height(20.dp))
        Text(
            "adb shell am broadcast -n com.gostupid.launcher/.directions.HereKeyReceiver --es key YOUR_KEY",
            style = Type.value.copy(color = Colors.text),
        )
        Spacer(Modifier.height(28.dp))
        Text("CHECK AGAIN", style = Type.label.copy(color = Colors.text), modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 8.dp))
    }
}

@Composable
private fun Prompt(message: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Text(message, style = Type.body)
        Spacer(Modifier.height(28.dp))
        Text(action, style = Type.label.copy(color = Colors.text), modifier = Modifier.clickable(onClick = onAction).padding(vertical = 8.dp))
    }
}

private class HereTileSource(private val client: HereClient) :
    OnlineTileSourceBase("HERE-lite-night", 0, 20, 256, ".png", arrayOf("https://maps.hereapi.com/")) {
    override fun getTileURLString(index: Long): String =
        client.tileUrl(MapTileIndex.getZoom(index).toLong(), MapTileIndex.getX(index).toLong(), MapTileIndex.getY(index).toLong())
}

@Composable
private fun HereMap(client: HereClient, path: List<LatLng>) {
    var mapView by remember { mutableStateOf<MapView?>(null) }
    DisposableEffect(Unit) { onDispose { mapView?.onDetach() } }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            Configuration.getInstance().userAgentValue = context.packageName
            MapView(context).apply {
                setTileSource(HereTileSource(client))
                setMultiTouchControls(true)
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                overlayManager.tilesOverlay.apply {
                    setColorFilter(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }))
                    loadingBackgroundColor = android.graphics.Color.BLACK
                    loadingLineColor = android.graphics.Color.BLACK
                }
                mapView = this
            }
        },
        update = { map ->
            map.overlays.removeAll { it is Polyline }
            if (path.size < 2) return@AndroidView
            val points = path.map { GeoPoint(it.lat, it.lng) }
            map.overlays += Polyline(map).apply {
                setPoints(points)
                outlinePaint.color = android.graphics.Color.WHITE
                outlinePaint.strokeWidth = 8f
            }
            map.post { map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points).increaseByScale(1.3f), false) }
            map.invalidate()
        },
    )
}
