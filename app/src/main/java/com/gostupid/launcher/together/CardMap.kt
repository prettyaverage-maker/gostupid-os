package com.gostupid.launcher.together

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.maps.GoMap
import com.gostupid.launcher.maps.HereKey
import com.gostupid.launcher.maps.MapsLaunch
import com.gostupid.launcher.maps.Place
import com.gostupid.launcher.maps.SavedPlaces
import com.gostupid.launcher.maps.currentLocation
import com.gostupid.launcher.maps.hasLocationPermission
import kotlinx.coroutines.launch

private val Ink = Color(0xFFF4F4F4)
private val Muted = Color(0xFF8C8C8C)
private val Action = TextStyle(fontFamily = Mono, fontSize = 13.sp, letterSpacing = 1.3.sp, color = Ink)

/** What the card shows in place of the map, if anything: the map needs a key and your location. */
fun mapCardNotice(hasKey: Boolean, hasLocation: Boolean): String? = when {
    !hasKey -> "Maps needs its key. Open the map to set it up."
    !hasLocation -> "Allow location to see where you are. Open the map to allow it."
    else -> null
}

/**
 * Maps as it sits inside its tool, the same shape as the camera: a rounded live map centred on
 * you, then where to go. Touching the map, "where to?" or a saved place opens the full map there.
 */
@Composable
fun ColumnScope.CardMap(onFull: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notice = remember { mapCardNotice(HereKey.get(context) != null, context.hasLocationPermission()) }
    val saved = remember { runCatching { SavedPlaces(context) }.getOrNull() }
    val places: List<Pair<String, Place>> = remember {
        runCatching {
            listOfNotNull(saved?.home?.let { "home" to it }, saved?.work?.let { "work" to it }) +
                saved?.recents.orEmpty().take(3).map { it.title.lowercase() to it }
        }.getOrDefault(emptyList())
    }
    val plain = remember { MutableInteractionSource() }
    fun go(place: Place? = null, search: Boolean = false) { MapsLaunch.ask(place, search); onFull() }

    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
        if (notice == null) {
            GoMap(Modifier.fillMaxSize()) { controller ->
                scope.launch {
                    context.currentLocation()?.let { controller.place(it, 14.5, 0f, 0.0); controller.showPuck(it, null) }
                }
            }
        } else {
            Text(notice, style = TextStyle(fontFamily = Mono, fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center), modifier = Modifier.padding(28.dp))
        }
        // The card's map is for looking; touching it opens the real one.
        Box(Modifier.fillMaxSize().clickable(interactionSource = plain, indication = null) { go() })
    }

    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("WHERE TO?", style = Action, modifier = Modifier.clickable(interactionSource = plain, indication = null) { go(search = true) }.padding(vertical = 8.dp))
        Spacer(Modifier.weight(1f))
        Text("FULL →", style = Action.copy(color = Muted), modifier = Modifier.clickable(interactionSource = plain, indication = null) { go() }.padding(vertical = 8.dp))
    }
    if (places.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        places.take(4).forEach { (name, place) ->
            Text(name, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink), maxLines = 1,
                modifier = Modifier.clickable(interactionSource = plain, indication = null) { go(place) }.padding(vertical = 8.dp).weight(1f, fill = false))
        }
    }
}
