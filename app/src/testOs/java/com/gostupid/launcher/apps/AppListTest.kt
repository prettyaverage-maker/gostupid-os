package com.gostupid.launcher.apps

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Product
import com.gostupid.launcher.Screen
import com.gostupid.launcher.together.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app list: found by typing, in the order you choose, and each app can be hidden or put on the home screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AppListTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val apps = listOf(
        AppInfo("WhatsApp", "com.whatsapp", installed = now - 400 * day, size = 120_000_000, opened = now - 2 * 3_600_000),
        AppInfo("Bank", "com.bank", installed = now - 3 * day, size = 45_000_000),
        AppInfo("Google Maps", "com.google.maps", installed = now - 900 * day, size = 1_300_000_000, opened = now - 5 * day),
        AppInfo("Authenticator", "com.auth", installed = now - 30 * day, size = 400_000, opened = now - 10 * 60_000),
    )

    @Test
    fun theOrderYouChoose() {
        assertEquals(listOf("Authenticator", "Bank", "Google Maps", "WhatsApp"), arrange(apps, Sort.Name).map { it.label })
        assertEquals(listOf("Authenticator", "WhatsApp", "Google Maps", "Bank"), arrange(apps, Sort.Recent).map { it.label })
        assertEquals(listOf("Bank", "Authenticator", "WhatsApp", "Google Maps"), arrange(apps, Sort.Newest).map { it.label })
        assertEquals(listOf("Google Maps", "WhatsApp", "Bank", "Authenticator"), arrange(apps, Sort.Size).map { it.label })
        assertEquals(Sort.Name, Sort.Size.next())
    }

    @Test
    fun typingNarrowsIt() {
        assertEquals(listOf("Google Maps"), arrange(apps, Sort.Name, "map").map { it.label })
        // The start of a word comes before a match in the middle of one.
        assertEquals(listOf("Authenticator", "Bank", "WhatsApp"), arrange(apps, Sort.Name, "a").map { it.label }.filter { it != "Google Maps" })
        assertEquals("Authenticator", arrange(apps, Sort.Size, "a").first().label)
        assertTrue(arrange(apps, Sort.Name, "zzz").isEmpty())
    }

    @Test
    fun hiddenAppsAreLeftOutUntilAskedFor() {
        val hidden = setOf("com.bank")
        assertEquals(listOf("Authenticator", "Google Maps", "WhatsApp"), arrange(apps, Sort.Name, hidden = hidden).map { it.label })
        assertEquals(listOf("Bank"), arrange(apps, Sort.Name, hidden = hidden, onlyHidden = true).map { it.label })
    }

    @Test
    fun whatItSaysBesideAnApp() {
        assertEquals("", beside(apps[0], Sort.Name, now))
        assertEquals("2h", beside(apps[0], Sort.Recent, now))
        assertEquals("", beside(apps[1], Sort.Recent, now))
        assertEquals("120 MB", beside(apps[0], Sort.Size, now))
        assertEquals("1.3 GB", beside(apps[2], Sort.Size, now))
        assertEquals("<1 MB", beside(apps[3], Sort.Size, now))
    }

    @Test
    fun theHomeScreenHoldsOnlySoMany() {
        val room = AppShelf.HOME_MAX - Product.words.size
        repeat(room) { assertTrue(AppShelf.setAppOnHome(context, "app.$it", true)) }
        assertFalse("full", AppShelf.setAppOnHome(context, "one.more", true))
        // Taking a tool off makes room, and then it can't come back until something else goes.
        assertTrue(AppShelf.setWordOnHome(context, Word.Music, false))
        assertFalse(Word.Music in AppShelf.homeWords(context))
        assertTrue(AppShelf.setAppOnHome(context, "one.more", true))
        assertFalse(AppShelf.setWordOnHome(context, Word.Music, true))
        assertTrue(AppShelf.setAppOnHome(context, "app.0", false))
        assertTrue(AppShelf.setWordOnHome(context, Word.Music, true))
        assertEquals(Product.words, AppShelf.homeWords(context))
    }

    @Test
    fun hidingTakesAnAppOffHomeToo() {
        AppShelf.setAppOnHome(context, "com.bank", true)
        AppShelf.setHidden(context, "com.bank", true)
        assertTrue(AppShelf.homeApps(context).isEmpty())
        assertEquals(setOf("com.bank"), AppShelf.hidden(context))
        AppShelf.setHidden(context, "com.bank", false)
        assertTrue(AppShelf.hidden(context).isEmpty())
    }

    private var opened: Screen? = null
    private fun show() = compose.setContent { GoTheme { MoreTools(onClose = {}, open = { opened = it }, apps = apps) } }

    @Test
    fun theListFindsAndSorts() {
        show()
        compose.onNodeWithText("whatsapp").assertExists()
        compose.onNodeWithText("settings").assertExists()
        compose.onNodeWithTag("find").performTextInput("ban")
        compose.onNodeWithText("bank").assertExists()
        compose.onAllNodesWithText("whatsapp").assertCountEquals(0)
        compose.onAllNodesWithText("settings").assertCountEquals(0)
        compose.onNodeWithText("A–Z").performClick()
        compose.onNodeWithText("RECENT").assertExists()
        assertEquals(Sort.Recent, AppShelf.sort(context))
    }

    @Test
    fun anAppGoesOnTheHomeScreen() {
        show()
        compose.onNodeWithTag("app-com.whatsapp").performTouchInput { swipeLeft() }
        compose.onNodeWithText("+ HOME").performClick()
        assertEquals(listOf("com.whatsapp"), AppShelf.homeApps(context))
        // Now it offers to take it off again.
        compose.onNodeWithTag("app-com.whatsapp").performTouchInput { longClick() }
        compose.onNodeWithText("− HOME").assertExists()
    }

    @Test
    fun anAppIsHiddenAndShownAgain() {
        show()
        compose.onNodeWithTag("app-com.bank").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("app-hide").performClick()
        compose.onAllNodesWithText("bank").assertCountEquals(0)
        compose.onNodeWithText("HIDDEN  1").performClick()
        compose.onNodeWithText("bank").assertExists()
        compose.onAllNodesWithText("whatsapp").assertCountEquals(0)
        compose.onNodeWithTag("app-com.bank").performTouchInput { swipeLeft() }
        compose.onNodeWithText("SHOW").performClick()
        assertTrue(AppShelf.hidden(context).isEmpty())
    }

    @Test
    fun aToolTakenOffHomeIsFoundHere() {
        AppShelf.setWordOnHome(context, Word.Music, false)
        show()
        compose.onNodeWithText("music").assertExists()
        compose.onNodeWithText("music").performTouchInput { longClick() }
        compose.onNodeWithTag("word-home").performClick()
        assertTrue(Word.Music in AppShelf.homeWords(context))
        compose.onAllNodesWithText("music").assertCountEquals(0)
    }

    @Test
    fun howItLooks() {
        AppShelf.setSort(context, Sort.Size)
        AppShelf.setHidden(context, "com.auth", true)
        show()
        compose.onNodeWithTag("app-com.whatsapp").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureRoboImage("screenshots/38-app-list.png")
    }
}
