package com.gostupid.launcher.apps

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.messages.chatConversations
import com.gostupid.launcher.messages.chatMessages
import com.gostupid.launcher.notify.Chat
import com.gostupid.launcher.notify.ChatMessage
import com.gostupid.launcher.notify.Chats
import com.gostupid.launcher.notify.Filter
import com.gostupid.launcher.notify.Held
import com.gostupid.launcher.notify.HeldList
import com.gostupid.launcher.notify.HeldNotice
import com.gostupid.launcher.notify.Verdict
import com.gostupid.launcher.notify.mergeChat
import com.gostupid.launcher.notify.readChat
import com.gostupid.launcher.notify.verdict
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

/** The notification filter, and other messaging apps' conversations in Messages. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class NotifyTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = 1_800_000_000_000L
    private val self = "com.gostupid.launcher"

    private fun decide(app: String, on: Boolean = true, through: Set<String> = setOf("com.bank"), category: String? = null, ongoing: Boolean = false, clearable: Boolean = true) =
        verdict(on, app, self, through, category, ongoing, clearable)

    @Test
    fun onlyWhatCanWaitIsHeld() {
        assertEquals(Verdict.Hold, decide("com.shop"))
        assertEquals("an app you let through", Verdict.Through, decide("com.bank"))
        assertEquals("GoStupid's own", Verdict.Through, decide(self))
        assertEquals("the phone's own", Verdict.Through, decide("android"))
        assertEquals("a call", Verdict.Through, decide("com.shop", category = Notification.CATEGORY_CALL))
        assertEquals("an alarm", Verdict.Through, decide("com.shop", category = Notification.CATEGORY_ALARM))
        assertEquals("directions", Verdict.Through, decide("com.shop", category = Notification.CATEGORY_NAVIGATION))
        assertEquals("music playing", Verdict.Through, decide("com.shop", ongoing = true))
        assertEquals("something that can't be dismissed", Verdict.Through, decide("com.shop", clearable = false))
        assertEquals("a promotion", Verdict.Hold, decide("com.shop", category = Notification.CATEGORY_PROMO))
    }

    @Test
    fun withTheFilterOffEverythingGetsThrough() {
        assertEquals(Verdict.Through, decide("com.shop", on = false))
        assertFalse("off until you turn it on", Filter.on(context))
    }

    private fun messaging(title: String?, vararg messages: Triple<String?, String, Long>, group: Boolean = false, reply: PendingIntent? = null): Notification {
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Me").build())
        if (title != null) style.setConversationTitle(title)
        style.setGroupConversation(group)
        messages.forEach { (who, text, time) -> style.addMessage(text, time, who?.let { Person.Builder().setName(it).build() }) }
        val builder = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setStyle(style)
            .setContentTitle(title ?: messages.last().first).setCategory(NotificationCompat.CATEGORY_MESSAGE).setShortcutId("jid-1")
        if (reply != null) builder.addAction(
            NotificationCompat.Action.Builder(0, "Reply", reply).addRemoteInput(RemoteInput.Builder("reply_text").setLabel("Reply").build()).build(),
        )
        return builder.build()
    }

    @Test
    fun aMessageNotificationBecomesAConversation() {
        val chat = readChat("com.whatsapp", "WhatsApp", messaging(null, Triple("Maya", "Are you coming?", now), Triple(null, "On my way", now + 1000), Triple("Maya", "Great", now + 2000)), "tag", now)!!
        assertEquals("Maya", chat.name)
        assertEquals("com.whatsapp|jid-1", chat.id)
        assertEquals(listOf("Are you coming?", "On my way", "Great"), chat.messages.map { it.text })
        assertEquals(listOf(false, true, false), chat.messages.map { it.fromMe })
        assertTrue(chat.unread)
        assertTrue("never one of the phone's own threads", chat.threadId < 0)
        assertTrue(chat.address.startsWith(Chat.PREFIX))
    }

    @Test
    fun aGroupSaysWhoSpoke() {
        val chat = readChat("org.telegram.messenger", "Telegram", messaging("Family", Triple("Mum", "Dinner Sunday?", now), Triple("Dad", "Yes", now + 1), group = true), null, now)!!
        assertEquals("Family", chat.name)
        assertTrue(chat.group)
        assertEquals(listOf("Mum: Dinner Sunday?", "Dad: Yes"), chatMessages(chat).map { it.body })
    }

    @Test
    fun whatIsNotAMessageIsLeftAlone() {
        val plain = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Backup").setContentText("Backing up").build()
        assertNull(readChat("com.whatsapp", "WhatsApp", plain, null, now))
        val summary = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("WhatsApp").setContentText("3 messages")
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setGroup("g").setGroupSummary(true).build()
        assertNull(readChat("com.whatsapp", "WhatsApp", summary, null, now))
        // An app that calls it a message but carries no conversation: its title and words are enough.
        val bare = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Sam").setContentText("hello")
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).build()
        assertEquals("hello", readChat("com.other", "Other", bare, "t", now)!!.messages.single().text)
    }

    @Test
    fun theSameMessageIsNeverAddedTwice() {
        val first = Chat("a|1", "a", "A", "Maya", false, listOf(ChatMessage("Maya", "hi", now, false)), true)
        // Apps repost the whole conversation each time something new arrives.
        val again = first.copy(messages = first.messages + ChatMessage("Maya", "you there?", now + 5000, false))
        val merged = mergeChat(first.copy(unread = false), again)
        assertEquals(listOf("hi", "you there?"), merged.messages.map { it.text })
        assertTrue(merged.unread)
        // Reposted with nothing new after you've read it: it stays read.
        assertFalse(mergeChat(merged.copy(unread = false), again).unread)
        // Your own reply, already added when you sent it, comes back from the app with its own time.
        val replied = merged.copy(messages = merged.messages + ChatMessage(null, "yes", now + 9000, true), unread = false)
        val echoed = mergeChat(replied, again.copy(messages = again.messages + ChatMessage(null, "yes", now + 9800, true)))
        assertEquals(listOf("hi", "you there?", "yes"), echoed.messages.map { it.text })
        assertFalse(echoed.unread)
    }

    @Test
    fun conversationsSitInTheInboxAndAreForgottenWhenDeleted() {
        val n = messaging(null, Triple("Maya", "Are you coming?", now))
        Chats.take(context, readChat("com.whatsapp", "WhatsApp", n, null, now)!!, n)
        val (row, name) = chatConversations(context).single()
        assertEquals("Maya", name)
        // What was said, and the app it is kept in as its source.
        assertEquals("Are you coming?", row.snippet)
        assertEquals("WhatsApp", row.source)
        assertEquals(1, row.unread)
        Chats.markRead(context, "com.whatsapp|jid-1")
        assertEquals(0, chatConversations(context).single().first.unread)
        // Turned off, they leave Messages; nothing is lost.
        Chats.setOn(context, false)
        assertTrue(chatConversations(context).isEmpty())
        Chats.setOn(context, true)
        Chats.remove(context, "com.whatsapp|jid-1")
        assertTrue(Chats.all(context).isEmpty())
    }

    @Test
    fun aReplyGoesThroughTheAppsOwnNotification() {
        val pending = PendingIntent.getBroadcast(context, 1, Intent("com.whatsapp.REPLY").setPackage(context.packageName), PendingIntent.FLAG_MUTABLE)
        val n = messaging(null, Triple("Maya", "Are you coming?", now), reply = pending)
        val chat = readChat("com.whatsapp", "WhatsApp", n, null, now)!!
        assertFalse("no notification seen yet, so nothing to reply through", Chats.reply(context, chat.id, "too early"))
        Chats.take(context, chat, n)
        assertTrue(Chats.canReply(chat.id))
        assertTrue(Chats.reply(context, chat.id, "On my way"))
        val sent = shadowOf(context as android.app.Application).broadcastIntents.last { it.action == "com.whatsapp.REPLY" }
        assertEquals("On my way", RemoteInput.getResultsFromIntent(sent)?.getCharSequence("reply_text").toString())
        val known = Chats.all(context).single()
        assertEquals("On my way", known.last!!.text)
        assertTrue(known.last!!.fromMe)
        assertFalse(known.unread)
    }

    @Test
    fun theQuietListKeepsWhatWasHeld() {
        Held.add(context, HeldNotice("k1", "com.shop", "Shop", "Sale", "50% off", now))
        Held.add(context, HeldNotice("k2", "com.news", "News", "Headline", "Something happened", now + 1))
        // Posted again with new words: it replaces its earlier self.
        Held.add(context, HeldNotice("k1", "com.shop", "Shop", "Sale", "70% off", now + 2))
        assertEquals(listOf("70% off", "Something happened"), Held.all(context).map { it.text })
        Held.clearApp(context, "com.news")
        assertEquals(listOf("k1"), Held.all(context).map { it.key })
        Held.clearAll(context)
        assertTrue(Held.all(context).isEmpty())
    }

    @Test
    fun theListLetsAnAppThroughOrClearsIt() {
        val held = listOf(HeldNotice("k1", "com.shop", "Shop", "Sale", "50% off", now), HeldNotice("k2", "com.news", "News", "Headline", "Something happened", now + 1))
        var cleared: String? = null
        var through: String? = null
        var filter = 0
        compose.setContent { GoTheme { HeldList(held, on = true, chats = true, through = 2, onClear = { cleared = it.key }, onThrough = { through = it.app }, onFilter = { filter++ }) } }
        compose.onNodeWithText("Sale").assertExists()
        compose.onNodeWithText("FILTER  ON").assertExists()
        compose.onNodeWithText("LET THROUGH  2").assertExists()
        compose.onNodeWithTag("held-k1").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("clear").performClick()
        assertEquals("k1", cleared)
        compose.onNodeWithTag("held-k2").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("let-through").performClick()
        assertEquals("com.news", through)
        compose.onNodeWithTag("filter").performClick()
        assertEquals(1, filter)
        compose.onAllNodesWithTag("clear").assertCountEquals(0)
        assertNotNull(compose.onNodeWithTag("clear-all"))
    }

    /** Stands in for copying a picture out of a notification: remembers what it was asked to keep. */
    private class FakeKeeper : com.gostupid.launcher.notify.MediaKeeper {
        val kept = mutableListOf<String>()
        override fun keep(uri: android.net.Uri, name: String): String? { kept += uri.toString(); return "/kept/$name" }
        override fun keep(bitmap: android.graphics.Bitmap, name: String): String? { kept += "bitmap"; return "/kept/$name" }
    }

    @Test
    fun aPictureInAMessageIsKept() {
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Me").build())
        val maya = Person.Builder().setName("Maya").build()
        style.addMessage(NotificationCompat.MessagingStyle.Message("Look at this", now, maya).setData("image/jpeg", android.net.Uri.parse("content://org.telegram/photo/1")))
        style.addMessage(NotificationCompat.MessagingStyle.Message("", now + 1, maya).setData("image/png", android.net.Uri.parse("content://org.telegram/photo/2")))
        style.addMessage(NotificationCompat.MessagingStyle.Message("a voice note", now + 2, maya).setData("audio/ogg", android.net.Uri.parse("content://org.telegram/voice/3")))
        val n = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setStyle(style).setShortcutId("jid-1").setCategory(NotificationCompat.CATEGORY_MESSAGE).build()
        val keeper = FakeKeeper()
        val chat = readChat("org.telegram.messenger", "Telegram", n, null, now, keeper)!!
        assertEquals(listOf("content://org.telegram/photo/1", "content://org.telegram/photo/2"), keeper.kept)
        assertEquals(3, chat.messages.size)
        assertNotNull(chat.messages[0].image)
        assertEquals("a picture with no words is still a message", "", chat.messages[1].text)
        assertNotNull(chat.messages[1].image)
        assertNull("sound is left in the app", chat.messages[2].image)
        // Without anywhere to keep pictures (a notification being removed), words alone are read.
        assertEquals(listOf("Look at this", "a voice note"), readChat("org.telegram.messenger", "Telegram", n, null, now)!!.messages.map { it.text })
        // In the inbox a picture with no words says so, and the bubble carries the file.
        Chats.take(context, chat.copy(messages = chat.messages.take(2)))
        assertEquals("Photo" to "Telegram", chatConversations(context).single().first.let { it.snippet to it.source })
        assertEquals(chat.messages[1].image, chatMessages(Chats.all(context).single())[1].image)
    }

    @Test
    fun aPictureThatArrivesLateJoinsItsMessage() {
        val first = Chat("a|1", "a", "A", "Maya", false, listOf(ChatMessage("Maya", "Photo", now, false)), true)
        val later = first.copy(messages = listOf(ChatMessage("Maya", "Photo", now, false, image = "/kept/1.jpg")))
        val merged = mergeChat(first, later)
        assertEquals(1, merged.messages.size)
        assertEquals("/kept/1.jpg", merged.messages.single().image)
    }

    @Test
    fun muchMoreOfAConversationIsKept() {
        var chat: Chat? = null
        repeat(520) { i -> chat = mergeChat(chat, Chat("a|1", "a", "A", "Maya", false, listOf(ChatMessage("Maya", "message $i", now + i, false)), true)) }
        assertEquals(500, chat!!.messages.size)
        assertEquals("message 519", chat!!.last!!.text)
    }

    @Test
    fun webAddressesAreFoundInAMessage() {
        val links = com.gostupid.launcher.messages.linksIn("see https://example.com/a?b=1 and www.gostupid.app, or t.me/maya. mail me@example.com")
        assertEquals(listOf("https://example.com/a?b=1", "https://www.gostupid.app", "https://t.me/maya"), links.map { it.second })
        assertEquals("https://example.com/a?b=1", "see https://example.com/a?b=1 and".substring(links[0].first.first, links[0].first.last + 1))
        assertTrue(com.gostupid.launcher.messages.linksIn("no links here. just words").isEmpty())
        val text = com.gostupid.launcher.messages.withLinks("go to example.com now")
        assertEquals("https://example.com", (text.getLinkAnnotations(0, text.length).single().item as androidx.compose.ui.text.LinkAnnotation.Url).url)
    }

    @Test
    fun aConversationShowsItsPictureAndOpensItWhole() {
        val file = java.io.File(Chats.mediaDir(context), "p.jpg")
        file.outputStream().use { android.graphics.Bitmap.createBitmap(40, 30, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
        val messages = listOf(
            com.gostupid.launcher.messages.Message(1, "Look at this https://example.com", now, false, com.gostupid.launcher.messages.Delivery.Received, image = file.path),
        )
        compose.setContent { GoTheme { com.gostupid.launcher.messages.Thread(messages, onSend = {}, onCall = {}, otherWord = "OPEN TELEGRAM") } }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("picture").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("OPEN TELEGRAM").assertExists()
        compose.onNodeWithTag("picture").performClick()
        compose.onNodeWithTag("picture-whole").assertExists()
        compose.onNodeWithTag("picture-whole").performClick()
        compose.onAllNodesWithTag("picture-whole").assertCountEquals(0)
    }
}
