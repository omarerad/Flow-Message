package com.flowmessage.system

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.sqrt

internal data class SpamModelSignal(val elevated: Boolean, val version: String)

/** Feature hashing and length normalization match tools/spam/train.py. */
internal class OfflineSpamModel private constructor(
    private val threshold: Float,
    private val bias: Float,
    private val weights: FloatArray
) {
    fun evaluate(message: String): SpamModelSignal? {
        if (message.length > 1_024) return null
        val ascii = buildString(message.length) {
            message.forEach { append(if (it.code < 128) it.lowercaseChar() else ' ') }
        }
        val words = word.findAll(urlOrEmail.replace(ascii, " ")).map { it.value }.toList()
        if (words.size < 4 || words.count { it in englishMarkers } < 2) return null
        val latin = ascii.count { it in 'a'..'z' }
        val letters = message.count(Char::isLetter)
        if (letters == 0 || latin * 5 < letters * 4) return null

        val indices = BooleanArray(FEATURE_COUNT)
        for (token in words) indices[hash('w', token, 0, token.length)] = true
        val padded = words.joinToString(" ", " ", " ")
        for (length in 3..5) {
            for (start in 0..padded.length - length) indices[hash('c', padded, start, length)] = true
        }
        var sum = 0.0
        var count = 0
        for (index in indices.indices) {
            if (indices[index]) {
                sum += weights[index]
                count++
            }
        }
        return SpamModelSignal(bias + sum / sqrt(count.coerceAtLeast(1).toDouble()) >= threshold, VERSION)
    }

    private fun hash(prefix: Char, value: String, start: Int, length: Int): Int {
        var result = (FNV_OFFSET xor prefix.code) * FNV_PRIME
        for (index in start until start + length) result = (result xor value[index].code) * FNV_PRIME
        return result and (FEATURE_COUNT - 1)
    }

    companion object {
        private const val FEATURE_COUNT = 8192
        private const val BYTES = 32784
        private const val FNV_OFFSET = 0x811c9dc5.toInt()
        private const val FNV_PRIME = 16777619
        const val VERSION = "uci-fsp1"
        private val word = Regex("[a-z]+")
        private val urlOrEmail = Regex("""(?:https?://|www\.)\S+|\S+@\S+""")
        private val englishMarkers = setOf(
            "your", "you", "the", "to", "and", "from", "for", "are", "with", "this", "have", "will",
            "has", "can", "was", "that", "not", "please", "now", "only", "is", "on", "of", "in"
        )

        fun load(input: InputStream): OfflineSpamModel? {
            val bytes = ByteArray(BYTES)
            val stream = DataInputStream(input)
            try {
                stream.readFully(bytes)
            } catch (_: EOFException) {
                return null
            }
            if (stream.read() != -1) return null
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (data.int != 0x31505346) return null
            val crc = CRC32().apply { update(bytes, 0, BYTES - Int.SIZE_BYTES) }.value
            if (data.getInt(BYTES - Int.SIZE_BYTES).toUInt().toLong() != crc) return null
            val threshold = data.float
            val bias = data.float
            val weights = FloatArray(FEATURE_COUNT) { data.float }
            if (!threshold.isFinite() || !bias.isFinite() || weights.any { !it.isFinite() }) return null
            return OfflineSpamModel(threshold, bias, weights)
        }
    }
}
