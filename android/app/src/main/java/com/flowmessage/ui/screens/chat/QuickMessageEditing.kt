package com.flowmessage.ui.screens.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.flowmessage.data.model.QuickMessage

internal data class QuickMessageExpansion(
    val start: Int,
    val expanded: String,
    val shortcut: String,
    val translation: Boolean = false
) {
    private val end: Int get() = start + expanded.length

    fun afterEdit(before: String, after: String): QuickMessageExpansion? {
        if (before == after) return this
        val prefix = before.commonPrefixWith(after).length
        if (prefix >= end) return this
        val suffix = before.substring(prefix).commonSuffixWith(after.substring(prefix)).length
        return if (before.length - suffix <= start) {
            copy(start = start + after.length - before.length)
        } else {
            null
        }
    }

    fun undo(value: TextFieldValue): TextFieldValue? {
        if (value.composition != null || !value.text.startsWith(expanded, start)) return null
        fun adjust(index: Int) = when {
            index <= start -> index
            index >= end -> index + shortcut.length - expanded.length
            else -> start + shortcut.length
        }
        return TextFieldValue(
            value.text.replaceRange(start, end, shortcut),
            TextRange(adjust(value.selection.start), adjust(value.selection.end))
        )
    }
}

internal fun expandQuickMessage(
    value: TextFieldValue,
    messages: List<QuickMessage>
): Pair<TextFieldValue, QuickMessageExpansion>? {
    if (value.composition != null || !value.selection.collapsed) return null
    val cursor = value.selection.end
    val start = value.text.take(cursor).indexOfLast(Char::isWhitespace) + 1
    val token = value.text.substring(start, cursor)
    if (token.isEmpty() || '@' in token || '/' in token || token.startsWith("www.", ignoreCase = true)) return null
    if (cursor < value.text.length && !value.text[cursor].isWhitespace()) return null
    val message = messages.firstOrNull { it.shortcut.equals(token, ignoreCase = true) } ?: return null
    val replacement = message.message + " "
    return TextFieldValue(
        value.text.replaceRange(start, cursor, replacement),
        TextRange(start + replacement.length)
    ) to QuickMessageExpansion(start, message.message, token)
}

internal fun insertQuickMessage(value: TextFieldValue, message: String): TextFieldValue {
    val start = value.selection.min
    val end = value.selection.max
    val leadingSpace = start > 0 && !value.text[start - 1].isWhitespace() && !message.first().isWhitespace()
    val trailingSpace = end < value.text.length && !value.text[end].isWhitespace() && !message.last().isWhitespace()
    val replacement = (if (leadingSpace) " " else "") + message + if (trailingSpace) " " else ""
    return TextFieldValue(value.text.replaceRange(start, end, replacement), TextRange(start + replacement.length))
}
