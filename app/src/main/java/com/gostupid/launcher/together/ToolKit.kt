package com.gostupid.launcher.together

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.paper.Paper

/** The look every tool shares, so the five read as one hand. Its numbers are [Paper]'s wherever the two meet. */
object Look {
    val Ink = Paper.Ink
    val Muted = Paper.Grey
    val Faint = Color(0xFF2B2B2B)
    val Ghost = Color(0xFF3A3A3A)
    val Field = Color(0xFF101010)
    val Alert = Paper.Red

    /** A person, a place, a note: the name on a row. */
    val Name = TextStyle(fontFamily = Outfit, fontSize = 20.sp, color = Ink)
    /** The small line under or beside a name. */
    val Meta = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Muted)
    /** A word you press: typewriter, wide-spaced. */
    val Action = Paper.Word
    /** Something you type into. */
    val Field20 = TextStyle(fontFamily = Outfit, fontSize = 20.sp, color = Ink)
}

/** The one dot: something here is waiting for you, [size] of red across. It glows softly, a little way past its own box. */
@Composable
fun Dot(modifier: Modifier = Modifier, size: Dp = 9.dp) {
    Spacer(
        modifier.size(size + 4.dp).drawWithCache {
            // The board's dot: 9dp of red, and around it what a 12dp blur of the same red would leave.
            val reach = size.toPx() * 19f / 9f
            val glow = Brush.radialGradient(
                0f to Look.Alert.copy(alpha = .3f), .39f to Look.Alert.copy(alpha = .22f), .69f to Look.Alert.copy(alpha = .08f), 1f to Look.Alert.copy(alpha = 0f),
                center = this.size.center, radius = reach,
            )
            onDrawBehind {
                drawCircle(glow, reach)
                drawCircle(Look.Alert, size.toPx() / 2f)
            }
        },
    )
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

/**
 * A word that does something, 44dp high so a thumb finds it. [underlined] marks the main one on the
 * screen. A label too long for its place goes onto a second line rather than being cut short.
 */
@Composable
fun WordAction(label: String, modifier: Modifier = Modifier, color: Color = Look.Ink, underlined: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier.width(IntrinsicSize.Max)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)
            .heightIn(min = Paper.Press).padding(top = 18.dp),
    ) {
        Text(label, style = Look.Action.copy(color = color))
        // The rule keeps its place whether or not it is drawn, so words side by side sit on one line.
        Spacer(Modifier.padding(top = 7.dp).fillMaxWidth().height(1.5.dp).background(if (underlined) color else Color.Transparent))
    }
}
