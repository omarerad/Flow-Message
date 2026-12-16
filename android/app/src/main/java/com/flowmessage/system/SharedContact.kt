package com.flowmessage.system

import com.flowmessage.data.model.UserProfile

data class SharedContact(val name: String, val numbers: List<String>) {
    fun asText(): String = (listOf(name) + numbers).joinToString("\n")

    fun asVCard(): String = contactVCard(name, numbers)
}

internal fun UserProfile.asVCard(): String =
    contactVCard(name.trim(), listOf(phone.trim()).filter(String::isNotEmpty), email.trim(), address.trim())

private fun contactVCard(name: String, numbers: List<String>, email: String = "", address: String = ""): String =
    buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        appendFoldedLine("FN:${escapeVCardText(name)}")
        appendFoldedLine("N:${escapeVCardText(name)};;;;")
        numbers.forEach { number ->
            appendFoldedLine("TEL:${escapeVCardText(number)}")
        }
        if (email.isNotEmpty()) appendFoldedLine("EMAIL:${escapeVCardText(email)}")
        if (address.isNotEmpty()) appendFoldedLine("ADR:;;${escapeVCardText(address)};;;;")
        append("END:VCARD\r\n")
    }

private fun StringBuilder.appendFoldedLine(line: String) {
    var lineBytes = 0
    line.codePoints().forEachOrdered { codePoint ->
        val character = String(Character.toChars(codePoint))
        val bytes = character.toByteArray(Charsets.UTF_8).size
        if (lineBytes + bytes > 75) {
            append("\r\n ")
            lineBytes = 1
        }
        append(character)
        lineBytes += bytes
    }
    append("\r\n")
}

private fun escapeVCardText(value: String): String = value
    .replace("\\", "\\\\")
    .replace("\r\n", "\n")
    .replace("\r", "\n")
    .replace("\n", "\\n")
    .replace(";", "\\;")
    .replace(",", "\\,")
