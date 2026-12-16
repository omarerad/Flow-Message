package com.flowmessage.data.model

data class OtpMessage(
    val id: String,
    val threadId: String,
    val address: String?,
    val text: String,
    val timestamp: Long,
    val code: String? = null
) {
    val correctionKey: String get() = "$id:$timestamp"
}
