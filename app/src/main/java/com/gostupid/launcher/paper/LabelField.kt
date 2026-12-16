// Ported from Bencho's "Label input" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.
package com.gostupid.launcher.paper

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Where a field's label is, as numbers. The label is the placeholder until the field is focused or has
 * something in it; then it lifts into the top edge and shrinks to 0.78 of itself, and the top line parts
 * under it from the middle outward, both on [lift], one curve that lands without passing its place (0.42
 * seconds). Focus inks the outline and the label ([ink], 0.22 seconds), and runs a small hop along the
 * label's [letters], each a beat after the one before. The outline is otherwise always whole: the label is
 * the event, and the line only makes room for it.
 */
class LabelModel(val letters: Int, up: Boolean = false) {
    var up = up
        private set
    var focused = false
        private set
    private var since = 10f
    private var liftFrom = if (up) 1f else 0f
    private var inkFrom = 0f
    // Seconds since focus arrived: the hop runs on this.
    private var hopping = 10f

    /** 0 the placeholder, 1 lifted into the top edge; how far the line has parted under it is the same number. */
    val lift: Float get() = along(liftFrom, if (up) 1f else 0f, since, LIFT, Arrive)

    /** 0 the outline and label at rest in grey, 1 in ink. */
    val ink: Float get() = along(inkFrom, if (focused) 1f else 0f, since, INK, Ease)

    /** How high letter [i] has hopped, 0 to 1 of the hop: up and back in 0.46 seconds, 24ms after the one before. */
    fun hop(i: Int): Float {
        val u = (hopping - i * STAGGER) / HOP
        return when {
            u <= 0f || u >= 1f -> 0f
            u < .38f -> Bounce.transform(u / .38f)
            else -> 1f - Bounce.transform((u - .38f) / .62f)
        }
    }

    val resting: Boolean get() = lift == (if (up) 1f else 0f) && ink == (if (focused) 1f else 0f) && hopping >= HOP + letters * STAGGER

    /** The field is [focused] and has [filled] something in it, or not. */
    fun set(focused: Boolean, filled: Boolean) {
        val up = focused || filled
        if (up == this.up && focused == this.focused) return
        liftFrom = lift
        inkFrom = ink
        if (focused && !this.focused) hopping = 0f
        this.up = up
        this.focused = focused
        since = 0f
    }

    /** One frame, [seconds] long. False once everything is still, which is when the frame loop stops. */
    fun tick(seconds: Float): Boolean {
        val dt = seconds.coerceIn(0f, .05f)
        since += dt
        hopping += dt
        return !resting
    }

    /** Everything where it is going at once, for a phone that has asked for no animations: no hop either. */
    fun rest() {
        since = 10f
        hopping = 10f
    }

    companion object {
        const val LIFT = .42f
        const val INK = .22f
        const val HOP = .46f
        const val STAGGER = .024f
        /** What the label is drawn at once lifted. */
        const val SMALL = .78f
        private val Bounce = CubicBezierEasing(.3f, .7f, .3f, 1f)

        /**
         * The part of the top line that is open under a lifted label, from [start] to [end] across, at [lift]:
         * nothing at 0, all of it at 1, opening from its middle outward.
         */
        fun parted(start: Float, end: Float, lift: Float): ClosedFloatingPointRange<Float> {
            val middle = (start + end) / 2f
            val l = lift.coerceIn(0f, 1f)
            return (middle - (middle - start) * l)..(middle + (end - middle) * l)
        }
    }
}

private val Typed = Paper.Sub.copy(fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = (-.01f).em, color = Paper.Ink)
private val Rest = Color(0xFF5C5C5C)

/**
 * A field whose [label] is its placeholder until you are in it, and then lifts into its top edge while the
 * outline parts under it from the middle. A [secret] one (a password) is hidden, with an eye that shows it
 * and hides it again without taking the focus. [value] must follow [onValue]; what is typed is kept nowhere
 * but in the caller's state.
 */
@Composable
fun LabelField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    focus: FocusRequester = remember { FocusRequester() },
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text, autoCorrectEnabled = false),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val still = rememberStill()
    val model = remember(label) { LabelModel(label.length, value.isNotEmpty()) }
    var frame by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(focused, value.isNotEmpty()) {
        model.set(focused, value.isNotEmpty())
        if (still) model.rest()
        frame++
        var last = 0L
        while (!model.resting) {
            withFrameNanos { now ->
                model.tick(if (last == 0L) .016f else (now - last) / 1e9f)
                last = now
            }
            frame++
        }
    }
    LaunchedEffect(shown) {
        val to = if (shown) 1f else 0f
        if (still) reveal.snapTo(to) else reveal.animateTo(to, androidx.compose.animation.core.tween(220, easing = Arrive))
    }
    val measurer = rememberTextMeasurer()
    val labelWidth = remember(label) { measurer.measure(label, Typed).size.width }

    Box(modifier.fillMaxWidth().height(56.dp).testTag("label-field")) {
        // The outline: whole, but for the part of the top line the label has parted.
        Canvas(Modifier.fillMaxSize()) {
            frame.let { }
            val corner = 18.dp.toPx()
            val start = maxOf(corner, 22.dp.toPx() - 5.dp.toPx())
            val end = 22.dp.toPx() + labelWidth * LabelModel.SMALL + 5.dp.toPx()
            val open = LabelModel.parted(start, end, model.lift)
            outline(open, corner, lerp(Rest, Paper.Ink, model.ink), (1f + .5f * model.ink).dp.toPx())
        }
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = Typed,
            cursorBrush = SolidColor(Paper.Ink),
            visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().align(Alignment.CenterStart)
                .padding(start = 22.dp, end = if (secret) 52.dp else 22.dp)
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label }
                .testTag("label-field-text"),
        )
        // The label, letter by letter so each can hop; it rises half the field and shrinks from its left.
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = 22.dp)
                .graphicsLayer {
                    frame.let { }
                    val lift = model.lift
                    transformOrigin = TransformOrigin(0f, .5f)
                    translationY = -lift * 28.dp.toPx()
                    scaleX = 1f - (1f - LabelModel.SMALL) * lift
                    scaleY = scaleX
                },
        ) {
            frame.let { }
            val ink = lerp(Paper.Grey, Paper.Ink, model.ink)
            label.forEachIndexed { i, c ->
                Text(c.toString(), style = Typed.copy(color = ink), modifier = Modifier.graphicsLayer { frame.let { }; translationY = -3.dp.toPx() * model.hop(i) })
            }
        }
        if (secret) Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(Paper.Press)
                // A toggle on what is being typed, not somewhere to go: the focus stays in the field.
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { shown = !shown }
                .semantics { contentDescription = if (shown) "Hide password" else "Show password" }
                .testTag("label-field-eye"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp)) {
                val r = reveal.value
                eye(false, 1f - r, 1f - .3f * r)
                eye(true, r, .7f + .3f * r)
            }
        }
    }
}

/** The field's outline, [weight] thick, round [corner]s, with the stretch [open] of its top line left out. */
private fun DrawScope.outline(open: ClosedFloatingPointRange<Float>, corner: Float, color: Color, weight: Float) {
    val s = weight / 2f
    val w = size.width
    val h = size.height
    val r = corner - s
    val path = Path().apply {
        moveTo(open.endInclusive, s)
        lineTo(w - corner, s)
        arcTo(Rect(w - s - 2 * r, s, w - s, s + 2 * r), -90f, 90f, false)
        lineTo(w - s, h - corner)
        arcTo(Rect(w - s - 2 * r, h - s - 2 * r, w - s, h - s), 0f, 90f, false)
        lineTo(corner, h - s)
        arcTo(Rect(s, h - s - 2 * r, s + 2 * r, h - s), 90f, 90f, false)
        lineTo(s, corner)
        arcTo(Rect(s, s, s + 2 * r, s + 2 * r), 180f, 90f, false)
        lineTo(open.start, s)
    }
    drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Butt))
}

/** The eye on a 24 grid, open or struck through ([off]), at [alpha] and [size] of itself. */
private fun DrawScope.eye(off: Boolean, alpha: Float, size: Float) {
    if (alpha <= 0f) return
    val unit = this.size.minDimension / 24f
    scale(size, center) {
        val outline = Path().apply {
            moveTo(2.5f * unit, 12f * unit)
            cubicTo(4.5f * unit, 7.8f * unit, 8f * unit, 5.5f * unit, 12f * unit, 5.5f * unit)
            cubicTo(16f * unit, 5.5f * unit, 19.5f * unit, 7.8f * unit, 21.5f * unit, 12f * unit)
            cubicTo(19.5f * unit, 16.2f * unit, 16f * unit, 18.5f * unit, 12f * unit, 18.5f * unit)
            cubicTo(8f * unit, 18.5f * unit, 4.5f * unit, 16.2f * unit, 2.5f * unit, 12f * unit)
            close()
        }
        val stroke = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(outline, Paper.Grey, alpha = alpha, style = stroke)
        if (off) drawLine(Paper.Grey, Offset(4f * unit, 4f * unit), Offset(20f * unit, 20f * unit), 2f * unit, StrokeCap.Round, alpha = alpha)
        else drawCircle(Paper.Grey, 3f * unit, Offset(12f * unit, 12f * unit), alpha = alpha, style = stroke)
    }
}
