package com.gostupid.launcher.maps

import android.content.Context
import android.graphics.Color
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.geometry.LatLng as MapPoint
import kotlin.math.hypot

private const val ROUTES = "routes"
private const val PINS = "pins"
private const val SELECTED = "selected"
private const val PUCK = "puck"
private const val TRANSIT = "transit"
private const val LABELS_START = "water-label"

/** Everything the Maps screens need from the map, without exposing MapLibre. */
class MapController internal constructor(private val map: MapLibreMap, private val style: Style) : MapSurface {
    override var onUserMove: () -> Unit = {}
    override var onRouteTap: (Int) -> Unit = {}
    override var onPinTap: (Int) -> Unit = {}
    override var onLongPress: (LatLng) -> Unit = {}

    private var density = 1f
    private var ring: CircleLayer? = null
    private var fingerDown = false
    private var moving = false

    init {
        map.addOnCameraMoveStartedListener { reason ->
            moving = true
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) onUserMove()
        }
        // The dots are crisp on whole levels only: wherever the map stops, it eases to the nearer one.
        map.addOnCameraIdleListener { moving = false; settle() }
        map.addOnMapLongClickListener { onLongPress(LatLng(it.latitude, it.longitude)); true }
        map.addOnMapClickListener { point ->
            val at = map.projection.toScreenLocation(point)
            // A dot and a dashed line are small things to hit: a thumb's worth around the touch counts.
            val reach = 14 * density
            val thumb = RectF(at.x - reach, at.y - reach, at.x + reach, at.y + reach)
            map.queryRenderedFeatures(thumb, "pins-circle", "pins-label").firstOrNull()?.let {
                onPinTap(it.getNumberProperty("index").toInt()); return@addOnMapClickListener true
            }
            map.queryRenderedFeatures(thumb, "routes-alt-casing", "routes-alt").firstOrNull()?.let {
                onRouteTap(it.getNumberProperty("index").toInt()); return@addOnMapClickListener true
            }
            false
        }
    }

    /** The map's view hears every touch first, so that a finger still down is never fought for the zoom. */
    internal fun touch(action: Int) {
        when (action) {
            MotionEvent.ACTION_DOWN -> { fingerDown = true; later.removeCallbacks(settling) }
            // A pinch held still and then let go ends without the map moving again: look once it has had time to.
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { fingerDown = false; settleIn(180) }
        }
    }

    private val later = Handler(Looper.getMainLooper())
    private val settling = Runnable { settle() }
    private var placedAt = 0L

    private fun settleIn(ms: Long) {
        later.removeCallbacks(settling)
        later.postDelayed(settling, ms)
    }

    private fun settle() {
        // Still moving: the stop that ends it comes here again.
        if (moving) return
        // The app is placing the camera frame by frame (following you): wait until it has stopped.
        if (SystemClock.uptimeMillis() - placedAt < 250) return settleIn(250)
        val to = settleZoom(map.cameraPosition.zoom, fingerDown) ?: return
        map.easeCamera(CameraUpdateFactory.zoomTo(to), 260)
    }

    override val bearing: Float get() = map.cameraPosition.bearing.toFloat()
    override val zoom: Double get() = map.cameraPosition.zoom
    override val tilt: Double get() = map.cameraPosition.tilt
    override val centre: LatLng get() = map.cameraPosition.target?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(0.0, 0.0)

    /** The nearest town, suburb or city name the style has drawn, measured from the middle of what the panels leave clear. */
    override fun placeName(): String? = runCatching {
        val w = map.width
        val h = map.height
        if (w <= 0f || h <= 0f) return null
        val cx = w / 2f
        val cy = (padTop.toFloat() + (h - padBottom.toFloat())) / 2f
        nearestLabel(map.queryRenderedFeatures(RectF(0f, 0f, w, h), "place-suburb", "place-town", "place-city").mapNotNull { feature ->
            val point = feature.geometry() as? Point ?: return@mapNotNull null
            val name = feature.getStringProperty("name:en") ?: feature.getStringProperty("name") ?: return@mapNotNull null
            val at = map.projection.toScreenLocation(MapPoint(point.latitude(), point.longitude()))
            ShownLabel(name, hypot(at.x - cx, at.y - cy))
        })
    }.getOrNull()

    override fun showRoutes(routes: List<Route>, selected: Int) {
        val features = routes.mapIndexed { i, route ->
            Feature.fromGeometry(LineString.fromLngLats(route.path.map { Point.fromLngLat(it.lng, it.lat) })).apply {
                addNumberProperty("index", i)
                addBooleanProperty("selected", i == selected)
            }
        }.sortedBy { it.getBooleanProperty("selected") }
        source(ROUTES).setGeoJson(FeatureCollection.fromFeatures(features))
    }

    /** During navigation, only the part of the route still ahead is drawn. */
    override fun showRemaining(route: Route, fromSegment: Int, position: LatLng?) {
        val ahead = listOfNotNull(position) + route.path.drop(fromSegment + 1)
        if (ahead.size < 2) return clearRoutes()
        val line = Feature.fromGeometry(LineString.fromLngLats(ahead.map { Point.fromLngLat(it.lng, it.lat) })).apply {
            addNumberProperty("index", 0)
            addBooleanProperty("selected", true)
        }
        source(ROUTES).setGeoJson(FeatureCollection.fromFeature(line))
    }

    override fun clearRoutes() {
        source(ROUTES).setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        source(TRANSIT).setGeoJson(FeatureCollection.fromFeatures(emptyList()))
    }

    /** Public transport: rides drawn as the route is, walking legs as a run of grey dots. */
    override fun showTransit(route: TransitRoute) {
        source(ROUTES).setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        source(TRANSIT).setGeoJson(FeatureCollection.fromFeatures(route.legs.filter { it.path.size >= 2 }.map { leg ->
            Feature.fromGeometry(LineString.fromLngLats(leg.path.map { Point.fromLngLat(it.lng, it.lat) })).apply {
                addBooleanProperty("walk", leg.walking)
            }
        }))
    }

    override fun showPins(places: List<Place>) {
        source(PINS).setGeoJson(FeatureCollection.fromFeatures(places.mapIndexed { i, p ->
            Feature.fromGeometry(Point.fromLngLat(p.position.lng, p.position.lat)).apply {
                addNumberProperty("index", i)
                addStringProperty("title", p.title)
            }
        }))
    }

    override fun showSelected(place: Place?) {
        source(SELECTED).setGeoJson(
            FeatureCollection.fromFeatures(listOfNotNull(place?.let { Feature.fromGeometry(Point.fromLngLat(it.position.lng, it.position.lat)) }))
        )
    }

    /** The user's position: an arrow when a heading is known, otherwise a dot. */
    override fun showPuck(position: LatLng?, heading: Float?) {
        source(PUCK).setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(position?.let {
            Feature.fromGeometry(Point.fromLngLat(it.lng, it.lat)).apply {
                addBooleanProperty("heading", heading != null)
                addNumberProperty("bearing", heading ?: 0f)
            }
        })))
    }

    /** The board's ring: out from the dot's edge to 15dp past it, fading as it goes; at rest a faint still one. */
    override fun pulse(phase: Float?) {
        val out = phase?.let { 1f - (1f - it.coerceIn(0f, 1f)).let { left -> left * left } }
        ring?.setProperties(
            PropertyFactory.circleRadius(if (out == null) 14f else 5.5f + 13f * out),
            PropertyFactory.circleOpacity(if (out == null) .14f else .7f * (1f - out)),
        )
    }

    /** Instant camera move; called every frame by the navigation animator. */
    override fun place(target: LatLng, zoom: Double, bearing: Float, tilt: Double) {
        placedAt = SystemClock.uptimeMillis()
        map.moveCamera(CameraUpdateFactory.newCameraPosition(position(target, zoom, bearing, tilt)))
    }

    override fun ease(target: LatLng, zoom: Double, bearing: Float, tilt: Double, durationMs: Int) {
        map.easeCamera(CameraUpdateFactory.newCameraPosition(position(target, restingZoom(zoom), bearing, tilt)), durationMs)
    }

    /** Fits [points] in view, on the whole zoom level below the one that would just hold them. */
    override fun fit(points: List<LatLng>, top: Int, bottom: Int, side: Int) {
        if (points.isEmpty()) return
        if (points.size == 1) return ease(points[0], STREET_ZOOM)
        val bounds = LatLngBounds.Builder().includes(points.map { MapPoint(it.lat, it.lng) }).build()
        val fitted = map.getCameraForLatLngBounds(bounds, intArrayOf(side, top, side, bottom))
            ?: return map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, side, top, side, bottom), 700)
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(fitted).zoom(fitZoom(fitted.zoom)).build()), 700)
    }

    override fun northUp() {
        val c = map.cameraPosition
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(c).zoom(restingZoom(c.zoom)).bearing(0.0).tilt(0.0).build()), 500)
    }

    private var padTop = 0.0
    private var padBottom = 0.0

    /** Keeps the camera's focus clear of panels; a large top padding puts the arrow low on screen while navigating. */
    override fun setPadding(top: Int, bottom: Int) {
        if (top.toDouble() == padTop && bottom.toDouble() == padBottom) return
        padTop = top.toDouble()
        padBottom = bottom.toDouble()
        map.easeCamera(CameraUpdateFactory.paddingTo(0.0, padTop, 0.0, padBottom), 300)
    }

    private fun position(target: LatLng, zoom: Double, bearing: Float, tilt: Double) =
        CameraPosition.Builder().target(MapPoint(target.lat, target.lng)).zoom(zoom).bearing(bearing.toDouble()).tilt(tilt)
            .padding(0.0, padTop, 0.0, padBottom).build()

    private fun source(id: String) = style.getSourceAs<GeoJsonSource>(id)!!

    /**
     * What the app draws on the map itself, in the map's own language: the route a dashed white line over a
     * black one, the other routes fainter, places plain white dots with their names, the place in hand a
     * white pin, and you a white dot with a slow ring. Nothing is blue.
     */
    internal fun install(context: Context) {
        density = context.resources.displayMetrics.density
        listOf(ROUTES, PINS, SELECTED, PUCK, TRANSIT).forEach { style.addSource(GeoJsonSource(it)) }
        style.addImage("puck-arrow", headingBitmap(density))
        style.addImage("pin", pinBitmap(density))

        val ink = Color.parseColor("#F4F4F4")
        val round = arrayOf(PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND))
        // The sketch's route: 3dp of white in dashes, on 9dp of black that keeps the land's dots off it.
        val dashes = PropertyFactory.lineDasharray(arrayOf(2.2f, 2f))
        val alt = Expression.eq(Expression.get("selected"), Expression.literal(false))
        val main = Expression.eq(Expression.get("selected"), Expression.literal(true))
        style.addLayerBelow(LineLayer("routes-alt-casing", ROUTES).withFilter(alt)
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(7f)), LABELS_START)
        style.addLayerBelow(LineLayer("routes-alt", ROUTES).withFilter(alt)
            .withProperties(*round, PropertyFactory.lineColor(ink), PropertyFactory.lineOpacity(.45f), PropertyFactory.lineWidth(2.2f), dashes), LABELS_START)
        style.addLayerBelow(LineLayer("routes-casing", ROUTES).withFilter(main)
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(9f)), LABELS_START)
        style.addLayerBelow(LineLayer("routes-main", ROUTES).withFilter(main)
            .withProperties(*round, PropertyFactory.lineColor(ink), PropertyFactory.lineWidth(3f), dashes), LABELS_START)

        val walk = Expression.eq(Expression.get("walk"), Expression.literal(true))
        style.addLayerBelow(LineLayer("transit-walk-casing", TRANSIT).withFilter(walk)
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(7f)), LABELS_START)
        style.addLayerBelow(LineLayer("transit-walk", TRANSIT).withFilter(walk).withProperties(
            *round, PropertyFactory.lineColor(Color.parseColor("#9A9A9A")), PropertyFactory.lineWidth(2.4f),
            PropertyFactory.lineDasharray(arrayOf(0f, 2.2f))), LABELS_START)
        style.addLayerBelow(LineLayer("transit-ride-casing", TRANSIT).withFilter(Expression.not(walk))
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(9f)), LABELS_START)
        style.addLayerBelow(LineLayer("transit-ride", TRANSIT).withFilter(Expression.not(walk))
            .withProperties(*round, PropertyFactory.lineColor(ink), PropertyFactory.lineWidth(3f), dashes), LABELS_START)

        style.addLayer(CircleLayer("pins-circle", PINS).withProperties(
            PropertyFactory.circleRadius(3.5f), PropertyFactory.circleColor(ink),
            PropertyFactory.circleStrokeColor(Color.BLACK), PropertyFactory.circleStrokeWidth(2f)))
        style.addLayer(SymbolLayer("pins-label", PINS).withProperties(
            PropertyFactory.textField(Expression.get("title")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(13f),
            PropertyFactory.textColor(ink),
            PropertyFactory.textHaloColor(Color.BLACK),
            PropertyFactory.textHaloWidth(1.6f),
            // Beside its dot, as on the board; on whichever side there is room.
            PropertyFactory.textVariableAnchor(arrayOf(Property.TEXT_ANCHOR_LEFT, Property.TEXT_ANCHOR_RIGHT, Property.TEXT_ANCHOR_TOP, Property.TEXT_ANCHOR_BOTTOM)),
            PropertyFactory.textRadialOffset(.8f),
            PropertyFactory.textJustify(Property.TEXT_JUSTIFY_AUTO),
            PropertyFactory.textMaxWidth(9f),
            PropertyFactory.textOptional(true)))

        style.addLayer(SymbolLayer("selected-pin", SELECTED).withProperties(
            PropertyFactory.iconImage("pin"),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)))

        val heading = Expression.eq(Expression.get("heading"), Expression.literal(true))
        ring = CircleLayer("puck-ring", PUCK).withFilter(Expression.not(heading)).withProperties(
            PropertyFactory.circleColor(ink), PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP))
        style.addLayer(ring!!)
        pulse(null)
        style.addLayer(CircleLayer("puck-dot", PUCK).withFilter(Expression.not(heading)).withProperties(
            PropertyFactory.circleRadius(4.5f), PropertyFactory.circleColor(Color.WHITE),
            PropertyFactory.circleStrokeColor(Color.BLACK), PropertyFactory.circleStrokeWidth(2f)))
        style.addLayer(SymbolLayer("puck-arrow", PUCK).withFilter(heading).withProperties(
            PropertyFactory.iconImage("puck-arrow"),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)))
    }
}

/** The style the map loads: the land, the coast and the roads in dots. */
const val MAP_STYLE = "map/gostupid-dots.json"

/**
 * A MapLibre map drawn in dots. The style's two pattern images are drawn for this screen and handed over
 * with the style, so they are there when it loads and before anything is drawn with them. [onReady] runs
 * once the style has loaded.
 */
@Composable
fun GoMap(modifier: Modifier = Modifier, onReady: (MapController) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    var surface by remember { mutableStateOf<MapController?>(null) }

    DisposableEffect(lifecycle) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> { mapView.onDestroy(); destroyed = true }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (!destroyed) {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
                mapView.onDestroy()
            }
        }
    }

    DisposableEffect(mapView) {
        mapView.getMapAsync { map ->
            map.uiSettings.apply {
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
            }
            map.setMinZoomPreference(MIN_ZOOM)
            map.setMaxZoomPreference(MAX_ZOOM)
            val density = context.resources.displayMetrics.density
            val patterns = DotPatterns.associate { it.id to patternBitmap(it, density) }
            val json = context.assets.open(MAP_STYLE).bufferedReader().use { it.readText() }
            val builder = Style.Builder().fromJson(json)
            patterns.forEach { (id, bitmap) -> builder.withImage(id, bitmap) }
            map.setStyle(builder) { style ->
                onReady(MapController(map, style).also { it.install(context); surface = it })
            }
            // Should the map ever ask for one all the same, it is given it.
            mapView.addOnStyleImageMissingListener { id -> patterns[id]?.let { bitmap -> map.style?.addImage(id, bitmap) } }
        }
        // The view hears touches before the map acts on them, and takes none of them for itself.
        mapView.setOnTouchListener { _, event -> surface?.touch(event.actionMasked); false }
        onDispose { mapView.setOnTouchListener(null) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}
