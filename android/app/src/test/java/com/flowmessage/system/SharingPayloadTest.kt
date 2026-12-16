package com.flowmessage.system

import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.UserProfile
import com.flowmessage.data.model.sharingMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharingPayloadTest {
    @Test
    fun locationLinkRoundTripsAndRejectsOtherUrls() {
        val point = SharedLocation(-33.868820, 151.209290)
        assertEquals("https://www.google.com/maps/search/?api=1&query=-33.868820%2C151.209290", point.mapsUrl())
        assertEquals(point, SharedLocation.fromMessage(point.mapsUrl()))
        assertNull(SharedLocation.fromMessage("https://www.google.com.evil.test/maps/search/?api=1&query=1%2C2"))
        assertNull(SharedLocation.fromMessage("https://www.google.com/maps/search/?api=1&query=91%2C2"))
        assertNull(SharedLocation.fromMessage("https://www.google.com/maps/search/?api=1&query=1%2CNaN"))
        assertNull(SharedLocation.fromMessage("Meet me here: ${point.mapsUrl()}"))
    }

    @Test
    fun vcardIncludesStructuredNameAndSelectedNumbers() {
        val card = SharedContact("Lee, Pat; Jr.\nTeam", listOf("+1 555 0100", "+1 555 0101"))
        assertEquals(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Lee\\, Pat\\; Jr.\\nTeam\r\n" +
                "N:Lee\\, Pat\\; Jr.\\nTeam;;;;\r\nTEL:+1 555 0100\r\n" +
                "TEL:+1 555 0101\r\nEND:VCARD\r\n",
            card.asVCard()
        )
        assertEquals("Lee, Pat; Jr.\nTeam\n+1 555 0100\n+1 555 0101", card.asText())
    }

    @Test
    fun vcardFoldsByUtf8BytesWithoutSplittingCharacters() {
        val name = "🙂".repeat(48)
        val card = SharedContact(name, listOf("+15550100")).asVCard()
        assertTrue(card.split("\r\n").all { it.toByteArray(Charsets.UTF_8).size <= 75 })
        assertTrue(card.replace("\r\n ", "").contains("FN:$name\r\n"))
    }

    @Test
    fun profileVCardIncludesOnlySavedBasicValues() {
        val profile = UserProfile(
            email = "pat@example.com",
            address = "Unit 3; ঢাকা, Bangladesh\nSecond floor",
            company = "Private company"
        )
        assertEquals(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:\r\nN:;;;;\r\nEMAIL:pat@example.com\r\n" +
                "ADR:;;Unit 3\\; ঢাকা\\, Bangladesh\\nSecond floor;;;;\r\nEND:VCARD\r\n",
            profile.asVCard().replace("\r\n ", "")
        )
    }

    @Test
    fun profileMessageKeepsFieldOrderAndLongValuesInBothFormats() {
        val note = "বাংলা & 🌻".repeat(200)
        val profile = UserProfile(phone = " +880 (19) 555-0100 ", company = "   ", additionalInfo = "First\n\n$note")
        val fields = linkedSetOf(ProfileField.ADDITIONAL_INFO, ProfileField.COMPANY, ProfileField.PHONE)
        assertEquals("Phone: +880 (19) 555-0100", profile.sharingMessage(ProfileMessageFormat.FORMATTED))
        assertEquals(
            "Phone: +880 (19) 555-0100\nAdditional Information: First\n$note",
            profile.sharingMessage(ProfileMessageFormat.FORMATTED, fields)
        )
        assertEquals(
            "+880 (19) 555-0100\nFirst\n$note",
            profile.sharingMessage(ProfileMessageFormat.PLAIN_TEXT, fields)
        )
        assertEquals("", UserProfile().sharingMessage(ProfileMessageFormat.FORMATTED))
    }
}
