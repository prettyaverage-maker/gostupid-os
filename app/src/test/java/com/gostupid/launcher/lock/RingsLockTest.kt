package com.gostupid.launcher.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Status
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.together.HomeData
import com.gostupid.launcher.together.Thread
import com.gostupid.launcher.together.nowItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val now = System.currentTimeMillis()
private val sample = HomeData(
    recents = listOf(RecentCall("+61400000001", "Maya Chen", CallKind.Missed, now - 3_600_000, 0)),
    threads = listOf(Thread("+61400000002", "Dad", "on my way", "21:40", now - 1_000_000, true)),
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DirectUnlockTest {
    @Test
    fun staysOffWithoutAndroidsAgent() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // Android hasn't bound the trust agent (as on any phone that isn't GoStupidOS): never ready, never unlocks.
        assertTrue(!DirectUnlock.ready(context))
        assertTrue(!DirectUnlock.unlock())
        DirectUnlock.setEnabled(context, false)
        assertTrue(!DirectUnlock.active)
        DirectUnlock.setEnabled(context, true)
        assertTrue(DirectUnlock.active)
    }
}

class RingsLockLogicTest {
    @Test
    fun oneLine() {
        assertEquals("Maya called" to "and 1 new message", lockLines(nowItems(sample)))
        assertEquals("Dad texted" to "", lockLines(nowItems(sample.copy(recents = emptyList()))))
        assertEquals("Nothing new" to "", lockLines(nowItems(HomeData())))
    }

    @Test
    fun exitWaitsForTheAnimation() {
        LockState.lock()
        LockState.animateExit = true
        LockState.release()
        assertTrue("plays its way out first", LockState.locked && LockState.leaving)
        LockState.release()  // a second signal (USER_PRESENT) changes nothing
        assertTrue(LockState.leaving)
        LockState.unlocked(); LockState.left()
        assertTrue(!LockState.locked && !LockState.leaving)
        // Classic layout: no animation, straight out.
        LockState.lock(); LockState.animateExit = false; LockState.release()
        assertTrue(!LockState.locked && !LockState.leaving)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RingsLockScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Sunday, December 6", "5G", "84%")

    @Test
    fun atRest() {
        compose.setContent { GoTheme { RingsLock(status, leaving = false, onUnlock = {}, onHomeReady = {}, onDone = {}, data = sample) } }
        compose.onNodeWithText("PIN").assertExists()
        compose.onRoot().captureRoboImage("screenshots/lock/01-rings.png")
    }

    @Test
    fun lettersFlyIntoTheCamera() {
        var leaving by mutableStateOf(false)
        var home = false
        var done = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GoTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    RingsLock(status, leaving = leaving, onUnlock = {}, onHomeReady = { home = true }, onDone = { done = true }, data = sample)
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        leaving = true
        compose.mainClock.advanceTimeBy(650)
        compose.onRoot().captureRoboImage("screenshots/lock/02-letters-mid.png")
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("screenshots/lock/03-letters-late.png")
        compose.mainClock.advanceTimeBy(1500)
        assertTrue("home arrives once most letters are in", home)
        assertTrue("lock goes after the last one", done)
    }
}
