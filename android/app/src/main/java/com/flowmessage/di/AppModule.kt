package com.flowmessage.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.LinkPreviewCacheDao
import com.flowmessage.data.local.NoteDao
import com.flowmessage.data.local.ScheduledSmsDao
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.local.SmsReplyEvidenceDao
import com.flowmessage.data.local.ThreadMetadataDao
import com.flowmessage.data.local.TrashedItemDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

private val Context.settingsPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SettingsDataStore.DATASTORE_NAME
)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `trashed_items` (
                    `id` TEXT NOT NULL,
                    `threadId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `subtitle` TEXT,
                    `previewText` TEXT NOT NULL,
                    `simSlot` INTEGER,
                    `messageTimestampMs` INTEGER NOT NULL,
                    `deletedAt` INTEGER NOT NULL,
                    `expiresAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_trashed_items_expiresAt` ON `trashed_items` (`expiresAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_trashed_items_deletedAt` ON `trashed_items` (`deletedAt`)")
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_thread_metadata_isArchived` ON `thread_metadata` (`isArchived`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_deleted_tombstones_type_targetId` ON `deleted_tombstones` (`type`, `targetId`)")
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sms_reply_evidence` (
                    `messageId` TEXT NOT NULL PRIMARY KEY, `threadId` TEXT NOT NULL, `senderKey` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL, `bodyDigest` TEXT NOT NULL, `replyPathPresent` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_reply_evidence_threadId` ON `sms_reply_evidence` (`threadId`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sms_reply_overrides` (
                    `threadId` TEXT NOT NULL, `senderKey` TEXT NOT NULL, PRIMARY KEY(`threadId`, `senderKey`)
                )
                """.trimIndent()
            )
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE trashed_items ADD COLUMN providerMessageIds TEXT")
        }
    }

    internal val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS message_reminders (
                    id TEXT NOT NULL PRIMARY KEY, threadId TEXT NOT NULL, messageId TEXT NOT NULL,
                    sender TEXT NOT NULL, outgoing INTEGER NOT NULL, body TEXT NOT NULL,
                    messageTime INTEGER NOT NULL, senderAddress TEXT, firstAt INTEGER NOT NULL,
                    count INTEGER NOT NULL, intervalMinutes INTEGER NOT NULL, generation TEXT NOT NULL,
                    installationId TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
                    nextIndex INTEGER NOT NULL, delivered INTEGER NOT NULL, previousDeliveries INTEGER NOT NULL,
                    lastAlertIndex INTEGER, alertToken TEXT, snoozeAt INTEGER, completedAt INTEGER,
                    markedDone INTEGER NOT NULL, schedulingError TEXT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_message_reminders_threadId_messageId ON message_reminders (threadId, messageId)")
        }
    }

    internal val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS inbox_index (id TEXT NOT NULL PRIMARY KEY, time INTEGER NOT NULL, signature INTEGER NOT NULL, category TEXT NOT NULL, version INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_inbox_index_category_time ON inbox_index(category, time)")
        }
    }

    internal val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS spam_metadata (
                    messageId TEXT NOT NULL, messageTime INTEGER NOT NULL, threadId TEXT NOT NULL,
                    senderKey TEXT NOT NULL, category TEXT NOT NULL, risk TEXT NOT NULL,
                    indicators TEXT NOT NULL, ruleVersion INTEGER NOT NULL, modelVersion TEXT,
                    assessedAt INTEGER NOT NULL, warning INTEGER NOT NULL, feedback INTEGER NOT NULL,
                    PRIMARY KEY(messageId, messageTime)
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS index_spam_metadata_threadId ON spam_metadata (threadId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_spam_metadata_senderKey_feedback_messageTime ON spam_metadata (senderKey, feedback, messageTime)")
        }
    }

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "flow_message.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
            .build()

    @Provides
    fun provideScheduledSmsDao(db: AppDatabase): ScheduledSmsDao = db.scheduledSmsDao()

    @Provides
    fun provideNoteDao(db: AppDatabase): NoteDao = db.noteDao()

    @Provides
    fun provideThreadMetadataDao(db: AppDatabase): ThreadMetadataDao = db.threadMetadataDao()

    @Provides
    fun provideDeletedTombstoneDao(db: AppDatabase): DeletedTombstoneDao = db.deletedTombstoneDao()

    @Provides
    fun provideLinkPreviewCacheDao(db: AppDatabase): LinkPreviewCacheDao = db.linkPreviewCacheDao()

    @Provides
    fun provideTrashedItemDao(db: AppDatabase): TrashedItemDao = db.trashedItemDao()

    @Provides
    fun provideSmsReplyEvidenceDao(db: AppDatabase): SmsReplyEvidenceDao = db.smsReplyEvidenceDao()

    @Provides
    fun provideSpamMetadataDao(db: AppDatabase): com.flowmessage.data.local.SpamMetadataDao = db.spamMetadataDao()

    @Provides
    @Singleton
    fun provideSettingsDataStorePreferences(
        @ApplicationContext context: Context
    ): DataStore<Preferences> = context.settingsPreferencesDataStore

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}
