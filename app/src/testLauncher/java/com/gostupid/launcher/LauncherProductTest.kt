package com.gostupid.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.calendar.Agenda
import com.gostupid.launcher.calendar.Event
import com.gostupid.launcher.calendar.agenda
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.Act
import com.gostupid.launcher.together.Hole
import com.gostupid.launcher.together.HoleOverride
import com.gostupid.launcher.together.HomeData
import com.gostupid.launcher.together.Person
import com.gostupid.launcher.together.TogetherScreen
import com.gostupid.launcher.together.Word
import com.gostupid.launcher.together.holeIsCentred
import com.gostupid.launcher.together.matches
import com.gostupid.launcher.together.perform
import org.junit.After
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
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** GoStupid Launcher: GoStupid's own screens on a Google Android phone that otherwise stays itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LauncherProductTest {
    @get:Rule
    val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val app get() = shadowOf(context as android.app.Application)
    private val maya = Person("Maya Chen", "+61400000001")
    private val status = Status("22:14", "Sun 6 Dec", "", "84%")

    @After fun noOverride() { HoleOverride.hole = null }

    /**
     * The launcher has its own Phone and Messages by choice (2026-12-08), so it declares texts and the
     * call log. What it must still never declare: anything that administers the phone, draws over
     * other apps, watches the screen, installs things, or needs a system signature.
     *
     * Changed 2026-12-08: the user asked for a notification filter and for other chat apps to sit in
     * Messages. Only notification access can do either, so the listener is now declared. It stays
     * inert until the user switches access on in Android's settings, and only Android may connect to it.
     */
    @Test
    fun itDeclaresNothingBeyondItsOwnTools() {
        val own = File("src/launcher/AndroidManifest.xml").readText()
        // The launcher's own manifest holds one thing: the key for Google's map. Nothing else may be added there.
        assertEquals(1, Regex("<(meta-data|uses-permission|activity|service|receiver|provider)\\b").findAll(own).count())
        assertTrue(own.contains("com.google.android.geo.API_KEY"))
        val manifest = File("src/main/AndroidManifest.xml").readText() + own
        listOf(
            "BIND_DEVICE_ADMIN", "BIND_TRUST_AGENT", "BIND_ACCESSIBILITY_SERVICE",
            "WRITE_SECURE_SETTINGS", "MODIFY_PHONE_STATE", "MANAGE_ROLE_HOLDERS", "PROVIDE_TRUST_AGENT", "USE_BIOMETRIC_INTERNAL",
            "SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES", "QUERY_ALL_PACKAGES", "WRITE_CALENDAR", "testOnly",
        ).forEach { assertFalse("$it is in the shared manifest", manifest.contains(it)) }
        // One notification listener, and only the system can bind it: no other app can feed it or read through it.
        val listeners = Regex("<service\\b[^>]*>", RegexOption.DOT_MATCHES_ALL).findAll(manifest).map { it.value }.filter { it.contains("NOTIFICATION_LISTENER") }.toList()
        assertEquals(1, listeners.size)
        assertTrue(listeners.single().contains("android:name=\".notify.GoListener\""))
        assertTrue(listeners.single().contains("android:permission=\"android.permission.BIND_NOTIFICATION_LISTENER_SERVICE\""))
        // What it reads from notifications is never sent anywhere: the notify package has no network code.
        File("src/main/java/com/gostupid/launcher/notify").listFiles()!!.forEach { f ->
            val code = f.readText()
            listOf("java.net.", "HttpURLConnection", "okhttp", "Socket(").forEach { assertFalse("${f.name} uses $it", code.contains(it)) }
        }
        // Everything it asks for at run time is declared, and the calendar is read, never written.
        Product.permissions.forEach { assertTrue(it, manifest.contains(it.substringAfterLast('.'))) }
        assertFalse(Product.WHOLE_PHONE)
    }

    /**
     * The launcher has no lock screen of its own, so it must never be allowed to show over a locked
     * phone. 0.36.0 to 0.40.0 did: set as the home app, GoStupid opened without unlocking.
     */
    @Test
    fun itNeverShowsOverALockedPhone() {
        assertFalse(Product.WHOLE_PHONE)
        val activity = File("src/main/java/com/gostupid/launcher/MainActivity.kt").readText()
        assertTrue(activity.contains("setShowWhenLocked(Product.WHOLE_PHONE)"))
        assertFalse(activity.contains("setShowWhenLocked(true)"))
        // In the manifest only an incoming call and a ringing alarm may show over the lock.
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val over = Regex("android:name=\"([^\"]+)\"[^>]*?android:showWhenLocked=\"true\"", RegexOption.DOT_MATCHES_ALL).findAll(manifest).map { it.groupValues[1] }.toList()
        assertEquals(listOf(".phone.InCallActivity", ".clock.RingActivity"), over)
        // And GoStupid's own lock screen is never armed: the phone's lock is the only one.
        val app = File("src/main/java/com/gostupid/launcher/GoStupidApp.kt").readText()
        assertTrue(app.contains("if (!Product.WHOLE_PHONE) return"))
        assertFalse(com.gostupid.launcher.lock.LockState.locked)
    }

    /**
     * "This week" on home counts pick-ups. The launcher has no lock of its own, so a pick-up is Android
     * saying the phone was unlocked, heard while the launcher runs. Nothing is declared for it.
     */
    @Test
    fun aPickUpIsThePhoneBeingUnlocked() {
        val pickups = com.gostupid.launcher.system.Pickups
        assertTrue(pickups.all(context).isEmpty())
        context.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(1, pickups.all(context).size)
        assertEquals(1, pickups.week(context).total)
        val manifest = File("src/main/AndroidManifest.xml").readText() + File("src/launcher/AndroidManifest.xml").readText()
        listOf("USER_PRESENT", "PACKAGE_USAGE_STATS").forEach { assertFalse("$it is declared", manifest.contains(it)) }
    }

    /**
     * Nothing listens to call audio: showing who is talking would need it, and the user has not said yes.
     * Neither the shared manifest nor the launcher's own holds RECORD_AUDIO or MODIFY_AUDIO_SETTINGS
     * today, and the launcher as it is built asks for neither. This fails the day that changes.
     */
    @Test
    fun nothingListensToACall() {
        val hearing = listOf("RECORD_AUDIO", "MODIFY_AUDIO_SETTINGS", "CAPTURE_AUDIO_OUTPUT")
        listOf("src/main/AndroidManifest.xml", "src/launcher/AndroidManifest.xml").forEach { path ->
            val manifest = File(path).readText()
            hearing.forEach { assertEquals("$it in $path", 0, Regex(it).findAll(manifest).count()) }
        }
        val asked = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        assertTrue("the built app's permissions can be read", asked.contains("android.permission.CALL_PHONE"))
        hearing.forEach { name -> assertTrue("the launcher asks for $name", asked.none { it.endsWith(name) }) }
    }

    /**
     * A call may show over the lock; nothing it opens may, least of all here, where GoStupid has no lock of
     * its own. With the phone locked an incoming call does not offer TEXT INSTEAD, and adding a call waits
     * until Android has unlocked the phone.
     */
    @Test
    fun aCallOpensNothingOverALockedPhone() {
        var texted = 0
        compose.setContent {
            GoTheme {
                com.gostupid.launcher.phone.CallScreen(
                    "Maya Chen", "INCOMING CALL", incoming = true, ended = false, status = status, locked = true,
                    fields = listOf(com.gostupid.launcher.paper.Field("number", maya.number)), onText = { texted++ },
                )
            }
        }
        compose.onNodeWithText("Maya Chen").assertExists()
        compose.onNodeWithText("DECLINE").assertExists()
        compose.onNodeWithTag("answer").assertExists()
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("TEXT INSTEAD")).fetchSemanticsNodes().size)
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/05-call-incoming-locked.png")
        assertEquals(0, texted)

        // ADD opens GoStupid's keypad. Locked, it does not open: Android is asked to unlock, and it opens once it has.
        val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        val keyguard = shadowOf(activity.getSystemService(android.app.KeyguardManager::class.java))
        var opened = 0
        keyguard.setKeyguardLocked(true)
        com.gostupid.launcher.phone.whenUnlocked(activity) { opened++ }
        assertEquals(0, opened)
        keyguard.setKeyguardLocked(false)
        assertEquals(1, opened)

        // Unlocked, TEXT INSTEAD opens a message to the caller in GoStupid's own Messages with nothing written.
        val draft = com.gostupid.launcher.phone.draftIntent(context, maya.number)
        assertEquals(MainActivity::class.java.name, draft.component?.className)
        assertEquals(maya.number, draft.getStringExtra(com.gostupid.launcher.messages.EXTRA_ADDRESS))
        // A build that left texts to the phone's own app would hand it the number with an empty message.
        val handed = com.gostupid.launcher.phone.draftIntent(context, maya.number, own = false)
        assertEquals(Intent.ACTION_SENDTO, handed.action)
        assertEquals(maya.number, handed.data?.schemeSpecificPart)
        assertEquals("", handed.getStringExtra("sms_body"))
    }

    @Test
    fun itsOwnScreensAndThePhonesApps() {
        assertEquals(listOf("phone", "messages", "calendar", "mail", "wallet", "camera", "notes", "maps", "music"), Product.words.map { it.label })
        // Phone, messages, calendar and the rest are GoStupid's own screens. Mail and the wallet are the phone's apps.
        listOf(Word.Phone, Word.Messages, Word.Calendar, Word.Camera, Word.Notes, Word.Maps, Word.Music).forEach { assertNull(it.label, Product.handoff(context, it)) }
        assertTrue(Product.handoff(context, Word.Mail)?.selector?.hasCategory(Intent.CATEGORY_APP_EMAIL) == true)
        assertTrue(Product.OWN_CALLS); assertTrue(Product.OWN_TEXTS)
        // The say-it line knows the launcher's words.
        assertEquals(Word.Wallet, matches("wal", emptyList()).first().word)
        assertEquals(Word.Calendar, matches("cale", emptyList()).first().word)
        // A text is still only ever written for you to send, in GoStupid's own Messages.
        val done = perform(context, Act.Text(maya, "Running late"))
        assertEquals(Word.Messages, done.open)
        assertNull("nothing was handed to another app", app.nextStartedActivity)
        // The hand-offs a build without its own Phone or Messages would use still say the right thing.
        assertEquals("+61400000001", Handoff.dial("+61400000001").data?.schemeSpecificPart)
        assertEquals("Running late", Handoff.text("+61400000001", "Running late").getStringExtra("sms_body"))
        assertNotNull(Handoff.messaging(context))
    }

    @Test
    fun home() {
        compose.setContent { GoTheme { TogetherScreen(status = status, data = HomeData(people = listOf(maya))) } }
        compose.mainClock.advanceTimeBy(900)
        Product.words.forEach { compose.onNodeWithText(it.label).assertExists() }
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/01-home.png")
        // Mail opens the phone's mail app rather than a GoStupid screen.
        compose.onNodeWithText("mail").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertTrue(app.nextStartedActivity?.selector?.hasCategory(Intent.CATEGORY_APP_EMAIL) == true)
    }

    /**
     * A camera hole in the middle of the top edge (the Phone (4a)) instead of the corner: the clock and
     * battery sit either side of it and the say-it line is centred under it, with the full width to type in.
     */
    @Test
    fun aCameraHoleInTheMiddle() {
        // 412dp wide at 3x: the middle is x = 618.
        assertTrue(holeIsCentred(Hole(Offset(618f, 60f), 30f), 1236f))
        assertTrue(holeIsCentred(Hole(Offset(560f, 60f), 30f), 1236f))
        assertFalse("the Phone (1)'s corner hole", holeIsCentred(Hole(Offset(92f, 83f), 26f), 1236f))
        assertFalse(holeIsCentred(Hole(Offset(1140f, 83f), 26f), 1236f))

        HoleOverride.hole = Hole(Offset(618f, 66f), 30f)
        compose.setContent { GoTheme { TogetherScreen(status = status, data = HomeData(people = listOf(maya))) } }
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithTag("clock").assertTextEquals("22:14")
        // The line is below the hole, not beside it, and spans the screen.
        val line = compose.onNodeWithTag("say-it").fetchSemanticsNode().boundsInRoot
        assertTrue("under the hole", line.top > 66f + 30f)
        assertTrue("the whole width", line.width > 1000f)
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/02-centre-hole.png")
        compose.onNodeWithTag("say-it").performTextInput("ring maya")
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/03-centre-hole-typing.png")
        // A tool opens under the same top line, its name centred.
        compose.onNodeWithTag("say-it").performTextInput("")
        HoleOverride.hole = null
    }

    @Test
    fun calendar() {
        val zone = TimeZone.getTimeZone("Australia/Sydney")
        fun at(day: Int, h: Int, m: Int = 0) = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis
        fun allDay(day: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, Calendar.DECEMBER, day) }.timeInMillis
        val now = at(8, 10, 30)
        val events = listOf(
            Event(1, "Standup", at(8, 9), at(8, 9, 15)),                                   // already over
            Event(2, "Dentist", at(8, 14), at(8, 14, 45), place = "Level 2, 80 Pitt St"),
            Event(3, "Rego due", allDay(8), allDay(9), allDay = true),
            Event(4, "Dinner with Maya", at(9, 19), at(9, 21), place = "The Loft", calendar = "Personal"),
            Event(5, "Flight to Melbourne", at(12, 6, 40), at(12, 8, 15)),
            Event(6, "Next year", at(8, 9) + 40L * 24 * 3_600_000, at(8, 10) + 40L * 24 * 3_600_000),
        )
        val days = agenda(events, now, zone, locale = Locale.ENGLISH)
        assertEquals(listOf("TODAY · TUE 8 DEC", "TOMORROW · WED 9 DEC", "SAT 12 DEC"), days.map { it.label })
        // Today: the all-day thing first, then what's still to come. The meeting that's over is gone.
        assertEquals(listOf("Rego due", "Dentist"), days[0].events.map { it.title })
        assertEquals(listOf("Dinner with Maya"), days[1].events.map { it.title })
        assertEquals("14:00 – 14:45", com.gostupid.launcher.calendar.whenLabel(events[1], zone))
        assertEquals("ALL DAY", com.gostupid.launcher.calendar.whenLabel(events[2], zone))
        assertEquals("Dentist", com.gostupid.launcher.calendar.nextUp(events, now)?.title)
        // An empty today still says so.
        assertEquals(listOf("TODAY · TUE 8 DEC"), agenda(emptyList(), now, zone, locale = Locale.ENGLISH).map { it.label })
        assertTrue(agenda(emptyList(), now, zone).single().events.isEmpty())

        compose.setContent { GoTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { Agenda(days) } } }
        compose.onNodeWithTag("event-Dinner with Maya").performClick()
        compose.onNodeWithText("CHANGE IT →").assertExists()
        compose.onNodeWithTag("new-event").assertExists()
        compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/launcher/04-calendar.png")
    }

    /** Push up on home: every app on the phone, the phone's own settings, and any tool taken off home. */
    @Test
    fun theAppListReachesThePhonesSettingsAndApps() {
        val shelf = com.gostupid.launcher.apps.AppShelf
        shelf.setWordOnHome(context, Word.Wallet, false)
        compose.setContent {
            GoTheme {
                com.gostupid.launcher.apps.MoreTools(onClose = {}, open = {}, apps = listOf(
                    com.gostupid.launcher.apps.AppInfo("WhatsApp", "com.whatsapp"), com.gostupid.launcher.apps.AppInfo("Telegram", "org.telegram.messenger"),
                ))
            }
        }
        compose.onNodeWithText("phone settings").assertExists()
        compose.onNodeWithText("wallet").assertExists()
        compose.onNodeWithText("telegram").assertExists()
        compose.onNodeWithText("phone settings").performClick()
        val started = shadowOf(context as android.app.Application).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_SETTINGS, started.action)
    }

    /** The launcher's settings are about the launcher. Everything about the phone itself is one row: the phone's own settings. */
    @Test
    fun itsSettingsAreAboutTheLauncherNotThePhone() {
        compose.setContent { GoTheme { SettingsScreen(status = Status("22:30", "Tuesday, December 8", "5G", "71%"), open = {}, onBack = {}) } }
        // Section headings are written in capitals.
        fun headings(name: String) = compose.onAllNodes(androidx.compose.ui.test.hasText(name.uppercase())).fetchSemanticsNodes().size
        listOf("Home screen", "Status bar", "Notifications", "Say it", "Keyboard", "Launcher").forEach { assertEquals(it, 1, headings(it)) }
        listOf("Connectivity", "Network", "Unlock", "Display & Sound", "Security", "Phone", "System", "Data & Storage").forEach { assertEquals(it, 0, headings(it)) }
        // (The keyboard row says ANDROID for the phone's own keyboard, so that word is checked by its row instead.)
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("All of Android's settings", substring = true)).fetchSemanticsNodes().size)
        listOf("Wi-Fi", "Bluetooth", "Mobile Network", "Display & Brightness", "Sound & Haptics", "Free space").forEach {
            assertEquals("no $it row", 0, compose.onAllNodes(androidx.compose.ui.test.hasText(it), useUnmergedTree = true).fetchSemanticsNodes().size)
        }
        compose.onNodeWithText("Phone settings").assertExists()
        compose.onNodeWithText("Home app").assertExists()
    }

    /** Hidden by default; one tap keeps the phone's own bar instead, and it is remembered. */
    @Test
    fun theStatusBarIsYoursToChoose() {
        val bars = com.gostupid.launcher.system.Bars
        assertFalse(bars.phones(context))
        compose.setContent { GoTheme { SettingsScreen(status = Status("22:30", "Tuesday, December 8", "5G", "71%"), open = {}, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasText("GoStupid shows its own clock", substring = true)).assertExists()
        compose.onNodeWithText("Status bar", useUnmergedTree = true).performClick()
        assertTrue(bars.phones(context))
        compose.onNode(androidx.compose.ui.test.hasText("The phone's own bar stays", substring = true)).assertExists()
    }

    /** While the phone's own status bar is on screen, GoStupid doesn't draw a second clock underneath it. */
    @Test
    fun underThePhonesBarThereIsNoSecondClock() {
        compose.setContent {
            GoTheme {
                androidx.compose.runtime.CompositionLocalProvider(com.gostupid.launcher.system.LocalPhoneBars provides true) {
                    TogetherScreen(status = Status("22:30", "Tuesday, December 8", "5G", "71%"), data = HomeData())
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasTestTag("clock")).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("22:30", substring = true)).fetchSemanticsNodes().size)
        compose.onNodeWithTag("say-it").assertExists()
    }
}
