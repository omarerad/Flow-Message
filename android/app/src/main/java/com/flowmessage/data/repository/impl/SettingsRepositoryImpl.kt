package com.flowmessage.data.repository.impl

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.ImportedFont
import com.flowmessage.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore
) : SettingsRepository {

    override val settings: Flow<AppSettings> = settingsDataStore.settingsFlow

    override fun getInitialSettings(): AppSettings = settingsDataStore.getInitialSnapshot()

    override suspend fun getSettings(): AppSettings = settingsDataStore.getSettings()

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        val previous = settingsDataStore.getSettings()
        val updated = settingsDataStore.updateSettings(transform)
        if (updated.autoBackup.enabled != previous.autoBackup.enabled ||
            updated.autoBackup.frequency != previous.autoBackup.frequency
        ) {
            AutoBackupScheduler.sync(context, updated.autoBackup)
        }
        return updated
    }

    override suspend fun saveSettings(settings: AppSettings) {
        settingsDataStore.saveSettings(settings)
        AutoBackupScheduler.sync(context, settings.autoBackup)
    }

    override suspend fun resetSettings(): AppSettings {
        val defaults = AppSettings()
        settingsDataStore.saveSettings(defaults)
        AutoBackupScheduler.sync(context, defaults.autoBackup)
        return defaults
    }

    override suspend fun importCustomFont(sourceUri: Uri, rawFileName: String): Result<ImportedFont> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmedName = rawFileName.trim().ifEmpty { "CustomFont.ttf" }
                val lower = trimmedName.lowercase()
                val ext = when {
                    lower.endsWith(".otf") -> ".otf"
                    lower.endsWith(".ttf") -> ".ttf"
                    else -> ".ttf"
                }
                val baseName = if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                    trimmedName.dropLast(4).ifBlank { "CustomFont" }
                } else {
                    trimmedName
                }
                val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
                val targetFile = File.createTempFile("font_", ext, fontsDir)
                val imported = runCatching {
                    val input = if (sourceUri.scheme == "content") {
                        context.contentResolver.openInputStream(sourceUri)
                            ?: error("Unable to open font stream")
                    } else {
                        File(sourceUri.path ?: sourceUri.toString()).inputStream()
                    }
                    input.use { source ->
                        FileOutputStream(targetFile).use { output -> source.copyTo(output) }
                    }

                    require(targetFile.length() > 0 && Typeface.Builder(targetFile).build() != null) {
                        "Invalid TTF/OTF font"
                    }
                    ImportedFont(
                        id = targetFile.nameWithoutExtension,
                        name = baseName,
                        uri = Uri.fromFile(targetFile).toString()
                    )
                }
                imported.onFailure { targetFile.delete() }.getOrThrow()
            }
        }
}
