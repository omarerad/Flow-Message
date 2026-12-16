package com.flowmessage.system

import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.ShortcutSelection
import com.flowmessage.data.repository.ShortcutMessageActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppShortcutManagerTest {
    @Test fun recentModeIgnoresFrequencyAndReturnsEmptyWithoutHistory() {
        val activity = mapOf("1" to ShortcutMessageActivity(100, 10), "2" to ShortcutMessageActivity(200, 0))
        assertEquals(listOf("2", "1"), rankShortcutThreads(activity, ShortcutSelection.RECENT))
        assertTrue(rankShortcutThreads(emptyMap(), ShortcutSelection.RECENT).isEmpty())
    }

    @Test fun frequentModeBreaksTiesByDateAndBackfillsFromOlderActivity() {
        val activity = mapOf(
            "1" to ShortcutMessageActivity(200, 3),
            "2" to ShortcutMessageActivity(300, 3),
            "3" to ShortcutMessageActivity(400, 0),
            "4" to ShortcutMessageActivity(100, 0)
        )
        assertEquals(listOf("2", "1", "3", "4"), rankShortcutThreads(activity, ShortcutSelection.FREQUENT))
    }

    @Test fun unsafeConversationsAreIneligibleEvenBeforeTheInboxRefreshes() {
        val ready = PrivacyState(ready = true)
        val thread = Conversation("25", title = "Test Contact", phoneNumber = "2025550160")
        val block = BlockedEntry("blocked", "2025550161", addedAt = "")
        fun eligible(conversation: Conversation, state: PrivacyState = ready) =
            isLauncherShortcutEligible(conversation, state, listOf(block), emptyList())

        assertTrue(eligible(thread))
        assertFalse(eligible(thread.copy(id = "draft")))
        assertFalse(eligible(thread.copy(isArchived = true)))
        assertFalse(eligible(thread.copy(isBlocked = true)))
        assertFalse(eligible(thread.copy(participantAddresses = listOf("2025550161"), isGroup = true)))
        assertFalse(eligible(thread, ready.copy(chatEnabled = true, lockedIds = setOf(thread.id))))
        assertFalse(eligible(thread, ready.copy(unavailable = true)))
    }
}
