package com.flowmessage.util

private val messageEmailPattern = Regex(
    """(?<![\p{L}\p{N}._%+@-])[A-Z0-9_%+-]+(?:[.'][A-Z0-9_%+-]+)*@(?:[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?\.)+[A-Z]{2,63}(?![\p{L}\p{N}_@-]|\.[\p{L}\p{N}_-])""",
    RegexOption.IGNORE_CASE
)

internal fun findMessageEmailAddresses(text: String): Sequence<MatchResult> =
    if ('@' in text) messageEmailPattern.findAll(text) else emptySequence()
