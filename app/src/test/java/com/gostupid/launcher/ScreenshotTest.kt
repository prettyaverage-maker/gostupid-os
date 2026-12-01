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
        // ===== TAB SCREENS (4) =====
        capture("01-home")

        // Tools tab
        compose.onNodeWithText("TOOLS").performClick()
        capture("02-tools")

        // Calculator from Tools
        compose.onNodeWithText("Calculator").performClick()
        listOf("1", "2", "×", "4", "=").forEach { compose.onNodeWithText(it).performClick() }
        capture("03-calculator")
        compose.onNodeWithText("←").performClick()

        // Settings tab
        compose.onNodeWithText("SETTINGS").performClick()
        capture("04-settings")

        // Notes tab
        compose.onNodeWithText("NOTES").performClick()
        capture("05-notes")

        // ===== SETTINGS SUB-SCREENS (4) =====
        // Display
        compose.onNodeWithText("DISPLAY").performClick()
        capture("06-display")
        compose.onNodeWithText("←").performClick()

        // Wi-Fi
        compose.onNodeWithText("WI-FI").performClick()
        capture("07-wifi")
        compose.onNodeWithText("←").performClick()

        // Bluetooth
        compose.onNodeWithText("BLUETOOTH").performClick()
        capture("08-bluetooth")
        compose.onNodeWithText("←").performClick()

        // Mobile network
        compose.onNodeWithText("MOBILE NETWORK").performClick()
        capture("09-mobile")
        compose.onNodeWithText("←").performClick()

        // Back to Home
        compose.onNodeWithText("HOME").performClick()

        // ===== IMMERSIVE SCREENS (15) =====
        // Maps
        compose.onNodeWithText("MAPS").performClick()
        capture("10-maps-explore")
        // Search in Maps
        compose.onNodeWithText("Search here").performClick()
        capture("11-maps-search")
        compose.onNodeWithText("←").performClick() // Back from search
        compose.onNodeWithText("←").performClick() // Back from maps

        // Markets
        compose.onNodeWithText("MARKETS").performClick()
        capture("12-markets")
        compose.onNodeWithText("←").performClick()

        // Phone
        compose.onNodeWithText("PHONE").performClick()
        capture("13-phone-keypad")
        // Recents tab
        compose.onNodeWithText("RECENTS").performClick()
        capture("14-phone-recents")
        // Contacts tab
        compose.onNodeWithText("CONTACTS").performClick()
        capture("15-phone-contacts")
        compose.onNodeWithText("←").performClick()

        // Contacts
        compose.onNodeWithText("CONTACTS").performClick()
        capture("16-contacts")
        compose.onNodeWithText("←").performClick()

        // Messages
        compose.onNodeWithText("MESSAGES").performClick()
        capture("17-messages-inbox")
        compose.onNodeWithText("NEW").performClick()
        capture("18-messages-new")
        compose.onNodeWithText("←").performClick() // Back from new message
        compose.onNodeWithText("←").performClick() // Back from messages

        // Camera
        compose.onNodeWithText("CAMERA").performClick()
        capture("19-camera")
        compose.onNodeWithText("←").performClick()

        // Clock
        compose.onNodeWithText("CLOCK").performClick()
        capture("20-clock-alarm")
        compose.onNodeWithText("Timer").performClick()
        capture("21-clock-timer")
        compose.onNodeWithText("Stopwatch").performClick()
        capture("22-clock-stopwatch")
        compose.onNodeWithText("←").performClick()

        // Music
        compose.onNodeWithText("MUSIC").performClick()
        capture("23-music-playing")
        // Library tab
        compose.onNodeWithText("LIBRARY").performClick()
        capture("24-music-library")
        // Search tab
        compose.onNodeWithText("SEARCH").performClick()
        capture("25-music-search")
        // Playlists tab
        compose.onNodeWithText("PLAYLISTS").performClick()
        capture("26-music-playlists")
        compose.onNodeWithText("←").performClick()

        // ===== LOCK SCREEN =====
        // Note: Lock screen requires LockState.locked = true
        // This would need a separate test setup
    }
}