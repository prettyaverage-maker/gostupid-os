package com.gostupid.launcher.together

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The one easing everything moves with: quick to start, soft to land. */
val FlowEase = CubicBezierEasing(.2f, .8f, .2f, 1f)
const val FlowMs = 280

/**
 * Screens move the way you're going. Forward, the new one arrives from the right as the old one
 * slips left; back, the reverse. Nothing cuts: you always see where the last thing went.
 */
fun flowSpec(forward: Boolean): ContentTransform {
    val dir = if (forward) 1 else -1
    val move = spring<IntOffset>(dampingRatio = 1f, stiffness = 300f)
    val fade = spring<Float>(dampingRatio = 1f, stiffness = 300f)
    return ContentTransform(
        targetContentEnter = slideInHorizontally(move) { dir * it / 6 } + fadeIn(fade),
        initialContentExit = slideOutHorizontally(move) { -dir * it / 6 } + fadeOut(spring(dampingRatio = 1f, stiffness = 600f)),
        sizeTransform = SizeTransform(clip = false),
    )
}

/** A place where one thing replaces another (a list and its detail, say), moving with [flowSpec]. */
@Composable
fun <T> Flow(target: T, forward: Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(targetState = target, modifier = modifier, transitionSpec = { flowSpec(forward) }, label = "flow") { content(it) }
}
