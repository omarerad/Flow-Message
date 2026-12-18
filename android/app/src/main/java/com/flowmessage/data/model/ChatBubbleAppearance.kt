package com.flowmessage.data.model

import androidx.annotation.StringRes
import com.flowmessage.R
import kotlinx.serialization.Serializable

@Serializable
enum class ChatBubbleShape(@get:StringRes val labelRes: Int) {
    DEFAULT(R.string.bubble_default_option),
    CLASSIC(R.string.bubble_shape_classic),
    ROUNDED(R.string.bubble_shape_rounded),
    SOFT(R.string.bubble_shape_soft),
    CAPSULE(R.string.bubble_shape_capsule),
    MINIMAL(R.string.bubble_shape_minimal),
    ASYMMETRIC(R.string.bubble_shape_asymmetric)
}

@Serializable
enum class ChatBubbleSpacing(@get:StringRes val labelRes: Int) {
    COMPACT(R.string.bubble_spacing_compact),
    DEFAULT(R.string.bubble_default_option),
    SPACIOUS(R.string.bubble_spacing_spacious)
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
