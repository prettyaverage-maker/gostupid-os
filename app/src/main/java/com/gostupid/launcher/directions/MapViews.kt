package com.gostupid.launcher.directions

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline

private class HereTileSource(private val client: HereClient) :
    OnlineTileSourceBase("HERE-lite-night", 0, 20, 256, ".png", arrayOf("https://maps.hereapi.com/")) {
    override fun getTileURLString(index: Long): String =
        client.tileUrl(MapTileIndex.getZoom(index).toLong(), MapTileIndex.getX(index).toLong(), MapTileIndex.getY(index).toLong())
}

/** A HERE-backed map drawn in pure greyscale on black. */
fun createHereMapView(context: Context, client: HereClient): MapView {
    Configuration.getInstance().userAgentValue = context.packageName
    return MapView(context).apply {
        setTileSource(HereTileSource(client))
        setMultiTouchControls(true)
        isTilesScaledToDpi = true
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        overlayManager.tilesOverlay.apply {
            setColorFilter(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }))
            loadingBackgroundColor = Color.BLACK
            loadingLineColor = Color.BLACK
        }
    }
}

class RouteLine(map: MapView, color: Int, width: Float) : Polyline(map) {
    init {
        outlinePaint.color = color
        outlinePaint.strokeWidth = width
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
    }
}

class PositionDot(var point: GeoPoint) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }

    override fun draw(canvas: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        val p = map.projection.toPixels(point, null)
        canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 22f, fill)
        canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 22f, ring)
    }
}

fun List<LatLng>.toGeoPoints() = map { GeoPoint(it.lat, it.lng) }
