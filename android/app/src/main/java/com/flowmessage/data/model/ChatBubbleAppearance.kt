package com.flowmessage.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ChatBubbleShape(val label: String) {
    DEFAULT("Default"),
    CLASSIC("Classic"),
    ROUNDED("Rounded"),
    SOFT("Soft"),
    CAPSULE("Capsule"),
    MINIMAL("Minimal"),
    ASYMMETRIC("Asymmetric")
}

@Serializable
enum class ChatBubbleSpacing(val label: String) {
    COMPACT("Compact"),
    DEFAULT("Default"),
    SPACIOUS("Spacious")
}

@Serializable
data class ChatBubbleAppearance(
    val sentBackground: String? = null,
    val receivedBackground: String? = null,
    val sentText: String? = null,
    val receivedText: String? = null,
    val shape: ChatBubbleShape = ChatBubbleShape.DEFAULT,
    val cornerRadius: Int? = null,
    val tails: Boolean = false,
    val grouping: Boolean = true,
    val spacing: ChatBubbleSpacing = ChatBubbleSpacing.DEFAULT,
    val opacity: Int = 100,
    val useAvatarColors: Boolean = false
)
