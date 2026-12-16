package com.flowmessage.system

object SmsForegroundState {
    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var activeConversationId: String? = null

    @Volatile
    var pendingInitialThreadId: String? = null
}
