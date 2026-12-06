package com.gostupid.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * GoStupid's own navigation gestures (the system ones left with the stock launcher):
 *  - swipe in from the left or right edge: [onBack]
 *  - swipe up from the bottom edge: [onHome]
 *  - swipe up from the bottom edge and hold: [onApps]
 * Only gestures that start in an edge strip are claimed; everything else reaches the screen untouched.
 */
fun Modifier.edgeGestures(
    enabled: Boolean,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onApps: () -> Unit,
    haptic: (Boolean) -> Unit = {},
): Modifier =
    if (!enabled) this else pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val side = when {
                down.position.x < 28.dp.toPx() -> 1
                down.position.x > size.width - 28.dp.toPx() -> -1
                else -> 0
            }
            val fromBottom = down.position.y > size.height - 44.dp.toPx()
            if (side == 0 && !fromBottom) return@awaitEachGesture

            var dx = 0f
            var dy = 0f
            var lastMoved = down.uptimeMillis
            var lastX = down.position.x
            var lastY = down.position.y
            var released = down.uptimeMillis
            val trigger = 80.dp.toPx()
            var buzzed = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                dx = change.position.x - down.position.x
                dy = change.position.y - down.position.y
                released = change.uptimeMillis
                if (abs(change.position.x - lastX) > 3f || abs(change.position.y - lastY) > 3f) {
                    lastMoved = change.uptimeMillis
                    lastX = change.position.x
                    lastY = change.position.y
                }
                // Only claim a swipe going our way: sideways from a side edge, upward from the bottom.
                // Anything else (like scrubbing the edge rail up and down) is left to the screen.
                val slop = 16.dp.toPx()
                val sideways = side != 0 && abs(dx) > slop && abs(dx) > abs(dy)
                val upward = fromBottom && -dy > slop && abs(dy) > abs(dx)
                if (!sideways && !upward && (abs(dx) > slop || abs(dy) > slop)) return@awaitEachGesture
                if (change.pressed && (sideways || upward)) change.consume()
                // A light tick the moment the swipe passes the point where it will act, so you feel it land.
                val past = (fromBottom && -dy > trigger && abs(dy) > abs(dx)) || (side != 0 && dx * side > trigger && abs(dx) > abs(dy))
                if (past && !buzzed) { buzzed = true; haptic(false) }
                if (!change.pressed) break
            }
            when {
                fromBottom && -dy > trigger && abs(dy) > abs(dx) ->
                    // Held still at the top of the swipe for a moment: the apps card (with a firmer buzz). Otherwise straight home.
                    if (released - lastMoved > 280) { haptic(true); onApps() } else onHome()
                side != 0 && dx * side > trigger && abs(dx) > abs(dy) -> onBack()
            }
        }
    }

/** The open apps, most recent first. Tap one to go there, × to close it, tap outside to dismiss. */
@Composable
fun AppSwitcher(apps: List<String>, onOpen: (Int) -> Unit, onClose: (Int) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .safeDrawingPadding()
            .padding(24.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            if (apps.isEmpty()) {
                Text("NO OPEN APPS", style = MaterialTheme.typography.labelLarge.copy(color = colors.onSurfaceVariant), modifier = Modifier.padding(bottom = 48.dp))
            } else {
                Text("OPEN APPS", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 12.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), reverseLayout = true) {
                    items(apps.size) { i ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                                .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { onOpen(i) }
                                .padding(start = 20.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(apps[i], style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable { onClose(i) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, "Close ${apps[i]}", tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            Text("SWIPE UP TO GO HOME", style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
