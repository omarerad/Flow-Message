package com.flowmessage.voice

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import android.util.Base64

/** Optional detached signature envelope. No online source or trust key by default. */
@Serializable
private data class SignedCatalogue(val payload: String, val signature: String)

@Serializable
private data class Revision(val sequence: Long, val packs: List<VoicePack>)

internal class VoiceCatalogue(private val context: Context, root: File) {
    private val verified = AtomicFile(File(root,"catalogue.json"))
    private val bundled by lazy {
        context.assets.open("voices.json").bufferedReader().use {
            Json.decodeFromString<List<VoicePack>>(it.readText())
        }
    }

    private fun read(bytes: ByteArray): Revision {
        require(bytes.size in 1..4_194_304)
        val envelope = Json.decodeFromString<SignedCatalogue>(bytes.decodeToString())
        val payload = Base64.decode(envelope.payload,Base64.DEFAULT)
        val key = context.assets.open("voice_catalogue_key.der").use {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(it.readBytes()))
        }
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(key)
        verifier.update(payload)
        require(verifier.verify(Base64.decode(envelope.signature,Base64.DEFAULT)))
        val revision = Json.decodeFromString<Revision>(payload.decodeToString())
        validateRevision(bundled,revision.packs)
        return revision
    }

    private fun current() = runCatching { read(verified.readFully()) }.getOrNull()

    @Synchronized fun load(): List<VoicePack> = current()?.packs ?: bundled

    // For a future authorized metadata transport. Verify before replacing
    // last-known-good data and reject replay or missing trusted versions.
    @Synchronized fun accept(envelope: ByteArray) {
        val next = read(envelope)
        val previous = current()
        require(next.sequence > (previous?.sequence ?: 0))
        if (previous != null) validateRevision(previous.packs,next.packs)
        val out = verified.startWrite()
        try {
            out.write(envelope)
            verified.finishWrite(out)
        } catch (failure: Exception) {
            verified.failWrite(out)
            throw failure
        }
    }
}

internal fun validateRevision(trusted: List<VoicePack>, packs: List<VoicePack>) {
    require(packs.size in 1..256 && packs.containsAll(trusted))
    require(packs.distinctBy { it.sha }.size == packs.size)
    val component = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,100}")
    val digest = Regex("[a-f0-9]{64}")
    val shared = trusted.first().files.filterKeys { it.startsWith("espeak-ng-data/") }
    for (p in packs) {
        require(p.runtime == "1.13.3" && p.family in supportedFamilies)
        require(component.matches(p.id) && component.matches(p.version))
        require(p.sha.matches(digest) && p.fingerprint.matches(digest))
        require(p.url == "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${p.id}.tar.bz2")
        require(p.license.isNotBlank() && p.revision.matches(Regex("[a-f0-9]{40}")))
        require(p.size in 1..300_000_000L && p.unpacked in 1..600_000_000L)
        require(p.files.size < 1024 && p.files.values.all { it in 0..p.unpacked })
        require(p.files.values.sum() == p.unpacked)
        require(p.model.matches(component) && p.model.endsWith(".onnx"))
        require(p.files.filterKeys { it.startsWith("espeak-ng-data/") } == shared)
        val permitted = setOf(p.model,p.model+".json","README.md","LICENSE","MODEL_CARD","tokens.txt",
            "voices.bin","lexicon-us-en.txt","lexicon-gb-en.txt","lexicon-zh.txt")
        require(p.files.keys.all { it in shared || it in permitted })
        require(p.files.keys.containsAll(listOf(p.model,"tokens.txt")))
        require(p.family == "Piper" || "voices.bin" in p.files)
        require(p.speakers.size in 1..128 && p.speakers.distinct() == p.speakers)
        require(p.speakers.all { it.isNotBlank() && '/' !in it })
        require(p.speakerIds.isEmpty() || p.speakerIds.size == p.speakers.size)
        require(p.locales.isEmpty() || p.locales.size == p.speakers.size)
        require(p.speakers.indices.all { i -> trusted.any { existing ->
            existing.family == p.family && existing.speakers.indices.any { existing.locale(it) == p.locale(i) }
        } })
    }
}
