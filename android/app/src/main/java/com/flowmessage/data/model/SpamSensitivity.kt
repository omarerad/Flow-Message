package com.flowmessage.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class SpamSensitivity { CONSERVATIVE, BALANCED, AGGRESSIVE }
