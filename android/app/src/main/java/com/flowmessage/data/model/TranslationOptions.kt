package com.flowmessage.data.model

@kotlinx.serialization.Serializable
data class TranslationOptions(
    val enabled: Boolean = false,
    val showShortcut: Boolean = true,
    val target: String = "",
    val excluded: Set<String> = emptySet(),
    val automatic: Boolean = false,
    val both: Boolean = false,
    val wifi: Boolean = true,
    val overrides: Map<String, Boolean> = emptyMap(),
    val outgoing: Map<String, String> = emptyMap()
)
