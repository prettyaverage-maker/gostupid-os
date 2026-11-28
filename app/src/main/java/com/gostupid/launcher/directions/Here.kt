package com.gostupid.launcher.directions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class LatLng(val lat: Double, val lng: Double) {
    override fun toString() = "$lat,$lng"
}

data class Place(val title: String, val address: String, val position: LatLng, val distanceMeters: Int?)

data class Step(val instruction: String, val lengthMeters: Int)

enum class Turn { Straight, SlightLeft, Left, SharpLeft, SlightRight, Right, SharpRight, UTurn, Arrive }

/** A point on the route where the driver/walker has to do something. [pathIndex] indexes [Route.path]. */
data class Maneuver(val pathIndex: Int, val turn: Turn, val road: String?, val instruction: String)

data class Route(
    val durationSeconds: Int,
    val lengthMeters: Int,
    val steps: List<Step>,
    val path: List<LatLng>,
    val maneuvers: List<Maneuver> = emptyList(),
)

enum class Mode(val label: String, val api: String) {
    Walk("Walk", "pedestrian"),
    Drive("Drive", "car"),
    Bike("Bike", "bicycle"),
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

class HereClient(private val apiKey: String) {

    suspend fun search(query: String, near: LatLng): List<Place> {
        val json = get(
            "https://discover.search.hereapi.com/v1/discover",
            "q" to query, "at" to near.toString(), "limit" to "8", "lang" to language(),
        )
        return parsePlaces(json)
    }

    suspend fun route(from: LatLng, to: LatLng, mode: Mode): Route {
        val json = get(
            "https://router.hereapi.com/v8/routes",
            "transportMode" to mode.api,
            "origin" to from.toString(),
            "destination" to to.toString(),
            "return" to "summary,polyline,actions,turnByTurnActions,instructions",
            "lang" to language(),
        )
        return parseRoute(json)
    }

    fun tileUrl(z: Long, x: Long, y: Long): String =
        "https://maps.hereapi.com/v3/base/mc/$z/$x/$y/png?style=lite.night&size=256&apiKey=${encode(apiKey)}"

    private suspend fun get(base: String, vararg params: Pair<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val query = (params.toList() + ("apiKey" to apiKey)).joinToString("&") { (k, v) -> "$k=${encode(v)}" }
        val connection = URL("$base?$query").openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        try {
            val code = connection.responseCode
            if (code == 401 || code == 403) throw HereException("HERE rejected the API key ($code)")
            if (code !in 200..299) throw HereException("HERE returned error $code")
            JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun language() = Locale.getDefault().toLanguageTag()

    companion object {
        fun parsePlaces(json: JSONObject): List<Place> {
            val items = json.optJSONArray("items") ?: return emptyList()
            return (0 until items.length()).mapNotNull { i ->
                val item = items.getJSONObject(i)
                val position = item.optJSONObject("position") ?: return@mapNotNull null
                Place(
                    title = item.optString("title"),
                    address = item.optJSONObject("address")?.optString("label").orEmpty(),
                    position = LatLng(position.getDouble("lat"), position.getDouble("lng")),
                    distanceMeters = if (item.has("distance")) item.getInt("distance") else null,
                )
            }
        }

        fun parseRoute(json: JSONObject): Route {
            val route = json.optJSONArray("routes")?.optJSONObject(0)
                ?: throw HereException("No route found")
            val sections = route.getJSONArray("sections")
            var duration = 0
            var length = 0
            val steps = mutableListOf<Step>()
            val path = mutableListOf<LatLng>()
            val maneuvers = mutableListOf<Maneuver>()
            for (s in 0 until sections.length()) {
                val section = sections.getJSONObject(s)
                val base = path.size
                section.optJSONObject("summary")?.let {
                    duration += it.optInt("duration")
                    length += it.optInt("length")
                }
                val actions = section.optJSONArray("actions")
                actions?.let {
                    for (a in 0 until it.length()) {
                        val action = it.getJSONObject(a)
                        val text = action.optString("instruction")
                        if (text.isNotBlank()) steps += Step(text, action.optInt("length"))
                    }
                }
                section.optString("polyline").takeIf { it.isNotEmpty() }?.let { path += FlexiblePolyline.decode(it) }

                val navActions = section.optJSONArray("turnByTurnActions") ?: actions ?: continue
                for (a in 0 until navActions.length()) {
                    val action = navActions.getJSONObject(a)
                    if (action.optString("action") == "depart") continue
                    val index = (base + action.optInt("offset")).coerceAtMost(path.lastIndex)
                    maneuvers += Maneuver(index, turnOf(action), roadName(action), action.optString("instruction"))
                }
            }
            return Route(duration, length, steps, path, maneuvers)
        }

        private fun turnOf(action: JSONObject): Turn {
            if (action.optString("action") == "arrive") return Turn.Arrive
            if (action.optString("action") == "uTurn") return Turn.UTurn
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
    }
}

/** Decoder for HERE's flexible polyline format (github.com/heremaps/flexible-polyline). */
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
}

fun formatDistance(meters: Int): String =
    if (meters < 1000) "$meters m" else String.format(Locale.getDefault(), "%.1f km", meters / 1000.0)

fun formatDuration(seconds: Int): String {
    val minutes = (seconds + 59) / 60
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)} min"
}
