package com.gostupid.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.Act
import com.gostupid.launcher.together.HomeData
import com.gostupid.launcher.together.Person
import com.gostupid.launcher.together.TogetherScreen
import com.gostupid.launcher.together.Word
import com.gostupid.launcher.together.matches
import com.gostupid.launcher.together.perform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** GoStupid Launcher: a home screen over the phone's own apps, asking for nothing it shouldn't. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LauncherProductTest {
    @get:Rule
    val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val app get() = shadowOf(context as android.app.Application)
    private val maya = Person("Maya Chen", "+61400000001")

    /**
     * What got the first launcher build blocked: it declared everything the OS does. The launcher's
     * manifest is src/main alone, and src/main must never grow any of this back.
     */
    @Test
    fun itDeclaresNothingThePhoneShouldWorryAbout() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse("the launcher has no manifest of its own to add things in", File("src/launcher/AndroidManifest.xml").exists())
        listOf(
            "READ_SMS", "RECEIVE_SMS", "SEND_SMS", "RECEIVE_MMS", "RECEIVE_WAP_PUSH", "READ_CALL_LOG", "WRITE_CALL_LOG", "CALL_PHONE",
            "ANSWER_PHONE_CALLS", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "WRITE_CONTACTS", "BIND_DEVICE_ADMIN", "BIND_TRUST_AGENT",
            "BIND_INCALL_SERVICE", "BIND_NOTIFICATION_LISTENER_SERVICE", "BIND_ACCESSIBILITY_SERVICE", "WRITE_SECURE_SETTINGS",
            "MODIFY_PHONE_STATE", "MANAGE_ROLE_HOLDERS", "PROVIDE_TRUST_AGENT", "SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES", "testOnly",
        ).forEach { assertFalse("$it is in the shared manifest", manifest.contains(it)) }
        // And it only asks at run time for what its own tools use.
        assertTrue(Product.permissions.none { it.contains("SMS") || it.contains("CALL") || it.contains("PHONE") })
        assertFalse(Product.WHOLE_PHONE)
    }

    @Test
    fun theHomeScreenReachesThePhonesOwnApps() {
        assertEquals(listOf("phone", "messages", "mail", "wallet", "camera", "notes", "maps", "music"), Product.words.map { it.label })
        // Phone, messages and mail hand off; GoStupid's own tools don't.
        assertEquals(Intent.ACTION_DIAL, Product.handoff(context, Word.Phone)?.action)
        assertNotNull(Product.handoff(context, Word.Messages))
        assertTrue(Product.handoff(context, Word.Mail)?.selector?.hasCategory(Intent.CATEGORY_APP_EMAIL) == true)
        listOf(Word.Camera, Word.Notes, Word.Maps, Word.Music).forEach { assertNull(Product.handoff(context, it)) }
        // The say-it line knows the new words.
        assertEquals(Word.Wallet, matches("wal", emptyList()).first().word)
        assertEquals(Word.Mail, matches("email", emptyList()).first().word)
    }

    @Test
    fun callsAndTextsOpenThePhonesAppsWithTheDetailsFilledIn() {
        // "ring maya": the dialler with her number in it. Nobody is rung by the launcher.
        perform(context, Act.Call(maya))
        val dial = app.nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, dial.action)
        assertEquals("tel", dial.data?.scheme); assertEquals("+61400000001", dial.data?.schemeSpecificPart)
        // "tell maya running late": the messaging app with the words written. Nothing is sent.
        val done = perform(context, Act.Text(maya, "Running late"))
        val text = app.nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, text.action)
        assertEquals("smsto", text.data?.scheme); assertEquals("+61400000001", text.data?.schemeSpecificPart)
        assertEquals("Running late", text.getStringExtra("sms_body"))
        assertNull("no GoStupid tool opens for it", done.open)
        assertEquals("sms_body", Handoff.text("1", "x").extras?.keySet()?.single())
    }

    @Test
    fun home() {
        compose.setContent { GoTheme { TogetherScreen(status = Status("22:14", "Sun 6 Dec", "", "84%"), data = HomeData(people = listOf(maya))) } }
        compose.mainClock.advanceTimeBy(900)
        // Its tools are the chips: the phone's own apps among GoStupid's, then the way to everything else.
        assertEquals(Product.words.map { it.label } + "more", com.gostupid.launcher.together.chipRow("", emptyList(), Product.words, HomeData()).map { it.label })
        compose.onNodeWithTag("chip-phone").assertExists()
        compose.onNodeWithText("Nothing new").assertExists()
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/01-home.png")
        // Mail opens the phone's mail app rather than a GoStupid screen.
        compose.onNodeWithTag("chip-mail").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertTrue(app.nextStartedActivity?.selector?.hasCategory(Intent.CATEGORY_APP_EMAIL) == true)
        // Typing still finds its own tools.
        compose.onNodeWithTag("say-it").performTextInput("not")
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithTag("answer").assertTextEquals("notes")
    }
}
