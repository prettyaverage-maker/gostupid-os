package com.gostupid.launcher.maps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gostupid.launcher.ui.Notice

/**
 * The launcher's map. Built with a Google key, it is Google's own map restyled in black and white,
 * with places and routes from Google, and the drive itself handed to the Google Maps app. Built
 * without one, it is the same map as GoStupidOS (its own, with HERE).
 *
 * Google's terms don't allow its places and routes on anyone else's map, which is why the two come
 * together or not at all.
 */
object MapsProvider {
    private const val META = "com.google.android.geo.API_KEY"
    private const val GOOGLE_MAPS = "com.google.android.apps.maps"

    /** The key the app was built with, or null. Google's map reads the same entry itself. */
    fun googleKey(context: Context): String? = runCatching {
        context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData?.getString(META)
    }.getOrNull()?.takeIf { it.isNotBlank() }

    fun usesGoogle(context: Context) = googleKey(context) != null

    fun client(context: Context, hereKey: String?): MapData =
        googleKey(context)?.let { GoogleClient(it, context.packageName, GoogleClient.signature(context)) } ?: HereClient(hereKey.orEmpty())

    @Composable
    fun Map(modifier: Modifier, onReady: (MapSurface) -> Unit) {
        val context = androidx.compose.ui.platform.LocalContext.current
        if (usesGoogle(context)) GoogleGoMap(modifier, onReady) else GoMap(modifier, onReady)
    }

    /** On Google's map the route is previewed here and driven in Google Maps. */
    fun handsOffNavigation(context: Context) = usesGoogle(context)

    /** Starts the journey in the Google Maps app: turn-by-turn for driving, walking and cycling; the trip planner for public transport. */
    fun navigate(context: Context, to: Place, mode: Mode) {
        val intent = navigation(to, mode)
        runCatching { context.startActivity(intent.setPackage(GOOGLE_MAPS)) }
            .recoverCatching { context.startActivity(intent.setPackage(null)) }
            .onFailure { Notice.show("Google Maps isn't on this phone to start the journey in") }
    }

    /** What is sent to Google Maps: only where to, and how. */
    fun navigation(to: Place, mode: Mode): Intent {
        val at = "${to.position.lat},${to.position.lng}"
        val uri = if (mode == Mode.Transit) Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$at&travelmode=transit")
        else Uri.parse("google.navigation:q=$at&mode=${when (mode) { Mode.Walk -> "w"; Mode.Bike -> "b"; else -> "d" }}")
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Google's map draws Google's own mark; GoStupid's own map names its sources. */
    fun attribution(context: Context) = if (usesGoogle(context)) "" else "© OpenStreetMap · OpenFreeMap · HERE"

    fun startLabel(context: Context) = if (usesGoogle(context)) "Start in Google Maps" else "Start"

    /**
     * Our own map folds away to a card. Google's does not: folded, the cover would hide Google's mark while
     * a piece of its map still showed through the card, and its mark has to stay on its map.
     */
    fun folds(context: Context) = !usesGoogle(context)
}
