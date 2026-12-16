package com.gostupid.launcher.maps

import android.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.URI

/** The dot map: the style the app loads, and the two pattern images drawn for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DotMapTest {
    private val context get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val style by lazy { JSONObject(context.assets.open(MAP_STYLE).bufferedReader().use { it.readText() }) }
    private val layers by lazy { style.getJSONArray("layers").let { all -> (0 until all.length()).map { all.getJSONObject(it) } } }

    @Test
    fun theStyleTheAppLoadsParsesAndTheOldOneIsGone() {
        assertEquals(8, style.getInt("version"))
        assertTrue(layers.size > 20)
        assertEquals(listOf("gostupid-dots.json"), File("src/main/assets/map").list()!!.toList())
        assertFalse(File("src/main/java/com/gostupid/launcher/maps/MapEngine.kt").readText().contains("gostupid-dark"))
    }

    @Test
    fun waterLabelIsStillTheFirstLabelLayerSoRoutesGoUnderEveryName() {
        assertEquals("water-label", layers.first { it.getString("type") == "symbol" }.getString("id"))
        // Everything drawn before it is ground, water and roads; every name comes after.
        val first = layers.indexOfFirst { it.getString("id") == "water-label" }
        assertTrue(layers.take(first).none { it.getString("type") == "symbol" })
        // The names the title block reads are there to be read.
        assertTrue(layers.map { it.getString("id") }.containsAll(listOf("place-suburb", "place-town", "place-city")))
    }

    @Test
    fun theStyleNamesOnlyTheTwoPatternImagesAndTheAppDrawsBoth() {
        val named = layers.flatMap { layer ->
            val paint = layer.optJSONObject("paint") ?: return@flatMap emptyList()
            paint.keys().asSequence().filter { it.endsWith("-pattern") }.map { paint.getString(it) }.toList()
        }.toSet()
        assertEquals(setOf("dot-land", "dot-green"), named)
        assertEquals(named, DotPatterns.map { it.id }.toSet())
        // No sprite sheet, and no icon the app would have to supply.
        assertFalse(style.has("sprite"))
        assertTrue(layers.none { it.optJSONObject("layout")?.has("icon-image") == true })
    }

    @Test
    fun theStyleAsksOnlyTheTileAndFontHostTheOldStyleAsked() {
        val text = style.toString().replace("\\/", "/")
        val hosts = Regex("https?://[^\"{}]+").findAll(text).map { URI(it.value).host }.toSet()
        assertEquals(setOf("tiles.openfreemap.org"), hosts)
        assertEquals("https://tiles.openfreemap.org/planet", style.getJSONObject("sources").getJSONObject("omt").getString("url"))
        assertTrue(style.getString("glyphs").startsWith("https://tiles.openfreemap.org/fonts/"))
        assertEquals(1, style.getJSONObject("sources").length())
    }

    @Test
    fun aPatternIsAnEightDpCellAtTheScreensDensity() {
        for ((density, side) in listOf(1f to 8, 2f to 16, 2.625f to 21, 2.75f to 22, 3f to 24, 3.5f to 28)) {
            DotPatterns.forEach { pattern ->
                val bitmap = patternBitmap(pattern, density)
                assertEquals("${pattern.id} at $density", side, bitmap.width)
                assertEquals(side, bitmap.height)
                assertEquals(side, patternPixels(pattern, density))
                // Marked with the screen's density, so the map lays the cell at 8dp and not at 8 pixels.
                assertEquals((density * 160).toInt(), bitmap.density)
            }
        }
    }

    @Test
    fun landIsOneDotInAClearCell() {
        val land = DotPatterns.first { it.id == "dot-land" }
        assertEquals(1, land.dots.size)
        val bitmap = patternBitmap(land, 3f)
        // The dot, at (2, 2)dp: ink at half strength.
        val dot = bitmap.getPixel(6, 6)
        assertEquals(128f, Color.alpha(dot).toFloat(), 3f)
        assertTrue(Color.red(dot) > 230)
        // Everywhere else the cell is clear, so the black ground under it shows.
        for ((x, y) in listOf(0 to 0, 18 to 18, 12 to 6, 6 to 12, 23 to 23, 18 to 6)) assertEquals("$x,$y", 0, Color.alpha(bitmap.getPixel(x, y)))
    }

    @Test
    fun greenIsTheLandsDotAndASecondOnBlackSoTheTwoFieldsLineUp() {
        val land = DotPatterns.first { it.id == "dot-land" }
        val green = DotPatterns.first { it.id == "dot-green" }
        assertEquals(land.cell, green.cell)
        assertEquals(2, green.dots.size)
        // The land's dot is where green's first is: where a park begins the rows of dots carry on.
        assertEquals(land.dots[0].x, green.dots[0].x); assertEquals(land.dots[0].y, green.dots[0].y)
        assertEquals(6f, green.dots[1].x); assertEquals(6f, green.dots[1].y)
        val bitmap = patternBitmap(green, 3f)
        for ((x, y) in listOf(6 to 6, 18 to 18)) {
            val dot = bitmap.getPixel(x, y)
            assertEquals(255, Color.alpha(dot))
            // Ink at 0.62 over black.
            assertEquals(151f, Color.red(dot).toFloat(), 4f)
        }
        // Its ground is black, not clear: it takes the land's place rather than adding to it.
        for ((x, y) in listOf(0 to 0, 18 to 6, 6 to 18, 12 to 12, 23 to 0)) assertEquals("$x,$y", Color.BLACK, bitmap.getPixel(x, y))
    }

    @Test
    fun theAppsOwnMarksAreWhiteAndBlackAndNeverBlue() {
        for (bitmap in listOf(headingBitmap(3f), pinBitmap(3f))) {
            var lit = 0
            for (x in 0 until bitmap.width) for (y in 0 until bitmap.height) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) == 0) continue
                lit++
                assertTrue("grey at $x,$y", kotlin.math.abs(Color.red(pixel) - Color.blue(pixel)) < 3 && kotlin.math.abs(Color.red(pixel) - Color.green(pixel)) < 3)
            }
            assertTrue(lit > 100)
        }
        // The pin is the board's: 22 by 28dp, its point at the foot.
        val pin = pinBitmap(3f)
        assertEquals(66, pin.width); assertEquals(84, pin.height)
        assertTrue(Color.alpha(pin.getPixel(33, 78)) > 0)
        assertEquals(0, Color.alpha(pin.getPixel(4, 78)))
    }
}
