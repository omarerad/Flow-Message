package com.flowmessage.system

import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.findConversationForRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.Json

class PrivacyPolicyTest {
    @Test
    fun privatePagesDefaultToOffAndCarryForwardEitherOldLock() {
        assertFalse(Json.decodeFromString<PrivacyOptions>("{}").privatePagesLocked)
        for (old in listOf("""{"lockNotes":true}""", """{"lockStorage":true}""")) {
            val upgraded = Json.decodeFromString<PrivacyOptions>(old)
            assertTrue(upgraded.privatePagesLocked)
            val disabled = Json.encodeToString(PrivacyOptions.serializer(), upgraded.copy(lockPrivatePages = false))
            assertFalse(Json.decodeFromString<PrivacyOptions>(disabled).privatePagesLocked)
        }
    }


    @Test
    fun privateNotificationsDoNotExposeActionsEvenWhenPreviewsAreAllowed() {
        val policy = PrivacyState(
            ready = true, chatEnabled = true, lockedIds = setOf("25"),
            options = PrivacyOptions(hideNotifications = false)
        )
        assertFalse(policy.redactNotification("25"))
        assertFalse(policy.allowNotificationAction("25"))
        assertTrue(policy.allowNotificationAction("26"))
        assertFalse(policy.copy(appEnabled = true).allowNotificationAction("26"))
        assertTrue(policy.copy(ready = false).redactNotification("26"))
    }

    @Test
    fun threadLookupDoesNotLetAnAddressOrTemporaryIdHideAProtectedThread() {
        val conversation = Conversation(
            id = "25", tempId = "pending-25", title = "Example", phoneNumber = "+1 202-555-0175"
        )
        val inbox = listOf(conversation)
        val policy = PrivacyState(
            ready = true, chatEnabled = true, lockedIds = setOf("25"),
            verifiedAddresses = mapOf("25" to "12025550175")
        )
        for (input in listOf("25", "pending-25", "+12025550175")) {
            val target = requireNotNull(inbox.findConversationForRoute(input))
            assertTrue(policy.isChatLocked(target.id, target.phoneNumber))
        }
        assertFalse(policy.isChatLocked("25", "+442025550175"))
        assertTrue(policy.notificationTargetsLockedChat("+12025550175", "+12025550175"))
        assertTrue(policy.notificationTargetsLockedChat("pending-mms"))
        assertFalse(policy.allowNotificationAction("+12025550175"))
    }

    @Test
    fun cooldownStartsOnFifthFailureAndHasACap() {
        assertEquals(0L, lockoutDuration(4))
        assertEquals(30_000L, lockoutDuration(5))
        assertEquals(60_000L, lockoutDuration(6))
        assertEquals(900_000L, lockoutDuration(20))
    }
}
