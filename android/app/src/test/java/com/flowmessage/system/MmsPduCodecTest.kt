package com.flowmessage.system

import com.flowmessage.system.pdu.PduHeaders
import com.flowmessage.system.pdu.PduWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class MmsPduCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val codec = DefaultMmsPduCodec()

    @Test
    fun `parseNotification extracts sender, subject, contentLocation, txId, and size`() {
        val baos = ByteArrayOutputStream()
        val w = PduWriter(baos)

        w.writeOctet(PduHeaders.MESSAGE_TYPE)
        w.writeOctet(PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
        w.writeOctet(PduHeaders.TRANSACTION_ID)
        w.writeTextString("tx-notify-123")
        w.writeOctet(PduHeaders.MMS_VERSION)
        w.writeOctet(PduHeaders.MMS_VERSION_1_2)

        // From: Address-present-token (0x80) + Encoded-string-value
        val fromInner = ByteArrayOutputStream()
        val fromW = PduWriter(fromInner)
        fromW.writeOctet(PduHeaders.FROM_ADDRESS_PRESENT_TOKEN)
        fromW.writeEncodedStringValue("+15551234567/TYPE=PLMN", PduHeaders.CHARSET_UTF_8)
        val fromBytes = fromInner.toByteArray()
        w.writeOctet(PduHeaders.FROM)
        w.writeValueLength(fromBytes.size)
        w.writeBytes(fromBytes)

        w.writeOctet(PduHeaders.SUBJECT)
        w.writeEncodedStringValue("Vacation photo", PduHeaders.CHARSET_UTF_8)

        w.writeOctet(PduHeaders.MESSAGE_CLASS)
        w.writeOctet(PduHeaders.MESSAGE_CLASS_PERSONAL)

        w.writeOctet(PduHeaders.MESSAGE_SIZE)
        w.writeLongInteger(245_760L)

        // Expiry: relative 86400s
        val expInner = ByteArrayOutputStream()
        val expW = PduWriter(expInner)
        expW.writeOctet(PduHeaders.VALUE_RELATIVE_TOKEN)
        expW.writeLongInteger(86_400L)
        val expBytes = expInner.toByteArray()
        w.writeOctet(PduHeaders.EXPIRY)
        w.writeValueLength(expBytes.size)
        w.writeBytes(expBytes)

        w.writeOctet(PduHeaders.CONTENT_LOCATION)
        w.writeTextString("http://mmsc.carrier.net/get?id=abc123")

        val parsed = codec.parseNotification(baos.toByteArray()).getOrThrow()
        assertEquals("tx-notify-123", parsed.transactionId)
        assertEquals("+15551234567", parsed.from)
        assertEquals("Vacation photo", parsed.subject)
        assertEquals(245_760L, parsed.messageSize)
        assertEquals(86_400L, parsed.expirySeconds)
        assertEquals("personal", parsed.messageClass)
        assertEquals("http://mmsc.carrier.net/get?id=abc123", parsed.contentLocation)
    }

    @Test
    fun `composeSendRequest and parseMessage round-trip text, jpeg, and smil parts`() {
        val fakeJpeg = ByteArray(1024) { idx -> (idx * 31 and 0xFF).toByte() }
        fakeJpeg[0] = 0xFF.toByte()
        fakeJpeg[1] = 0xD8.toByte()

        val outgoing = OutgoingMms(
            transactionId = "T-ROUNDTRIP-1",
            recipients = listOf("+15550001111", "+15550002222"),
            subject = "Group Update",
            dateSeconds = 1_712_345_678L,
            deliveryReport = true,
            parts = listOf(
                OutgoingMmsPart(
                    contentType = "text/plain",
                    contentId = "<text_0>",
                    fileName = "body.txt",
                    textBody = "Hello everyone! Check this image."
                ),
                OutgoingMmsPart(
                    contentType = "image/jpeg",
                    contentId = "<img_1>",
                    fileName = "sunset.jpg",
                    rawBytes = fakeJpeg
                )
            )
        )

        val pduFile = tempFolder.newFile("send_req.pdu")
        val byteLen = codec.composeSendRequest(outgoing, null, pduFile).getOrThrow()
        assertTrue(byteLen > fakeJpeg.size)

        val outDir = File(tempFolder.root, "parsed_parts")
        val parsed = pduFile.inputStream().use { input ->
            codec.parseMessage(input, outDir).getOrThrow()
        }

        assertEquals(PduHeaders.MESSAGE_TYPE_SEND_REQ, parsed.messageType)
        assertEquals("T-ROUNDTRIP-1", parsed.transactionId)
        assertEquals("Group Update", parsed.subject)
        assertEquals(1_712_345_678L, parsed.dateSeconds)
        assertEquals(listOf("+15550001111", "+15550002222"), parsed.to)

        // Expect SMIL + text/plain + image/jpeg
        assertEquals(3, parsed.parts.size)
        val smilPart = parsed.parts.first { it.contentType == "application/smil" }
        assertTrue(smilPart.text.orEmpty().contains("sunset.jpg"))

        val textPart = parsed.parts.first { it.contentType == "text/plain" }
        assertEquals("Hello everyone! Check this image.", textPart.text)

        val imgPart = parsed.parts.first { it.contentType == "image/jpeg" }
        assertNotNull(imgPart.file)
        assertEquals(fakeJpeg.size.toLong(), imgPart.sizeBytes)
        assertArrayEquals(fakeJpeg, imgPart.file!!.readBytes())
    }

    @Test
    fun `parseSendConf parses status and messageId`() {
        val baos = ByteArrayOutputStream()
        val w = PduWriter(baos)
        w.writeOctet(PduHeaders.MESSAGE_TYPE)
        w.writeOctet(PduHeaders.MESSAGE_TYPE_SEND_CONF)
        w.writeOctet(PduHeaders.TRANSACTION_ID)
        w.writeTextString("T-ROUNDTRIP-1")
        w.writeOctet(PduHeaders.MMS_VERSION)
        w.writeOctet(PduHeaders.MMS_VERSION_1_2)
        w.writeOctet(PduHeaders.RESPONSE_STATUS)
        w.writeOctet(PduHeaders.RESPONSE_STATUS_OK)
        w.writeOctet(PduHeaders.MESSAGE_ID)
        w.writeTextString("msg-id-999")

        val conf = codec.parseSendConf(baos.toByteArray()).getOrThrow()
        assertEquals("T-ROUNDTRIP-1", conf.transactionId)
        assertEquals(PduHeaders.RESPONSE_STATUS_OK, conf.responseStatus)
        assertEquals("msg-id-999", conf.messageId)
    }
}
