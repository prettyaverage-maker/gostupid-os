package com.gostupid.launcher.lock

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.Telephony
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** Whether GoStupid's lock screen is showing. Set when the screen turns off, cleared on unlock. */
object LockState {
    var locked by mutableStateOf(false)
    /** Camera opened from the lock screen: usable without unlocking, but the photo roll stays hidden. */
    var camera by mutableStateOf(false)
    /** Bumped on every unlock so the home screen can play its arrival animation. */
    var unlocks by mutableStateOf(0)

    /** The lock screen is playing its way out (letters into the camera); it calls [unlocked] and [left]. */
    var leaving by mutableStateOf(false)
    /** True when the lock screen animates out rather than vanishing (the Together home). */
    var animateExit = false
    /** Bumped when the screen turns on or GoStupid comes back, so the lock can ask Android to listen for a fingerprint. */
    var wakes by mutableStateOf(0)

    fun unlocked() {
        if (locked) unlocks++
        locked = false
        camera = false
    }

    /** Android's lock has been unlocked: step aside, with the exit animation when there is one. */
    fun release() {
        if (!locked || leaving) return
        if (animateExit && !camera) leaving = true else unlocked()
    }

    fun left() { leaving = false }

    fun lock() {
        locked = true
        leaving = false
        camera = false
    }
}

data class Weather(val celsius: Int, val code: Int) {
    val label get() = weatherLabel(code)
}

fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1, 2 -> "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    in 51..57 -> "Drizzle"
    in 61..67, in 80..82 -> "Rain"
    in 71..77, 85, 86 -> "Snow"
    in 95..99 -> "Storm"
    else -> ""
}

object WeatherSource {
    /** Current temperature near the last known location, cached for 30 minutes. Free Open-Meteo data, no key. */
    suspend fun current(context: Context): Weather? {
        val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
        val cachedAt = prefs.getLong("at", 0)
        if (System.currentTimeMillis() - cachedAt < 30 * 60_000 && prefs.contains("c")) {
            return Weather(prefs.getInt("c", 0), prefs.getInt("code", 0))
        }
        val (lat, lng) = lastLocation(context) ?: return null
        return runCatching {
            withContext(Dispatchers.IO) {
                val c = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current=temperature_2m,weather_code")
                    .openConnection() as HttpURLConnection
                c.connectTimeout = 8_000
                c.readTimeout = 8_000
                try { parse(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
            }
        }.getOrNull()?.also {
            prefs.edit().putInt("c", it.celsius).putInt("code", it.code).putLong("at", System.currentTimeMillis()).apply()
        } ?: if (prefs.contains("c")) Weather(prefs.getInt("c", 0), prefs.getInt("code", 0)) else null
    }

    fun parse(body: String): Weather {
        val current = JSONObject(body).getJSONObject("current")
        return Weather(current.getDouble("temperature_2m").roundToInt(), current.optInt("weather_code"))
    }

    @SuppressLint("MissingPermission")
    private fun lastLocation(context: Context): Pair<Double, Double>? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = context.getSystemService(LocationManager::class.java)
        return lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }?.let { "%.2f".format(java.util.Locale.US, it.latitude).toDouble() to "%.2f".format(java.util.Locale.US, it.longitude).toDouble() }
    }
}

fun unreadMessages(context: Context): Int {
    if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return 0
    return runCatching {
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms.READ} = 0", null, null)
            ?.use { it.count } ?: 0
    }.getOrDefault(0)
}
