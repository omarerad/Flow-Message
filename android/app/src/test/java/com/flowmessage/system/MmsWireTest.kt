package com.flowmessage.system

import com.flowmessage.system.pdu.PduReader
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MmsWireTest {
    @get:Rule val temp = TemporaryFolder()
    private val codec = DefaultMmsPduCodec()
    private fun fixture(name: String) = javaClass.getResourceAsStream("/mms/$name.pdu")!!.use { it.readBytes() }

    @Test fun subscriptionSelection() {
        val sims = mapOf(1 to 17, 2 to 29)
        assertEquals(29, selectMmsSubscription(-1, 2, 17, sims))
        assertEquals(17, selectMmsSubscription(17, 2, 29, sims))
        assertEquals(-1, selectMmsSubscription(42, 1, 17, sims))
        assertEquals(-1, selectMmsSubscription(-1, null, -1, sims))
        assertEquals(29, selectMmsSubscription(-1, null, -1, mapOf(2 to 29)))
        assertEquals(-1, selectMmsSubscription(-1, 2, 17, null))
        assertEquals(17, selectMmsSubscription(-1, null, 17, null))
    }

    @Test fun fixedSendVector() {
        val file = temp.newFile()
        val req = OutgoingMms("lab", listOf("+12025550146"), dateSeconds = 1,
            parts = listOf(OutgoingMmsPart("text/plain", "<a>", "a.txt", textBody = "hi")))
        codec.composeSendRequest(req, null, file).getOrThrow()
        assertArrayEquals(fixture("send"), file.readBytes())
    }

    @Test fun malformedResponses() {
        val bytes = fixture("success")
        assertEquals("id", codec.parseSendConf(bytes).getOrThrow().messageId)
        for (n in 0..9) assertTrue(codec.parseSendConf(bytes.copyOf(n)).isFailure)
        assertTrue(codec.parseSendConf(bytes.apply { this[1] = 0 }).isFailure)
    }

    @Test fun malformedMultipartAndLengths() {
        val bytes = fixture("send")
        assertTrue(codec.parseMessage(bytes.dropLast(1).toByteArray().inputStream(), temp.root).isFailure)
        assertTrue(runCatching { PduReader(ByteArray(6) { -1 }.inputStream()).readUintvar() }.isFailure)
    }

    @Test fun errorsHaveSpecificDiagnostics() {
        for (code in 0..12) assertFalse(MmsTransferReceiver.mapMmsError(code).contains("code "))
        assertTrue(MmsTransferReceiver.mapMmsError(999).contains("999"))
    }
}
