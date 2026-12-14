package com.gostupid.launcher.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.together.Dot
import com.gostupid.launcher.together.WordAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class RingOfDotsTest {
    @Test
    fun dotsGoRoundClockwiseFromThreeOClock() {
        val c = Offset(100f, 100f)
        fun at(degrees: Float) = ringPoint(c, 50f, degrees).let { Math.round(it.x) to Math.round(it.y) }
        assertEquals(150 to 100, at(0f))
        assertEquals(100 to 150, at(90f))     // down the screen: clockwise, as an arc is drawn
        assertEquals(50 to 100, at(180f))
        assertEquals(100 to 50, at(-90f))     // twelve o'clock, where the halo's arcs begin
        assertEquals(at(10f), at(370f))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class PaperTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aWordYouPressIsTallEnoughForAThumb() {
        var pressed = 0
        compose.setContent {
            GoTheme {
                Row {
                    WordAction("CALL", underlined = true, modifier = Modifier.testTag("main")) { pressed++ }
                    WordAction("TEXT", modifier = Modifier.testTag("plain")) { pressed++ }
                }
            }
        }
        compose.onNodeWithTag("main").assertHeightIsAtLeast(44.dp)
        // Underlined or not, the two are the same height, so they sit on one line.
        val height = compose.onNodeWithTag("main").fetchSemanticsNode().size.height
        assertEquals(height, compose.onNodeWithTag("plain").fetchSemanticsNode().size.height)
        assertTrue("no taller than it needs to be", height < 46 * 3)
        compose.onNodeWithTag("plain").performClick()
        assertEquals(1, pressed)
    }

    @Test
    fun aWordTooLongForItsPlaceWrapsRatherThanLosingItsEnd() {
        compose.setContent { GoTheme { Box(Modifier.width(200.dp)) { WordAction("ADD THE MODEL FOR SENTENCES LIKE THIS →", modifier = Modifier.testTag("long")) {} } } }
        compose.onNodeWithTag("long").assertHeightIsAtLeast(60.dp)
        assertTrue(compose.onNodeWithTag("long").fetchSemanticsNode().size.width <= 200 * 3)
    }

    @Test
    fun aCardSaysWhatItIsAndWhatIsKnown() {
        compose.setContent {
            GoTheme {
                Column(Modifier.fillMaxSize().background(Paper.Ground).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PaperCard(
                        Modifier.heightIn(min = 320.dp).testTag("waiting"),
                        footer = {
                            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                                WordAction("CALL", underlined = true) {}
                                WordAction("TEXT", underlined = true) {}
                            }
                        },
                    ) {
                        CardHeader("01 / 04", "missed call", light = { RedLight(Modifier.testTag("light")) })
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Maya called", style = Paper.Title)
                            Text("twice", style = Paper.Sub)
                        }
                        Hairline()
                        Table(listOf(
                            Field("when", "10:23 today"),
                            Field("number", "+61 412 555 019"),
                            Field("ring") { DotRing(12, Modifier.size(14.dp).testTag("drawn")) },
                        ))
                    }
                    PaperCard(Modifier.testTag("plain")) {
                        CardHeader("this phone", "mon 14 dec")
                        Text("This week", style = Paper.Heading)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Dot()
                            Text("84", style = Paper.Figure)
                            Text("62", style = Paper.Reading)
                            Text("00 06 12 18", style = Paper.Mark)
                        }
                    }
                }
            }
        }
        // Keys and values are written in capitals whatever they were given as.
        compose.onNodeWithText("WHEN").assertExists()
        compose.onNodeWithText("10:23 TODAY").assertExists()
        // A value can be drawn instead of written.
        compose.onNodeWithTag("drawn").assertExists()
        fun left(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.left
        fun right(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.right
        val card = compose.onNodeWithTag("waiting").fetchSemanticsNode().boundsInRoot
        // With the red light on the left, the number and the kind stack on the right.
        assertTrue(compose.onNodeWithTag("light").fetchSemanticsNode().boundsInRoot.left < card.left + 30.dp.value * 3)
        assertTrue(right("01 / 04") > card.right - 30.dp.value * 3)
        assertTrue(right("MISSED CALL") > card.right - 30.dp.value * 3)
        // The card is taller than its parts here: what you can do keeps to its bottom edge, the rest to the top.
        assertEquals(card.bottom - 20 * 3, compose.onNodeWithText("CALL").fetchSemanticsNode().boundsInRoot.bottom, 2f)
        assertTrue(compose.onNodeWithText("RING").fetchSemanticsNode().boundsInRoot.bottom < card.bottom - 80 * 3)
        // Without one, the two labels take a side each.
        val plain = compose.onNodeWithTag("plain").fetchSemanticsNode().boundsInRoot
        assertTrue(left("THIS PHONE") < plain.left + 30.dp.value * 3)
        assertTrue(right("MON 14 DEC") > plain.right - 30.dp.value * 3)
        compose.onRoot().captureRoboImage("screenshots/paper/01-card.png")
    }
}
