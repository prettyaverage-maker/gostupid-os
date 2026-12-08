package com.gostupid.launcher.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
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

    init {
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) onUserMove()
        }
        map.addOnMapLongClickListener { onLongPress(LatLng(it.latitude, it.longitude)); true }
        map.addOnMapClickListener { point ->
            val screen = map.projection.toScreenLocation(point)
            map.queryRenderedFeatures(screen, "pins-circle", "pins-label").firstOrNull()?.let {
                onPinTap(it.getNumberProperty("index").toInt()); return@addOnMapClickListener true
            }
            map.queryRenderedFeatures(screen, "routes-alt").firstOrNull()?.let {
                onRouteTap(it.getNumberProperty("index").toInt()); return@addOnMapClickListener true
            }
            false
        }
    }

    override val bearing: Float get() = map.cameraPosition.bearing.toFloat()
    override val zoom: Double get() = map.cameraPosition.zoom
    override val tilt: Double get() = map.cameraPosition.tilt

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

    /** Public transport: rides drawn solid white, walking legs dashed grey. */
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

    /** Instant camera move; called every frame by the navigation animator. */
    override fun place(target: LatLng, zoom: Double, bearing: Float, tilt: Double) {
        map.moveCamera(CameraUpdateFactory.newCameraPosition(position(target, zoom, bearing, tilt)))
    }

    override fun ease(target: LatLng, zoom: Double, bearing: Float, tilt: Double, durationMs: Int) {
        map.easeCamera(CameraUpdateFactory.newCameraPosition(position(target, zoom, bearing, tilt)), durationMs)
    }

    override fun fit(points: List<LatLng>, top: Int, bottom: Int, side: Int) {
        if (points.isEmpty()) return
        if (points.size == 1) return ease(points[0], 15.5)
        val bounds = LatLngBounds.Builder().includes(points.map { MapPoint(it.lat, it.lng) }).build()
        map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, side, top, side, bottom), 700)
    }

    override fun northUp() {
        val c = map.cameraPosition
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(c).bearing(0.0).tilt(0.0).build()), 500)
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

    internal fun install(context: Context) {
        listOf(ROUTES, PINS, SELECTED, PUCK, TRANSIT).forEach { style.addSource(GeoJsonSource(it)) }
        style.addImage("puck-arrow", puckBitmap(context))

        val round = arrayOf(PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND))
        val alt = Expression.eq(Expression.get("selected"), Expression.literal(false))
        val main = Expression.eq(Expression.get("selected"), Expression.literal(true))
        style.addLayerBelow(LineLayer("routes-alt-casing", ROUTES).withFilter(alt)
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(11f)), LABELS_START)
        style.addLayerBelow(LineLayer("routes-alt", ROUTES).withFilter(alt)
            .withProperties(*round, PropertyFactory.lineColor(Color.parseColor("#6E6E6E")), PropertyFactory.lineWidth(6f)), LABELS_START)
        style.addLayerBelow(LineLayer("routes-casing", ROUTES).withFilter(main)
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(15f)), LABELS_START)
        style.addLayerBelow(LineLayer("routes-main", ROUTES).withFilter(main)
            .withProperties(*round, PropertyFactory.lineColor(Color.parseColor("#F0EFEE")), PropertyFactory.lineWidth(9f)), LABELS_START)

        val walk = Expression.eq(Expression.get("walk"), Expression.literal(true))
        style.addLayerBelow(LineLayer("transit-walk", TRANSIT).withFilter(walk).withProperties(
            PropertyFactory.lineColor(Color.parseColor("#9A9A9A")), PropertyFactory.lineWidth(4f),
            PropertyFactory.lineDasharray(arrayOf(1f, 1.6f)), PropertyFactory.lineCap(Property.LINE_CAP_ROUND)), LABELS_START)
        style.addLayerBelow(LineLayer("transit-ride-casing", TRANSIT).withFilter(Expression.not(walk))
            .withProperties(*round, PropertyFactory.lineColor(Color.BLACK), PropertyFactory.lineWidth(13f)), LABELS_START)
        style.addLayerBelow(LineLayer("transit-ride", TRANSIT).withFilter(Expression.not(walk))
            .withProperties(*round, PropertyFactory.lineColor(Color.parseColor("#F0EFEE")), PropertyFactory.lineWidth(7f)), LABELS_START)

        style.addLayer(CircleLayer("pins-circle", PINS).withProperties(
            PropertyFactory.circleRadius(6f), PropertyFactory.circleColor(Color.WHITE),
            PropertyFactory.circleStrokeColor(Color.BLACK), PropertyFactory.circleStrokeWidth(2f)))
        style.addLayer(SymbolLayer("pins-label", PINS).withProperties(
            PropertyFactory.textField(Expression.get("title")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(12f),
            PropertyFactory.textColor(Color.WHITE),
            PropertyFactory.textHaloColor(Color.BLACK),
            PropertyFactory.textHaloWidth(1.5f),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
            PropertyFactory.textOffset(arrayOf(0f, 0.9f)),
            PropertyFactory.textMaxWidth(8f),
            PropertyFactory.textOptional(true)))

        style.addLayer(CircleLayer("selected-ring", SELECTED).withProperties(
            PropertyFactory.circleRadius(12f), PropertyFactory.circleColor(Color.WHITE),
            PropertyFactory.circleStrokeColor(Color.BLACK), PropertyFactory.circleStrokeWidth(3f)))
        style.addLayer(CircleLayer("selected-dot", SELECTED).withProperties(
            PropertyFactory.circleRadius(4f), PropertyFactory.circleColor(Color.BLACK)))

        val heading = Expression.eq(Expression.get("heading"), Expression.literal(true))
        style.addLayer(CircleLayer("puck-halo", PUCK).withProperties(
            PropertyFactory.circleRadius(26f), PropertyFactory.circleColor(Color.WHITE), PropertyFactory.circleOpacity(0.12f),
            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)))
        style.addLayer(CircleLayer("puck-dot", PUCK).withFilter(Expression.not(heading)).withProperties(
            PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(Color.WHITE),
            PropertyFactory.circleStrokeColor(Color.BLACK), PropertyFactory.circleStrokeWidth(3f)))
        style.addLayer(SymbolLayer("puck-arrow", PUCK).withFilter(heading).withProperties(
            PropertyFactory.iconImage("puck-arrow"),
            PropertyFactory.iconSize(0.5f),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)))
    }
}

/** White disc with a dark navigation arrow, like the mockup's vehicle pointer. */
private fun puckBitmap(context: Context): Bitmap {
    val size = (48 * context.resources.displayMetrics.density * 2).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.WHITE
    canvas.drawCircle(c, c, c * 0.92f, paint)
    paint.color = Color.parseColor("#121414")
    canvas.drawPath(Path().apply {
        moveTo(c, c - size * 0.30f)
        lineTo(c + size * 0.22f, c + size * 0.28f)
        lineTo(c, c + size * 0.16f)
        lineTo(c - size * 0.22f, c + size * 0.28f)
        close()
    }, paint)
    return bitmap
}

/** A MapLibre map in the GoStupid black-and-white style. [onReady] runs once the style has loaded. */
@Composable
fun GoMap(modifier: Modifier = Modifier, onReady: (MapController) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }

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
            map.setMinZoomPreference(2.0)
            val json = context.assets.open("map/gostupid-dark.json").bufferedReader().use { it.readText() }
            map.setStyle(Style.Builder().fromJson(json)) { style ->
                onReady(MapController(map, style).also { it.install(context) })
            }
        }
        onDispose { }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}
