package com.flowmessage.translation

import androidx.compose.runtime.*
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.TranslationOptions
import com.flowmessage.system.SharedLocation
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class Original(val id: String, val text: String, val sender: String? = null, val time: Long = 0)

// English is included in ML Kit. Other destinations require a downloaded pack.
internal fun availableTranslations(installed: Set<String>, source: String?): List<String> =
    (installed + "en").filterNot { it == source }

internal fun Conversation.translationIdentity(thread: String = id): String? {
    val addresses = participantAddresses.ifEmpty { listOfNotNull(phoneNumber?.takeIf(String::isNotBlank)) }
    if (addresses.isEmpty()) return null
    return java.security.MessageDigest.getInstance("SHA-256")
        .digest((thread + "\u0000" + addresses.sorted().joinToString("\u0000")).toByteArray())
        .joinToString("") { "%02x".format(it) }
}
internal fun Message.original() = Original("$isMms:$id:$dateTimestamp", text,
    senderAddress.takeIf { sender == MessageSender.THEM && !isOtp }, dateTimestamp)
internal fun Message.eligible() = !isScheduled && localContactText == null &&
    text.any(Char::isLetter) && SharedLocation.fromMessage(text) == null && !text.startsWith("BEGIN:VCARD", true)

private val address = Regex("""(?i)(?:https?://|www\.)\S+|\S+@\S+\.\S+|\b[\w.-]+\.[a-z]{2,}(?:/\S*)?""")
private val code = Regex("""(?i)(?=.*\d)[a-z0-9-]{4,10}""")
internal fun Message.automaticCandidate() = sender != MessageSender.ME && !isOtp && eligible() &&
    !code.matches(text.trim()) && address.replace(text, "").any(Char::isLetter)

internal data class ResultText(val source: String, val target: String, val text: String, val original: Boolean = false)
internal sealed interface Outcome {
    data class Ready(val result: ResultText) : Outcome
    data class Missing(val source: String, val codes: Set<String>) : Outcome
    data object Unknown : Outcome
    data object Same : Outcome
    data object Failed : Outcome
}

// Session lifetime is a single foreground conversation with fixed incoming preferences.
internal class TranslationSession(
    private val engine: TranslationEngine,
    private val missing: (Set<String>) -> Set<String>
) {
    private val active = Mutex()
    private val results = mutableStateMapOf<Original, ResultText>()
    private val manual = mutableSetOf<Original>()
    private val order = LinkedHashSet<Original>()
    private val detected = LinkedHashMap<Original, String>()
    private var size = 0
    private var revision = 0

    operator fun get(key: Original) = results[key]
    fun toggle(key: Original) { results[key]?.let { results[key] = it.copy(original = !it.original) } }
    fun retain(messages: List<Message>) {
        revision++
        if (order.isEmpty() && detected.isEmpty()) return
        val live = HashSet<Original>()
        for (message in messages) {
            val key = message.original()
            if (key in order || key in detected) live.add(key)
        }
        order.filterNot { it in live }.forEach { remove(it) }
        detected.keys.retainAll(live)
    }
    private fun remove(key: Original) {
        manual.remove(key)
        order.remove(key)
        results.remove(key)?.let { size -= key.text.length + it.text.length }
    }
    fun clear() {
        revision++
        results.clear()
        manual.clear()
        order.clear()
        detected.clear()
        size = 0
    }

    private fun context(key: Original): String? {
        if (key.sender.isNullOrBlank()) return null
        return detected.entries.filter { (previous, _) ->
            previous.sender == key.sender && key.time - previous.time in 1L..900_000L
        }.sortedByDescending { it.key.time }.take(4).map { it.value }.distinct().singleOrNull()
    }

    private suspend fun detect(key: Original, sample: String): String? {
        detected[key]?.let { return it }
        val before = revision
        val guesses = engine.candidates(sample)
        currentCoroutineContext().ensureActive()
        val direct = resolve(sample, guesses, null)
        if (direct == null) return resolve(sample, guesses, context(key))
        if (before == revision && key.sender != null && !brief(sample) && key.text.length < 1024) {
            detected[key] = direct
            if (detected.size > 150) detected.remove(detected.keys.first())
        }
        return direct
    }

    private suspend fun content(text: String) = withContext(Dispatchers.Default) {
        analyze(text)
    }

    suspend fun sourceFor(key: Original): String? = active.withLock {
        results[key]?.source ?: run {
            val parts = content(key.text)
            if (parts.mixed || parts.ranges.isEmpty()) null else detect(key, parts.sample(key.text))
        }
    }

    private suspend fun translate(key: Original, target: String, source: String?,
                                  excluded: Set<String>): Outcome {
        val text = key.text
        val parts = content(text)
        if (parts.ranges.isEmpty() || parts.ranges.size > 64 || text.length > 32_768) return Outcome.Unknown
        val rule = correction(text, parts, target, source)
        val common = source ?: rule?.first ?: if (parts.mixed) null else detect(key, parts.sample(text))
        if (common == null && !parts.mixed) return Outcome.Unknown
        if (common == target || common in excluded) return Outcome.Same
        if (rule != null) {
            val needed = missing(setOf(rule.first, target))
            if (needed.isNotEmpty()) return Outcome.Missing(rule.first, needed)
            return Outcome.Ready(ResultText(rule.first, target, rule.second))
        }

        val out = StringBuilder()
        var cursor = 0
        var translatedFrom: String? = null
        var unchanged = false
        for (range in parts.ranges) {
            val input = text.substring(range)
            val from = if (parts.mixed) engine.identify(input) else common
            if (from == null || from == target || from in excluded || (source != null && from != source)) continue
            val needed = missing(setOf(from, target))
            if (needed.isNotEmpty()) {
                if (!parts.mixed) return Outcome.Missing(from, needed)
                continue
            }
            // The original boundary punctuation is appended verbatim below. Some
            // models also supply a terminal mark even when the input omitted it.
            val raw = engine.translate(input, from, target).trimEnd()
            val next = text.getOrNull(range.last + 1)
            val output = validated(input, if (next != null && next in "?!.,…؟।。！？،" && raw.endsWith(next)) {
                raw.trimEnd(next)
            } else raw)
            if (input == output) {
                unchanged = true
                continue
            }
            // The existing indicator can describe one source only.
            if (translatedFrom != null && translatedFrom != from) return Outcome.Unknown
            translatedFrom = from
            out.append(text, cursor, range.first).append(output)
            cursor = range.last + 1
        }
        val from = translatedFrom ?: return if (unchanged) Outcome.Same else Outcome.Unknown
        return Outcome.Ready(ResultText(from, target, out.append(text, cursor, text.length).toString()))
    }

    suspend fun run(key: Original, target: String, source: String? = null,
                    auto: TranslationOptions? = null, draft: Boolean = false): Outcome = active.withLock {
        try {
            if (auto?.enabled == false) return Outcome.Unknown
            val before = revision
            val to = engine.language(target) ?: return Outcome.Unknown
            val explicit = source?.let { engine.language(it) ?: return Outcome.Unknown }
            val cached = if (draft) null else results[key]
            if (cached != null && (auto != null && key in manual ||
                    (cached.target == to && (explicit == null || explicit == cached.source) &&
                        cached.source !in auto?.excluded.orEmpty()))) {
                order.remove(key)
                order.add(key)
                if (auto == null) manual.add(key)
                val result = if (auto == null && cached.original) cached.copy(original = false) else cached
                results[key] = result
                return Outcome.Ready(result)
            }
            val outcome = translate(key, to, explicit, auto?.excluded.orEmpty())
            currentCoroutineContext().ensureActive()
            if (before != revision) return Outcome.Unknown
            if (!draft && outcome is Outcome.Ready) {
                remove(key)
                results[key] = outcome.result
                if (auto == null) manual.add(key)
                order.add(key)
                size += key.text.length + outcome.result.text.length
                while (order.size > 150 || size > 850_000) remove(order.first())
            }
            outcome
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { Outcome.Failed }
    }
}
