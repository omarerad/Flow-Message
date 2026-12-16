package com.flowmessage.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ReminderSource(
    val threadId: String,
    val messageId: String,
    val sender: String,
    val outgoing: Boolean,
    val body: String,
    val messageTime: Long,
    val senderAddress: String? = null
)

data class ReminderSchedule(val firstAt: Long, val count: Int, val intervalMinutes: Int) {
    fun isValid(now: Long) = firstAt > now && count in 1..100 && intervalMinutes in 1..MAX_INTERVAL_MINUTES

    fun timeOf(index: Int): Long = firstAt + index * intervalMinutes * 60_000L

    companion object {
        const val MAX_INTERVAL_MINUTES = 365 * 24 * 60
    }
}

@Entity(tableName = "message_reminders", indices = [Index(value = ["threadId", "messageId"])])
data class MessageReminder(
    @PrimaryKey val id: String,
    val threadId: String,
    val messageId: String,
    val sender: String,
    val outgoing: Boolean,
    val body: String,
    val messageTime: Long,
    val senderAddress: String?,
    val firstAt: Long,
    val count: Int,
    val intervalMinutes: Int,
    val generation: String,
    val installationId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val nextIndex: Int = 0,
    val delivered: Int = 0,
    val previousDeliveries: Int = 0,
    val lastAlertIndex: Int? = null,
    val alertToken: String? = null,
    val snoozeAt: Long? = null,
    val completedAt: Long? = null,
    val markedDone: Boolean = false,
    val schedulingError: String? = null
) {
    val source get() = ReminderSource(threadId, messageId, sender, outgoing, body, messageTime, senderAddress)
    val schedule get() = ReminderSchedule(firstAt, count, intervalMinutes)
    val repeatAt get() = if (!markedDone && nextIndex < count) schedule.timeOf(nextIndex) else null
    val nextAt get() = listOfNotNull(repeatAt, snoozeAt).minOrNull()
    val active get() = nextAt != null

    fun dueOccurrence(now: Long): Int? {
        val next = repeatAt ?: return null
        if (now < next) return null
        val interval = intervalMinutes * 60_000L
        return ((now - firstAt) / interval).coerceAtMost((count - 1).toLong()).toInt()
    }
}

@Dao
interface MessageReminderDao {
    @Query("SELECT * FROM message_reminders")
    fun observeAll(): Flow<List<MessageReminder>>

    @Query("SELECT * FROM message_reminders WHERE threadId = :threadId AND markedDone = 0 AND (nextIndex < count OR snoozeAt IS NOT NULL)")
    fun observeActive(threadId: String): Flow<List<MessageReminder>>

    @Query("SELECT * FROM message_reminders WHERE id = :id")
    fun observe(id: String): Flow<MessageReminder?>

    @Query("SELECT * FROM message_reminders WHERE id = :id")
    suspend fun get(id: String): MessageReminder?

    @Query("SELECT * FROM message_reminders WHERE markedDone = 0 AND (nextIndex < count OR snoozeAt IS NOT NULL)")
    suspend fun pending(): List<MessageReminder>

    @Query("SELECT * FROM message_reminders WHERE threadId = :threadId AND messageId = :messageId AND markedDone = 0 AND (nextIndex < count OR snoozeAt IS NOT NULL) LIMIT 1")
    suspend fun active(threadId: String, messageId: String): MessageReminder?

    @Upsert
    suspend fun save(reminder: MessageReminder)

    @Delete
    suspend fun delete(reminder: MessageReminder)
}
