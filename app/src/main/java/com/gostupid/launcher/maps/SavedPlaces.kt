package com.gostupid.launcher.maps

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Home, Work and recent places, kept on the phone. */
class SavedPlaces(context: Context) {
    private val prefs = context.getSharedPreferences("maps_places", Context.MODE_PRIVATE)

    var home: Place?
        get() = prefs.getString("home", null)?.let { fromJson(JSONObject(it)) }
        set(value) = prefs.edit().putString("home", value?.let { toJson(it).toString() }).apply()

    var work: Place?
        get() = prefs.getString("work", null)?.let { fromJson(JSONObject(it)) }
        set(value) = prefs.edit().putString("work", value?.let { toJson(it).toString() }).apply()

    val recents: List<Place>
        get() = prefs.getString("recents", null)?.let { raw ->
            val array = JSONArray(raw)
            (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
        }.orEmpty()

    fun remember(place: Place) {
        val updated = (listOf(place.copy(distanceMeters = null)) + recents.filterNot { it.title == place.title && it.address == place.address })
            .take(MAX_RECENTS)
        prefs.edit().putString("recents", JSONArray(updated.map(::toJson)).toString()).apply()
    }

    private fun toJson(p: Place) = JSONObject()
        .put("title", p.title).put("address", p.address)
        .put("lat", p.position.lat).put("lng", p.position.lng)
        .put("id", p.id).put("category", p.category)

    private fun fromJson(o: JSONObject) = Place(
        title = o.getString("title"),
        address = o.optString("address"),
        position = LatLng(o.getDouble("lat"), o.getDouble("lng")),
        id = o.optString("id").ifBlank { null }.takeIf { o.has("id") && !o.isNull("id") },
        category = o.optString("category").takeIf { o.has("category") && !o.isNull("category") },
    )

    private companion object {
        const val MAX_RECENTS = 8
    }
}
