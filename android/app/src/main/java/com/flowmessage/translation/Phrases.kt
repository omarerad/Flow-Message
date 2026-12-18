package com.flowmessage.translation

// Session-only caches never survive a change to this table or pipeline.
internal data class Phrase(val from: String, val to: String, val input: String, val output: String)

private val reviewed = listOf(
    Phrase("en", "bn", "hi", "হাই"),
    Phrase("bn", "en", "হাই", "Hi")
)

internal fun correction(text: String, content: Content, target: String, source: String?): Pair<String, String>? {
    val range = content.ranges.singleOrNull() ?: return null
    val core = text.substring(range)
    val rule = reviewed.singleOrNull {
        it.to == target && (source == null || it.from == source) && it.input == core.replaceFirstChar { ch -> ch.lowercaseChar() }
    } ?: return null
    val rest = text.removeRange(range)
    if (rest.codePoints().anyMatch { Character.isLetterOrDigit(it) || it == 64 || it == 35 }) return null
    return rule.from to text.replaceRange(range, rule.output)
}
