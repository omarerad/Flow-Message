package com.flowmessage.util

import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleKeepHelperTest {

    private fun msg(
        id: String,
        text: String,
        ts: Long
    ): Message = Message(
        id = id,
        text = text,
        timestamp = "12:00 PM",
        dateLabel = "Today",
        dateTimestamp = ts,
        sender = MessageSender.THEM,
        status = MessageStatus.DELIVERED
    )

    @Test
    fun singleMessage_withContactName_usesNameAndExactText() {
        val payload = GoogleKeepHelper.buildKeepNotePayload(
            messages = listOf(msg("1", text = "Line 1\nLine 2", ts = 1000L)),
            conversationTitle = "John Smith",
            conversationPhone = "+15550100"
        )
        assertEquals("John Smith", payload.title)
        assertEquals("Line 1\nLine 2", payload.body)
    }

    @Test
    fun singleMessage_unknownNumber_usesPhoneNumber() {
        val payload = GoogleKeepHelper.buildKeepNotePayload(
            messages = listOf(msg("1", text = "Code: 482913", ts = 1000L)),
            conversationTitle = null,
            conversationPhone = "+15550199"
        )
        assertEquals("+15550199", payload.title)
        assertEquals("Code: 482913", payload.body)
    }

    @Test
    fun multipleMessages_sameConversation_sortsChronologicallyAndDeduplicates() {
        val m2 = msg("2", text = "Second", ts = 2000L)
        val m1 = msg("1", text = "First", ts = 1000L)
        val payload = GoogleKeepHelper.buildKeepNotePayload(
            messages = listOf(m2, m1, m2),
            conversationTitle = "Alice",
            conversationPhone = "+15550101"
        )
        assertEquals("Alice", payload.title)
        assertEquals("First\n\nSecond", payload.body)
    }

    @Test
    fun multipleMessages_differentConversations_usesSavedMessagesTitle() {
        val m1 = msg("1", text = "Msg A", ts = 1000L)
        val m2 = msg("2", text = "Msg B", ts = 2000L)
        val payload = GoogleKeepHelper.buildKeepNotePayload(
            messages = listOf(m1, m2),
            conversationTitle = "Alice",
            conversationPhone = "+15550101",
            isSingleConversation = false
        )
        assertEquals("Saved Messages", payload.title)
        assertEquals("Msg A\n\nMsg B", payload.body)
    }

    @Test
    fun emptyMessageText_fallsBackWithoutOmitting() {
        val m1 = msg("1", text = "", ts = 1000L)
        val payload = GoogleKeepHelper.buildKeepNotePayload(
            messages = listOf(m1),
            conversationTitle = "Bob",
            conversationPhone = null
        )
        assertEquals("Bob", payload.title)
        assertEquals("[Empty message]", payload.body)
    }
}
