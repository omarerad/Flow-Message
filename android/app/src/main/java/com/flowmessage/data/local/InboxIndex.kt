package com.flowmessage.data.local

import androidx.room.*

@Entity(tableName = "inbox_index", indices = [Index("category", "time")])
data class InboxIndex(
    @PrimaryKey val id: String, val time: Long, val signature: Int,
    val category: String, val version: Int
)

@Dao
interface InboxIndexDao {
    @Query("SELECT * FROM inbox_index WHERE id IN (:ids)")
    suspend fun cached(ids: List<String>): List<InboxIndex>

    @Upsert suspend fun save(rows: List<InboxIndex>)

    @Query("SELECT messageId FROM spam_metadata WHERE feedback = 1")
    suspend fun reported(): List<String>
}
