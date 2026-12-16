package com.flowmessage.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `Message and Conversation with MMS attachments round-trip via JSON`() {
        val attachment = MmsAttachment(
            id = "part_1",
            mimeType = "image/jpeg",
            uri = "content://mms/part/1",
            fileName = "photo.jpg",
            sizeBytes = 42_500L,
            width = 800,
            height = 600
        )
        val msg = Message(
            id = "mms_101",
            sender = MessageSender.THEM,
            text = "Check this photo",
            timestamp = "10:15 AM",
            dateTimestamp = 1_700_000_000_000L,
            simSlot = 1,
            status = MessageStatus.DELIVERED,
            isMms = true,
            mmsId = "101",
            attachments = listOf(attachment),
            subject = "Trip pics",
            groupRecipients = listOf("+15550001", "+15550002"),
            mmsSize = 45_000L,
            mmsRetrievalStatus = MmsRetrievalStatus.SUCCESS
        )
        val conv = Conversation(
            id = "42",
            title = "Group Chat",
            lastMessage = "Check this photo",
            messages = listOf(msg)
        )

        val encoded = json.encodeToString(conv)
        val decoded = json.decodeFromString<Conversation>(encoded)
        assertEquals(conv, decoded)
    }

    @Test
    fun `legacy SMS JSON without MMS fields decodes cleanly with defaults`() {
        val legacyMsgJson = """
            {
              "id": "msg_5",
              "sender": "them",
              "text": "Hello",
              "timestamp": "9:00 AM"
            }
        """.trimIndent()

        val decoded = json.decodeFromString<Message>(legacyMsgJson)
        assertFalse(decoded.isMms)
        assertTrue(decoded.attachments.isEmpty())
        assertEquals(null, decoded.mmsRetrievalStatus)

        val legacySettingsJson = """{"accentName":"Blue"}"""
        val decodedSettings = json.decodeFromString<AppSettings>(legacySettingsJson)
        assertTrue(decodedSettings.mmsAutoRetrieve)
        assertFalse(decodedSettings.mmsAutoRetrieveRoaming)
        assertEquals(0, decodedSettings.mmsMaxSizeKb)
        assertTrue(decodedSettings.mmsGroupMessaging)
        assertFalse(decodedSettings.mmsShowSubjectField)
    }
}
