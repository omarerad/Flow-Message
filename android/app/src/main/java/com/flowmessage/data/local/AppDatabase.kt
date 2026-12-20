package com.flowmessage.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScheduledSmsEntity::class,
        NoteEntity::class,
        ThreadMetadataEntity::class,
        DeletedTombstoneEntity::class,
        LinkPreviewCacheEntity::class,
        TrashedItemEntity::class,
        SmsReplyEvidence::class,
        SmsReplyOverride::class,
        MessageReminder::class,
        SpamMetadata::class,
        InboxIndex::class
    ],
    version = 8,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun noteDao(): NoteDao
    abstract fun messageReminderDao(): MessageReminderDao
    abstract fun threadMetadataDao(): ThreadMetadataDao
    abstract fun deletedTombstoneDao(): DeletedTombstoneDao
    abstract fun linkPreviewCacheDao(): LinkPreviewCacheDao
    abstract fun trashedItemDao(): TrashedItemDao
    abstract fun smsReplyEvidenceDao(): SmsReplyEvidenceDao
    abstract fun spamMetadataDao(): SpamMetadataDao
    abstract fun inboxIndexDao(): InboxIndexDao
}
