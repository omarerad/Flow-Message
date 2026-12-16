package com.flowmessage.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sms_reply_evidence", indices = [Index("threadId")])
data class SmsReplyEvidence(
    @PrimaryKey val messageId: String,
    val threadId: String,
    val senderKey: String,
    val timestamp: Long,
    val bodyDigest: String,
    val replyPathPresent: Boolean
)

@Entity(tableName = "sms_reply_overrides", primaryKeys = ["threadId", "senderKey"])
data class SmsReplyOverride(val threadId: String, val senderKey: String)

@Dao
interface SmsReplyEvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putEvidence(evidence: SmsReplyEvidence)

    @Query("SELECT * FROM sms_reply_evidence WHERE messageId = :messageId")
    fun observeEvidence(messageId: String): Flow<SmsReplyEvidence?>

    @Query("DELETE FROM sms_reply_evidence WHERE messageId IN (:messageIds)")
    suspend fun deleteEvidence(messageIds: List<String>)

    @Query("DELETE FROM sms_reply_evidence WHERE threadId = :threadId")
    suspend fun deleteThreadEvidence(threadId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM sms_reply_overrides WHERE threadId = :threadId AND senderKey = :senderKey)")
    fun observeOverride(threadId: String, senderKey: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enableReplies(override: SmsReplyOverride)

    @Query("DELETE FROM sms_reply_overrides WHERE threadId = :threadId AND senderKey = :senderKey")
    suspend fun resetOverride(threadId: String, senderKey: String)

    @Query("DELETE FROM sms_reply_overrides WHERE threadId = :threadId")
    suspend fun deleteThreadOverrides(threadId: String)
}
