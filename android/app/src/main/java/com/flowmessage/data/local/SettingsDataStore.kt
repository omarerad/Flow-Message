package com.flowmessage.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.activeCustomTheme
import com.flowmessage.data.model.useSolidPaletteStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    private val mirrorPrefs: SharedPreferences by lazy {
        context.getSharedPreferences(MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodeSettings(prefs[KEY_APP_SETTINGS_JSON])
        }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun saveSettings(settings: AppSettings) {
        val serialized = json.encodeToString(settings)
        dataStore.edit { prefs ->
            prefs[KEY_APP_SETTINGS_JSON] = serialized
        }
        mirrorSyncToSharedPreferences(settings, serialized)
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var updated = AppSettings()
        var serialized = ""
        dataStore.edit { prefs ->
            val current = decodeSettings(prefs[KEY_APP_SETTINGS_JSON])
            updated = transform(current)
            serialized = json.encodeToString(updated)
            prefs[KEY_APP_SETTINGS_JSON] = serialized
        }
        mirrorSyncToSharedPreferences(updated, serialized)
        return updated
    }

    fun getInitialSnapshot(): AppSettings {
        val rawSnapshot = mirrorPrefs.getString(KEY_SETTINGS_SNAPSHOT_JSON, null)
        if (!rawSnapshot.isNullOrBlank()) {
            return decodeSettings(rawSnapshot)
        }
        val mode = com.flowmessage.data.model.ThemeMode.fromId(getMirroredThemeMode())
        val style = com.flowmessage.data.model.SurfaceStyle.fromId(getMirroredStyle())
        return AppSettings(
            themeMode = mode,
            style = style,
            wallpaperBackground = isWallpaperBackgroundMirrored()
        )
    }

    fun syncMutedContacts(mutedSet: Set<String>) {
        mirrorPrefs.edit()
            .putStringSet(KEY_MUTED_CONTACTS, mutedSet)
            .commit()
    }

    fun getMutedContacts(): Set<String> =
        mirrorPrefs.getStringSet(KEY_MUTED_CONTACTS, emptySet())?.toSet() ?: emptySet()

    fun getMirroredThemeMode(): String? = mirrorPrefs.getString(KEY_THEME_MODE, null)

    fun getMirroredStyle(): String = mirrorPrefs.getString(KEY_STYLE, "solid") ?: "solid"

    fun isWallpaperBackgroundMirrored(): Boolean =
        mirrorPrefs.getBoolean(KEY_WALLPAPER_ENABLED, false)

    fun setMirroredWallpaperHasBitmap(hasBitmap: Boolean) {
        mirrorPrefs.edit()
            .putBoolean(KEY_WALLPAPER_HAS_BITMAP, hasBitmap)
            .apply()
    }

    private fun mirrorSyncToSharedPreferences(settings: AppSettings, serializedJson: String? = null) {
        mirrorPrefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.id)
            .putString(KEY_STYLE, settings.style.id)
            .putBoolean(KEY_WALLPAPER_ENABLED, settings.wallpaperBackground)
            .putBoolean(KEY_CUSTOM_WALLPAPER_SET, !settings.activeCustomWallpaperUri.isNullOrBlank())
            .putString(KEY_SETTINGS_SNAPSHOT_JSON, serializedJson ?: json.encodeToString(settings))
            .commit()
    }

    private fun decodeSettings(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching {
            val stored = json.parseToJsonElement(raw) as JsonObject
            val settings = json.decodeFromJsonElement<AppSettings>(stored)
            // Older settings always exposed OTP, without storing a tab preference for it.
            if ("otpTabEnabled" in stored) settings else settings.copy(otpTabEnabled = true)
        }
            .map { settings ->
                if (settings.activeCustomTheme == null && CollectionTheme.fromId(settings.collectionThemeId) != null) {
                    settings.useSolidPaletteStyle()
                } else {
                    settings.copy(launcherIcon = settings.resolvedLauncherIcon)
                }
            }
            .getOrDefault(AppSettings())
    }

    companion object {
        const val DATASTORE_NAME = "flow_message_settings"
        const val MIRROR_PREFS_NAME = "hyper_messages_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_STYLE = "style"
        const val KEY_WALLPAPER_ENABLED = "wallpaper_background_enabled"
        const val KEY_WALLPAPER_HAS_BITMAP = "wallpaper_has_bitmap"
        const val KEY_CUSTOM_WALLPAPER_SET = "custom_wallpaper_set"
        const val KEY_MUTED_CONTACTS = "muted_contacts_set"
        const val KEY_SETTINGS_SNAPSHOT_JSON = "settings_snapshot_json"

        private val KEY_APP_SETTINGS_JSON = stringPreferencesKey("app_settings_json")
    }
}
