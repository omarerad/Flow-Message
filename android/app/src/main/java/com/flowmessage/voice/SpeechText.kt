package com.flowmessage.voice

import com.flowmessage.translation.Packs
import java.util.Locale

internal object SpeechText {
    private val link = Regex("""(?i)\b(?:https?://|www\.)\S+""")
    private val email = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val numbers = Regex("""\d{5,}""")
    private val whitespace = Regex("""\s+""")
    private val symbols = Regex("""[\p{So}\p{Cs}\u200d\ufe0f\u202a-\u202e\u2066-\u2069]""")

    fun normalize(text: String, lang: String): String {
        val english = lang == "en"
        val clean = text.replace(link, if (english) " link " else " ")
            .replace(email, if (english) " email address " else " ")
            .replace(symbols, " ")
            .replace('\u200c',' ')
        val digits = buildString {
            for (c in clean) append(c.digitToIntOrNull()?.digitToChar() ?: c)
        }
        return digits.replace(numbers) { it.value.toList().joinToString(" ") }
            .replace(whitespace," ").trim()
    }

    // Keep complete words and prefer nearby sentence or clause boundaries.
    fun chunks(text: String, lang: String): List<String> {
        if (text.length <= 48 && lang != "zh") return listOf(text.trim()).filter { it.any(Char::isLetterOrDigit) }
        val result = mutableListOf<String>()
        // Keep successive JNI calls comparable in duration. A long second
        // phrase can exhaust the first buffer, especially at 1.5x.
        val max = when (lang) { "zh" -> 21; "ar", "fa" -> 52; else -> 56 }
        var start = 0
        while (start < text.length) {
            var end = minOf(text.length, start + max)
            if (end < text.length) {
                val range = end - 1 downTo start + max / 3
                // Keep digit-by-digit codes together, including normalized OTPs.
                fun boundary(i: Int) = text[i].isWhitespace() &&
                    !(text[i-1].isDigit() && text.getOrNull(i+1)?.isDigit() == true)
                val cut = range.firstOrNull { text[it] in "。！？؟" ||
                    (text[it] in ".!?;" && text[it+1].isWhitespace()) }
                    ?: range.firstOrNull { text[it] in "，،," && !text[it+1].isDigit() }
                    ?: ((if (start == 0 && lang == "en") 39 else end) downTo start+1).firstOrNull(::boundary)
                    ?: if (lang == "zh") null else
                        (end until minOf(text.length,start+126)).firstOrNull(::boundary)
                if (cut != null) end = cut+1
                if (text[end-1].isHighSurrogate()) end--
            }
            val piece = text.substring(start,end).trim()
            if (piece.any(Char::isLetterOrDigit)) result.add(piece)
            start = end
        }
        return result
    }

    suspend fun supports(text: String, lang: String): Boolean {
        val letters = text.filter(Char::isLetter)
        if (letters.isEmpty()) return text.any(Char::isDigit)
        val scripts = letters.map { Character.UnicodeScript.of(it.code) }.toSet()
        val expected = when (lang) {
            "ar","fa" -> Character.UnicodeScript.ARABIC
            "ru" -> Character.UnicodeScript.CYRILLIC
            "zh" -> Character.UnicodeScript.HAN
            else -> Character.UnicodeScript.LATIN
        }
        if (scripts != setOf(expected)) return false
        if (lang == "zh" || lang == "ru") return true
        val identified = Packs.engine.identify(text.take(500))
        if (identified != null) return identified == lang
        // Play Services detection can be unavailable offline. Require positive
        // evidence for languages sharing the same writing system.
        val words = text.lowercase(Locale.ROOT).split(Regex("""[^\p{L}]+""")).toSet()
        val hints = when (lang) {
            "en" -> setOf("hello","hi","okay","thanks","the","your","you","this","is","have","will","and","for","with","please","from","are","that","we","to")
            "fa" -> setOf("سلام","پیام","شما","برای","است","این","که","به","از","را")
            "ar" -> setOf("مرحبا","السلام","عليكم","هذه","من","في","على","إلى","أن","هذا")
            "es" -> setOf("hola","para","que","los","las","con","el","es","una")
            "pt" -> setOf("olá","não","mensagem","uma","que","com","sua","em")
            "de" -> setOf("hallo","ist","die","der","das","und","ich","du","für")
            else -> emptySet()
        }
        return words.count { it in hints } >= if (letters.length < 10) 1 else 2
    }
}
