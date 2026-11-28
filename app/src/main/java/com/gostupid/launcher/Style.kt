package com.gostupid.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Grotesk = FontFamily(
    variable(R.font.space_grotesk, 400),
    variable(R.font.space_grotesk, 500),
    variable(R.font.space_grotesk, 700),
)

val Mono = FontFamily(
    variable(R.font.jetbrains_mono, 400),
    variable(R.font.jetbrains_mono, 500),
    variable(R.font.jetbrains_mono, 600),
)

object Colors {
    val background = Color.Black
    val text = Color(0xFFE3E2E2)
    val secondary = Color(0xFFC8C6C5)
    val muted = Color(0xFF808080)
    val faint = Color(0xFF666666)
    val error = Color(0xFFFFB4AB)
}

object Type {
    val clock = TextStyle(fontFamily = Grotesk, fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.04).em, color = Colors.text)
    val date = TextStyle(fontFamily = Grotesk, fontSize = 15.sp, color = Colors.secondary.copy(alpha = 0.7f))
    val title = TextStyle(fontFamily = Grotesk, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em, color = Colors.text)
    val tool = TextStyle(fontFamily = Grotesk, fontSize = 28.sp, letterSpacing = (-0.02).em, color = Colors.text)
    val row = TextStyle(fontFamily = Grotesk, fontSize = 17.sp, color = Colors.text)
    val body = TextStyle(fontFamily = Grotesk, fontSize = 17.sp, lineHeight = 26.sp, color = Colors.text)
    val value = TextStyle(fontFamily = Mono, fontSize = 13.sp, color = Colors.muted)
    val label = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 0.12.em, color = Color(0xFF707070))
    val big = TextStyle(fontFamily = Mono, fontSize = 56.sp, fontWeight = FontWeight.Normal, color = Colors.text)
}

object Space {
    val screen = 24.dp
    val toolGap = 20.dp
    val rowGap = 28.dp
}
