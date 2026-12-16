package com.flowmessage.data.repository

import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.ScheduledMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SmsEvent {
    data class IncomingSms(
        val id: String,
        val address: String,
        val body: String,
        val threadId: String,
        val dateTimestamp: Long,
        val timestamp: String,
        val simSlot: Int = 1
    ) : SmsEvent

    data class IncomingMms(
        val threadId: String,
        val mmsId: String,
        val from: String,
        val retrievalStatus: MmsRetrievalStatus,
        val errorReason: String? = null
    ) : SmsEvent

    data class MessageStatusChanged(
        val id: String,
        val status: MessageStatus,
        val error: String? = null,
        val nativeId: String? = null
    ) : SmsEvent

    data class ScheduledMessageUpdated(val item: ScheduledMessage) : SmsEvent

    data class ScheduledMessageSent(
        val item: ScheduledMessage,
        val nativeMsgId: String? = null
    ) : SmsEvent

    data class ScheduledMessageDelivered(
        val id: String,
        val status: String
    ) : SmsEvent

    data class NotificationClicked(val threadId: String) : SmsEvent

    data class ContactMuted(
        val threadId: String,
        val address: String
    ) : SmsEvent

    data class MessageDeletedFromNotification(
        val threadId: String,
        val msgId: String
    ) : SmsEvent

    data class MessagesMovedToTrash(val threadId: String, val messageIds: Set<String>) : SmsEvent

    data class ConversationRead(val threadId: String) : SmsEvent

    data class DefaultSmsRoleChanged(val isDefault: Boolean) : SmsEvent

    data object WallpaperChanged : SmsEvent

    data class TtsPlayback(
        val state: TtsEventType,
        val utteranceId: String? = null
    ) : SmsEvent
}

enum class TtsEventType {
    START,
    DONE,
    ERROR,
    STOP
}

@Singleton
class SmsEventBus @Inject constructor() {
    private val _events = MutableSharedFlow<SmsEvent>(
        replay = 0,
        extraBufferCapacity = 64
    )
    val events: SharedFlow<SmsEvent> = _events.asSharedFlow()

    suspend fun emit(event: SmsEvent) {
        _events.emit(event)
    }

    fun tryEmit(event: SmsEvent): Boolean = _events.tryEmit(event)
}
