package com.flowmessage.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.model.Note
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.model.TrashedItem

@Entity(
    tableName = "scheduled_messages",
    indices = [
        Index(value = ["status"]),
        Index(value = ["scheduledTime"]),
        Index(value = ["conversationId"])
    ]
)
data class ScheduledSmsEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val recipientAddress: String,
    val recipientName: String? = null,
    val messageBody: String,
    val simSlot: Int = 1,
    val subId: Int = -1,
    val scheduledTime: Long,
    val status: String = ScheduledMessageStatus.SCHEDULED.id,
    val attemptCount: Int = 0,
    val maxAttempts: Int = 6,
    val nextRetryTime: Long = 0L,
    val lastError: String? = null,
    val sentTime: Long = 0L,
    val deliveredTime: Long = 0L,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): ScheduledMessage = ScheduledMessage(
        id = id,
        conversationId = conversationId,
        recipientAddress = recipientAddress,
        recipientName = recipientName,
        messageBody = messageBody,
        simSlot = simSlot,
        subId = subId,
        scheduledTime = scheduledTime,
        status = ScheduledMessageStatus.fromId(status),
        attemptCount = attemptCount,
        maxAttempts = maxAttempts,
        nextRetryTime = nextRetryTime,
        lastError = lastError,
        sentTime = sentTime.takeIf { it > 0L },
        deliveredTime = deliveredTime.takeIf { it > 0L },
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(item: ScheduledMessage): ScheduledSmsEntity = ScheduledSmsEntity(
            id = item.id,
            conversationId = item.conversationId,
            recipientAddress = item.recipientAddress,
            recipientName = item.recipientName,
            messageBody = item.messageBody,
            simSlot = item.simSlot,
            subId = item.subId,
            scheduledTime = item.scheduledTime,
            status = item.status.id,
            attemptCount = item.attemptCount,
            maxAttempts = item.maxAttempts,
            nextRetryTime = item.nextRetryTime,
            lastError = item.lastError,
            sentTime = item.sentTime ?: 0L,
            deliveredTime = item.deliveredTime ?: 0L,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt
        )
    }
}

@Entity(
    tableName = "notes",
    indices = [Index(value = ["updatedAt"])]
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): Note = Note(
        id = id,
        title = title,
        content = content,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(note: Note): NoteEntity = NoteEntity(
            id = note.id,
            title = note.title,
            content = note.content,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt
        )
    }
}

@Entity(
    tableName = "thread_metadata",
    indices = [Index(value = ["isArchived"])]
)
data class ThreadMetadataEntity(
    @PrimaryKey val threadId: String,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isBlocked: Boolean = false,
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val simSlot: Int = 1,
    val favoriteMessageIdsJson: String = "[]",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "deleted_tombstones",
    indices = [
        Index(value = ["type"]),
        Index(value = ["type", "targetId"])
    ]
)
data class DeletedTombstoneEntity(
    @PrimaryKey val key: String, // e.g. "conv:<id>" or "msg:<id>"
    val targetId: String,
    val type: String, // "CONVERSATION" or "MESSAGE"
    val deletedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_CONVERSATION = "CONVERSATION"
        const val TYPE_MESSAGE = "MESSAGE"

        fun forConversation(convId: String): DeletedTombstoneEntity = DeletedTombstoneEntity(
            key = "conv:$convId",
            targetId = convId,
            type = TYPE_CONVERSATION
        )

        fun forMessage(msgId: String): DeletedTombstoneEntity = DeletedTombstoneEntity(
            key = "msg:$msgId",
            targetId = msgId,
            type = TYPE_MESSAGE
        )
    }
}

@Entity(tableName = "link_preview_cache")
data class LinkPreviewCacheEntity(
    @PrimaryKey val url: String,
    val domain: String,
    val title: String,
    val description: String,
    val image: String? = null,
    val siteName: String? = null,
    val cachedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): LinkPreviewData = LinkPreviewData(
        url = url,
        domain = domain,
        title = title,
        description = description,
        image = image,
        siteName = siteName
    )

    companion object {
        fun fromDomain(data: LinkPreviewData): LinkPreviewCacheEntity = LinkPreviewCacheEntity(
            url = data.url,
            domain = data.domain,
            title = data.title,
            description = data.description,
            image = data.image,
            siteName = data.siteName
        )
    }
}

@Entity(
    tableName = "trashed_items",
    indices = [
        Index(value = ["expiresAt"]),
        Index(value = ["deletedAt"])
    ]
)
data class TrashedItemEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val title: String,
    val subtitle: String? = null,
    val previewText: String,
    val simSlot: Int? = null,
    val messageTimestampMs: Long,
    val deletedAt: Long,
    val expiresAt: Long,
    val providerMessageIds: String? = null
) {
    fun messageIds(): List<String> = providerMessageIds?.split(',').orEmpty()

    fun toDomain(): TrashedItem = TrashedItem(
        id = id,
        threadId = threadId,
        title = title,
        subtitle = subtitle,
        previewText = previewText,
        simSlot = simSlot,
        messageTimestampMs = messageTimestampMs,
        deletedAt = deletedAt,
        expiresAt = expiresAt,
        canRestore = !providerMessageIds.isNullOrEmpty()
    )

    companion object {
        const val RETENTION_MS = 30L * 24L * 60L * 60L * 1000L

        fun fromDomain(item: TrashedItem): TrashedItemEntity = TrashedItemEntity(
            id = item.id,
            threadId = item.threadId,
            title = item.title,
            subtitle = item.subtitle,
            previewText = item.previewText,
            simSlot = item.simSlot,
            messageTimestampMs = item.messageTimestampMs,
            deletedAt = item.deletedAt,
            expiresAt = item.expiresAt
        )
    }
}
