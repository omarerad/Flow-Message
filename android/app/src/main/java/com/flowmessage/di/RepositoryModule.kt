package com.flowmessage.di

import com.flowmessage.data.repository.BackupRepository
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.data.repository.NotesRepository
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.TtsController
import com.flowmessage.data.repository.WallpaperRepository
import com.flowmessage.data.repository.impl.BackupRepositoryImpl
import com.flowmessage.data.repository.impl.HapticControllerImpl
import com.flowmessage.data.repository.impl.LinkPreviewRepositoryImpl
import com.flowmessage.data.repository.impl.NotesRepositoryImpl
import com.flowmessage.data.repository.impl.ScheduledSmsRepositoryImpl
import com.flowmessage.data.repository.impl.SettingsRepositoryImpl
import com.flowmessage.data.repository.impl.TelephonySmsRepositoryImpl
import com.flowmessage.data.repository.impl.TtsControllerImpl
import com.flowmessage.data.repository.impl.WallpaperRepositoryImpl
import com.flowmessage.system.DefaultMmsPduCodec
import com.flowmessage.system.MmsPduCodec
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSmsRepository(impl: TelephonySmsRepositoryImpl): SmsRepository

    @Binds
    @Singleton
    abstract fun bindScheduledSmsRepository(impl: ScheduledSmsRepositoryImpl): ScheduledSmsRepository

    @Binds
    @Singleton
    abstract fun bindNotesRepository(impl: NotesRepositoryImpl): NotesRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository

    @Binds
    @Singleton
    abstract fun bindLinkPreviewRepository(impl: LinkPreviewRepositoryImpl): LinkPreviewRepository

    @Binds
    @Singleton
    abstract fun bindWallpaperRepository(impl: WallpaperRepositoryImpl): WallpaperRepository

    @Binds
    @Singleton
    abstract fun bindTtsController(impl: TtsControllerImpl): TtsController

    @Binds
    @Singleton
    abstract fun bindHapticController(impl: HapticControllerImpl): HapticController

    @Binds
    @Singleton
    abstract fun bindMmsPduCodec(impl: DefaultMmsPduCodec): MmsPduCodec
}
