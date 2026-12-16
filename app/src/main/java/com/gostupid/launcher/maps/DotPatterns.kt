package com.gostupid.launcher.maps

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.roundToInt

/** One dot of a pattern: where its middle is in the cell and its radius, in dp, and how strong it is. */
data class PatternDot(val x: Float, val y: Float, val r: Float, val alpha: Float)

/** A square the map tiles land with: [cell] dp a side, see-through or on a black [ground]. */
data class DotPattern(val id: String, val ground: Boolean, val dots: List<PatternDot>, val cell: Int = 8)

/**
 * The two images the dot style names (sketch 005). Land is one dot to a cell. Green has a second, and a
 * black ground so it takes the land's place; its first dot is the land's own, so the two fields line up.
 */
val DotPatterns = listOf(
    DotPattern("dot-land", ground = false, dots = listOf(PatternDot(2f, 2f, .75f, .5f))),
    DotPattern("dot-green", ground = true, dots = listOf(PatternDot(2f, 2f, .85f, .62f), PatternDot(6f, 6f, .85f, .62f))),
)

/** How many pixels a side the pattern's image is on a screen of [density]: whole, and never nothing. */
fun patternPixels(pattern: DotPattern, density: Float): Int = (pattern.cell * density).roundToInt().coerceAtLeast(1)

/** [pattern] drawn for a screen of [density] pixels to the dp. Marked with that density, so the map lays it at its dp size. */
fun patternBitmap(pattern: DotPattern, density: Float): Bitmap {
    val side = patternPixels(pattern, density)
    // The cell is a whole number of pixels; the dots keep their places in it.
    val scale = side / pattern.cell.toFloat()
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    bitmap.density = (density * 160f).roundToInt()
    val canvas = Canvas(bitmap)
    if (pattern.ground) canvas.drawColor(Color.BLACK)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    pattern.dots.forEach { dot ->
        paint.color = Color.argb((dot.alpha * 255).roundToInt(), 244, 244, 244)
        canvas.drawCircle(dot.x * scale, dot.y * scale, dot.r * scale, paint)
    }
    return bitmap
}

/** A white arrowhead with a black edge, pointing up: you, while you are moving. The map turns it the way you head. */
fun headingBitmap(density: Float): Bitmap {
    val size = (34 * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.density = (density * 160f).roundToInt()
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun shape(inset: Float) = android.graphics.Path().apply {
        moveTo(size / 2f, inset); lineTo(size - inset - 4 * density, size - inset); lineTo(size / 2f, size - inset - 7 * density); lineTo(inset + 4 * density, size - inset); close()
    }
    paint.color = Color.BLACK; canvas.drawPath(shape(1 * density), paint)
    paint.color = Color.WHITE; canvas.drawPath(shape(4 * density), paint)
    return bitmap
}

/** The pin on the place you are looking at or going to: the board's white drop with a black eye, its point at the place. */
fun pinBitmap(density: Float): Bitmap {
    val w = (22 * density).roundToInt().coerceAtLeast(1)
    val h = (28 * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bitmap.density = (density * 160f).roundToInt()
    val canvas = Canvas(bitmap)
    canvas.scale(density, density)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // The board's path: a circle of 9 about (11, 10.5), drawn down to a point at (11, 27).
    val drop = android.graphics.Path().apply {
        moveTo(11f, 27f)
        cubicTo(11f, 27f, 2f, 16.5f, 2f, 10.5f)
        arcTo(android.graphics.RectF(2f, 1.5f, 20f, 19.5f), 180f, 180f)
        cubicTo(20f, 16.5f, 11f, 27f, 11f, 27f)
        close()
    }
    paint.color = Color.BLACK; paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
    canvas.drawPath(drop, paint)
    paint.style = Paint.Style.FILL; paint.color = Color.rgb(244, 244, 244)
    canvas.drawPath(drop, paint)
    paint.color = Color.BLACK
    canvas.drawCircle(11f, 10.5f, 3.4f, paint)
    return bitmap
}
