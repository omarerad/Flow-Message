package com.flowmessage.translation

import java.lang.Character.UnicodeScript

// Never send these spans through the model. Ordered alternatives consume complete
// links, references and amounts before considering individual numbers or symbols.
private val protected = Regex(
    listOf(
        """(?i)\b(?:[a-z][a-z0-9+.-]*://|mailto:|tel:|www\.)\S+""",
        """(?i)\b[\w.+%-]+@[\w.-]+\.[a-z]{2,}""",
        """(?i)\b(?:[\w-]+\.)+[a-z]{2,}(?:[/?#]\S*)?""",
        """(?:[a-zA-Z]:\\|(?<!\S)(?:\.{0,2}/|~/))\S+""",
        """[@#][\p{L}\p{M}\p{N}_]+""",
        """(?:\p{Sc}|\b[A-Z]{3}\b)[ \u00a0]*[+-]?\p{N}+(?:[., \u00a0]\p{N}+)*""",
        """(?<![\p{L}\p{N}])(?=[a-zA-Z0-9_-]*[0-9])[a-zA-Z0-9_-]*[a-zA-Z][a-zA-Z0-9_-]*\b""",
        """[+(\-]?\p{N}+(?:[().,/: \u00a0-]+\p{N}+)*(?:[ ]?(?i:am|pm)\b|[%\p{Sc}])?""",
        """[\p{So}\p{Sk}\p{Cf}\uFE0F\u20E3\r\n\t]| {2,}"""
    ).joinToString("|") { "(?:$it)" }
)

internal data class Content(val ranges: List<IntRange>, val mixed: Boolean) {
    fun sample(text: String) = ranges.joinToString(" ") { text.substring(it) }
}

private fun script(cp: Int) = when (val value = UnicodeScript.of(cp)) {
    UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.HANGUL -> UnicodeScript.HAN
    else -> value
}

internal fun analyze(text: String): Content {
    val ranges = mutableListOf<IntRange>()
    val scripts = mutableSetOf<UnicodeScript>()
    fun scan(start: Int, end: Int) {
        var first = -1
        var last = start
        var current: UnicodeScript? = null
        var i = start
        while (i < end) {
            val cp = text.codePointAt(i)
            val next = i + Character.charCount(cp)
            if (Character.isLetter(cp)) {
                val s = script(cp)
                scripts.add(s)
                if (current != null && current != s) {
                    ranges.add(first until last)
                    first = -1
                }
                if (first < 0) first = i
                current = s
                last = next
            } else if (first >= 0 && Character.getType(cp) in 6..8) last = next
            i = next
        }
        if (first >= 0) ranges.add(first until last)
    }
    var start = 0
    for (match in protected.findAll(text)) {
        scan(start, match.range.first)
        start = match.range.last + 1
    }
    scan(start, text.length)
    return Content(ranges, scripts.size > 1)
}

internal fun validated(input: String, output: String): String {
    val clean = output.trim()
    if (clean == input) return input
    check(clean.any(Char::isLetter) && !protected.containsMatchIn(clean))
    check('\uFFFD' !in clean && '\u0000' !in clean)
    val half = clean.length / 2
    check(half < 12 || clean.take(half).trim() != clean.drop(half).trim() ||
        input.take(input.length / 2).trim() == input.drop(input.length / 2).trim())
    return clean
}
