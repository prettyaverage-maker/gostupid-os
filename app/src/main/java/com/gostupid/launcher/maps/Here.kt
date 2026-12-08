package com.gostupid.launcher.maps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class LatLng(val lat: Double, val lng: Double) {
    override fun toString() = "$lat,$lng"
}

data class Place(
    val title: String,
    val address: String,
    val position: LatLng,
    val distanceMeters: Int? = null,
    val id: String? = null,
    val category: String? = null,
)

data class PlaceDetails(
    val phone: String?,
    val website: String?,
    val openNow: Boolean?,
    val hours: List<String>,
    val categories: List<String>,
)

sealed interface Suggestion {
    data class Result(val place: Place) : Suggestion
    /** A category or chain ("Coffee", "McDonald's") that expands into a list of places. */
    data class Query(val title: String) : Suggestion
}

data class Step(val instruction: String, val lengthMeters: Int)

enum class Turn { Straight, SlightLeft, Left, SharpLeft, SlightRight, Right, SharpRight, UTurn, Roundabout, Arrive }

/** A point on the route where the driver/walker has to do something. [pathIndex] indexes [Route.path]. */
data class Maneuver(
    val pathIndex: Int,
    val turn: Turn,
    val road: String?,
    val instruction: String,
    val exit: Int? = null,
)

data class SpeedLimit(val pathIndex: Int, val metersPerSecond: Double?)

data class Route(
    val durationSeconds: Int,
    val lengthMeters: Int,
    val steps: List<Step>,
    val path: List<LatLng>,
    val maneuvers: List<Maneuver> = emptyList(),
    val speedLimits: List<SpeedLimit> = emptyList(),
    /** Main road of the route, e.g. "M1", to tell alternatives apart. */
    val via: String? = null,
)

enum class Mode(val label: String, val api: String) {
    Drive("Drive", "car"),
    Walk("Walk", "pedestrian"),
    Bike("Bike", "bicycle"),
    Transit("Transit", "transit"),
}

class HereException(message: String) : Exception(message)

object HereKey {
    private const val PREFS = "here"

    fun get(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("api_key", null)?.takeIf { it.isNotBlank() }

    fun set(context: Context, key: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("api_key", key.trim()).apply()
}

class HereKeyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("key")?.let { HereKey.set(context, it) }
    }
}

class HereClient(private val apiKey: String) : MapData {

    override suspend fun transit(from: LatLng, to: LatLng): List<TransitRoute> = hereTransit(from, to)

    override suspend fun autosuggest(query: String, near: LatLng): List<Suggestion> = parseSuggestions(
        get(
            "https://autosuggest.search.hereapi.com/v1/autosuggest",
            "q" to query, "at" to near.toString(), "limit" to "10", "lang" to language(),
        )
    )

    /** Free-text or category search. With a [corridor], only places along that route are returned. */
    override suspend fun discover(query: String, near: LatLng, corridor: List<LatLng>?): List<Place> {
        val params = mutableListOf("q" to query, "at" to near.toString(), "limit" to "20", "lang" to language())
        if (corridor != null && corridor.size >= 2) {
            params += "route" to "${FlexiblePolyline.encode(simplify(corridor, 120))};w=1000"
        }
        return parsePlaces(get("https://discover.search.hereapi.com/v1/discover", *params.toTypedArray()))
    }

    override suspend fun details(id: String): PlaceDetails =
        parseDetails(get("https://lookup.search.hereapi.com/v1/lookup", "id" to id, "lang" to language()))

    override suspend fun reverse(at: LatLng): Place? =
        parsePlaces(get("https://revgeocode.search.hereapi.com/v1/revgeocode", "at" to at.toString(), "lang" to language()))
            .firstOrNull()

    /** Up to three alternative routes, fastest first. Stops ([via]) disable alternatives, as HERE requires. */
    override suspend fun routes(from: LatLng, to: LatLng, mode: Mode, via: List<LatLng>): List<Route> {
        val params = mutableListOf(
            "transportMode" to mode.api,
            "origin" to from.toString(),
            "destination" to to.toString(),
            "return" to "summary,polyline,actions,turnByTurnActions,instructions",
            "spans" to "names,speedLimit",
            "lang" to language(),
        )
        via.forEach { params += "via" to it.toString() }
        if (via.isEmpty()) params += "alternatives" to "2"
        return parseRoutes(get("https://router.hereapi.com/v8/routes", *params.toTypedArray()))
    }

    internal suspend fun get(base: String, vararg params: Pair<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val query = (params.toList() + ("apiKey" to apiKey)).joinToString("&") { (k, v) -> "$k=${encode(v)}" }
        val connection = URL("$base?$query").openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        try {
            val code = connection.responseCode
            if (code == 401 || code == 403) throw HereException("HERE rejected the API key ($code)")
            if (code !in 200..299) throw HereException("HERE returned error $code")
            JSONObject(connection.inputStream.bufferedReader().readText())
        } catch (e: UnknownHostException) {
            throw HereException("No internet connection")
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun language() = Locale.getDefault().toLanguageTag()

    companion object {
        private val queryTypes = setOf("categoryQuery", "chainQuery")

        fun parseSuggestions(json: JSONObject): List<Suggestion> {
            val items = json.optJSONArray("items") ?: return emptyList()
            return items.objects().mapNotNull { item ->
                if (item.optString("resultType") in queryTypes) Suggestion.Query(item.optString("title"))
                else parsePlace(item)?.let { Suggestion.Result(it) }
            }
        }

        fun parsePlaces(json: JSONObject): List<Place> =
            json.optJSONArray("items")?.objects()?.mapNotNull(::parsePlace).orEmpty()

        private fun parsePlace(item: JSONObject): Place? {
            val position = item.optJSONObject("position") ?: return null
            return Place(
                title = item.optString("title"),
                address = item.optJSONObject("address")?.optString("label").orEmpty(),
                position = LatLng(position.getDouble("lat"), position.getDouble("lng")),
                distanceMeters = if (item.has("distance")) item.getInt("distance") else null,
                id = item.optString("id").ifBlank { null },
                category = item.optJSONArray("categories")?.optJSONObject(0)?.optString("name")?.ifBlank { null },
            )
        }

        fun parseDetails(json: JSONObject): PlaceDetails {
            val contacts = json.optJSONArray("contacts")?.optJSONObject(0)
            fun contact(type: String) = contacts?.optJSONArray(type)?.optJSONObject(0)?.optString("value")?.ifBlank { null }
            val hours = json.optJSONArray("openingHours")?.optJSONObject(0)
            return PlaceDetails(
                phone = contact("phone") ?: contact("mobile"),
                website = contact("www"),
                openNow = hours?.takeIf { it.has("isOpen") }?.optBoolean("isOpen"),
                hours = hours?.optJSONArray("text")?.let { t -> (0 until t.length()).map { t.getString(it) } }.orEmpty(),
                categories = json.optJSONArray("categories")?.objects()?.map { it.optString("name") }.orEmpty(),
            )
        }

        fun parseRoute(json: JSONObject): Route = parseRoutes(json).first()

        fun parseRoutes(json: JSONObject): List<Route> {
            val routes = json.optJSONArray("routes")?.objects().orEmpty()
            if (routes.isEmpty()) throw HereException("No route found")
            return routes.map(::parseOne)
        }

        private fun parseOne(route: JSONObject): Route {
            var duration = 0
            var length = 0
            val steps = mutableListOf<Step>()
            val path = mutableListOf<LatLng>()
            val maneuvers = mutableListOf<Maneuver>()
            val limits = mutableListOf<SpeedLimit>()
            val names = mutableListOf<Pair<Int, String?>>()

            for (section in route.getJSONArray("sections").objects()) {
                val base = path.size
                section.optJSONObject("summary")?.let {
                    duration += it.optInt("duration")
                    length += it.optInt("length")
                }
                val actions = section.optJSONArray("actions")
                actions?.objects()?.forEach {
                    val text = it.optString("instruction")
                    if (text.isNotBlank()) steps += Step(text, it.optInt("length"))
                }
                section.optString("polyline").takeIf { it.isNotEmpty() }?.let { path += FlexiblePolyline.decode(it) }

                section.optJSONArray("spans")?.objects()?.forEach { span ->
                    val index = (base + span.optInt("offset")).coerceAtMost(path.lastIndex)
                    if (span.has("speedLimit")) limits += SpeedLimit(index, span.optDouble("speedLimit").takeIf { it > 0 })
                    if (span.has("names")) names += index to span.optJSONArray("names")?.optJSONObject(0)?.optString("value")
                }

                val navActions = section.optJSONArray("turnByTurnActions") ?: actions ?: continue
                for (action in navActions.objects()) {
                    val type = action.optString("action")
                    if (type == "depart") continue
                    if (type == "roundaboutExit" && maneuvers.lastOrNull()?.turn == Turn.Roundabout) continue
                    val index = (base + action.optInt("offset")).coerceAtMost(path.lastIndex)
                    maneuvers += Maneuver(
                        pathIndex = index,
                        turn = turnOf(action),
                        road = roadName(action),
                        instruction = action.optString("instruction"),
                        exit = if (action.has("exit")) action.optInt("exit") else null,
                    )
                }
            }
            return Route(duration, length, steps, path, maneuvers, limits, mainRoad(names, path))
        }

        private fun mainRoad(names: List<Pair<Int, String?>>, path: List<LatLng>): String? {
            if (names.isEmpty() || path.size < 2) return null
            val meters = mutableMapOf<String, Double>()
            names.forEachIndexed { i, (start, name) ->
                if (name.isNullOrBlank()) return@forEachIndexed
                val end = names.getOrNull(i + 1)?.first ?: path.lastIndex
                var d = 0.0
                for (p in start until end) d += distanceMeters(path[p], path[p + 1])
                meters[name] = (meters[name] ?: 0.0) + d
            }
            return meters.maxByOrNull { it.value }?.key
        }

        private fun turnOf(action: JSONObject): Turn {
            val type = action.optString("action")
            if (type == "arrive") return Turn.Arrive
            if (type == "uTurn") return Turn.UTurn
            if (type.startsWith("roundabout")) return Turn.Roundabout
            val left = when (action.optString("direction")) {
                "left" -> true
                "right" -> false
                else -> return Turn.Straight
            }
            return when (action.optString("severity")) {
                "light" -> if (left) Turn.SlightLeft else Turn.SlightRight
                "heavy" -> if (left) Turn.SharpLeft else Turn.SharpRight
                else -> if (left) Turn.Left else Turn.Right
            }
        }

        private fun roadName(action: JSONObject): String? {
            val road = action.optJSONObject("nextRoad") ?: return null
            for (field in listOf("name", "number")) {
                val value = road.optJSONArray(field)?.optJSONObject(0)?.optString("value")
                if (!value.isNullOrBlank()) return value
            }
            return null
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

        /** Keeps every n-th point so a corridor fits in a URL. */
        private fun simplify(points: List<LatLng>, max: Int): List<LatLng> {
            if (points.size <= max) return points
            val step = points.size.toDouble() / (max - 1)
            return (0 until max - 1).map { points[(it * step).toInt()] } + points.last()
        }
    }
}

/** HERE's flexible polyline format (github.com/heremaps/flexible-polyline), 2D only. */
object FlexiblePolyline {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun decode(encoded: String): List<LatLng> {
        var index = 0

        fun unsigned(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                val value = ALPHABET.indexOf(encoded[index++])
                require(value >= 0) { "Invalid polyline character" }
                result = result or ((value and 0x1F).toLong() shl shift)
                if (value and 0x20 == 0) return result
                shift += 5
            }
        }

        fun signed(): Long {
            val value = unsigned()
            return if (value and 1L != 0L) (value shr 1).inv() else value shr 1
        }

        require(unsigned() == 1L) { "Unsupported polyline version" }
        val header = unsigned()
        val factor = Math.pow(10.0, (header and 15).toDouble())
        val hasThirdDimension = (header shr 4) and 7 != 0L

        var lat = 0L
        var lng = 0L
        val points = mutableListOf<LatLng>()
        while (index < encoded.length) {
            lat += signed()
            lng += signed()
            if (hasThirdDimension) signed()
            points += LatLng(lat / factor, lng / factor)
        }
        return points
    }

    fun encode(points: List<LatLng>, precision: Int = 5): String {
        val out = StringBuilder()

        fun unsigned(input: Long) {
            var value = input
            while (value > 0x1F) {
                out.append(ALPHABET[((value and 0x1F) or 0x20).toInt()])
                value = value shr 5
            }
            out.append(ALPHABET[value.toInt()])
        }

        fun signed(value: Long) = unsigned(if (value < 0) (value shl 1).inv() else value shl 1)

        unsigned(1)
        unsigned(precision.toLong())
        val factor = Math.pow(10.0, precision.toDouble())
        var lastLat = 0L
        var lastLng = 0L
        for (p in points) {
            val lat = (p.lat * factor).roundToLong()
            val lng = (p.lng * factor).roundToLong()
            signed(lat - lastLat)
            signed(lng - lastLng)
            lastLat = lat
            lastLng = lng
        }
        return out.toString()
    }
}

fun formatDistance(meters: Int): String = when {
    meters < 1000 -> "${(meters / 10) * 10} m"
    meters < 10_000 -> String.format(Locale.getDefault(), "%.1f km", meters / 1000.0)
    else -> "${meters / 1000} km"
}

fun formatDuration(seconds: Int): String {
    val minutes = (seconds + 59) / 60
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)} min"
}

fun formatEta(secondsFromNow: Int, now: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now + secondsFromNow * 1000L))
