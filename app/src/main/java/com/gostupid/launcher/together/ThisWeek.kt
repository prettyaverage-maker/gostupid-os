package com.gostupid.launcher.together

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Hairline
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.PaperCard
import com.gostupid.launcher.system.Week
import com.gostupid.launcher.system.strength

// An empty hour, then the four strengths of a busy one, as the board draws them.
private val Tones = listOf(Color(0xFF3A3A3A), Color(0xFF2E2E2E), Color(0xFF5C5C5C), Color(0xFF9A9A9A), Paper.Ink)
private val RowHeight = 13.dp

/**
 * "This week": pick-ups hour by hour for the last seven days, as dots. A tiny dot is an hour with none,
 * a blank is an hour that wasn't counted or hasn't come, and the busiest hour is red. Without [full]
 * room it keeps the picture and says the rest in one line.
 */
@Composable
internal fun WeekCard(week: Week, number: String, full: Boolean, modifier: Modifier = Modifier) {
    PaperCard(modifier) {
        CardHeader(number, "this phone")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("This week", style = Paper.Heading)
            Text(
                if (full || week.total == 0) "PICK-UPS, HOUR BY HOUR" else "${week.total} PICK-UPS, MOST ON ${week.busiest.uppercase()}",
                style = Paper.Cell.copy(color = Paper.Grey), maxLines = 1,
            )
        }
        if (week.total == 0) {
            // Nothing to draw yet, and an empty grid would say "none" where the truth is "not counted".
            Text("Nothing counted yet. From now on each unlock is one pick-up, kept on this phone only.", style = Paper.Sub, modifier = Modifier.testTag("week-empty"))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp)) {
                    listOf("00", "06", "12", "18").forEach { Text(it, style = Paper.Mark, modifier = Modifier.weight(1f)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.width(12.dp)) {
                        week.days.forEach { Box(Modifier.height(RowHeight), contentAlignment = Alignment.CenterStart) { Text(it.letter, style = Paper.Mark.copy(letterSpacing = 0.sp)) } }
                    }
                    WeekDots(week, Modifier.weight(1f).height(RowHeight * week.days.size).testTag("week-dots"))
                }
                if (full) Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("LESS", style = Paper.Mark)
                    Tones.drop(1).forEach { Box(Modifier.size(8.dp).background(it, CircleShape)) }
                    Text("MORE", style = Paper.Mark)
                }
            }
            if (full) {
                Hairline()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("TOTAL" to "${week.total}", "BUSIEST" to week.busiest).forEach { (label, reading) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(label, style = Paper.Cell.copy(color = Paper.Grey))
                            Text(reading, style = Paper.Figure, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekDots(week: Week, modifier: Modifier) {
    val spoken = "Pick-ups hour by hour for the last seven days: ${week.total} in all, most on ${week.busiest}."
    Canvas(modifier.semantics { contentDescription = spoken }) {
        val column = size.width / 24f
        val row = size.height / week.days.size
        week.days.forEachIndexed { d, day ->
            day.hours.forEachIndexed { h, count ->
                val at = Offset(column * (h + .5f), row * (d + .5f))
                when {
                    count < 0 -> Unit
                    count == 0 -> drawCircle(Tones[0], 1.5.dp.toPx(), at)
                    else -> drawCircle(if (week.peak == d to h) Paper.Red else Tones[strength(count, week.max)], 4.dp.toPx(), at)
                }
            }
        }
    }
}
