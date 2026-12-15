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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.camera.CameraCard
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
import com.gostupid.launcher.phone.PhonePad
import com.gostupid.launcher.phone.dialMatches
import com.gostupid.launcher.phone.RecentCall
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.Status
import com.gostupid.launcher.paper.Field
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

    /** Shows [content] and, given a [name], keeps a picture of it under that name. */
    private fun render(name: String?, padded: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(if (padded) Modifier.padding(horizontal = 24.dp, vertical = 16.dp) else Modifier)) {
                    content()
                }
            }
        }
        if (name != null) shot(name)
    }

    // The first root is the screen itself; a text cursor can add a small popup root of its own.
    private fun shot(name: String) = compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png")

    private val people = listOf(
        Contact(1, "Maya Chen", listOf(PhoneNumber("+61 412 555 019", "Mobile"))),
        Contact(2, "Mum", listOf(PhoneNumber("+61 412 000 111", "Mobile"))),
        Contact(3, "Dad", listOf(PhoneNumber("+61 400 000 002", "Mobile"))),
    )
    private val calls get() = listOf(
        RecentCall("+61412555019", "Maya Chen", CallKind.Missed, now - hour, 0),
        RecentCall("+61400000002", "Dad", CallKind.Outgoing, now - 30 * hour, 610),
        RecentCall("+61298765432", null, CallKind.Incoming, now - 50 * hour, 252),
    )

    /** Phone C, nothing typed: recent calls sit above the pad, the missed one marked. */
    @Test
    fun keypad() = render("30-phone-keypad", padded = false) {
        PhonePad("", {}, dialMatches("", people, calls, now), onCall = {})
    }

    /** Phone C, 6-2 typed: the digits spell Maya, and CALL names who it will ring. */
    @Test
    fun recents() = render("31-phone-recents", padded = false) {
        PhonePad("62", {}, dialMatches("62", people, calls, now), onCall = {})
    }

    private val status = Status("22:14", "Monday, December 14", "5G", "84%")

    /** A call with one person: the card says who and for how long, the room draws them and you, the keys sit by the thumb. */
    @Test
    fun inCall() = render("32-call-active", padded = false) {
        CallScreen(
            "Marcus Vance", "04:32", incoming = false, ended = false, status = status, speaker = true,
            fields = listOf(Field("number", "+61 412 555 019"), Field("line", "Mobile"), Field("started", "22:09")),
        )
    }

    /** Someone is ringing and the phone is unlocked: slide to answer, or decline, or decline and write to them instead. */
    @Test
    fun incomingCall() = render("33-call-incoming", padded = false) {
        CallScreen(
            "Toni McNally", "INCOMING CALL", incoming = true, ended = false, status = status, line = "Mobile", onText = {},
            fields = listOf(Field("number", "+61 412 555 019"), Field("last spoke", "21 days ago")),
        )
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

    private val conversations get() = listOf(
        Conversation(1, "+61412555019", "I'd love that! Last night was soooo fun!", now - hour, 2, false, "SMS") to "Toni McNally",
        Conversation(4, "chat:org.telegram.messenger|9", "Sent you the photos from Saturday", now - 3 * hour, 1, false, "Telegram") to "Maya Chen",
        Conversation(2, "+61412000111", "How are the piano lessons going?", now - 26 * hour, 0, false, "SMS") to "Mum",
        Conversation(3, "+61400000000", "See you at 7", now - 5 * 24 * hour, 0, true, "SMS") to "Alex Kim",
    )

    /** The inbox at rest: how many are waiting at the top, the latest lowest, the lens and NEW MESSAGE by the thumb. */
    @Test
    fun inbox() = render("36-messages-inbox") { Inbox(conversations, {}, {}, archived = 2) }

    /** The lens open with "to" typed: Toni by name, Maya by what she said last. */
    @Test
    fun inboxFinding() {
        render(null) { Inbox(conversations, {}, {}, archived = 2) }
        compose.onNodeWithTag("seek-lens").performClick()
        compose.onNodeWithTag("seek-field").performTextInput("to")
        compose.onNodeWithText("Toni McNally").assertExists()
        compose.onNodeWithText("Maya Chen").assertExists()
        compose.onAllNodesWithText("Mum").assertCountEquals(0)
        shot("36b-messages-find")
    }

    @Test
    fun inboxNothingFound() {
        render(null) { Inbox(conversations, {}, {}, archived = 2) }
        compose.onNodeWithTag("seek-lens").performClick()
        compose.onNodeWithTag("seek-field").performTextInput("zz")
        compose.onNodeWithText("No one here by that name.").assertExists()
        shot("36c-messages-nothing-found")
    }

    @Test
    fun thread() = render("37-messages-thread") {
        Thread(
            listOf(
                Message(1, "It was so nice to meet you last night :) I'd love to meet again sometime soon. Are you up for grabbing a drink on Tuesday?", now - 2 * hour, true, Delivery.Sent),
                Message(2, "I'd love that! Last night was soooo fun! I'm free Tuesday. Let me know where and when you have in mind", now - hour, false, Delivery.Received),
                Message(3, "The Loft at 7?", now - 10 * 60_000, true, Delivery.Failed),
            ),
            {}, {}, name = "Toni McNally",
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

    /** Camera A: the viewfinder in the card, FLASH · zoom stops · MONO, last photo · shutter · FLIP. */
    @Test
    fun cameraCard() = render("39-camera-card", padded = false) {
        CameraCard(
            ui = CameraUi(Lens.Normal, FlashMode.Off, ShotMode.Still, mono = true, exposure = 0, exposureRange = -4..4,
                rollCount = 12, rollThumb = null, busy = false, countdown = null, secure = false, battery = "84%",
                zoom = 1f, zoomStops = listOf(0.6f, 1f, 2f, 5f)),
            shutterFlash = 0f,
            viewfinder = {
                val bitmap = javaClass.classLoader!!.getResourceAsStream("maps/bg-explore.png").use(BitmapFactory::decodeStream)
                Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
            },
            onFocus = { _, _ -> }, onFlash = {}, onMono = {}, onShutter = {}, onRoll = {},
        )
    }
}
