package com.gostupid.launcher.together

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit

/** The look every tool shares, so the five read as one hand. */
object Look {
    val Ink = Color(0xFFF4F4F4)
    val Muted = Color(0xFF8C8C8C)
    val Faint = Color(0xFF2B2B2B)
    val Ghost = Color(0xFF3A3A3A)
    val Field = Color(0xFF101010)
    val Alert = Color(0xFFFF453A)

    /** A person, a place, a note: the name on a row. */
    val Name = TextStyle(fontFamily = Outfit, fontSize = 20.sp, color = Ink)
    /** The small line under or beside a name. */
    val Meta = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted)
    /** A word you press: typewriter, spaced. */
    val Action = TextStyle(fontFamily = Mono, fontSize = 13.sp, letterSpacing = 1.3.sp, color = Ink)
    /** Something you type into. */
    val Field20 = TextStyle(fontFamily = Outfit, fontSize = 20.sp, color = Ink)
}

/** The one dot: something here is waiting for you. */
@Composable
fun Dot(modifier: Modifier = Modifier) {
    Canvas(modifier.size(13.dp)) {
        drawCircle(Look.Alert.copy(alpha = .28f), 6.5.dp.toPx())
        drawCircle(Look.Alert, 3.5.dp.toPx())
    }
}

/** A row in a list: a name, a small line under it, and maybe a time on the right. No lines between rows. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(
    name: String, meta: String, modifier: Modifier = Modifier, trailing: String = "", dot: Boolean = false,
    onHold: (() -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth()
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onLongClick = onHold, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) { Dot(); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(name, style = Look.Name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Look.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (trailing.isNotEmpty()) Text(trailing, style = Look.Meta, modifier = Modifier.padding(start = 12.dp))
    }
}

/** A word that does something. [underlined] marks the main one on the screen. */
@Composable
fun WordAction(label: String, modifier: Modifier = Modifier, color: Color = Look.Ink, underlined: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier.width(IntrinsicSize.Max)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(label, style = Look.Action.copy(color = color), maxLines = 1)
        if (underlined) Spacer(Modifier.padding(top = 5.dp).fillMaxWidth().height(1.dp).background(color))
    }
}
