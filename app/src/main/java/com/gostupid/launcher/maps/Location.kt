package com.gostupid.launcher.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

fun Context.hasLocationPermission() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Best recent fix, else waits up to 20 s for a new one. No Google services needed. */
@SuppressLint("MissingPermission")
suspend fun Context.currentLocation(): LatLng? {
    if (!hasLocationPermission()) return null
    val lm = getSystemService(LocationManager::class.java)
    val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { lm.isProviderEnabled(it) }

    val recent = providers.mapNotNull { lm.getLastKnownLocation(it) }
        .filter { System.currentTimeMillis() - it.time < 2 * 60_000 }
        .minByOrNull { it.accuracy }
    if (recent != null) return recent.toLatLng()

    val provider = providers.firstOrNull() ?: return null
    return withTimeoutOrNull(20_000) {
        suspendCancellableCoroutine<Location?> { cont ->
            lm.getCurrentLocation(provider, null, mainExecutor) { cont.resume(it) }
        }
    }?.toLatLng()
}

/** Continuous GPS fixes, about once a second, for live navigation. */
@SuppressLint("MissingPermission")
fun Context.locationUpdates(): Flow<Location> = callbackFlow {
    val lm = getSystemService(LocationManager::class.java)
    val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .firstOrNull { lm.isProviderEnabled(it) }
    if (provider == null || !hasLocationPermission()) {
        close()
        return@callbackFlow
    }
    val listener = LocationListener { trySend(it) }
    lm.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper())
    awaitClose { lm.removeUpdates(listener) }
}

fun Location.toLatLng() = LatLng(latitude, longitude)

/**
 * Roughly where the phone is, at once: the last place any provider knew, however old, or failing
 * that where the map last had you. Good enough to open the map on the right streets while a real
 * fix is found.
 */
@SuppressLint("MissingPermission")
fun Context.roughLocation(): LatLng? {
    if (hasLocationPermission()) {
        val lm = getSystemService(LocationManager::class.java)
        runCatching {
            listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        }.getOrNull()?.let { return it.toLatLng() }
    }
    val prefs = getSharedPreferences("maps_last", Context.MODE_PRIVATE)
    if (!prefs.contains("lat")) return null
    return LatLng(prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lng", 0f).toDouble())
}

/** Remembers where the map last had you, for [roughLocation] next time. */
fun Context.rememberLocation(at: LatLng) =
    getSharedPreferences("maps_last", Context.MODE_PRIVATE).edit().putFloat("lat", at.lat.toFloat()).putFloat("lng", at.lng.toFloat()).apply()
