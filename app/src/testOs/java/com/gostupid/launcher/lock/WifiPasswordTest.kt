package com.gostupid.launcher.lock

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.settings.PasswordSheet
import com.gostupid.launcher.system.Security
import com.gostupid.launcher.system.WifiNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Joining a Wi-Fi network: a card of what is known of it, and the password in a field whose label lifts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WifiPasswordTest {
    @get:Rule
    val compose = createComposeRule()

    private val joined = mutableListOf<String>()
    private var cancelled = 0
    private val network = WifiNetwork("Harbour House", 3, Security.Wpa, saved = false, connected = false)

    private fun show() = compose.setContent { GoTheme { PasswordSheet(network, onJoin = { joined += it }, onCancel = { cancelled++ }) } }

    private fun shown() = compose.onNodeWithTag("label-field-text").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun shot(name: String) = compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png")

    @Test
    fun theCardSaysOnlyWhatIsKnownOfTheNetwork() {
        compose.setContent { GoTheme { PasswordSheet(network, onJoin = {}, onCancel = {}) } }
        compose.onNodeWithText("Harbour House").assertExists()
        compose.onNodeWithText("needs a password").assertExists()
        compose.onNodeWithText("WPA").assertExists()
        compose.onNodeWithText("GOOD").assertExists()
        // The phone's list does not say a network's band, so the card does not either.
        assertEquals(0, compose.onAllNodes(hasText("BAND")).fetchSemanticsNodes().size)
    }

    @Test
    fun theEyeShowsAndHidesThePassword() {
        show()
        compose.onNodeWithTag("label-field-text").performTextInput("hunter22")
        assertTrue("hidden: ${shown()}", shown().none { it.isLetterOrDigit() })
        compose.onNodeWithContentDescription("Show password").performClick()
        assertEquals("hunter22", shown())
        compose.onNodeWithContentDescription("Hide password").performClick()
        assertTrue(shown().none { it.isLetterOrDigit() })
    }

    @Test
    fun joinStillJoinsAndOnlyWithEightOrMore() {
        show()
        compose.onNodeWithTag("label-field-text").performTextInput("short")
        compose.onNodeWithText("JOIN").performClick()
        assertTrue(joined.isEmpty())
        compose.onNodeWithText("Wi-Fi passwords are at least 8 characters").assertExists()
        compose.onNodeWithTag("label-field-text").performTextInput("er22")
        compose.onNodeWithText("JOIN").performClick()
        assertEquals(listOf("shorter22"), joined)
        compose.onNodeWithText("CANCEL").performClick()
        assertEquals(1, cancelled)
    }

    /** Empty and not in it: the label is the placeholder, the outline whole. */
    @Test
    fun theCardEmpty() {
        var focus: androidx.compose.ui.focus.FocusManager? = null
        compose.setContent {
            GoTheme {
                focus = androidx.compose.ui.platform.LocalFocusManager.current
                PasswordSheet(network, onJoin = {}, onCancel = {})
            }
        }
        compose.runOnIdle { focus!!.clearFocus() }
        compose.waitForIdle()
        shot("22b-wifi-password")
    }

    /** In the field with something typed: the label has lifted into the top edge and the line parted under it. */
    @Test
    fun theCardWithTheLabelLifted() {
        show()
        compose.onNodeWithTag("label-field-text").performTextInput("harbour")
        shot("22c-wifi-password-typed")
    }
}
