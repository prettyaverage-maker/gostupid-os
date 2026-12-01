package com.gostupid.launcher

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Walks the real launcher: the four tabs, then every app and settings page, checking each one
 * has exactly one back arrow that returns where you came from. The detailed per-screen
 * screenshots live in the feature tests (maps, apps, lock, music).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")

    private fun back() {
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Back")[0].performClick()
    }

    @Test
    fun screens() {
        capture("01-home")

        compose.onNodeWithText("TOOLS").performClick()
        capture("02-tools")

        compose.onNodeWithText("Calculator").performClick()
        listOf("1", "2", "×", "4", "=").forEach { compose.onNodeWithText(it).performClick() }
        capture("03-calculator")
        back()

        // Every app opened from Tools gets one shared back-and-title bar.
        listOf("Phone" to "03b-phone", "Messages" to "03c-messages", "Contacts" to "03d-contacts",
            "Clock" to "03e-clock", "Music" to "03f-music").forEach { (tool, shot) ->
            compose.onNodeWithText(tool).performClick()
            capture(shot)
            back()
            compose.onNodeWithText("Calculator").assertExists()
        }

        // Gestures: swipe in from the left edge goes back; swipe up from the bottom goes home.
        compose.onNodeWithText("Calculator").performClick()
        compose.onRoot().performTouchInput { swipe(start = Offset(2f, height / 2f), end = Offset(width * 0.6f, height / 2f), durationMillis = 200) }
        compose.onNodeWithText("Calculator").assertExists()
        compose.onNodeWithText("Music").performClick()
        compose.onRoot().performTouchInput { swipe(start = Offset(width / 2f, height - 4f), end = Offset(width / 2f, height * 0.5f), durationMillis = 200) }
        compose.onNodeWithText("Phone").assertExists()
        compose.onNodeWithText("TOOLS").assertExists()

        compose.onNodeWithText("SETTINGS").performClick()
        capture("04-settings")
        listOf("Wi-Fi", "Bluetooth", "Mobile Network", "Display & Brightness").forEach { row ->
            compose.onNodeWithText(row).performClick()
            back()
            compose.onNodeWithText("GoStupid version").assertExists()
        }

        compose.onNodeWithText("NOTES").performClick()
        capture("05-notes")
    }
}
