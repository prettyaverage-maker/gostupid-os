package com.gostupid.launcher

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    @Test
    fun screens() {
        capture("1-home")
        compose.onNodeWithText("TOOLS").performClick()
        capture("2-tools")
        compose.onNodeWithText("Calculator").performClick()
        listOf("1", "2", "×", "4", "=").forEach { compose.onNodeWithText(it).performClick() }
        capture("3-calculator")
        compose.onNodeWithText("←").performClick()
        compose.onNodeWithText("SETTINGS").performClick()
        capture("4-settings")
        compose.onNodeWithText("NOTES").performClick()
        capture("5-notes")
    }
}
