package com.gostupid.launcher.maps

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** GoStupidOS: its own map, drawn in dots, with places and routes from HERE. Navigation is GoStupid's own. */
object MapsProvider {
    fun usesGoogle(context: Context) = false
    fun client(context: Context, hereKey: String?): MapData = HereClient(hereKey.orEmpty())
    @Composable fun Map(modifier: Modifier, onReady: (MapSurface) -> Unit) = GoMap(modifier, onReady)
    fun handsOffNavigation(context: Context) = false
    fun navigate(context: Context, to: Place, mode: Mode) = Unit
    fun attribution(context: Context) = "© OpenStreetMap · OpenFreeMap · HERE"
    fun startLabel(context: Context) = "Start"
    /** The map is ours, so it can lie under a cover and fold away. */
    fun folds(context: Context) = true
}
