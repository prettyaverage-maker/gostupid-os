package com.gostupid.launcher.maps

/**
 * What the maps screen needs from a map and from a source of places and routes, so that the screen
 * itself doesn't care who provides them. GoStupidOS draws its own map and asks HERE. The launcher, on a
 * phone with Google's services, can use Google's map and Google's places and routes instead. Which one
 * a build uses is decided in its MapsProvider (src/os or src/launcher).
 */
interface MapSurface {
    var onUserMove: () -> Unit
    var onRouteTap: (Int) -> Unit
    var onPinTap: (Int) -> Unit
    var onLongPress: (LatLng) -> Unit

    val bearing: Float
    /** Zoom on the scale the maps screen was tuned on (the vector map's); a surface converts if its own differs. */
    val zoom: Double
    val tilt: Double
    /** The middle of what the map shows. */
    val centre: LatLng

    /** The nearest place name the map itself is showing near its middle, where the map can tell. Never a guess. */
    fun placeName(): String? = null
    /** The slow ring round your position: [phase] runs 0 to 1 through one breath; null is the ring at rest. */
    fun pulse(phase: Float?) {}

    fun showRoutes(routes: List<Route>, selected: Int)
    fun showRemaining(route: Route, fromSegment: Int, position: LatLng?)
    fun clearRoutes()
    fun showTransit(route: TransitRoute)
    fun showPins(places: List<Place>)
    fun showSelected(place: Place?)
    fun showPuck(position: LatLng?, heading: Float?)
    fun place(target: LatLng, zoom: Double, bearing: Float, tilt: Double)
    fun ease(target: LatLng, zoom: Double, bearing: Float = this.bearing, tilt: Double = 0.0, durationMs: Int = 800)
    fun fit(points: List<LatLng>, top: Int, bottom: Int, side: Int)
    fun northUp()
    fun setPadding(top: Int, bottom: Int)
}

interface MapData {
    suspend fun autosuggest(query: String, near: LatLng): List<Suggestion>
    suspend fun discover(query: String, near: LatLng, corridor: List<LatLng>? = null): List<Place>
    suspend fun details(id: String): PlaceDetails
    suspend fun reverse(at: LatLng): Place?
    suspend fun routes(from: LatLng, to: LatLng, mode: Mode, via: List<LatLng> = emptyList()): List<Route>
    suspend fun transit(from: LatLng, to: LatLng): List<TransitRoute>
    /** A suggestion can arrive without knowing where its place is; this finds out. The same place back if it's known. */
    suspend fun locate(place: Place): Place = place
}
