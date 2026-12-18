package com.flowmessage.translation

import androidx.compose.runtime.*
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.TranslationOptions
import com.flowmessage.system.SharedLocation
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class Original(val id: String, val text: String)
internal fun Message.original() = Original("$isMms:$id:$dateTimestamp", text)
internal fun Message.eligible() = !isScheduled && localContactText == null &&
    text.any(Char::isLetter) && SharedLocation.fromMessage(text) == null && !text.startsWith("BEGIN:VCARD", true)

private val address = Regex("""(?i)(?:https?://|www\.)\S+|\S+@\S+\.\S+|\b[\w.-]+\.[a-z]{2,}(?:/\S*)?""")
private val code = Regex("""(?i)(?=.*\d)[a-z0-9-]{4,10}""")
internal fun Message.automaticCandidate() = sender != MessageSender.ME && !isOtp && eligible() &&
    !code.matches(text.trim()) && address.replace(text, "").any(Char::isLetter)

internal data class ResultText(val source: String, val text: String, val original: Boolean = false)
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
    private val order = LinkedHashSet<Original>()
    private val detected = LinkedHashMap<Original, String?>()
    private var size = 0

    operator fun get(key: Original) = results[key]
    fun forgetSource(key: Original) {
        detected.remove(key)
        remove(key)
    }
    fun toggle(key: Original) { results[key]?.let { results[key] = it.copy(original = !it.original) } }
    fun retain(messages: List<Message>) {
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
        order.remove(key)
        results.remove(key)?.let { size -= key.text.length + it.text.length }
    }
    fun clear() {
        results.clear()
        order.clear()
        detected.clear()
        size = 0
    }

    suspend fun run(key: Original, target: String, source: String? = null,
                    auto: TranslationOptions? = null, draft: Boolean = false): Outcome = active.withLock {
        try {
            if (!draft && source == null) results[key]?.let {
                order.remove(key)
                order.add(key)
                return Outcome.Ready(it)
            }
            val from = source ?: (if (!draft && detected.containsKey(key)) detected[key]
                else engine.identify(key.text).also {
                    if (!draft && key.text.length < 1024) {
                        detected[key] = it
                        if (detected.size > 150) detected.remove(detected.keys.first())
                    }
                }) ?: return Outcome.Unknown
            if (from == target || auto?.excluded?.contains(from) == true) return Outcome.Same
            val needed = missing(setOf(from, target))
            if (needed.isNotEmpty()) return Outcome.Missing(from, needed)
            val value = ResultText(from, engine.translate(key.text, from, target))
            currentCoroutineContext().ensureActive()
            if (!draft) {
                remove(key)
                results[key] = value
                order.add(key)
                size += key.text.length + value.text.length
                while (order.size > 150 || size > 850_000) remove(order.first())
            }
            Outcome.Ready(value)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { Outcome.Failed }
    }
}
