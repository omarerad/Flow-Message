package com.flowmessage.system.pdu

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * Streaming WAP/MMS binary PDU writer writing directly to an [OutputStream].
 */
class PduWriter(private val out: OutputStream) {

    fun writeOctet(value: Int) {
        out.write(value and 0xFF)
    }

    fun writeBytes(bytes: ByteArray) {
        out.write(bytes)
    }

    fun writeShortInteger(value: Int) {
        out.write((value and 0x7F) or 0x80)
    }

    fun writeLongInteger(value: Long) {
        require(value >= 0L) { "Long-integer must be non-negative: $value" }
        if (value == 0L) {
            out.write(1)
            out.write(0)
            return
        }
        val temp = ByteArray(8)
        var v = value
        var count = 0
        while (v > 0L) {
            temp[7 - count] = (v and 0xFFL).toByte()
            v = v ushr 8
            count++
        }
        out.write(count)
        out.write(temp, 8 - count, count)
    }

    fun writeUintvar(value: Int) {
        require(value >= 0) { "Uintvar must be non-negative: $value" }
        var v = value
        val buf = ByteArray(5)
        var idx = 4
        buf[idx] = (v and 0x7F).toByte()
        v = v ushr 7
        while (v > 0) {
            idx--
            buf[idx] = ((v and 0x7F) or 0x80).toByte()
            v = v ushr 7
        }
        out.write(buf, idx, 5 - idx)
    }

    fun writeValueLength(length: Int) {
        if (length < 31) {
            out.write(length)
        } else {
            out.write(31)
            writeUintvar(length)
        }
    }

    fun writeTextString(text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        if (bytes.isNotEmpty() && (bytes[0].toInt() and 0xFF) >= 0x80) {
            out.write(0x7F) // Quote prefix when first char has high bit set
        }
        out.write(bytes)
        out.write(0x00)
    }

    fun writeEncodedStringValue(text: String, charsetMib: Int = PduHeaders.CHARSET_UTF_8) {
        val cs = PduHeaders.charsetForMib(charsetMib)
        val textBytes = text.toByteArray(cs)
        val inner = ByteArrayOutputStream(textBytes.size + 4)
        val innerWriter = PduWriter(inner)
        if (charsetMib < 0x80) {
            innerWriter.writeShortInteger(charsetMib)
        } else {
            innerWriter.writeLongInteger(charsetMib.toLong())
        }
        require(0.toByte() !in textBytes)
        if (textBytes.firstOrNull()?.toInt()?.let { it < 0 } == true) innerWriter.writeOctet(0x7f)
        innerWriter.writeBytes(textBytes)
        innerWriter.writeOctet(0x00)
        val encoded = inner.toByteArray()
        writeValueLength(encoded.size)
        writeBytes(encoded)
    }

    fun writeContentTypeWithParams(
        mimeType: String,
        charsetMib: Int? = null,
        name: String? = null,
        start: String? = null,
        relatedType: String? = null
    ) {
        val code = PduHeaders.codeForContentType(mimeType)
        val hasParams = charsetMib != null || !name.isNullOrBlank() || !start.isNullOrBlank() || !relatedType.isNullOrBlank()
        if (!hasParams && code != null) {
            writeShortInteger(code)
            return
        }
        if (!hasParams) {
            writeTextString(mimeType)
            return
        }

        val inner = ByteArrayOutputStream()
        val w = PduWriter(inner)
        if (code != null) {
            w.writeShortInteger(code)
        } else {
            w.writeTextString(mimeType)
        }
        if (charsetMib != null) {
            w.writeOctet(PduHeaders.PARAM_CHARSET)
            if (charsetMib < 0x80) w.writeShortInteger(charsetMib) else w.writeLongInteger(charsetMib.toLong())
        }
        if (!name.isNullOrBlank()) {
            w.writeOctet(PduHeaders.PARAM_NAME)
            w.writeTextString(name)
        }
        if (!relatedType.isNullOrBlank()) {
            w.writeOctet(PduHeaders.PARAM_TYPE_REL)
            val relCode = PduHeaders.codeForContentType(relatedType)
            if (relCode != null) {
                w.writeShortInteger(relCode)
            } else {
                w.writeTextString(relatedType)
            }
        }
        if (!start.isNullOrBlank()) {
            w.writeOctet(PduHeaders.PARAM_START)
            w.writeTextString(start)
        }
        val payload = inner.toByteArray()
        writeValueLength(payload.size)
        writeBytes(payload)
    }

    fun copyFrom(input: InputStream): Long {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            out.write(buffer, 0, read)
            total += read
        }
        return total
    }
}
