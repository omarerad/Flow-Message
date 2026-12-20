package com.flowmessage.system

import android.content.ContentResolver
import android.net.Uri
import com.flowmessage.system.pdu.PduHeaders
import com.flowmessage.system.pdu.PduReader
import com.flowmessage.system.pdu.PduWriter
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedMmsNotification(
    val transactionId: String,
    val contentLocation: String,
    val from: String,
    val subject: String? = null,
    val messageSize: Long = 0L,
    val expirySeconds: Long = 0L,
    val messageClass: String? = null
)

data class ParsedMmsPart(
    val contentType: String,
    val contentId: String? = null,
    val contentLocation: String? = null,
    val name: String? = null,
    val charset: Int? = null,
    val text: String? = null,
    val file: File? = null,
    val sizeBytes: Long = 0L
)

data class ParsedMms(
    val messageType: Int,
    val transactionId: String? = null,
    val messageId: String? = null,
    val from: String? = null,
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val subject: String? = null,
    val dateSeconds: Long = System.currentTimeMillis() / 1000L,
    val retrieveStatus: Int = PduHeaders.RETRIEVE_STATUS_OK,
    val retrieveText: String? = null,
    val parts: List<ParsedMmsPart> = emptyList()
)

data class ParsedSendConf(
    val transactionId: String? = null,
    val messageId: String? = null,
    val responseStatus: Int = PduHeaders.RESPONSE_STATUS_OK,
    val responseText: String? = null
)

data class OutgoingMmsPart(
    val contentType: String,
    val contentId: String,
    val fileName: String,
    val stagedUri: Uri? = null,
    val textBody: String? = null,
    val rawBytes: ByteArray? = null,
    val sizeBytes: Long = 0L
)

data class OutgoingMms(
    val transactionId: String = "T${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val recipients: List<String>,
    val subject: String? = null,
    val dateSeconds: Long = System.currentTimeMillis() / 1000L,
    val deliveryReport: Boolean = false,
    val readReport: Boolean = false,
    val parts: List<OutgoingMmsPart>
)

interface MmsPduCodec {
    fun parseNotification(data: ByteArray): Result<ParsedMmsNotification>
    fun parseMessage(pduInput: InputStream, partOutputDir: File): Result<ParsedMms>
    fun parseSendConf(data: ByteArray): Result<ParsedSendConf>
    fun composeSendRequest(
        outgoing: OutgoingMms,
        contentResolver: ContentResolver?,
        outputFile: File
    ): Result<Long>
}

@Singleton
class DefaultMmsPduCodec @Inject constructor() : MmsPduCodec {

    override fun parseNotification(data: ByteArray): Result<ParsedMmsNotification> = runCatching {
        val reader = PduReader(ByteArrayInputStream(data))
        var messageType = -1
        var transactionId = ""
        var contentLocation = ""
        var from = ""
        var subject: String? = null
        var messageSize = 0L
        var expirySeconds = 0L
        var messageClass: String? = null

        while (true) {
            val tag = reader.readOctet()
            if (tag == -1) break
            when (tag) {
                PduHeaders.MESSAGE_TYPE -> messageType = reader.readOctet()
                PduHeaders.TRANSACTION_ID -> transactionId = reader.readTextString()
                PduHeaders.MMS_VERSION -> reader.readOctet()
                PduHeaders.CONTENT_LOCATION -> contentLocation = reader.readTextString()
                PduHeaders.FROM -> from = readFromHeader(reader)
                PduHeaders.SUBJECT -> subject = reader.readEncodedStringValue().text
                PduHeaders.MESSAGE_SIZE -> messageSize = reader.readLongInteger()
                PduHeaders.EXPIRY -> expirySeconds = readExpiryOrTime(reader)
                PduHeaders.MESSAGE_CLASS -> messageClass = readMessageClass(reader)
                else -> reader.skipGenericValue()
            }
        }

        require(messageType == PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND) {
            "Expected M-Notification.ind (0x82), got 0x${messageType.toString(16)}"
        }
        require(contentLocation.isNotBlank()) {
            "M-Notification.ind missing X-Mms-Content-Location"
        }

        ParsedMmsNotification(
            transactionId = transactionId.ifBlank { "tx_${System.currentTimeMillis()}" },
            contentLocation = contentLocation.trim(),
            from = PduHeaders.normalizeAddress(from),
            subject = subject?.takeIf { it.isNotBlank() },
            messageSize = messageSize,
            expirySeconds = expirySeconds,
            messageClass = messageClass
        )
    }

    override fun parseSendConf(data: ByteArray): Result<ParsedSendConf> = runCatching {
        val reader = PduReader(ByteArrayInputStream(data))
        var messageType = -1
        var transactionId: String? = null
        var messageId: String? = null
        var version = -1
        var responseStatus = -1
        var responseText: String? = null

        while (true) {
            val tag = reader.readOctet()
            if (tag == -1) break
            when (tag) {
                PduHeaders.MESSAGE_TYPE -> messageType = reader.readOctet()
                PduHeaders.TRANSACTION_ID -> transactionId = reader.readTextString()
                PduHeaders.MMS_VERSION -> version = reader.requireOctet()
                PduHeaders.RESPONSE_STATUS -> responseStatus = reader.readOctet()
                PduHeaders.RESPONSE_TEXT -> responseText = reader.readEncodedStringValue().text
                PduHeaders.MESSAGE_ID -> messageId = reader.readTextString()
                else -> reader.skipGenericValue()
            }
        }

        require(version in 0x90..0x9f)
        require(responseStatus in 0x80..0xff && !transactionId.isNullOrBlank())
        if (messageType != PduHeaders.MESSAGE_TYPE_SEND_CONF) {
            error("Expected M-Send.conf (0x81), got 0x${messageType.toString(16)}")
        }

        ParsedSendConf(
            transactionId = transactionId,
            messageId = messageId,
            responseStatus = responseStatus,
            responseText = responseText
        )
    }

    override fun parseMessage(pduInput: InputStream, partOutputDir: File): Result<ParsedMms> = runCatching {
        if (!partOutputDir.exists()) partOutputDir.mkdirs()
        val reader = PduReader(BufferedInputStream(pduInput, 16 * 1024))

        var messageType = -1
        var transactionId: String? = null
        var messageId: String? = null
        var from: String? = null
        val toList = mutableListOf<String>()
        val ccList = mutableListOf<String>()
        var subject: String? = null
        var dateSeconds = System.currentTimeMillis() / 1000L
        var retrieveStatus = PduHeaders.RETRIEVE_STATUS_OK
        var retrieveText: String? = null
        var topContentType = ""

        loop@ while (true) {
            val tag = reader.readOctet()
            if (tag == -1) break
            when (tag) {
                PduHeaders.MESSAGE_TYPE -> messageType = reader.readOctet()
                PduHeaders.TRANSACTION_ID -> transactionId = reader.readTextString()
                PduHeaders.MESSAGE_ID -> messageId = reader.readTextString()
                PduHeaders.MMS_VERSION -> reader.readOctet()
                PduHeaders.DATE -> dateSeconds = reader.readLongInteger()
                PduHeaders.FROM -> from = PduHeaders.normalizeAddress(readFromHeader(reader)).takeIf { it.isNotBlank() }
                PduHeaders.TO -> {
                    val addr = PduHeaders.normalizeAddress(reader.readEncodedStringValue().text)
                    if (addr.isNotBlank()) toList.add(addr)
                }
                PduHeaders.CC -> {
                    val addr = PduHeaders.normalizeAddress(reader.readEncodedStringValue().text)
                    if (addr.isNotBlank()) ccList.add(addr)
                }
                PduHeaders.SUBJECT -> subject = reader.readEncodedStringValue().text.takeIf { it.isNotBlank() }
                PduHeaders.RETRIEVE_STATUS -> retrieveStatus = reader.readOctet()
                PduHeaders.RETRIEVE_TEXT -> retrieveText = reader.readEncodedStringValue().text
                PduHeaders.DELIVERY_REPORT, PduHeaders.READ_REPORT, PduHeaders.PRIORITY, PduHeaders.MESSAGE_CLASS -> {
                    if (tag == PduHeaders.MESSAGE_CLASS) readMessageClass(reader) else reader.readOctet()
                }
                PduHeaders.CONTENT_TYPE -> {
                    // Content-Type is ALWAYS the final PDU header before the multipart body
                    topContentType = reader.readContentType().mimeType
                    break@loop
                }
                else -> reader.skipGenericValue()
            }
        }

        require(messageType == PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF || messageType == PduHeaders.MESSAGE_TYPE_SEND_REQ)
        require(retrieveStatus == PduHeaders.RETRIEVE_STATUS_OK)
        require(topContentType.contains("multipart", ignoreCase = true))
        val parts = mutableListOf<ParsedMmsPart>()
        run {
            val partCount = reader.readUintvar()
            require(partCount in 1..1024)
            for (index in 0 until partCount) {
                require(reader.peekOctet() != -1)
                val headersLen = reader.readUintvar()
                val dataLen = reader.readUintvar()

                require(headersLen in 1..65536)
                val headerStart = reader.bytesRead
                val ctInfo = reader.readContentType()
                var contentId: String? = null
                var contentLocation: String? = null
                var partName: String? = ctInfo.name

                while (reader.bytesRead - headerStart < headersLen) {
                    val partHeaderTag = reader.requireOctet()
                    when (partHeaderTag) {
                        PduHeaders.PART_HEADER_CONTENT_LOCATION -> {
                            contentLocation = reader.readTextString()
                        }
                        PduHeaders.PART_HEADER_CONTENT_ID -> {
                            contentId = reader.readTextString().removePrefix("\"")
                        }
                        PduHeaders.PART_HEADER_CONTENT_DISPOSITION -> {
                            val dispPeek = reader.peekOctet()
                            if (dispPeek in 0..30 || dispPeek == 31) {
                                val dLen = reader.readValueLength()
                                val dStart = reader.bytesRead
                                reader.requireOctet() // disposition value
                                while (reader.bytesRead - dStart < dLen) {
                                    val pTag = reader.requireOctet()
                                    if (pTag == PduHeaders.PARAM_FILENAME || pTag == PduHeaders.PARAM_FILENAME_V14 ||
                                        pTag == PduHeaders.PARAM_NAME || pTag == PduHeaders.PARAM_NAME_V14
                                    ) {
                                        partName = reader.readTextString()
                                    } else {
                                        reader.skipGenericValue()
                                    }
                                }
                            } else {
                                reader.skipGenericValue()
                            }
                        }
                        else -> {
                            if (partHeaderTag < 0x80) {
                                reader.unreadOctet(partHeaderTag)
                                reader.readTextString()
                                reader.skipGenericValue()
                            } else {
                                reader.skipGenericValue()
                            }
                        }
                    }
                }

                val remainingHeaderBytes = headersLen - (reader.bytesRead - headerStart)
                require(remainingHeaderBytes >= 0)
                if (remainingHeaderBytes > 0) {
                    reader.skipBytes(remainingHeaderBytes)
                }

                val mime = ctInfo.mimeType.lowercase()
                if (mime == "text/plain") {
                    val raw = if (dataLen > 0) reader.readBytes(dataLen) else ByteArray(0)
                    val cs = PduHeaders.charsetForMib(ctInfo.charset ?: PduHeaders.CHARSET_UTF_8)
                    val decodedText = String(raw, cs)
                    parts.add(
                        ParsedMmsPart(
                            contentType = mime,
                            contentId = contentId,
                            contentLocation = contentLocation,
                            name = partName ?: contentLocation,
                            charset = ctInfo.charset,
                            text = decodedText,
                            sizeBytes = dataLen.toLong()
                        )
                    )
                } else if (mime == "application/smil") {
                    val raw = if (dataLen > 0) reader.readBytes(dataLen) else ByteArray(0)
                    parts.add(
                        ParsedMmsPart(
                            contentType = mime,
                            contentId = contentId,
                            contentLocation = contentLocation,
                            name = partName ?: "smil.xml",
                            charset = ctInfo.charset,
                            text = String(raw, StandardCharsets.UTF_8),
                            sizeBytes = dataLen.toLong()
                        )
                    )
                } else {
                    val safeFileName = sanitizeFileName(partName ?: contentLocation ?: "part_$index", mime)
                    val outFile = File(partOutputDir, "${index}_$safeFileName")
                    if (dataLen > 0) {
                        BufferedOutputStream(FileOutputStream(outFile), 16 * 1024).use { bos ->
                            reader.copyExactTo(dataLen.toLong(), bos)
                        }
                    } else {
                        outFile.writeBytes(ByteArray(0))
                    }
                    parts.add(
                        ParsedMmsPart(
                            contentType = mime,
                            contentId = contentId,
                            contentLocation = contentLocation,
                            name = safeFileName,
                            charset = ctInfo.charset,
                            file = outFile,
                            sizeBytes = outFile.length()
                        )
                    )
                }
            }
        }

        require(parts.isNotEmpty())
        ParsedMms(
            messageType = messageType,
            transactionId = transactionId,
            messageId = messageId,
            from = from,
            to = toList,
            cc = ccList,
            subject = subject,
            dateSeconds = dateSeconds,
            retrieveStatus = retrieveStatus,
            retrieveText = retrieveText,
            parts = parts
        )
    }

    override fun composeSendRequest(
        outgoing: OutgoingMms,
        contentResolver: ContentResolver?,
        outputFile: File
    ): Result<Long> = runCatching {
        require(outgoing.recipients.isNotEmpty()) { "Outgoing MMS requires at least one recipient" }
        outputFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

        val smilXml = buildSmilDocument(outgoing.parts)
        val smilPart = OutgoingMmsPart(
            contentType = "application/smil",
            contentId = "<smil>",
            fileName = "smil.xml",
            rawBytes = smilXml.toByteArray(StandardCharsets.UTF_8)
        )
        val allParts = listOf(smilPart) + outgoing.parts

        BufferedOutputStream(FileOutputStream(outputFile), 16 * 1024).use { bos ->
            val writer = PduWriter(bos)

            // Mandatory M-Send.req headers
            writer.writeOctet(PduHeaders.MESSAGE_TYPE)
            writer.writeOctet(PduHeaders.MESSAGE_TYPE_SEND_REQ)

            writer.writeOctet(PduHeaders.TRANSACTION_ID)
            writer.writeTextString(outgoing.transactionId)

            writer.writeOctet(PduHeaders.MMS_VERSION)
            writer.writeOctet(PduHeaders.MMS_VERSION_1_2)

            writer.writeOctet(PduHeaders.DATE)
            writer.writeLongInteger(outgoing.dateSeconds)

            // From = Insert-address-token (carrier injects device MSISDN)
            writer.writeOctet(PduHeaders.FROM)
            writer.writeValueLength(1)
            writer.writeOctet(PduHeaders.FROM_INSERT_ADDRESS_TOKEN)

            // Recipients
            outgoing.recipients.forEach { recipient ->
                val clean = PduHeaders.normalizeAddress(recipient)
                if (clean.isNotEmpty()) {
                    writer.writeOctet(PduHeaders.TO)
                    val address = if ('@' in clean) clean else {
                        val number = clean.filterNot { it in " ()-." }
                        require(number.matches(Regex("[+]?[0-9]+"))) { "Invalid MMS address" }
                        "$number/TYPE=PLMN"
                    }
                    writer.writeEncodedStringValue(address, PduHeaders.CHARSET_UTF_8)
                }
            }

            if (!outgoing.subject.isNullOrBlank()) {
                writer.writeOctet(PduHeaders.SUBJECT)
                writer.writeEncodedStringValue(outgoing.subject.trim(), PduHeaders.CHARSET_UTF_8)
            }

            writer.writeOctet(PduHeaders.MESSAGE_CLASS)
            writer.writeOctet(PduHeaders.MESSAGE_CLASS_PERSONAL)

            writer.writeOctet(PduHeaders.PRIORITY)
            writer.writeOctet(PduHeaders.PRIORITY_NORMAL)

            writer.writeOctet(PduHeaders.DELIVERY_REPORT)
            writer.writeOctet(if (outgoing.deliveryReport) PduHeaders.VALUE_YES else PduHeaders.VALUE_NO)

            writer.writeOctet(PduHeaders.READ_REPORT)
            writer.writeOctet(if (outgoing.readReport) PduHeaders.VALUE_YES else PduHeaders.VALUE_NO)

            // Content-Type MUST be the last header before multipart body
            writer.writeOctet(PduHeaders.CONTENT_TYPE)
            writer.writeContentTypeWithParams(
                mimeType = "application/vnd.wap.multipart.related",
                start = "<smil>",
                relatedType = "application/smil"
            )

            // Multipart body
            writer.writeUintvar(allParts.size)

            for (part in allParts) {
                val partHeadersBytes = buildPartHeaders(part)
                val dataLength = resolvePartDataLength(part, contentResolver)

                writer.writeUintvar(partHeadersBytes.size)
                writer.writeUintvar(dataLength)
                writer.writeBytes(partHeadersBytes)

                when {
                    part.rawBytes != null -> writer.writeBytes(part.rawBytes)
                    part.textBody != null -> writer.writeBytes(part.textBody.toByteArray(StandardCharsets.UTF_8))
                    part.stagedUri != null -> {
                        val stream = openPartStream(part.stagedUri, contentResolver)
                            ?: error("Cannot open staged attachment stream")
                        stream.use { input ->
                            val copied = writer.copyFrom(input)
                            if (copied != dataLength.toLong()) {
                                error("Attachment size mismatch during PDU composition: expected $dataLength, wrote $copied")
                            }
                        }
                    }
                }
            }
        }

        outputFile.length()
    }

    private fun buildPartHeaders(part: OutgoingMmsPart): ByteArray {
        val baos = ByteArrayOutputStream()
        val w = PduWriter(baos)
        val isText = part.contentType.equals("text/plain", ignoreCase = true) ||
            part.contentType.equals("application/smil", ignoreCase = true)
        w.writeContentTypeWithParams(
            mimeType = part.contentType,
            charsetMib = if (isText) PduHeaders.CHARSET_UTF_8 else null,
            name = part.fileName
        )
        w.writeOctet(PduHeaders.PART_HEADER_CONTENT_ID)
        w.writeOctet(0x22) // WSP Quoted-string
        w.writeTextString(part.contentId)
        w.writeOctet(PduHeaders.PART_HEADER_CONTENT_LOCATION)
        w.writeTextString(part.fileName)
        return baos.toByteArray()
    }

    private fun resolvePartDataLength(part: OutgoingMmsPart, contentResolver: ContentResolver?): Int {
        part.rawBytes?.let { return it.size }
        part.textBody?.let { return it.toByteArray(StandardCharsets.UTF_8).size }
        val uri = part.stagedUri ?: return 0
        if (uri.scheme == "file") {
            val f = File(uri.path.orEmpty())
            if (f.exists()) return f.length().toInt()
        }
        if (part.sizeBytes > 0L) return part.sizeBytes.toInt()
        val cr = contentResolver ?: error("ContentResolver required for attachment")
        return cr.openAssetFileDescriptor(uri, "r")?.use { afd ->
            val len = afd.length
            if (len >= 0L) len.toInt() else -1
        }?.takeIf { it >= 0 } ?: run {
            cr.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val r = stream.read(buf)
                    if (r == -1) break
                    total += r
                }
                total
            } ?: error("Cannot determine attachment size")
        }
    }

    private fun openPartStream(uri: Uri, contentResolver: ContentResolver?): InputStream? {
        if (uri.scheme == "file") {
            val f = File(uri.path.orEmpty())
            return if (f.exists()) f.inputStream() else null
        }
        return contentResolver?.openInputStream(uri)
    }

    private fun buildSmilDocument(parts: List<OutgoingMmsPart>): String {
        val sb = StringBuilder()
        sb.append("<smil><head><layout><root-layout/><region id=\"Image\" fit=\"meet\"/><region id=\"Text\"/></layout></head><body>")
        val mediaParts = parts.filterNot { it.contentType.equals("text/plain", ignoreCase = true) }
        val textParts = parts.filter { it.contentType.equals("text/plain", ignoreCase = true) }

        if (mediaParts.isEmpty() && textParts.isNotEmpty()) {
            sb.append("<par dur=\"5000ms\">")
            textParts.forEach { t ->
                sb.append("<text src=\"${escapeXml(t.fileName)}\" region=\"Text\"/>")
            }
            sb.append("</par>")
        } else {
            mediaParts.forEachIndexed { idx, media ->
                sb.append("<par dur=\"5000ms\">")
                val tag = when {
                    media.contentType.startsWith("image/") -> "<img src=\"${escapeXml(media.fileName)}\" region=\"Image\"/>"
                    media.contentType.startsWith("video/") -> "<video src=\"${escapeXml(media.fileName)}\" region=\"Image\"/>"
                    media.contentType.startsWith("audio/") -> "<audio src=\"${escapeXml(media.fileName)}\"/>"
                    else -> "<ref src=\"${escapeXml(media.fileName)}\"/>"
                }
                sb.append(tag)
                if (idx == 0) {
                    textParts.forEach { t ->
                        sb.append("<text src=\"${escapeXml(t.fileName)}\" region=\"Text\"/>")
                    }
                }
                sb.append("</par>")
            }
        }
        sb.append("</body></smil>")
        return sb.toString()
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun readFromHeader(reader: PduReader): String {
        val len = reader.readValueLength()
        if (len <= 0) return ""
        val start = reader.bytesRead
        val token = reader.readOctet()
        val result = when (token) {
            PduHeaders.FROM_ADDRESS_PRESENT_TOKEN -> reader.readEncodedStringValue().text
            PduHeaders.FROM_INSERT_ADDRESS_TOKEN -> ""
            else -> ""
        }
        val remaining = len - (reader.bytesRead - start)
        if (remaining > 0) reader.skipBytes(remaining)
        return result
    }

    private fun readExpiryOrTime(reader: PduReader): Long {
        val len = reader.readValueLength()
        if (len <= 0) return 0L
        val start = reader.bytesRead
        reader.readOctet() // absolute/relative token
        val value = reader.readLongInteger()
        val remaining = len - (reader.bytesRead - start)
        if (remaining > 0) reader.skipBytes(remaining)
        return value
    }

    private fun readMessageClass(reader: PduReader): String {
        val peek = reader.peekOctet()
        return if (peek >= 0x80) {
            when (reader.readOctet()) {
                PduHeaders.MESSAGE_CLASS_PERSONAL -> "personal"
                PduHeaders.MESSAGE_CLASS_ADVERTISEMENT -> "advertisement"
                PduHeaders.MESSAGE_CLASS_INFORMATIONAL -> "informational"
                PduHeaders.MESSAGE_CLASS_AUTO -> "auto"
                else -> "personal"
            }
        } else {
            reader.readTextString()
        }
    }

    private fun sanitizeFileName(raw: String, mimeType: String): String {
        val base = raw.substringAfterLast('/').takeLast(150).replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "attachment" }
        if (base.contains('.')) return base
        val ext = when (mimeType.lowercase()) {
            "image/jpeg", "image/jpg" -> ".jpg"
            "image/png" -> ".png"
            "image/gif" -> ".gif"
            "image/webp" -> ".webp"
            "video/mp4" -> ".mp4"
            "video/3gpp" -> ".3gp"
            "audio/mpeg", "audio/mp3" -> ".mp3"
            "audio/amr" -> ".amr"
            "audio/aac" -> ".aac"
            "audio/mp4", "audio/m4a" -> ".m4a"
            "audio/ogg" -> ".ogg"
            "application/pdf" -> ".pdf"
            "text/x-vcard", "text/vcard" -> ".vcf"
            else -> ""
        }
        return "$base$ext"
    }
}
