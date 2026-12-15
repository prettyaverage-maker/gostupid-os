package com.gostupid.launcher.apps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.messages.Archive
import com.gostupid.launcher.messages.Conversation
import com.gostupid.launcher.messages.Inbox
import com.gostupid.launcher.messages.findConversations
import com.gostupid.launcher.messages.sortAway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Finding a conversation: by who it is with or by what was said last, whatever the case, in memory only. */
class FindingConversationsTest {
    private val now = 1_800_000_000_000L
    private val all = listOf(
        Conversation(1, "+61400000001", "Running ten late, save me a seat", now, 1, false, "SMS") to "Maya Okafor",
        Conversation(2, "chat:org.telegram.messenger|7", "Sent you the photos from Saturday", now - 60_000, 1, false, "Telegram") to "Toni McNally",
        Conversation(3, "+61400000003", "Call when you land", now - 120_000, 0, false, "SMS") to "Dad",
        Conversation(4, "+61400000004", "Café at noon?", now - 180_000, 0, true, "SMS") to "Zoë Martin",
    )
    private fun find(query: String) = findConversations(all, query).map { it.first.threadId }

    @Test
    fun byWhoItIsWithOrByWhatWasSaidLast() {
        assertEquals(listOf(1L), find("maya"))
        assertEquals(listOf(2L), find("photos"))
        assertEquals(listOf(1L, 3L), find("la"))
        assertEquals(listOf(3L), find("when you"))
        // Where a conversation is kept is not what it says or who it is with.
        assertEquals(emptyList<Long>(), find("telegram"))
    }

    @Test
    fun whateverTheCaseAndWithTheSpaceAroundItIgnored() {
        assertEquals(listOf(3L), find("DAD"))
        assertEquals(listOf(1L), find("  Okafor "))
        assertEquals(listOf(4L), find("ZOË"))
        assertEquals(listOf(4L), find("café"))
    }

    @Test
    fun withNothingAskedEverythingIsThereInItsOrder() {
        assertEquals(listOf(1L, 2L, 3L, 4L), find(""))
        assertEquals(listOf(1L, 2L, 3L, 4L), find("   "))
        assertEquals(emptyList<Long>(), find("xyz"))
    }
}

/** The inbox: ten at a time, and a sideways swipe to put a conversation away or delete it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class InboxTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = 1_800_000_000_000L
    private fun conversation(i: Int, unread: Int = 0) = Conversation(i.toLong(), "+6140000000$i", "message $i", now - i * 60_000L, unread, false) to "Person $i"
    private val fourteen = (1..14).map { conversation(it) }

    private lateinit var focus: FocusManager
    private var putAway = mutableListOf<Long>()
    private var deleted = mutableListOf<Long>()
    private var opened = mutableListOf<Long>()

    private fun show(conversations: List<Pair<Conversation, String>> = fourteen, archived: Int = 0) = compose.setContent {
        GoTheme {
            focus = LocalFocusManager.current
            Box(Modifier.fillMaxSize()) {
                Inbox(
                    conversations, onOpen = { opened += it.threadId }, onNew = {}, archived = archived,
                    onPutAway = { putAway += it.threadId }, onDelete = { deleted += it.threadId },
                )
            }
        }
    }

    @Test
    fun onlyTheLatestTenUntilAskedForMore() {
        show()
        compose.onNodeWithText("Person 1").assertExists()
        compose.onNodeWithText("Person 10").assertExists()
        compose.onAllNodesWithText("Person 11").assertCountEquals(0)
        compose.onNodeWithTag("show-more").assertExists()
        compose.onNodeWithText("SHOW MORE  4").performClick()
        compose.onAllNodesWithTag("show-more").assertCountEquals(0)
    }

    @Test
    fun tenOrFewerNeedNoMore() {
        show(fourteen.take(10))
        compose.onAllNodesWithTag("show-more").assertCountEquals(0)
        compose.onAllNodesWithTag("archived").assertCountEquals(0)
    }

    @Test
    fun aSwipePutsAConversationAway() {
        show()
        compose.onNodeWithTag("conversation-2").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("put-away").assertExists()
        assertTrue("swiping does nothing by itself", putAway.isEmpty() && opened.isEmpty())
        compose.onNodeWithTag("put-away").performClick()
        assertEquals(listOf(2L), putAway)
        compose.onAllNodesWithTag("put-away").assertCountEquals(0)
    }

    @Test
    fun deletingAsksOnceMore() {
        show()
        compose.onNodeWithTag("conversation-3").performTouchInput { swipeRight() }
        compose.onNodeWithTag("delete").performClick()
        assertTrue("one tap is not enough to delete", deleted.isEmpty())
        compose.onNodeWithText("Delete it for good?").assertExists()
        compose.onNodeWithTag("delete-sure").performClick()
        assertEquals(listOf(3L), deleted)
    }

    @Test
    fun keepLeavesItAlone() {
        show()
        compose.onNodeWithTag("conversation-3").performTouchInput { longClick() }
        compose.onNodeWithTag("delete").performClick()
        compose.onNodeWithTag("keep").performClick()
        assertTrue(deleted.isEmpty())
        compose.onNodeWithText("Person 3").assertExists()
        compose.onAllNodesWithTag("delete").assertCountEquals(0)
    }

    @Test
    fun swipingBackClosesIt() {
        show()
        compose.onNodeWithTag("conversation-1").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("put-away").assertExists()
        compose.onNodeWithTag("conversation-1").performTouchInput { swipeRight() }
        compose.onAllNodesWithTag("put-away").assertCountEquals(0)
    }

    @Test
    fun whatIsPutAwayIsCounted() {
        show(archived = 3)
        compose.onNodeWithText("ARCHIVED  3").assertExists()
    }

    private fun find(query: String) {
        compose.onNodeWithTag("seek-lens").performClick()
        compose.onNodeWithTag("seek-field").assertIsFocused()
        compose.onNodeWithTag("seek-field").performTextInput(query)
    }

    @Test
    fun theHeaderSaysHowManyAreWaiting() {
        show(fourteen.mapIndexed { i, (c, name) -> c.copy(unread = if (i % 5 == 0) 2 else 0) to name })
        compose.onNodeWithText("MESSAGES").assertExists()
        compose.onNodeWithText("3 WAITING").assertExists()
    }

    @Test
    fun withNothingWaitingTheHeaderSaysSo() {
        show()
        compose.onNodeWithText("NONE WAITING").assertExists()
    }

    @Test
    fun theLensFindsConversationsByNameOrByWhatWasSaid() {
        show()
        // The lens sits by the thumb with NEW MESSAGE beside it; open, the field covers the words.
        compose.onNodeWithTag("new-message").assertExists()
        find("person 1")
        listOf(1, 10, 11, 12, 13, 14).forEach { compose.onNodeWithText("Person $it").assertExists() }
        compose.onAllNodesWithText("Person 2").assertCountEquals(0)
        compose.onAllNodesWithTag("show-more").assertCountEquals(0)
        // By what was said last, whatever its case.
        compose.onNodeWithTag("seek-field").performTextReplacement("MESSAGE 7")
        compose.onNodeWithText("Person 7").assertExists()
        compose.onAllNodesWithText("Person 1").assertCountEquals(0)
        assertTrue("finding opens nothing", opened.isEmpty())
    }

    @Test
    fun whatTheLensFindsComesTenAtATimeWithShowMore() {
        show()
        // Everyone is found, not only the ten on show, and SHOW MORE says how many more were found.
        find("person")
        compose.onNodeWithText("Person 10").assertExists()
        compose.onAllNodesWithText("Person 11").assertCountEquals(0)
        compose.onNodeWithText("SHOW MORE  4").performClick()
        compose.onAllNodesWithTag("show-more").assertCountEquals(0)
    }

    @Test
    fun whenNothingIsFoundItSaysSo() {
        show()
        find("zzz")
        compose.onNodeWithText("No one here by that name.").assertExists()
        compose.onAllNodesWithTag("show-more").assertCountEquals(0)
    }

    @Test
    fun leftEmptyTheLensClosesAndShutItShowsEveryoneAgain() {
        show()
        compose.onNodeWithTag("seek-lens").performClick()
        compose.runOnIdle { focus.clearFocus() }
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        // With something typed, it stays open and keeps finding.
        find("person 3")
        compose.runOnIdle { focus.clearFocus() }
        compose.onNodeWithTag("seek-field").assertExists()
        compose.onAllNodesWithText("Person 4").assertCountEquals(0)
        // Pressing the lens again clears it and closes it: everyone is back, ten at a time.
        compose.onNodeWithTag("seek-close").performClick()
        compose.onAllNodesWithTag("seek-field").assertCountEquals(0)
        compose.onNodeWithText("Person 4").assertExists()
        compose.onNodeWithText("SHOW MORE  4").assertExists()
    }

    @Test
    fun aSwipeStillWorksOnWhatIsFound() {
        show()
        find("person 2")
        compose.onNodeWithTag("conversation-2").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("put-away").performClick()
        assertEquals(listOf(2L), putAway)
    }

    @Test
    fun aNewerMessageBringsAConversationBack() {
        val (c, _) = conversation(5)
        val away = mapOf(c.threadId to c.date)
        assertTrue(Archive.isAway(c, away))
        assertFalse("something newer arrived", Archive.isAway(c.copy(date = c.date + 1), away))
        assertFalse(Archive.isAway(conversation(6).first, away))
        val (live, gone) = sortAway(fourteen, away)
        assertEquals(13, live.size)
        assertEquals(listOf(5L), gone.map { it.first.threadId })
    }

    @Test
    fun whatIsPutAwayIsRemembered() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val (c, _) = conversation(7)
        assertTrue(Archive.load(context).isEmpty())
        Archive.put(context, c)
        assertEquals(mapOf(7L to c.date), Archive.load(context))
        Archive.take(context, 7)
        assertTrue(Archive.load(context).isEmpty())
    }
}
