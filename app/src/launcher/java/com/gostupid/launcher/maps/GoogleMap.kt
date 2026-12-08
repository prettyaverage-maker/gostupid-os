package com.gostupid.launcher.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.LatLng as GLatLng

/**
 * Google's map, drawn black and white, behind the same [MapSurface] the maps screen already uses.
 * Routes are white lines, places white dots, you a white dot with a ring. Google's own mark stays on
 * the map, as its terms require; the bottom padding keeps it clear of the "Where to?" strip.
 */
class GoogleSurface(private val map: GoogleMap, context: Context) : MapSurface {
    override var onUserMove: () -> Unit = {}
    override var onRouteTap: (Int) -> Unit = {}
    override var onPinTap: (Int) -> Unit = {}
    override var onLongPress: (LatLng) -> Unit = {}

    private val density = context.resources.displayMetrics.density
    /** The strip at the foot of the map on the explore screen: Google's mark must sit above it. */
    private val footPx = (76 * density).toInt()
    private val lines = ArrayList<Polyline>()
    private val pins = ArrayList<Marker>()
    private var selected: Marker? = null
    private var puck: Marker? = null
    private var headed = false

    private val dotIcon = dot(11f, 0xFFF4F4F4.toInt(), ring = 0xFF000000.toInt())
    private val selectedIcon = dot(17f, 0xFFFFFFFF.toInt(), ring = 0xFF000000.toInt())
    private val youIcon = dot(9f, 0xFFFFFFFF.toInt(), halo = 0x33FFFFFF)
    private val headingIcon = arrow()

    init {
        map.uiSettings.apply {
            isCompassEnabled = false; isMyLocationButtonEnabled = false; isMapToolbarEnabled = false
            isZoomControlsEnabled = false; isIndoorLevelPickerEnabled = false
        }
        map.isBuildingsEnabled = false
        map.isIndoorEnabled = false
        runCatching { map.setMapStyle(MapStyleOptions(context.assets.open("map/google-mono.json").bufferedReader().use { it.readText() })) }
        map.setPadding(0, 0, 0, footPx)
        map.setOnCameraMoveStartedListener { if (it == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) onUserMove() }
        map.setOnMapLongClickListener { onLongPress(LatLng(it.latitude, it.longitude)) }
        map.setOnMarkerClickListener { m -> (m.tag as? Int)?.let { onPinTap(it) }; true }
        map.setOnPolylineClickListener { l -> (l.tag as? Int)?.let { onRouteTap(it) } }
    }

    // Google's zoom runs one step ahead of the scale the maps screen was tuned on.
    override val bearing: Float get() = map.cameraPosition.bearing
    override val zoom: Double get() = map.cameraPosition.zoom - 1.0
    override val tilt: Double get() = map.cameraPosition.tilt.toDouble()

    private fun g(p: LatLng) = GLatLng(p.lat, p.lng)
    private fun position(target: LatLng, zoom: Double, bearing: Float, tilt: Double) =
        CameraPosition.Builder().target(g(target)).zoom((zoom + 1.0).toFloat()).bearing(bearing).tilt(tilt.toFloat().coerceIn(0f, 67f)).build()

    private fun line(path: List<LatLng>, color: Int, widthDp: Float, z: Float, tag: Int? = null, dashed: Boolean = false) {
        if (path.size < 2) return
        lines += map.addPolyline(PolylineOptions().addAll(path.map(::g)).color(color).width(widthDp * density).zIndex(z).clickable(tag != null)
            .apply { if (dashed) pattern(listOf(Dash(8 * density), Gap(8 * density))) }).also { it.tag = tag }
    }

    override fun clearRoutes() { lines.forEach { it.remove() }; lines.clear() }

    override fun showRoutes(routes: List<Route>, selected: Int) {
        clearRoutes()
        // The others first and greyer, so the chosen one lies on top; tapping another chooses it.
        routes.forEachIndexed { i, r -> if (i != selected) line(r.path, 0xFF6A6A6A.toInt(), 5f, 1f, tag = i) }
        routes.getOrNull(selected)?.let { line(it.path, 0xFFFFFFFF.toInt(), 6.5f, 2f, tag = selected) }
    }

    override fun showRemaining(route: Route, fromSegment: Int, position: LatLng?) {
        clearRoutes()
        line(listOfNotNull(position) + route.path.drop(fromSegment + 1), 0xFFFFFFFF.toInt(), 6.5f, 2f)
    }

    override fun showTransit(route: TransitRoute) {
        clearRoutes()
        route.legs.forEach { leg -> if (leg.walking) line(leg.path, 0xFF9A9A9A.toInt(), 4f, 1f, dashed = true) else line(leg.path, 0xFFFFFFFF.toInt(), 6.5f, 2f) }
    }

    override fun showPins(places: List<Place>) {
        pins.forEach { it.remove() }; pins.clear()
        places.forEachIndexed { i, p ->
            map.addMarker(MarkerOptions().position(g(p.position)).icon(dotIcon).anchor(.5f, .5f).zIndex(3f))?.let { it.tag = i; pins += it }
        }
    }

    override fun showSelected(place: Place?) {
        selected?.remove(); selected = null
        if (place != null) selected = map.addMarker(MarkerOptions().position(g(place.position)).icon(selectedIcon).anchor(.5f, .5f).zIndex(4f))
    }

    override fun showPuck(position: LatLng?, heading: Float?) {
        if (position == null) { puck?.remove(); puck = null; return }
        val marker = puck ?: map.addMarker(MarkerOptions().position(g(position)).icon(youIcon).anchor(.5f, .5f).flat(true).zIndex(5f)).also { puck = it; headed = false } ?: return
        marker.position = g(position)
        // An arrow while you're moving, a dot while you're not; swapped only when that changes.
        if ((heading != null) != headed) { headed = heading != null; marker.setIcon(if (headed) headingIcon else youIcon) }
        if (heading != null) marker.rotation = heading
    }

    override fun place(target: LatLng, zoom: Double, bearing: Float, tilt: Double) =
        map.moveCamera(CameraUpdateFactory.newCameraPosition(position(target, zoom, bearing, tilt)))

    override fun ease(target: LatLng, zoom: Double, bearing: Float, tilt: Double, durationMs: Int) =
        map.animateCamera(CameraUpdateFactory.newCameraPosition(position(target, zoom, bearing, tilt)), durationMs, null)

    override fun fit(points: List<LatLng>, top: Int, bottom: Int, side: Int) {
        if (points.isEmpty()) return
        if (points.size == 1) { ease(points[0], 15.5); return }
        val bounds = LatLngBounds.Builder().apply { points.forEach { include(g(it)) } }.build()
        // The map's own padding already clears the sheets; this is the breathing room inside that.
        runCatching { map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, maxOf(side, top, 24)), 700, null) }
    }

    override fun northUp() {
        val c = map.cameraPosition
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(c).bearing(0f).tilt(0f).build()), 500, null)
    }

    override fun setPadding(top: Int, bottom: Int) = map.setPadding(0, top, 0, maxOf(bottom, footPx))

    private fun dot(radiusDp: Float, fill: Int, ring: Int? = null, halo: Int? = null): BitmapDescriptor {
        val r = radiusDp * density
        val size = ((if (halo != null) r * 2.6f else r + 2 * density) * 2).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (halo != null) { p.color = halo; c.drawCircle(size / 2f, size / 2f, size / 2f, p) }
        if (ring != null) { p.color = ring; c.drawCircle(size / 2f, size / 2f, r + 1.5f * density, p) }
        p.color = fill; c.drawCircle(size / 2f, size / 2f, r, p)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    /** A white arrowhead pointing up; the marker turns it to the way you're heading. */
    private fun arrow(): BitmapDescriptor {
        val size = (34 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun shape(inset: Float) = android.graphics.Path().apply {
            moveTo(size / 2f, inset); lineTo(size - inset - 4 * density, size - inset); lineTo(size / 2f, size - inset - 7 * density); lineTo(inset + 4 * density, size - inset); close()
        }
        p.color = 0xFF000000.toInt(); c.drawPath(shape(1 * density), p)
        p.color = 0xFFFFFFFF.toInt(); c.drawPath(shape(4 * density), p)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}

/** Google's map in the GoStupid look. [onReady] runs once the map can be drawn on. */
@Composable
fun GoogleGoMap(modifier: Modifier = Modifier, onReady: (MapSurface) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(context).apply { onCreate(null) } }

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
        mapView.getMapAsync { map -> onReady(GoogleSurface(map, context)) }
        onDispose { }
    }
    AndroidView(factory = { mapView }, modifier = modifier)
}
