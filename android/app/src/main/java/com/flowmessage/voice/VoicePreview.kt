package com.flowmessage.voice

import android.util.AtomicFile
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.CRC32

internal data class VoicePreview(val pcm: FloatArray, val rate: Int)

// Stored inside the versioned, private pack directory so removing the pack
// also removes its previews. Invalidate if the sample or speaker changes.
internal class PreviewFile(dir: File, pack: VoicePack, speaker: Int) {
    private val file = AtomicFile(File(dir, ".preview-$speaker"))
    private val identity = listOf("pcm-v1", pack.runtime, pack.preset(speaker),
        pack.speakerIds.getOrNull(speaker) ?: speaker, pack.locale(speaker).toLanguageTag(),
        pack.sample(speaker)).hashCode()

    fun read(): VoicePreview? {
        val bytes = try {
            file.openRead().use { input ->
                val size = input.channel.size()
                if (size !in 16L..MAX_BYTES || size % 4 != 0L) return null
                ByteArray(size.toInt()).also { DataInputStream(input).readFully(it) }
            }
        } catch (_: IOException) {
            return null
        }
        val data = ByteBuffer.wrap(bytes)
        if (data.int != identity) return null
        val rate = data.int
        if (rate !in 8000..48000 || data.int != checksum(bytes)) return null
        val pcm = FloatArray(data.remaining() / 4)
        data.asFloatBuffer().get(pcm)
        if (pcm.any { !it.isFinite() || it !in -1f..1f }) return null
        return VoicePreview(pcm, rate)
    }

    fun save(sample: VoicePreview) {
        if (sample.pcm.size > (MAX_BYTES - 12) / 4) return
        val data = ByteBuffer.allocate(12 + sample.pcm.size * 4)
        data.putInt(identity).putInt(sample.rate).putInt(0)
        data.asFloatBuffer().put(sample.pcm)
        data.putInt(8, checksum(data.array()))
        val output = try { file.startWrite() } catch (_: IOException) { return }
        try {
            output.write(data.array())
            file.finishWrite(output)
        } catch (_: IOException) {
            // A full disk must not prevent playback.
            file.failWrite(output)
        }
    }

    fun delete() = file.delete()

    private fun checksum(bytes: ByteArray) = CRC32().apply {
        update(bytes, 0, 8)
        update(bytes, 12, bytes.size - 12)
    }.value.toInt()

    private companion object {
        const val MAX_BYTES = 4L * 1024 * 1024
    }
}
