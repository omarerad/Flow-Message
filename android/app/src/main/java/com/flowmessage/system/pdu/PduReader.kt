package com.flowmessage.system.pdu

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

data class EncodedStringValue(
    val charset: Int,
    val text: String
)

data class ContentTypeInfo(
    val mimeType: String,
    val charset: Int? = null,
    val name: String? = null,
    val start: String? = null,
    val relatedType: String? = null
)

/**
 * Streaming WAP/MMS binary PDU reader (OMA-MMS-ENC / WAP-230-WSP).
 */
class PduReader(private val input: InputStream) {

    private var pushedBack: Int = -1
    var bytesRead: Long = 0L
        private set

    fun readOctet(): Int {
        if (pushedBack != -1) {
            val b = pushedBack
            pushedBack = -1
            bytesRead++
            return b
        }
        val b = input.read()
        if (b != -1) bytesRead++
        return b
    }

    fun requireOctet(): Int {
        val b = readOctet()
        if (b == -1) throw EOFException("Unexpected end of MMS PDU stream")
        return b
    }

    fun peekOctet(): Int {
        if (pushedBack == -1) {
            val b = input.read()
            if (b == -1) return -1
            pushedBack = b
        }
        return pushedBack
    }

    fun unreadOctet(b: Int) {
        check(pushedBack == -1) { "Only 1-byte pushback supported" }
        pushedBack = b and 0xFF
        bytesRead--
    }

    fun readBytes(length: Int): ByteArray {
        require(length in 0..(8 * 1024 * 1024))
        val out = ByteArray(length)
        var offset = 0
        if (pushedBack != -1 && length > 0) {
            out[0] = pushedBack.toByte()
            pushedBack = -1
            offset = 1
            bytesRead++
        }
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read == -1) throw EOFException("Unexpected EOF reading $length bytes")
            offset += read
            bytesRead += read
        }
        return out
    }

    fun skipBytes(length: Long) {
        var remaining = length
        if (pushedBack != -1 && remaining > 0) {
            pushedBack = -1
            remaining--
            bytesRead++
        }
        val buffer = ByteArray(4096)
        while (remaining > 0) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read == -1) throw EOFException("Unexpected EOF skipping $length bytes")
            remaining -= read
            bytesRead += read
        }
    }

    fun copyExactTo(length: Long, dest: java.io.OutputStream) {
        var remaining = length
        if (pushedBack != -1 && remaining > 0) {
            dest.write(pushedBack)
            pushedBack = -1
            remaining--
            bytesRead++
        }
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read == -1) throw EOFException("Unexpected EOF copying $length bytes")
            dest.write(buffer, 0, read)
            remaining -= read
            bytesRead += read
        }
    }

    fun readUintvar(): Int {
        var result = 0
        var count = 0
        while (true) {
            val b = requireOctet()
            require(count < 5 && result <= (Int.MAX_VALUE ushr 7))
            result = (result shl 7) or (b and 0x7F)
            count++
            if ((b and 0x80) == 0) return result
        }
    }

    fun readShortInteger(): Int {
        val b = requireOctet()
        return b and 0x7F
    }

    fun readLongInteger(): Long {
        val len = requireOctet()
        if (len > 8) throw IOException("Long-integer length $len > 8")
        var result = 0L
        repeat(len) {
            result = (result shl 8) or (requireOctet().toLong() and 0xFFL)
        }
        return result
    }

    fun readIntegerValue(): Long {
        val peek = peekOctet()
        if (peek == -1) throw EOFException("Unexpected EOF reading integer")
        return if (peek >= 0x80) {
            readShortInteger().toLong()
        } else {
            readLongInteger()
        }
    }

    fun readValueLength(): Int {
        val first = requireOctet()
        return when {
            first < 31 -> first
            first == 31 -> readUintvar()
            else -> throw IOException("Invalid Value-length prefix: 0x${first.toString(16)}")
        }
    }

    /**
     * Reads a null-terminated WSP Text-string (skipping optional Quote 0x7F).
     */
    fun readTextStringBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        var first = requireOctet()
        if (first == 0x7F) {
            first = requireOctet()
        }
        var current = first
        while (current != 0) {
            require(out.size() < 65536)
            out.write(current)
            current = requireOctet()
        }
        return out.toByteArray()
    }

    fun readTextString(): String = String(readTextStringBytes(), StandardCharsets.UTF_8)

    fun readEncodedStringValue(): EncodedStringValue {
        val peek = peekOctet()
        if (peek == -1) throw EOFException("Unexpected EOF reading Encoded-string-value")
        // Simple Text-string (not length-prefixed)
        if (peek >= 0x20 || peek == 0x00) {
            val text = readTextString()
            return EncodedStringValue(PduHeaders.CHARSET_UTF_8, text)
        }
        val length = readValueLength()
        if (length == 0) return EncodedStringValue(PduHeaders.CHARSET_UTF_8, "")
        val startPos = bytesRead
        val charset = readIntegerValue().toInt()
        val consumed = (bytesRead - startPos).toInt()
        val remaining = (length - consumed).coerceAtLeast(0)
        val rawBytes = if (remaining > 0) readBytes(remaining) else ByteArray(0)
        val trimmed = if (rawBytes.isNotEmpty() && rawBytes.last() == 0.toByte()) {
            rawBytes.copyOf(rawBytes.size - 1)
        } else {
            rawBytes
        }
        val cs = PduHeaders.charsetForMib(charset)
        val offset = if (trimmed.firstOrNull()?.toInt() == 0x7f) 1 else 0
        return EncodedStringValue(charset, String(trimmed, offset, trimmed.size - offset, cs))
    }

    fun readContentType(): ContentTypeInfo {
        val peek = peekOctet()
        if (peek == -1) throw EOFException("Unexpected EOF reading Content-Type")
        if (peek >= 0x80) {
            val code = readShortInteger()
            return ContentTypeInfo(
                mimeType = PduHeaders.wellKnownContentTypeForCode(code) ?: "application/octet-stream"
            )
        }
        if (peek >= 0x20) {
            return ContentTypeInfo(mimeType = readTextString())
        }

        val length = readValueLength()
        val startBytes = bytesRead
        val mediaPeek = peekOctet()
        val mimeType = when {
            mediaPeek >= 0x80 -> {
                val code = readShortInteger()
                PduHeaders.wellKnownContentTypeForCode(code) ?: "application/octet-stream"
            }
            mediaPeek in 0..30 -> {
                readLongInteger()
                "application/octet-stream"
            }
            else -> readTextString()
        }

        var charset: Int? = null
        var name: String? = null
        var start: String? = null
        var relatedType: String? = null

        while (bytesRead - startBytes < length) {
            val paramTag = requireOctet()
            when (paramTag) {
                PduHeaders.PARAM_CHARSET -> {
                    val p = peekOctet()
                    charset = if (p >= 0x80 || p in 0..30) {
                        readIntegerValue().toInt()
                    } else {
                        val csName = readTextString().lowercase()
                        when {
                            csName.contains("utf-8") -> PduHeaders.CHARSET_UTF_8
                            csName.contains("utf-16") -> PduHeaders.CHARSET_UTF_16
                            csName.contains("iso-8859-1") -> PduHeaders.CHARSET_ISO_8859_1
                            csName.contains("ascii") -> PduHeaders.CHARSET_US_ASCII
                            else -> PduHeaders.CHARSET_UTF_8
                        }
                    }
                }
                PduHeaders.PARAM_NAME, PduHeaders.PARAM_NAME_V14,
                PduHeaders.PARAM_FILENAME, PduHeaders.PARAM_FILENAME_V14 -> {
                    name = readTextString()
                }
                PduHeaders.PARAM_START -> {
                    start = readTextString()
                }
                PduHeaders.PARAM_TYPE_REL, PduHeaders.PARAM_TYPE -> {
                    val p = peekOctet()
                    relatedType = if (p >= 0x80) {
                        PduHeaders.wellKnownContentTypeForCode(readShortInteger())
                    } else if (p in 0..30) {
                        readLongInteger().toString()
                    } else {
                        readTextString()
                    }
                }
                else -> {
                    if (paramTag < 0x80) {
                        // Untyped parameter name + value
                        unreadOctet(paramTag)
                        readTextString()
                        skipGenericValue()
                    } else {
                        skipGenericValue()
                    }
                }
            }
        }

        val over = (bytesRead - startBytes) - length
        require(over == 0L) { "Invalid Content-Type length" }

        return ContentTypeInfo(
            mimeType = mimeType,
            charset = charset,
            name = name,
            start = start,
            relatedType = relatedType
        )
    }

    fun skipGenericValue() {
        val b = peekOctet()
        if (b == -1) return
        when {
            b >= 0x80 -> readOctet() // Short-integer
            b == 0x7F || b >= 0x20 || b == 0x00 -> readTextStringBytes() // Text-string
            else -> {
                val len = readValueLength()
                if (len > 0) skipBytes(len.toLong())
            }
        }
    }
}
