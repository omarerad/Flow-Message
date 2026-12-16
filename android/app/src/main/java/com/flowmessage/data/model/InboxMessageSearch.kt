package com.flowmessage.data.model

enum class InboxMessageType { IMAGE, VIDEO, PLACE, LINK }

data class InboxMessageSearch(
    val query: String,
    val type: InboxMessageType? = null,
    val subscriptionId: Int? = null
)

data class InboxMessageMatch(
    val id: String,
    val text: String,
    val timestamp: Long,
    val mediaType: String? = null
)
