package com.flowmessage.util

import java.text.Normalizer

/** A case-insensitive substring query that treats canonically equivalent text alike. */
internal class SearchText(query: String) {
    private val normalizedQuery = Normalizer.normalize(query, Normalizer.Form.NFC)
    private val scriptQuery = normalizedQuery.foldArabicSearchForms()

    fun matches(text: String): Boolean =
        text.contains(normalizedQuery, ignoreCase = true) ||
            (scriptQuery.isNotEmpty() && text.any { it >= '\u0080' } &&
                Normalizer.normalize(text, Normalizer.Form.NFC).foldArabicSearchForms().contains(scriptQuery, ignoreCase = true))

    private fun String.foldArabicSearchForms(): String {
        if (none { it in '\u0600'..'\u06ff' }) return this
        return buildString(length) {
            for (character in this@foldArabicSearchForms) {
                when (character) {
                    '\u064a' -> append('\u06cc')
                    '\u0643' -> append('\u06a9')
                    '\u0640', in '\u064b'..'\u0652', '\u0670', '\u200c' -> Unit
                    else -> append(character)
                }
            }
        }
    }
}
