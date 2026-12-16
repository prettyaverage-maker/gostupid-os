package com.gostupid.launcher.maps

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Fold
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.rememberStill
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ProgressRing
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.StatusBar
import com.gostupid.launcher.rememberStatus
import com.gostupid.launcher.Status
import com.gostupid.launcher.ui.ScreenTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Somewhere the say-it line asked the map to go: "home", "work", a place to route to, or a kind of
 * place to look for nearby. Read once.
 */
object MapsLaunch {
    data class Ask(val what: String, val route: Boolean)
    private var pending: Ask? = null
    /** [route] true: find the place and show the way there. False: list what's around. */
    fun ask(destination: String, route: Boolean = true) { pending = Ask(destination, route) }
    fun take(): Ask? = pending.also { pending = null }
}

private sealed interface MapState {
    data object Explore : MapState
    data object Search : MapState
    data class Results(val query: String, val places: List<Place>, val message: String? = null) : MapState
    data class Viewing(val place: Place, val back: MapState) : MapState
    data class Preview(val destination: Place, val stops: List<Place>) : MapState
    data class Navigating(val session: NavigationSession) : MapState
}

data class Fix(val position: LatLng, val heading: Float?, val speed: Float)

private data class PuckTarget(val position: LatLng, val heading: Float?)

/** Holds one trip: the route being followed, voice prompts and off-route detection. */
class NavigationSession(val destination: Place, stops: List<Place>, route: Route, val mode: Mode) {
    var tracker = RouteTracker(route); private set
    var guide = VoiceGuide(mode); private set
    var stops = stops; private set
    private var offRouteFixes = 0
    private val offRouteLimit = if (mode == Mode.Drive) 50.0 else 35.0

    val route get() = tracker.route

    /** Returns the progress, and whether the user has strayed long enough to need a new route. */
    fun update(position: LatLng): Pair<Progress?, Boolean> {
        stops = stops.filter { distanceMeters(it.position, position) > 40 }
        val progress = tracker.locate(position)
        offRouteFixes = if (progress != null && progress.offRouteMeters > offRouteLimit) offRouteFixes + 1 else 0
        val reroute = offRouteFixes >= 3
        if (reroute) offRouteFixes = 0
        return progress to reroute
    }

    fun replaceRoute(route: Route, newStops: List<Place> = stops) {
        tracker = RouteTracker(route)
        guide = VoiceGuide(mode)
        stops = newStops
    }
}

@Composable
fun MapsScreen(onExit: () -> Unit) {
    val context = LocalContext.current
    var keyVersion by remember { mutableIntStateOf(0) }
    val apiKey = remember(keyVersion) { HereKey.get(context) }
    var hasPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    val status = rememberStatus()

    when {
        !hasPermission -> MobileBlankShell {
            Message("Maps needs your location to show where you are and plan routes.", null, "ALLOW LOCATION") {
                permissionLauncher.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        // A build with Google's map and places has its key built in; nothing to send.
        MapsProvider.usesGoogle(context) -> MapsApp(remember { MapsProvider.client(context, null) }, onExit, status)
        apiKey == null -> MobileBlankShell {
            Message(
                "Maps needs your HERE API key. Send it from your PC once:",
                "adb shell am broadcast -n ${context.packageName}/com.gostupid.launcher.maps.HereKeyReceiver --es key YOUR_KEY",
                "CHECK AGAIN",
            ) { keyVersion++ }
        }
        else -> MapsApp(remember(apiKey) { MapsProvider.client(context, apiKey) }, onExit, status)
    }
}

@Composable
private fun Message(text: String, command: String?, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        command?.let {
            Spacer(Modifier.height(20.dp))
            Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
        }
        Spacer(Modifier.height(28.dp))
        Text(action, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), modifier = Modifier.clickable(onClick = onAction).padding(vertical = 8.dp))
    }
}

internal val exploreChips = listOf(
    QuickChip("Home", Icons.Filled.Home, null),
    QuickChip("Work", Icons.Filled.Work, null),
    QuickChip("Coffee", Icons.Filled.LocalCafe, "coffee"),
    QuickChip("Food", Icons.Filled.Restaurant, "restaurant"),
    QuickChip("Petrol", Icons.Filled.LocalGasStation, "petrol station"),
    QuickChip("Groceries", Icons.Filled.LocalGroceryStore, "supermarket"),
    QuickChip("Parking", Icons.Filled.LocalParking, "parking"),
)

private val alongChips = listOf(
    QuickChip("Petrol", Icons.Filled.LocalGasStation, "petrol station"),
    QuickChip("Coffee", Icons.Filled.LocalCafe, "coffee"),
    QuickChip("Food", Icons.Filled.Restaurant, "restaurant"),
    QuickChip("Toilets", Icons.Filled.Wc, "toilet"),
    QuickChip("Parking", Icons.Filled.LocalParking, "parking"),
)

@Composable
private fun MapsApp(client: MapData, onExit: () -> Unit, status: Status) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }.toInt()
    val scope = rememberCoroutineScope()
    val saved = remember { SavedPlaces(context) }
    val voice = remember { Voice(context) }

    var controller by remember { mutableStateOf<MapSurface?>(null) }
    var state by remember { mutableStateOf<MapState>(MapState.Explore) }
    var fix by remember { mutableStateOf<Fix?>(null) }
    var following by remember { mutableStateOf(true) }
    var tilted by remember { mutableStateOf(true) }
    var voiceOn by remember { mutableStateOf(true) }
    var cameraBearing by remember { mutableStateOf(0f) }
    var progress by remember { mutableStateOf<Progress?>(null) }
    var rerouting by remember { mutableStateOf(false) }
    var showSteps by remember { mutableStateOf(false) }
    var alongResults by remember { mutableStateOf<Loadable<List<Place>>?>(null) }
    var savedVersion by remember { mutableIntStateOf(0) }
    // The map folds away to a card and opens by unfolding from it, where the map is ours to cover.
    val folds = remember { MapsProvider.folds(context) }
    var unfolded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { unfolded = true }
    val still = rememberStill()
    // What the map itself says of where it is looking, read a few times a second while it is open.
    var looking by remember { mutableStateOf<Looking?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            view.keepScreenOn = false
            voice.shutdown()
        }
    }
    LaunchedEffect(voiceOn) { voice.muted = !voiceOn }
    LaunchedEffect(state is MapState.Navigating) { view.keepScreenOn = state is MapState.Navigating }

    // Open on where you are: roughly at once, then properly as soon as the phone knows.
    LaunchedEffect(Unit) {
        if (fix == null) context.roughLocation()?.let { if (fix == null) fix = Fix(it, null, 0f) }
        val rough = fix
        context.currentLocation()?.let { if (fix == null || fix === rough) fix = Fix(it, null, 0f) }
    }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(controller, fix != null) {
        val c = controller ?: return@LaunchedEffect
        val at = fix?.position ?: return@LaunchedEffect
        // Straight to street level on you, without a flight across the world to get there.
        if (!opened && state == MapState.Explore) { opened = true; c.place(at, STREET_ZOOM, 0f, 0.0) }
    }
    LaunchedEffect(fix?.position) { fix?.position?.let { context.rememberLocation(it) } }
    LaunchedEffect(Unit) {
        context.locationUpdates().collect { loc ->
            fix = Fix(loc.toLatLng(), loc.takeIf { it.hasBearing() && it.speed > 1.5f }?.bearing, loc.speed)
        }
    }

    fun dp(v: Int) = with(density) { v.dp.roundToPx() }

    // --- Navigation updates on every fix ---
    suspend fun reroute(session: NavigationSession) {
        val from = fix?.position ?: return
        rerouting = true
        runCatching { client.routes(from, session.destination.position, session.mode, session.stops.map { it.position }).first() }
            .onSuccess { session.replaceRoute(it) }
        rerouting = false
    }

    LaunchedEffect(fix, state) {
        val session = (state as? MapState.Navigating)?.session ?: return@LaunchedEffect
        val position = fix?.position ?: return@LaunchedEffect
        val (p, needsReroute) = session.update(position)
        progress = p
        if (p != null) session.guide.prompt(p, session.route, session.destination.title)?.let(voice::say)
        if (needsReroute && !rerouting) scope.launch { reroute(session) }
        if (p != null) controller?.showRemaining(session.route, p.segmentIndex, if (p.offRouteMeters < 30) p.snapped else position)
    }

    // --- Smooth position arrow + camera follow ---
    val puckTarget by remember {
        derivedStateOf {
            val f = fix ?: return@derivedStateOf null
            val p = progress
            if (state is MapState.Navigating && p != null && p.offRouteMeters < 30) PuckTarget(p.snapped, p.bearing)
            else PuckTarget(f.position, f.heading)
        }
    }
    val navigating by rememberUpdatedState(state is MapState.Navigating)
    val followNow by rememberUpdatedState(following)
    val tiltNow by rememberUpdatedState(tilted)
    val speedNow by rememberUpdatedState(fix?.speed ?: 0f)
    val modeNow by rememberUpdatedState((state as? MapState.Navigating)?.session?.mode ?: Mode.Drive)

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        var shown: LatLng? = null
        var shownBearing = 0f
        // Following a journey, the map keeps to whole zoom levels; between two it travels, a level a second.
        var shownZoom: Double? = null
        snapshotFlow { puckTarget }.filterNotNull().collectLatest { target ->
            val from = shown ?: target.position
            val fromBearing = shownBearing
            val toBearing = target.heading ?: shownBearing
            val start = withFrameNanos { it }
            var last = start
            do {
                val now = withFrameNanos { it }
                val t = ((now - start) / 900_000_000f).coerceIn(0f, 1f)
                val position = LatLng(from.lat + (target.position.lat - from.lat) * t, from.lng + (target.position.lng - from.lng) * t)
                val bearing = lerpAngle(fromBearing, toBearing, t)
                shown = position
                shownBearing = bearing
                c.showPuck(position, target.heading?.let { bearing })
                var travelling = false
                if (followNow && navigating) {
                    val goal = navZoom(modeNow, speedNow)
                    val step = ((now - last) / 1e9).coerceIn(0.0, .05)
                    val zoom = shownZoom?.let { it + (goal - it).coerceIn(-step, step) } ?: goal
                    shownZoom = zoom
                    travelling = zoom != goal
                    c.place(position, zoom, bearing, if (tiltNow) 55.0 else 0.0)
                } else {
                    shownZoom = null
                    if (followNow) c.place(position, c.zoom, c.bearing, c.tilt)
                }
                last = now
            } while (t < 1f || travelling)
        }
    }

    // The slow ring round where you are: only while the map can be seen, you are a dot on it, and the
    // phone has not asked for stillness. Twenty steps a second is plenty for a ring that takes 2.4.
    val ringing = controller != null && fix != null && fix?.heading == null && state !is MapState.Navigating && (unfolded || !folds) && !still
    LaunchedEffect(controller, ringing) {
        val c = controller ?: return@LaunchedEffect
        if (!ringing) { c.pulse(null); return@LaunchedEffect }
        val start = withFrameNanos { it }
        var step = -1L
        while (true) {
            val since = withFrameNanos { it } - start
            if (since / 50_000_000L != step) { step = since / 50_000_000L; c.pulse((since % 2_400_000_000L) / 2.4e9f) }
        }
    }

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        c.onUserMove = { following = false }
        c.onLongPress = { at ->
            scope.launch {
                val place = runCatching { client.reverse(at) }.getOrNull()?.copy(position = at)
                    ?: Place("Dropped pin", "%.5f, %.5f".format(at.lat, at.lng), at)
                state = MapState.Viewing(place, state.let { if (it is MapState.Viewing) it.back else it })
            }
        }
        var beat = 0
        var name: String? = null
        while (true) {
            cameraBearing = c.bearing
            // The name is asked of the map once a second: it is the dearer question.
            if (beat++ % 4 == 0) name = c.placeName()
            looking = Looking(name, c.zoom, c.centre.lat)
            delay(250)
        }
    }

    // --- What the map shows in each state ---
    LaunchedEffect(controller, state, savedVersion) {
        val c = controller ?: return@LaunchedEffect
        when (val s = state) {
            MapState.Explore, MapState.Search -> {
                c.clearRoutes(); c.showPins(emptyList()); c.showSelected(null); c.setPadding(0, 0)
            }
            is MapState.Results -> {
                c.clearRoutes(); c.showSelected(null); c.showPins(s.places); c.setPadding(dp(120), dp(380))
                following = false
                c.fit(s.places.map { it.position } + listOfNotNull(fix?.position), dp(40), dp(40), dp(40))
            }
            is MapState.Viewing -> {
                c.clearRoutes(); c.showSelected(s.place)
                c.showPins((s.back as? MapState.Results)?.places.orEmpty())
                c.setPadding(dp(120), dp(330))
                following = false
                c.ease(s.place.position, maxOf(c.zoom, STREET_ZOOM), c.bearing, 0.0)
            }
            is MapState.Preview -> {
                c.showPins(s.stops); c.showSelected(s.destination); c.setPadding(dp(120), dp(440))
                following = false
            }
            is MapState.Navigating -> {
                c.showPins(s.session.stops); c.showSelected(s.session.destination)
                following = true
            }
        }
    }

    LaunchedEffect(controller, state is MapState.Navigating, following) {
        val c = controller ?: return@LaunchedEffect
        if (state is MapState.Navigating) c.setPadding(if (following) (screenHeightPx * 0.42).toInt() else dp(200), dp(220))
    }

    // --- Search ---
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf(emptyList<Suggestion>()) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    val near = fix?.position

    fun distanceTo(place: Place): Int? = near?.let { distanceMeters(it, place.position).toInt() }

    fun runQuery(q: String) {
        val at = near ?: run { searchMessage = "Waiting for your location…"; return }
        state = MapState.Results(q, emptyList(), "Searching…")
        scope.launch {
            state = try {
                val places = client.discover(q, at)
                MapState.Results(q, places, if (places.isEmpty()) "No results for $q" else null)
            } catch (e: Exception) {
                MapState.Results(q, emptyList(), e.message ?: "Search failed")
            }
        }
    }

    fun open(place: Place, back: MapState) {
        saved.remember(place)
        state = MapState.Viewing(place, back)
    }

    // Arriving with somewhere in mind. A saved place opens straight away. A named place is looked up
    // and its route shown, without stopping at a list. A kind of place ("coffee") lists what's nearby.
    LaunchedEffect(Unit) {
        val wanted = MapsLaunch.take() ?: return@LaunchedEffect
        val saved_ = when (wanted.what.lowercase()) { "home", "my place", "my house" -> saved.home; "work", "the office", "office" -> saved.work; else -> null }
        if (saved_ != null) { state = MapState.Preview(saved_, emptyList()); return@LaunchedEffect }
        state = MapState.Results(wanted.what, emptyList(), "Finding ${wanted.what}…")
        val at = snapshotFlow { fix?.position }.filterNotNull().first()
        if (!wanted.route) { runQuery(wanted.what); return@LaunchedEffect }
        state = try {
            val places = client.discover(wanted.what, at)
            val best = places.firstOrNull()
            if (best == null) MapState.Results(wanted.what, emptyList(), "Nothing found for ${wanted.what}")
            else { saved.remember(best); MapState.Preview(best, emptyList()) }
        } catch (e: Exception) {
            MapState.Results(wanted.what, emptyList(), e.message ?: "Search failed")
        }
    }

    LaunchedEffect(query, state is MapState.Search, near != null) {
        if (state !is MapState.Search) return@LaunchedEffect
        val at = near
        if (query.isBlank()) { suggestions = emptyList(); searchMessage = null; return@LaunchedEffect }
        if (at == null) { searchMessage = "Waiting for your location…"; return@LaunchedEffect }
        delay(250)
        try {
            suggestions = client.autosuggest(query.trim(), at)
            searchMessage = if (suggestions.isEmpty()) "No matches" else null
        } catch (e: Exception) {
            searchMessage = e.message
        }
    }

    // --- Place details ---
    var details by remember { mutableStateOf<PlaceDetails?>(null) }
    LaunchedEffect((state as? MapState.Viewing)?.place) {
        details = null
        val id = (state as? MapState.Viewing)?.place?.id ?: return@LaunchedEffect
        details = runCatching { client.details(id) }.getOrNull()
    }

    // --- Route preview ---
    var mode by remember { mutableStateOf(Mode.Drive) }
    var routes by remember { mutableStateOf<Loadable<List<Route>>>(Loadable.Loading) }
    var selectedRoute by remember { mutableIntStateOf(0) }
    var transit by remember { mutableStateOf<Loadable<List<TransitRoute>>>(Loadable.Loading) }
    val preview = state as? MapState.Preview
    LaunchedEffect(preview, mode, near != null) {
        val p = preview ?: return@LaunchedEffect
        val from = near ?: run {
            routes = Loadable.Failed("Waiting for your location…"); transit = routes as Loadable.Failed
            return@LaunchedEffect
        }
        selectedRoute = 0
        if (mode == Mode.Transit) {
            transit = Loadable.Loading
            transit = try {
                Loadable.Ready(client.transit(from, p.destination.position))
            } catch (e: Exception) {
                Loadable.Failed(e.message ?: "Couldn't find public transport")
            }
            return@LaunchedEffect
        }
        routes = Loadable.Loading
        routes = try {
            Loadable.Ready(client.routes(from, p.destination.position, mode, p.stops.map { it.position }))
        } catch (e: Exception) {
            Loadable.Failed(e.message ?: "Couldn't plan a route")
        }
    }
    LaunchedEffect(controller, routes, transit, mode, selectedRoute, preview) {
        val c = controller ?: return@LaunchedEffect
        if (preview == null) return@LaunchedEffect
        if (mode == Mode.Transit) {
            val option = (transit as? Loadable.Ready)?.value?.getOrNull(selectedRoute) ?: run { c.clearRoutes(); return@LaunchedEffect }
            c.showTransit(option)
            c.fit(option.path, dp(30), dp(30), dp(40))
            return@LaunchedEffect
        }
        val ready = (routes as? Loadable.Ready)?.value ?: return@LaunchedEffect
        c.showRoutes(ready, selectedRoute)
        c.onRouteTap = { selectedRoute = it }
        c.fit(ready.flatMap { it.path }, dp(30), dp(30), dp(40))
    }

    // --- Back: steps back inside the map first (search to the map, a place to its results), then leaves ---
    val stepBack: () -> Unit = {
        when {
            showSteps -> showSteps = false
            alongResults != null -> alongResults = null
            else -> when (val s = state) {
                MapState.Explore -> onExit()
                MapState.Search, is MapState.Results -> state = MapState.Explore
                is MapState.Viewing -> state = s.back
                is MapState.Preview -> state = MapState.Viewing(s.destination, MapState.Explore)
                is MapState.Navigating -> state = MapState.Preview(s.session.destination, s.session.stops)
            }
        }
    }
    com.gostupid.launcher.ui.InnerBack(state != MapState.Explore || showSteps || alongResults != null, stepBack)

    // How long the drive home and to work is from here, for the chips on the map.
    var driveTimes by remember { mutableStateOf(emptyMap<String, Int>()) }
    LaunchedEffect(near != null, savedVersion) {
        val from = near ?: return@LaunchedEffect
        listOf("Home" to saved.home, "Work" to saved.work).forEach { (label, place) ->
            if (place != null) runCatching { client.routes(from, place.position, Mode.Drive).first().durationSeconds }
                .onSuccess { driveTimes = driveTimes + (label to it) }
        }
    }

    val title = looking?.let { l ->
        val travel = when (val s = state) { is MapState.Preview -> mode; is MapState.Navigating -> s.session.mode; else -> null }
        mapTitle(l.name, travel, l.zoom, l.latitude)
    }

    @Composable
    fun Overlays(onFold: (() -> Unit)?) {
                when (val s = state) {
                    MapState.Explore -> ExploreOverlay(
                        title = title,
                        onFold = onFold,
                        attribution = MapsProvider.attribution(context),
                        places = remember(savedVersion, driveTimes) {
                            listOf("Home" to saved.home, "Work" to saved.work).map { (label, place) ->
                                PlaceChip(label, if (place == null) "set" else driveTimes[label]?.let { "${(it + 30) / 60} min" })
                            }
                        },
                        bearing = cameraBearing,
                        following = following,
                        onPlace = { label ->
                            (if (label == "Home") saved.home else saved.work)?.let { open(it, MapState.Explore) } ?: run { query = ""; state = MapState.Search }
                        },
                        onCompass = { controller?.northUp() },
                        onMyLocation = {
                            // The map travels to you first and follows you after: following while it
                            // travels would cut the journey short.
                            val at = fix?.position
                            val c = controller
                            if (at == null || c == null) following = true
                            else {
                                c.ease(at, maxOf(c.zoom, STREET_ZOOM))
                                scope.launch { delay(850); following = true }
                            }
                        },
                    )
                    MapState.Search -> SearchOverlay(
                        query = query,
                        suggestions = suggestions,
                        recents = remember(savedVersion) { saved.recents },
                        home = remember(savedVersion) { saved.home },
                        work = remember(savedVersion) { saved.work },
                        message = searchMessage,
                        distanceTo = ::distanceTo,
                        onPick = { picked -> scope.launch { open(runCatching { client.locate(picked) }.getOrDefault(picked), MapState.Explore) } },
                        onQueryPick = ::runQuery,
                        nearby = exploreChips.filter { it.query != null },
                    )
                    is MapState.Results -> {
                        LaunchedEffect(controller, s) { controller?.onPinTap = { i -> s.places.getOrNull(i)?.let { open(it, s) } } }
                        MapTop(title, cameraBearing, { controller?.northUp() }, onFold)
                        ResultsOverlay(s.query, s.places, s.message, ::distanceTo, { open(it, s) }, { query = s.query; state = MapState.Search }) {
                            state = MapState.Explore
                        }
                    }
                    is MapState.Viewing -> {
                      MapTop(title, cameraBearing, { controller?.northUp() }, onFold)
                      PlaceSheetOverlay(
                        place = s.place,
                        details = details,
                        distance = distanceTo(s.place),
                        isHome = remember(savedVersion) { saved.home?.position == s.place.position },
                        isWork = remember(savedVersion) { saved.work?.position == s.place.position },
                        onDirections = { state = MapState.Preview(s.place, emptyList()) },
                        onCall = { dial(context, it) },
                        onSaveHome = { saved.home = s.place; savedVersion++ },
                        onSaveWork = { saved.work = s.place; savedVersion++ },
                        onClose = { state = s.back },
                      )
                    }
                    is MapState.Preview -> {
                        MapTop(title, cameraBearing, { controller?.northUp() }, onFold)
                        RoutePreviewOverlay(
                            destination = s.destination,
                            stops = s.stops,
                            mode = mode,
                            routes = routes,
                            selected = selectedRoute,
                            onMode = { mode = it },
                            transit = transit,
                            onSelect = { selectedRoute = it },
                            onSteps = { showSteps = true },
                            startLabel = MapsProvider.startLabel(context),
                            onStart = {
                                // A build on Google's map hands the drive itself to Google Maps.
                                if (MapsProvider.handsOffNavigation(context)) { MapsProvider.navigate(context, s.destination, mode); return@RoutePreviewOverlay }
                                val route = (routes as? Loadable.Ready)?.value?.getOrNull(selectedRoute) ?: return@RoutePreviewOverlay
                                progress = null
                                following = true
                                state = MapState.Navigating(NavigationSession(s.destination, s.stops, route, mode))
                                voice.say("Starting route to ${s.destination.title}")
                            },
                            onBack = { state = MapState.Viewing(s.destination, MapState.Explore) },
                        )
                        val option = (transit as? Loadable.Ready)?.value?.getOrNull(selectedRoute)
                        if (showSteps && mode == Mode.Transit && option != null) {
                            TransitItinerary(s.destination.title, option) { showSteps = false }
                        }
                        val route = (routes as? Loadable.Ready)?.value?.getOrNull(selectedRoute)
                        if (showSteps && mode != Mode.Transit && route != null) {
                            StepsSheet(s.destination.title, route, RouteTracker(route).maneuverDistances, 0.0, -1) { showSteps = false }
                        }
                    }
                    is MapState.Navigating -> {
                        val session = s.session
                        NavHud(
                            ui = navUi(session, progress, fix, rerouting, voiceOn, following, tilted),
                            status = status,
                            onBack = { state = MapState.Preview(session.destination, session.stops) },
                            onVoice = { voiceOn = !voiceOn },
                            onSearchAlong = { alongResults = Loadable.Ready(emptyList()) },
                            onOverview = {
                                following = false
                                controller?.fit(session.route.path, dp(40), dp(40), dp(40))
                            },
                            onRecenter = { following = true },
                            onTilt = { tilted = !tilted },
                            onSteps = { showSteps = true },
                            onReroute = { scope.launch { reroute(session) } },
                            onExit = { state = MapState.Explore; progress = null },
                        )
                        if (showSteps) {
                            val along = progress?.let { session.tracker.maneuverDistances.getOrNull(it.nextIndex)?.minus(it.metersToNext) } ?: 0.0
                            StepsSheet(session.destination.title, session.route, session.tracker.maneuverDistances, along, progress?.nextIndex ?: -1) {
                                showSteps = false
                            }
                        }
                        alongResults?.let { results ->
                            AlongRouteSheet(
                                results = results,
                                onChip = { chip ->
                                    val at = fix?.position ?: return@AlongRouteSheet
                                    val ahead = session.route.path.drop((progress?.segmentIndex ?: 0))
                                    alongResults = Loadable.Loading
                                    scope.launch {
                                        alongResults = try {
                                            Loadable.Ready(client.discover(chip.query ?: chip.label, at, ahead))
                                        } catch (e: Exception) {
                                            Loadable.Failed(e.message ?: "Search failed")
                                        }
                                    }
                                },
                                onAddStop = { stop ->
                                    alongResults = null
                                    scope.launch {
                                        val from = fix?.position ?: return@launch
                                        rerouting = true
                                        val stops = session.stops + stop
                                        runCatching { client.routes(from, session.destination.position, session.mode, stops.map { it.position }).first() }
                                            .onSuccess { session.replaceRoute(it, stops); controller?.showPins(stops) }
                                        rerouting = false
                                    }
                                },
                                onClose = { alongResults = null },
                            )
                        }
                    }
                }
                // One lens for the map and for searching it: it is the same thing, grown.
                if (state == MapState.Explore || state == MapState.Search) MapLens(
                    query = query,
                    onQuery = { query = it },
                    searching = state == MapState.Search,
                    onSearching = { open ->
                        if (open && state == MapState.Explore) state = MapState.Search
                        if (!open && state == MapState.Search) state = MapState.Explore
                    },
                    onSubmit = { if (query.isNotBlank()) runQuery(query.trim()) },
                )
    }

    MobileBlankShell(
        immersive = true,
        content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (folds) Fold(
                    open = unfolded,
                    title = title?.heading ?: "Map",
                    line = title?.under.orEmpty(),
                    onUnfold = { unfolded = true },
                    modifier = Modifier.fillMaxSize(),
                    label = title?.name?.let { "Unfold the map of $it" } ?: "Unfold the map",
                    hint = "Tap the map to unfold it",
                    under = { MapsProvider.Map(Modifier.fillMaxSize()) { controller = it } },
                ) { Overlays { unfolded = false } }
                else {
                    MapsProvider.Map(Modifier.fillMaxSize()) { controller = it }
                    Overlays(null)
                }
            }
        },
    )
}

/** What the map says of where it is looking: the place it names, its zoom (on 512 tiles) and its latitude. */
private data class Looking(val name: String?, val zoom: Double, val latitude: Double)

@Composable
private fun AlongRouteSheet(
    results: Loadable<List<Place>>,
    onChip: (QuickChip) -> Unit,
    onAddStop: (Place) -> Unit,
    onClose: () -> Unit,
) {
    MapSheet(onClose, maxHeight = 560.dp) {
        CardHeader("Along the route", "")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            alongChips.forEach { chip -> WordAction(chip.label.uppercase(), underlined = true) { onChip(chip) } }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            when (results) {
                Loadable.Loading -> Text("Searching…", style = Paper.Sub)
                is Loadable.Failed -> Text(results.message, style = Paper.Sub)
                is Loadable.Ready -> results.value.forEach { place ->
                    PlaceRow(place.title, "ADD STOP · ${place.address}", { onAddStop(place) })
                }
            }
        }
        WordAction("CLOSE", color = Paper.Grey, onClick = onClose)
    }
}

fun navUi(
    session: NavigationSession,
    progress: Progress?,
    fix: Fix?,
    rerouting: Boolean,
    voiceOn: Boolean,
    following: Boolean,
    tilted: Boolean,
    now: Long = System.currentTimeMillis(),
): NavUi {
    val route = session.route
    val destination = session.destination.title
    val next = progress?.next(route)
    val after = progress?.let { route.maneuvers.getOrNull(it.nextIndex + 1) }
    val onRoute = progress != null && progress.offRouteMeters < 30
    val remainingSeconds = progress?.remainingSeconds ?: route.durationSeconds
    return NavUi(
        turn = when {
            progress == null -> null
            progress.arrived -> Turn.Arrive
            else -> next?.turn ?: Turn.Arrive
        },
        metersToNext = progress?.metersToNext ?: 0,
        headline = when {
            fix == null -> "Waiting for GPS…"
            progress == null -> "Finding your position on the route…"
            progress.arrived -> "Arrive at $destination"
            else -> next?.headline(destination) ?: "Arrive at $destination"
        },
        thenLine = after?.let { "Then ${it.headline(destination)}" },
        legFraction = progress?.legFraction ?: 0f,
        tripFraction = progress?.tripFraction ?: 0f,
        heading = if (onRoute) progress!!.bearing else fix?.heading ?: 0f,
        speedKmh = fix?.let { (it.speed * 3.6f).roundToInt() }?.takeIf { session.mode == Mode.Drive || it > 3 },
        limitKmh = progress?.speedLimitMetersPerSecond?.let { (it * 3.6 / 5).roundToInt() * 5 },
        remainingSeconds = remainingSeconds,
        remainingMeters = progress?.remainingMeters ?: route.lengthMeters,
        eta = formatEta(remainingSeconds, now),
        nextCue = next?.let { "Next: ${it.road ?: if (it.turn == Turn.Arrive) destination else it.headline(destination)}" },
        note = if (rerouting) "Rerouting…" else null,
        arrived = progress?.arrived == true,
        destination = destination,
        voiceOn = voiceOn,
        following = following,
        tilted = tilted,
    )
}

private fun lerpAngle(from: Float, to: Float, t: Float): Float {
    val delta = ((to - from + 540f) % 360f) - 180f
    return (from + delta * t + 360f) % 360f
}

private fun dial(context: Context, number: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}