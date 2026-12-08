package com.gostupid.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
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
 * Walks the real app: home, then out to other screens by the say-it line, back by the arrow and
 * by gesture, and the pull-down controls. Every screen has exactly one top line with one back arrow.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) = compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png")

    private fun say(text: String) {
        compose.onNodeWithTag("say-it").performTextInput(text)
        compose.onNodeWithTag("say-it").performImeAction()
        compose.waitForIdle()
    }

    private fun back() {
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Back")[0].performClick()
        compose.waitForIdle()
    }

    @Test
    fun screens() {
        compose.onNodeWithText("phone").assertExists()
        compose.onNodeWithText("messages").assertExists()
        capture("01-home")

        // Settings, and a page inside it: back returns one step at a time.
        say("sett")
        compose.onNodeWithText("settings").assertExists()
        compose.onNodeWithText("GoStupid version").assertExists()
        capture("04-settings")
        compose.onNodeWithText("Wi-Fi").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("wi-fi").assertExists()
        back()
        compose.onNodeWithText("GoStupid version").assertExists()
        back()
        compose.onNodeWithText("phone").assertExists()

        // Every other tool is one word away and sits under the same top line.
        listOf("calc" to "03-calculator", "clock" to "03e-clock", "contacts" to "03d-contacts", "markets" to "03g-markets").forEach { (word, shot) ->
            say(word)
            compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
            capture(shot)
            back()
            compose.onNodeWithText("phone").assertExists()
        }

        // Gestures: swipe in from the left edge goes back; swipe up from the bottom goes home.
        say("sett")
        compose.onNodeWithText("Wi-Fi").performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot())[0].performTouchInput { swipe(start = Offset(2f, height / 2f), end = Offset(width * 0.6f, height / 2f), durationMillis = 200) }
        compose.waitForIdle()
        compose.onNodeWithText("GoStupid version").assertExists()
        compose.onAllNodes(isRoot())[0].performTouchInput { swipe(start = Offset(width / 2f, height - 4f), end = Offset(width / 2f, height * 0.5f), durationMillis = 200) }
        compose.waitForIdle()
        compose.onNodeWithText("phone").assertExists()

        // Push up on home: the other tools rise from below. Markets is one of them.
        compose.onAllNodes(isRoot())[0].performTouchInput { swipe(start = Offset(width / 2f, height * 0.6f), end = Offset(width / 2f, height * 0.2f), durationMillis = 250) }
        compose.waitForIdle()
        compose.onAllNodesWithTag("more-tools").assertCountEquals(1)
        capture("02b-more-tools")
        compose.onNodeWithText("calculator").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
        back()
        compose.onNodeWithText("phone").assertExists()

        // Pull down on home: the tools give way to the controls. The arrow puts them back.
        compose.onAllNodes(isRoot())[0].performTouchInput { swipe(start = Offset(width / 2f, height * 0.35f), end = Offset(width / 2f, height * 0.85f), durationMillis = 250) }
        compose.waitForIdle()
        compose.onAllNodesWithTag("controls").assertCountEquals(1)
        compose.onNodeWithText("ALL SETTINGS →").assertExists()
        capture("02-controls")
        back()
        compose.onAllNodesWithTag("controls").assertCountEquals(0)
    }
}
