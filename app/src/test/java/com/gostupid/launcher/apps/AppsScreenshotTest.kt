package com.gostupid.launcher.apps

import androidx.compose.material3.MaterialTheme
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.camera.CameraChrome
import com.gostupid.launcher.camera.CameraUi
import com.gostupid.launcher.camera.FlashMode
import com.gostupid.launcher.camera.Lens
import com.gostupid.launcher.camera.ShotMode
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactDetail
import com.gostupid.launcher.contacts.ContactList
import com.gostupid.launcher.contacts.PhoneNumber
import com.gostupid.launcher.messages.Conversation
import com.gostupid.launcher.messages.Delivery
import com.gostupid.launcher.messages.Inbox
import com.gostupid.launcher.messages.Message
import com.gostupid.launcher.messages.Thread
import com.gostupid.launcher.phone.CallKind
import com.gostupid.launcher.phone.CallScreen
import com.gostupid.launcher.phone.Keypad
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.phone.RecentsList
import com.gostupid.launcher.GoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AppsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = System.currentTimeMillis()
    private val hour = 60 * 60 * 1000L

    private fun render(name: String, padded: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(if (padded) Modifier.padding(horizontal = 24.dp, vertical = 16.dp) else Modifier)) {
                    content()
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun keypad() = render("30-phone-keypad") { Keypad("0412 555 019", {}, {}) }

    @Test
    fun recents() = render("31-phone-recents") {
        RecentsList(
            listOf(
                RecentCall("+61412555019", "Toni McNally", CallKind.Incoming, now - hour, 252),
                RecentCall("+61298765432", null, CallKind.Missed, now - 3 * hour, 0),
                RecentCall("+61412000111", "Mum", CallKind.Outgoing, now - 30 * hour, 610),
            ),
            onCall = {},
        )
    }

    @Test
    fun inCall() = render("32-call-active", padded = false) {
        CallScreen("Marcus Vance", "+61 412 555 019", "04:32", incoming = false, ended = false, battery = "84%", speaker = true)
    }

    @Test
    fun incomingCall() = render("33-call-incoming", padded = false) {
        CallScreen("Toni McNally", "+61 412 555 019", "INCOMING CALL", incoming = true, ended = false, battery = "84%")
    }

    private val toni = Contact(1, "Toni McNally", listOf(PhoneNumber("+61 412 555 019", "Mobile"), PhoneNumber("+61 2 9555 0100", "Work")))

    @Test
    fun contacts() = render("34-contacts") {
        ContactList(
            listOf(Contact(2, "Alex Kim", listOf(PhoneNumber("1", "Mobile"))), Contact(3, "Ana Ruiz", listOf(PhoneNumber("1", "Mobile"))),
                Contact(4, "Mum", listOf(PhoneNumber("1", "Mobile"))), toni),
            "", {}, {}, {},
        )
    }

    @Test
    fun contactDetail() = render("35-contact-detail") { ContactDetail(toni, {}, {}, {}) }

    @Test
    fun inbox() = render("36-messages-inbox") {
        Inbox(
            listOf(
                Conversation(1, "+61412555019", "I'd love that! Last night was soooo fun!", now - hour, 2, false) to "Toni McNally",
                Conversation(2, "+61412000111", "How are the piano lessons going?", now - 26 * hour, 0, false) to "Mum",
                Conversation(3, "+61400000000", "See you at 7", now - 5 * 24 * hour, 0, true) to "Alex Kim",
            ),
            {}, {},
        )
    }

    @Test
    fun thread() = render("37-messages-thread") {
        Thread(
            listOf(
                Message(1, "It was so nice to meet you last night :) I'd love to meet again sometime soon. Are you up for grabbing a drink on Tuesday?", now - 2 * hour, true, Delivery.Sent),
                Message(2, "I'd love that! Last night was soooo fun! I'm free Tuesday. Let me know where and when you have in mind", now - hour, false, Delivery.Received),
                Message(3, "The Loft at 7?", now - 10 * 60_000, true, Delivery.Failed),
            ),
            {}, {},
        )
    }

    @Test
    fun zoomLabels() {
        org.junit.Assert.assertEquals("0.6", com.gostupid.launcher.camera.zoomLabel(0.6f))
        org.junit.Assert.assertEquals("1", com.gostupid.launcher.camera.zoomLabel(1f))
        org.junit.Assert.assertEquals("1.4", com.gostupid.launcher.camera.zoomLabel(1.43f))
        org.junit.Assert.assertEquals("5", com.gostupid.launcher.camera.zoomLabel(5f))
    }

    @Test
    fun camera() = render("38-camera", padded = false) {
        CameraChrome(
            ui = CameraUi(Lens.Normal, FlashMode.Off, ShotMode.Still, mono = true, exposure = 0, exposureRange = -4..4,
                rollCount = 12, rollThumb = null, busy = false, countdown = null, secure = false, battery = "84%",
                zoom = 1f, zoomStops = listOf(0.6f, 1f, 2f, 5f)),
            shutterFlash = 0f,
            viewfinder = {
                val bitmap = javaClass.classLoader!!.getResourceAsStream("maps/bg-explore.png").use(BitmapFactory::decodeStream)
                Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
            },
            onFocus = { _, _ -> }, onFlash = {}, onMono = {},
            onShutter = {}, onRoll = {}, onExit = {}, onFlip = {},
        )
    }
}
