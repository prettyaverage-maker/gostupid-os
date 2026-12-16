package com.gostupid.launcher.maps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.paper.Paper

/**
 * What a map's title block says: where (only if the map itself is showing a name for it), what kind of
 * map, its true scale, and a round distance to measure by.
 */
data class MapTitle(val name: String?, val kind: String, val scale: String, val bar: ScaleBar) {
    val line get() = "$kind · $scale"
    /** The two lines a folded map's card carries: the place over the kind and scale, or the kind over the scale. */
    val heading get() = name ?: kind
    val under get() = if (name != null) line else scale
}

/** The title for a map at [zoom] (on 512 tiles) and [latitude], travelling by [mode] if a way is in use. */
fun mapTitle(name: String?, mode: Mode?, zoom: Double, latitude: Double): MapTitle =
    MapTitle(name?.takeIf { it.isNotBlank() }, mapKind(mode), scaleText(mapScale(zoom, latitude)), scaleBar(metersPerDp(zoom, latitude)))

private val BlockShape = RoundedCornerShape(18.dp)
private val BlockName = Paper.Figure.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
private val BlockLine = Paper.Sub.copy(fontSize = 12.sp, lineHeight = 16.sp)
private val BlockMark = Paper.Mark.copy(letterSpacing = .08.em)

/**
 * The title block in the map's corner. North turns with the map ([bearing] is the way the top of the map
 * faces); pressing it turns the map north up again.
 */
@Composable
fun TitleBlock(title: MapTitle, bearing: Float, modifier: Modifier = Modifier, onNorth: (() -> Unit)? = null) {
    Row(
        modifier.background(Paper.Card, BlockShape).padding(start = 14.dp, top = 12.dp, bottom = 12.dp).testTag("title-block"),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            title.name?.let { Text(it, style = BlockName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("map-name")) }
            Text(title.line, style = BlockLine, maxLines = 1, modifier = Modifier.testTag("map-line"))
            Canvas(Modifier.padding(top = 6.dp).width(title.bar.dp.dp).height(5.dp)) {
                // A bracket open at the top: the distance is between its two ends.
                val t = 1.dp.toPx()
                val path = Path().apply { moveTo(t / 2, 0f); lineTo(t / 2, size.height - t / 2); lineTo(size.width - t / 2, size.height - t / 2); lineTo(size.width - t / 2, 0f) }
                drawPath(path, Paper.Grey, style = Stroke(t, cap = StrokeCap.Butt, join = StrokeJoin.Miter))
            }
            Row(Modifier.width(maxOf(title.bar.dp + 17f, 64f).dp)) {
                Text("0", style = BlockMark)
                Spacer(Modifier.weight(1f))
                Text(title.bar.label, style = BlockMark, modifier = Modifier.testTag("map-bar"))
            }
        }
        Column(
            Modifier
                .then(if (onNorth != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onNorth) else Modifier)
                .clearAndSetSemantics {
                    testTag = "north"
                    contentDescription = "North up"
                    if (onNorth != null) { role = Role.Button; onClick { onNorth(); true } }
                }
                .heightIn(min = Paper.Press).padding(start = 18.dp, end = 14.dp, top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Canvas(Modifier.size(14.dp, 18.dp).rotate(-bearing)) {
                val u = size.width / 14f
                drawPath(Path().apply { moveTo(7 * u, 1 * u); lineTo(12.5f * u, 16 * u); lineTo(7 * u, 12.5f * u); lineTo(1.5f * u, 16 * u); close() }, Color(0xFF9A9A9A))
            }
            Text("N", style = Paper.Mark.copy(letterSpacing = 0.em))
        }
    }
}

/** FOLD, in the map's other corner: the board's two arrows closing on each other, and the word. */
@Composable
fun FoldButton(onFold: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(Paper.Press).background(Paper.Card, RoundedCornerShape(14.dp))
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onFold)
            .semantics { contentDescription = "Fold the map away" }
            .padding(horizontal = 14.dp).testTag("fold"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(Modifier.size(14.dp)) {
            val u = size.width / 14f
            val pen = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u) }, Paper.Ink, style = pen)
            line(13f, 1f, 8.5f, 5.5f); line(8.5f, 2.5f, 8.5f, 5.5f, 11.5f, 5.5f)
            line(1f, 13f, 5.5f, 8.5f); line(5.5f, 11.5f, 5.5f, 8.5f, 2.5f, 8.5f)
        }
        Text("FOLD", style = Paper.Word.copy(fontSize = 12.sp, letterSpacing = .16.em))
    }
}

/** The top of the map: its title block in one corner and, where the map folds, FOLD in the other. */
@Composable
fun MapTop(title: MapTitle?, bearing: Float, onNorth: () -> Unit, onFold: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(16.dp)) {
        // FOLD keeps its corner however long the place's name is.
        if (title != null) TitleBlock(title, bearing, Modifier.align(Alignment.TopStart).padding(end = if (onFold != null) 104.dp else 0.dp), onNorth)
        if (onFold != null) FoldButton(onFold, Modifier.align(Alignment.TopEnd))
    }
}
