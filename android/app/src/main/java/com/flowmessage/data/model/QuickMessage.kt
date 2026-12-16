package com.flowmessage.data.model

import kotlinx.serialization.Serializable

@Serializable
data class QuickMessage(
    val id: String,
    val shortcut: String,
    val message: String,
    val label: String = "",
    val showInBar: Boolean = true
) {
    val displayLabel: String get() = label.ifBlank { message }
}
