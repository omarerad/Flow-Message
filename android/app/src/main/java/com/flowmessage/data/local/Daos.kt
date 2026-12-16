package com.flowmessage.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledSmsDao {
    @Query("SELECT * FROM scheduled_messages ORDER BY scheduledTime ASC")
    fun observeAll(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE conversationId = :conversationId ORDER BY scheduledTime ASC")
    fun observeForConversation(conversationId: String): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ScheduledSmsEntity?

    @Query("SELECT * FROM scheduled_messages WHERE status IN ('scheduled', 'sending') ORDER BY scheduledTime ASC")
    suspend fun getPending(): List<ScheduledSmsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScheduledSmsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ScheduledSmsEntity>)

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun deleteById(id: String)

}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    suspend fun getAll(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ThreadMetadataDao {
    @Query("SELECT * FROM thread_metadata")
    fun observeAll(): Flow<List<ThreadMetadataEntity>>

    @Query("SELECT * FROM thread_metadata")
    suspend fun getAll(): List<ThreadMetadataEntity>

    @Query("SELECT * FROM thread_metadata WHERE threadId = :threadId LIMIT 1")
    suspend fun getByThreadId(threadId: String): ThreadMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ThreadMetadataEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ThreadMetadataEntity>)

    @Query("UPDATE thread_metadata SET isBlocked = 0 WHERE threadId IN (:threadIds) AND isBlocked = 1")
    suspend fun clearBlocked(threadIds: List<String>)

    @Query("DELETE FROM thread_metadata WHERE threadId = :threadId")
    suspend fun deleteByThreadId(threadId: String)
}

@Dao
interface DeletedTombstoneDao {
    @Query("SELECT * FROM deleted_tombstones")
    fun observeAll(): Flow<List<DeletedTombstoneEntity>>

    @Query("SELECT targetId FROM deleted_tombstones WHERE type = :type")
    suspend fun getTargetIdsByType(type: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DeletedTombstoneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DeletedTombstoneEntity>)

    @Query("DELETE FROM deleted_tombstones WHERE targetId = :targetId AND type = :type")
    suspend fun deleteByTarget(targetId: String, type: String)

    @Query("DELETE FROM deleted_tombstones WHERE targetId IN (:targetIds) AND type = :type")
    suspend fun deleteByTargets(targetIds: List<String>, type: String)

    @Query("DELETE FROM deleted_tombstones")
    suspend fun clearAll()
}

@Dao
interface LinkPreviewCacheDao {
    @Query("SELECT * FROM link_preview_cache WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): LinkPreviewCacheEntity?

    @Query("SELECT * FROM link_preview_cache WHERE url IN (:urls) AND cachedAt > :cutoff")
    suspend fun getByUrls(urls: List<String>, cutoff: Long): List<LinkPreviewCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LinkPreviewCacheEntity)

    @Query("DELETE FROM link_preview_cache")
    suspend fun clearAll()
}

@Dao
interface TrashedItemDao {
    @Query("SELECT * FROM trashed_items WHERE expiresAt > :nowMs ORDER BY deletedAt DESC")
    fun observeActive(nowMs: Long): Flow<List<TrashedItemEntity>>

    @Query("SELECT * FROM trashed_items")
    suspend fun getAll(): List<TrashedItemEntity>

    @Query("SELECT * FROM trashed_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TrashedItemEntity>

    @Query("SELECT * FROM trashed_items WHERE expiresAt <= :nowMs")
    suspend fun getExpired(nowMs: Long): List<TrashedItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrashedItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TrashedItemEntity>)

    @Query("DELETE FROM trashed_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM trashed_items WHERE expiresAt <= :nowMs")
    suspend fun purgeExpired(nowMs: Long)

    @Query("DELETE FROM trashed_items")
    suspend fun deleteAll()
}
