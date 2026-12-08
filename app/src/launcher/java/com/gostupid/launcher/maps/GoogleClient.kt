package com.gostupid.launcher.maps

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale

/**
 * Places and routes from Google (Places API and Routes API), for the launcher's Google map. The key is
 * the user's own, restricted to this app: every request says which app is asking and how it is signed,
 * and Google refuses the key from anything else.
 *
 * What is sent to Google: what you search for, where you are (to rank results and start routes) and
 * where you're going. Nothing else from the phone.
 */
class GoogleClient(private val key: String, private val packageName: String, private val certSha1: String) : MapData {

    override suspend fun autosuggest(query: String, near: LatLng): List<Suggestion> = parseAutocomplete(
        post("https://places.googleapis.com/v1/places:autocomplete", null, JSONObject()
            .put("input", query)
            .put("includeQueryPredictions", true)
            .put("origin", point(near))
            .put("locationBias", around(near)))
    )

    override suspend fun discover(query: String, near: LatLng, corridor: List<LatLng>?): List<Place> = parsePlaces(
        post("https://places.googleapis.com/v1/places:searchText",
            "places.id,places.displayName,places.formattedAddress,places.location,places.primaryTypeDisplayName",
            JSONObject().put("textQuery", query).put("pageSize", 12).put("locationBias", around(near))),
        near,
    )

    override suspend fun details(id: String): PlaceDetails = parseDetails(
        get("https://places.googleapis.com/v1/places/${id.removePrefix(PREFIX)}",
            "nationalPhoneNumber,websiteUri,regularOpeningHours.openNow,regularOpeningHours.weekdayDescriptions,primaryTypeDisplayName")
    )

    /** A dropped pin is shown as a pin with its coordinates; naming it would need another Google service switched on. */
    override suspend fun reverse(at: LatLng): Place? = null

    override suspend fun locate(place: Place): Place {
        val id = place.id?.takeIf { it.startsWith(PREFIX) && place.position == UNPLACED } ?: return place
        val json = get("https://places.googleapis.com/v1/places/${id.removePrefix(PREFIX)}", "location,formattedAddress")
        val at = json.optJSONObject("location") ?: return place
        return place.copy(position = LatLng(at.getDouble("latitude"), at.getDouble("longitude")), address = json.optString("formattedAddress").ifBlank { place.address })
    }

    override suspend fun routes(from: LatLng, to: LatLng, mode: Mode, via: List<LatLng>): List<Route> {
        val body = JSONObject()
            .put("origin", waypoint(from)).put("destination", waypoint(to))
            .put("travelMode", when (mode) { Mode.Walk -> "WALK"; Mode.Bike -> "BICYCLE"; else -> "DRIVE" })
            .put("computeAlternativeRoutes", via.isEmpty())
            .put("languageCode", Locale.getDefault().toLanguageTag()).put("units", "METRIC")
        if (mode == Mode.Drive) body.put("routingPreference", "TRAFFIC_AWARE")
        if (via.isNotEmpty()) body.put("intermediates", JSONArray(via.map(::waypoint)))
        val found = parseRoutes(post("https://routes.googleapis.com/directions/v2:computeRoutes",
            "routes.duration,routes.distanceMeters,routes.description,routes.polyline.encodedPolyline," +
                "routes.legs.steps.distanceMeters,routes.legs.steps.polyline.encodedPolyline,routes.legs.steps.navigationInstruction", body))
        if (found.isEmpty()) throw GoogleException("No route found")
        return found
    }

    override suspend fun transit(from: LatLng, to: LatLng): List<TransitRoute> = parseTransit(
        post("https://routes.googleapis.com/directions/v2:computeRoutes",
            "routes.legs.steps.travelMode,routes.legs.steps.distanceMeters,routes.legs.steps.staticDuration," +
                "routes.legs.steps.polyline.encodedPolyline,routes.legs.steps.transitDetails",
            JSONObject().put("origin", waypoint(from)).put("destination", waypoint(to)).put("travelMode", "TRANSIT")
                .put("computeAlternativeRoutes", true).put("languageCode", Locale.getDefault().toLanguageTag())),
        System.currentTimeMillis(),
    )

    // ---------- talking to Google ----------

    private suspend fun post(url: String, fields: String?, body: JSONObject) = call(url, fields, body)
    private suspend fun get(url: String, fields: String?) = call(url, fields, null)

    private suspend fun call(url: String, fields: String?, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("X-Goog-Api-Key", key)
            // The key only works for this app, signed with this key: Google checks both.
            c.setRequestProperty("X-Android-Package", packageName)
            c.setRequestProperty("X-Android-Cert", certSha1)
            if (fields != null) c.setRequestProperty("X-Goog-FieldMask", fields)
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw GoogleException(explain(code, text))
            JSONObject(text.ifBlank { "{}" })
        } finally { c.disconnect() }
    }

    companion object {
        /** Marks a place id as Google's. */
        const val PREFIX = "g:"
        /** Where a suggestion sits until [locate] has asked: Google's suggestions don't say. */
        val UNPLACED = LatLng(0.0, 0.0)

        /** The app's signing certificate as Google wants it: SHA-1, upper-case hex, no separators. */
        fun signature(context: Context): String = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val cert = info.signingInfo!!.apkContentsSigners.first().toByteArray()
            MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
        }.getOrDefault("")

        /** What went wrong, in words someone setting up their own key can act on. */
        fun explain(code: Int, body: String): String {
            val said = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrDefault("")
            return when {
                code == 403 && said.contains("has not been used", true) || said.contains("is disabled", true) -> "That Google service isn't switched on for your key yet"
                code == 403 || code == 401 -> "Google refused the key. Check it is restricted to this app's name and signature"
                code == 429 -> "Google says too many requests for now"
                else -> "Google couldn't answer ($code)"
            }
        }

        private fun point(at: LatLng) = JSONObject().put("latitude", at.lat).put("longitude", at.lng)
        private fun around(at: LatLng) = JSONObject().put("circle", JSONObject().put("center", point(at)).put("radius", 50_000.0))
        private fun waypoint(at: LatLng) = JSONObject().put("location", JSONObject().put("latLng", point(at)))
        private fun text(o: JSONObject?, key: String) = o?.optJSONObject(key)?.optString("text").orEmpty()
        private fun seconds(duration: String) = duration.removeSuffix("s").toDoubleOrNull()?.toInt() ?: 0
        private fun objects(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }

        /** Google's line encoding: each point as the difference from the last, five decimal places, in base 64 pieces. */
        fun decodePolyline(encoded: String): List<LatLng> {
            val out = ArrayList<LatLng>()
            var i = 0; var lat = 0; var lng = 0
            fun next(): Int {
                var result = 0; var shift = 0
                while (i < encoded.length) {
                    val b = encoded[i++].code - 63
                    result = result or ((b and 0x1f) shl shift); shift += 5
                    if (b < 0x20) break
                }
                return if (result and 1 != 0) (result shr 1).inv() else result shr 1
            }
            while (i < encoded.length) { lat += next(); lng += next(); out += LatLng(lat / 1e5, lng / 1e5) }
            return out
        }

        fun parseAutocomplete(json: JSONObject): List<Suggestion> = objects(json.optJSONArray("suggestions")).mapNotNull { s ->
            s.optJSONObject("queryPrediction")?.let { return@mapNotNull text(it, "text").takeIf(String::isNotBlank)?.let(Suggestion::Query) }
            val p = s.optJSONObject("placePrediction") ?: return@mapNotNull null
            val format = p.optJSONObject("structuredFormat")
            val title = text(format, "mainText").ifBlank { text(p, "text") }
            if (title.isBlank() || p.optString("placeId").isBlank()) return@mapNotNull null
            Suggestion.Result(Place(title, text(format, "secondaryText"), UNPLACED,
                distanceMeters = if (p.has("distanceMeters")) p.optInt("distanceMeters") else null, id = PREFIX + p.getString("placeId")))
        }

        fun parsePlaces(json: JSONObject, near: LatLng?): List<Place> = objects(json.optJSONArray("places")).mapNotNull { p ->
            val at = p.optJSONObject("location") ?: return@mapNotNull null
            val position = LatLng(at.optDouble("latitude"), at.optDouble("longitude"))
            Place(text(p, "displayName").ifBlank { p.optString("formattedAddress") }, p.optString("formattedAddress"), position,
                distanceMeters = near?.let { distanceMeters(it, position).toInt() }, id = PREFIX + p.optString("id"),
                category = text(p, "primaryTypeDisplayName").ifBlank { null })
        }.let { found -> if (near != null) found.sortedBy { it.distanceMeters } else found }

        fun parseDetails(json: JSONObject): PlaceDetails {
            val hours = json.optJSONObject("regularOpeningHours")
            val days = hours?.optJSONArray("weekdayDescriptions")
            return PlaceDetails(
                phone = json.optString("nationalPhoneNumber").ifBlank { null },
                website = json.optString("websiteUri").ifBlank { null },
                openNow = if (hours?.has("openNow") == true) hours.optBoolean("openNow") else null,
                hours = (0 until (days?.length() ?: 0)).map { days!!.optString(it) },
                categories = listOfNotNull(text(json, "primaryTypeDisplayName").ifBlank { null }),
            )
        }

        private fun turn(maneuver: String): Turn = when (maneuver) {
            "TURN_SLIGHT_LEFT", "FORK_LEFT", "RAMP_LEFT" -> Turn.SlightLeft
            "TURN_LEFT" -> Turn.Left
            "TURN_SHARP_LEFT" -> Turn.SharpLeft
            "TURN_SLIGHT_RIGHT", "FORK_RIGHT", "RAMP_RIGHT" -> Turn.SlightRight
            "TURN_RIGHT" -> Turn.Right
            "TURN_SHARP_RIGHT" -> Turn.SharpRight
            "UTURN_LEFT", "UTURN_RIGHT" -> Turn.UTurn
            "ROUNDABOUT_LEFT", "ROUNDABOUT_RIGHT" -> Turn.Roundabout
            else -> Turn.Straight
        }

        fun parseRoutes(json: JSONObject): List<Route> = objects(json.optJSONArray("routes")).map { r ->
            val steps = objects(r.optJSONArray("legs")).flatMap { objects(it.optJSONArray("steps")) }
            val path = ArrayList<LatLng>()
            val maneuvers = ArrayList<Maneuver>()
            val list = ArrayList<Step>()
            steps.forEach { s ->
                val instruction = s.optJSONObject("navigationInstruction")
                val words = instruction?.optString("instructions").orEmpty()
                if (words.isNotBlank()) {
                    list += Step(words, s.optInt("distanceMeters"))
                    // The turn is made where this step begins: the last point of the path so far.
                    maneuvers += Maneuver((path.size - 1).coerceAtLeast(0), turn(instruction!!.optString("maneuver")), null, words)
                }
                val piece = decodePolyline(s.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty())
                // Each piece starts where the last one ended.
                path += if (path.isNotEmpty() && piece.firstOrNull() == path.last()) piece.drop(1) else piece
            }
            val whole = decodePolyline(r.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty())
            val line = if (path.size >= 2) path else whole
            Route(seconds(r.optString("duration")), r.optInt("distanceMeters"), list, line,
                maneuvers = if (maneuvers.isNotEmpty()) maneuvers + Maneuver(line.lastIndex.coerceAtLeast(0), Turn.Arrive, null, "Arrive") else emptyList(),
                via = r.optString("description").ifBlank { null })
        }

        private fun kind(vehicle: String) = when (vehicle) {
            "BUS", "INTERCITY_BUS", "TROLLEYBUS", "SHARE_TAXI" -> TransitKind.Bus
            "HEAVY_RAIL", "COMMUTER_TRAIN", "RAIL", "HIGH_SPEED_TRAIN", "LONG_DISTANCE_TRAIN" -> TransitKind.Train
            "SUBWAY", "METRO_RAIL", "MONORAIL" -> TransitKind.Metro
            "TRAM", "LIGHT_RAIL" -> TransitKind.Tram
            "FERRY" -> TransitKind.Ferry
            else -> TransitKind.Other
        }

        private fun instant(s: String) = runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)

        /** Public transport options. Walking between rides has no timetable, so its times are worked out from the rides either side. */
        fun parseTransit(json: JSONObject, now: Long): List<TransitRoute> = objects(json.optJSONArray("routes")).mapNotNull { r ->
            val steps = objects(r.optJSONArray("legs")).flatMap { objects(it.optJSONArray("steps")) }
            if (steps.isEmpty()) return@mapNotNull null
            // Runs of walking become one walk.
            data class Part(val ride: JSONObject?, var seconds: Int, var meters: Int, val path: ArrayList<LatLng>)
            val parts = ArrayList<Part>()
            steps.forEach { s ->
                val ride = s.optJSONObject("transitDetails")
                val path = decodePolyline(s.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty())
                val last = parts.lastOrNull()
                if (ride == null && last != null && last.ride == null) { last.seconds += seconds(s.optString("staticDuration")); last.meters += s.optInt("distanceMeters"); last.path += path }
                else parts += Part(ride, seconds(s.optString("staticDuration")), s.optInt("distanceMeters"), ArrayList(path))
            }
            fun depart(p: Part) = instant(p.ride!!.optJSONObject("stopDetails")?.optString("departureTime").orEmpty())
            fun arrive(p: Part) = instant(p.ride!!.optJSONObject("stopDetails")?.optString("arrivalTime").orEmpty())
            fun stop(p: Part?, which: String) = p?.ride?.optJSONObject("stopDetails")?.optJSONObject(which)?.optString("name").orEmpty()
            // The clock starts so that the first walk ends as the first ride leaves.
            val firstRide = parts.indexOfFirst { it.ride != null }
            var clock = if (firstRide >= 0) depart(parts[firstRide]) - parts.take(firstRide).sumOf { it.seconds } * 1000L else now
            val legs = parts.mapIndexed { i, p ->
                if (p.ride == null) {
                    val start = clock; clock += p.seconds * 1000L
                    TransitLeg(TransitKind.Walk, null, null, stop(parts.getOrNull(i - 1), "arrivalStop"), stop(parts.getOrNull(i + 1), "departureStop"), start, clock, 0, p.meters, p.path)
                } else {
                    val line = p.ride.optJSONObject("transitLine")
                    clock = arrive(p)
                    TransitLeg(kind(line?.optJSONObject("vehicle")?.optString("type").orEmpty()),
                        line?.optString("nameShort")?.ifBlank { null } ?: line?.optString("name")?.ifBlank { null },
                        p.ride.optString("headsign").ifBlank { null }, stop(p, "departureStop"), stop(p, "arrivalStop"),
                        depart(p), arrive(p), p.ride.optInt("stopCount"), p.meters, p.path)
                }
            }
            TransitRoute(legs)
        }
    }
}

class GoogleException(message: String) : Exception(message)
