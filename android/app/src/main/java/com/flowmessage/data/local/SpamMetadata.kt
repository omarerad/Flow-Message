package com.flowmessage.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "spam_metadata", primaryKeys = ["messageId", "messageTime"],
    indices = [Index("threadId"), Index(value = ["senderKey", "feedback", "messageTime"])])
data class SpamMetadata(
    val messageId: String,
    val messageTime: Long,
    val threadId: String,
    val senderKey: String,
    val category: String,
    val risk: String,
    val indicators: String,
    val ruleVersion: Int,
    val modelVersion: String?,
    val assessedAt: Long,
    val warning: Boolean,
    val feedback: Int = 0
) {
    val showWarning: Boolean get() = feedback == REPORTED || warning && feedback != RESTORED

    companion object {
        const val REPORTED = 1
        const val RESTORED = -1
    }
}

@Dao
abstract class SpamMetadataDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAssessment(value: SpamMetadata)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun replace(value: SpamMetadata)

    @Query("SELECT * FROM spam_metadata WHERE messageId = :id AND messageTime = :time")
    abstract suspend fun find(id: String, time: Long): SpamMetadata?

    @Transaction
    open suspend fun recordFeedback(value: SpamMetadata) {
        val current = find(value.messageId, value.messageTime)
        replace(if (current?.threadId == value.threadId) current.copy(feedback = value.feedback) else value)
    }

    @Query("SELECT * FROM spam_metadata WHERE threadId = :threadId")
    abstract fun observeThread(threadId: String): Flow<List<SpamMetadata>>

    @Query("SELECT * FROM spam_metadata WHERE feedback = 1 ORDER BY messageTime DESC")
    abstract fun observeReports(): Flow<List<SpamMetadata>>

    @Query("UPDATE spam_metadata SET feedback = -1 WHERE messageId = :id AND messageTime = :time AND feedback = 1")
    abstract suspend fun restore(id: String, time: Long)

    @Transaction
    open suspend fun restoreAll(values: List<SpamMetadata>) {
        values.forEach { restore(it.messageId, it.messageTime) }
    }

    @Query("SELECT feedback FROM spam_metadata WHERE senderKey = :key AND feedback != 0 AND messageTime >= :since ORDER BY messageTime DESC LIMIT 20")
    abstract suspend fun recentFeedback(key: String, since: Long): List<Int>
}
