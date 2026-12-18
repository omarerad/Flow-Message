package com.flowmessage.translation

internal data class Candidate(val code: String?, val confidence: Float)

private const val HIGH = .90f
private const val MEDIUM = .75f
private const val LOW = .50f
private const val MARGIN = .15f
private val words = Regex("""\p{L}[\p{L}\p{M}]*""")
private val acronym = Regex("""\p{Lu}{1,5}""")

internal fun brief(text: String): Boolean =
    text.codePoints().filter { Character.isLetter(it) }.limit(8).count() < 8 &&
        words.findAll(text).take(3).count() < 3

internal fun resolve(text: String, candidates: List<Candidate>, context: String?): String? {
    // Isolated greetings have very little evidence. Only the reviewed greeting
    // bypasses ranking. Other hints require agreement with the detector.
    if (text == "hi" || text == "Hi") return "en"
    val ranked = candidates.sortedByDescending { it.confidence }
    val best = ranked.firstOrNull() ?: return null
    val code = best.code ?: return null
    if (acronym.matches(text.trim())) return null
    val gap = best.confidence - (ranked.getOrNull(1)?.confidence ?: 0f)
    if (gap < MARGIN || best.confidence < LOW) return null
    val greeting = when (text.lowercase()) {
        "hello" -> "en"
        "hola" -> "es"
        "bonjour" -> "fr"
        "नमस्ते" -> "hi"
        else -> null
    }
    if (gap >= .35f && (code == greeting || best.confidence >= MEDIUM)) return code
    return code.takeIf {
        best.confidence >= HIGH || (best.confidence >= MEDIUM && !brief(text)) || context == code
    }
}
