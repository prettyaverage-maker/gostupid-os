package com.gostupid.launcher.maps

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** The map can be this far out and this far in. */
const val MIN_ZOOM = 2.0
const val MAX_ZOOM = 20.0
/** Street level: where the map opens on you, and how close it comes to one place. */
const val STREET_ZOOM = 15.0

/**
 * The dots are crisp on whole zoom levels only: between two the engine stretches them. So the map comes to
 * rest on the nearer whole level.
 */
fun restingZoom(zoom: Double): Double = floor(zoom + .5).coerceIn(MIN_ZOOM, MAX_ZOOM)

/** Fitting a route or a place: the whole level below the fit, so everything fitted is still in view. */
fun fitZoom(fit: Double): Double = floor(fit + 1e-6).coerceIn(MIN_ZOOM, MAX_ZOOM)

/**
 * Where to ease to now the map has stopped at [zoom], or null to leave it alone: while a finger is still
 * down (it must not be fought), and once it is on a whole level (so settling never asks for more settling).
 */
fun settleZoom(zoom: Double, fingerDown: Boolean): Double? {
    if (fingerDown) return null
    val rest = restingZoom(zoom)
    return rest.takeIf { abs(it - zoom) > .005 }
}

/** How much ground one dp covers at [zoom] (on 512 tiles) and [latitude], in metres. */
fun metersPerDp(zoom: Double, latitude: Double): Double =
    40_075_016.686 * cos(Math.toRadians(latitude)) / (512.0 * 2.0.pow(zoom))

/** The map's true scale, as the N of "1 : N": 6299.2 dp to the metre, at 160 to the inch. */
fun mapScale(zoom: Double, latitude: Double): Double = metersPerDp(zoom, latitude) * 6299.2

/** "1 : 100 000": the scale to two figures, in threes. */
fun scaleText(scale: Double): String {
    if (scale.isNaN() || scale < 1.0) return "1 : 1"
    val step = 10.0.pow(floor(log10(scale)) - 1).coerceAtLeast(1.0)
    val round = (scale / step).roundToLong() * step.toLong()
    return "1 : " + round.toString().reversed().chunked(3).joinToString(" ").reversed()
}

/** A scale bar: a round distance and how long it is on the screen. */
data class ScaleBar(val meters: Int, val dp: Float) {
    val label get() = if (meters >= 1000) "${meters / 1000} KM" else "$meters M"
}

/** The longest round distance (1, 2 or 5 and noughts) that is no longer than [maxDp] on the screen. */
fun scaleBar(metersPerDp: Double, maxDp: Float = 80f): ScaleBar {
    var best = 1
    var unit = 1
    while (unit <= 10_000_000) {
        for (lead in intArrayOf(1, 2, 5)) if (lead * unit / metersPerDp <= maxDp) best = lead * unit
        unit *= 10
    }
    return ScaleBar(best, (best / metersPerDp).toFloat())
}

/** What kind of map it is: named for the way of travelling in use, or just a map. */
fun mapKind(mode: Mode?): String = when (mode) {
    Mode.Drive -> "Driving map"
    Mode.Walk -> "Walking map"
    Mode.Bike -> "Cycling map"
    Mode.Transit -> "Transit map"
    null -> "Map"
}

/** The words under the place name: "Driving map · 1 : 25 000". */
fun mapLine(mode: Mode?, zoom: Double, latitude: Double): String = "${mapKind(mode)} · ${scaleText(mapScale(zoom, latitude))}"

/** A place label the map is showing, and how far it is from the middle of the screen. */
data class ShownLabel(val name: String, val distance: Float)

/** The name for the title block: the label nearest the middle, or nothing when the map shows none. */
fun nearestLabel(labels: List<ShownLabel>): String? = labels.filter { it.name.isNotBlank() }.minByOrNull { it.distance }?.name

/** Following a journey: a whole level, closer the slower you go. */
fun navZoom(mode: Mode, speed: Float): Double = when {
    mode != Mode.Drive -> 17.0
    speed > 22 -> 15.0
    speed > 12 -> 16.0
    else -> 17.0
}
