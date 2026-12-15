package com.gostupid.launcher

import android.content.Context
import android.media.AudioManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Volume
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pull-down controls: brightness and volume are rows of bars, and each sets what it says. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ControlsTest {
    @get:Rule
    val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val status = Status("22:14", "Monday, December 14", "5G", "84%")

    @Test
    fun brightnessAndVolumeAreRowsOfBars() {
        var brightness = -1f
        var volume = -1f
        var settings = 0
        compose.setContent {
            GoTheme {
                QuickPanelContent(
                    status = status, tiles = emptyList(), brightness = .6f, onBrightness = { brightness = it },
                    volume = 6 / 15f, volumeSteps = 15, onVolume = { volume = it }, onSettings = { settings++ },
                )
            }
        }
        compose.onNodeWithText("CONTROLS").assertExists()
        compose.onNodeWithText("MONDAY, DECEMBER 14").assertExists()
        compose.onNodeWithText("BRIGHTNESS").assertExists()
        compose.onNodeWithText("60").assertExists()
        compose.onNodeWithText("VOLUME").assertExists()
        compose.onNodeWithText("40").assertExists()
        // Drag the brightness down: it is set as the finger goes, not when it lifts.
        compose.onNodeWithTag("brightness").performTouchInput {
            down(Offset(width * .6f, height - 40f)); moveTo(Offset(width * .4f, height - 40f)); moveTo(Offset(width * .2f, height - 40f)); up()
        }
        compose.waitForIdle()
        assertEquals(.2f, brightness, .01f)
        compose.onNodeWithText("20").assertExists()
        // Never all the way to black.
        compose.onNodeWithTag("brightness").performTouchInput { down(Offset(0f, height - 40f)); up() }
        compose.waitForIdle()
        assertEquals(.02f, brightness, .001f)
        // Volume keeps to the phone's own steps: a tap at four fifths is twelve of fifteen.
        compose.onNodeWithTag("volume").performTouchInput { down(Offset(width * .8f, height - 40f)); up() }
        compose.waitForIdle()
        assertEquals(12 / 15f, volume, .0001f)
        compose.onNodeWithText("80").assertExists()
        compose.onNodeWithText("ALL SETTINGS →").performClick()
        assertEquals(1, settings)
    }

    @Test
    fun aControlThePhoneWontLetItSetIsNotDrawn() {
        compose.setContent { GoTheme { QuickPanelContent(status = status, tiles = emptyList(), brightness = null, onBrightness = {}) } }
        compose.onAllNodesWithTag("brightness").assertCountEquals(0)
        compose.onAllNodesWithTag("volume").assertCountEquals(0)
        compose.onNodeWithText("ALL SETTINGS →").assertExists()
    }

    @Test
    fun thePlayingBarDrivesThePlayerAndGoesToMusic() {
        val did = mutableListOf<String>()
        compose.setContent {
            GoTheme {
                QuickPanelContent(
                    status = status, tiles = emptyList(), brightness = null, onBrightness = {},
                    music = com.gostupid.launcher.music.NowPlaying("u", "Borderline", "Tame Impala", "The Slow Rush", 237_000, 84_000, paused = true),
                    onMusicToggle = { did += "toggle" }, onMusicNext = { did += "next" }, onMusicPrevious = { did += "previous" }, onMusicOpen = { did += "open" },
                )
            }
        }
        compose.onNodeWithText("Borderline").assertExists()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithContentDescription("Previous").performClick()
        // The bar itself goes to Music; here it stays a bar.
        compose.onNodeWithContentDescription("Open music").performClick()
        assertEquals(listOf("toggle", "next", "previous", "open"), did)
        compose.onAllNodesWithText("1:24").assertCountEquals(0)
    }

    @Test
    fun withNothingPlayingThereIsNoBar() {
        compose.setContent { GoTheme { QuickPanelContent(status = status, tiles = emptyList(), brightness = null, onBrightness = {}) } }
        compose.onAllNodesWithTag("playing").assertCountEquals(0)
    }

    @Test
    fun volumeIsThePhonesMediaVolume() {
        val audio = context.getSystemService(AudioManager::class.java)
        val steps = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        assertEquals(steps, Volume.steps(context))
        Volume.set(context, 1f)
        assertEquals(steps, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(1f, Volume.level(context))
        Volume.set(context, 0f)
        assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        // What is set is one of the phone's steps, and reads back as exactly that step.
        Volume.set(context, 6f / steps + .01f)
        assertEquals(6, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(6f / steps, Volume.level(context))
        // Only media: the ringer is left alone.
        val ring = audio.getStreamVolume(AudioManager.STREAM_RING)
        Volume.set(context, .5f)
        assertEquals(ring, audio.getStreamVolume(AudioManager.STREAM_RING))
    }

    @Test
    fun theBrightnessReadIsTheBrightnessSet() {
        (2..100).forEach { percent -> assertEquals(percent, Brightness.percentOf(Brightness.rawOf(percent))) }
        assertEquals(255, Brightness.rawOf(100))
        assertEquals("never fully dark", 2, Brightness.percentOf(Brightness.rawOf(0)))
        if (Brightness.canWrite(context)) {
            Brightness.setPercent(context, 37)
            assertEquals(37, Brightness.percent(context))
        }
    }
}
