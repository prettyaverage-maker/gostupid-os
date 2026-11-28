package com.gostupid.launcher.directions

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS = 6_371_000.0

fun distanceMeters(a: LatLng, b: LatLng): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2).let { it * it } +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).let { it * it }
    return 2 * EARTH_RADIUS * atan2(sqrt(h), sqrt(1 - h))
}

fun bearingDegrees(from: LatLng, to: LatLng): Float {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLng = Math.toRadians(to.lng - from.lng)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return ((Math.toDegrees(atan2(y, x)) + 360) % 360).toFloat()
}

data class Progress(
    /** Closest point on the route to the user. */
    val snapped: LatLng,
    val offRouteMeters: Double,
    val segmentIndex: Int,
    val bearing: Float,
    val next: Maneuver?,
    val metersToNext: Int,
    val remainingMeters: Int,
    val remainingSeconds: Int,
    val arrived: Boolean,
)

/** Precomputes distances along a route so each GPS fix can be placed on it quickly. */
class RouteTracker(val route: Route) {
    private val path = route.path
    private val cumulative = DoubleArray(path.size).also { cum ->
        for (i in 1 until path.size) cum[i] = cum[i - 1] + distanceMeters(path[i - 1], path[i])
    }
    private val total = cumulative.lastOrNull() ?: 0.0

    fun locate(position: LatLng): Progress? {
        if (path.size < 2) return null

        var best = Double.MAX_VALUE
        var bestIndex = 0
        var bestT = 0.0
        var bestPoint = path[0]
        for (i in 0 until path.lastIndex) {
            val (t, point) = project(position, path[i], path[i + 1])
            val d = distanceMeters(position, point)
            if (d < best) {
                best = d; bestIndex = i; bestT = t; bestPoint = point
            }
        }

        val along = cumulative[bestIndex] + bestT * (cumulative[bestIndex + 1] - cumulative[bestIndex])
        val remaining = (total - along).coerceAtLeast(0.0)
        val next = route.maneuvers.firstOrNull { cumulative[it.pathIndex] > along + 3 }
        val toNext = next?.let { cumulative[it.pathIndex] - along } ?: remaining
        val seconds = if (total > 0) route.durationSeconds * remaining / total else 0.0

        return Progress(
            snapped = bestPoint,
            offRouteMeters = best,
            segmentIndex = bestIndex,
            bearing = bearingDegrees(path[bestIndex], path[bestIndex + 1]),
            next = next,
            metersToNext = toNext.toInt(),
            remainingMeters = remaining.toInt(),
            remainingSeconds = seconds.toInt(),
            arrived = remaining < 25,
        )
    }

    // Flat-earth projection is accurate enough over a single route segment.
    private fun project(p: LatLng, a: LatLng, b: LatLng): Pair<Double, LatLng> {
        val scale = cos(Math.toRadians(a.lat))
        val ax = a.lng * scale; val ay = a.lat
        val bx = b.lng * scale; val by = b.lat
        val px = p.lng * scale; val py = p.lat
        val dx = bx - ax; val dy = by - ay
        val lengthSq = dx * dx + dy * dy
        val t = if (lengthSq == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lengthSq).coerceIn(0.0, 1.0)
        return t to LatLng(a.lat + t * (b.lat - a.lat), a.lng + t * (b.lng - a.lng))
    }
}
