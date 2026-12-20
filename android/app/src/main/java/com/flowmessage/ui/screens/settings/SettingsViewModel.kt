package com.flowmessage.ui.screens.settings

import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.CustomAppTheme
import com.flowmessage.data.model.ThemeFiles
import com.flowmessage.data.model.activeCustomTheme
import com.flowmessage.data.model.activeThemePalette
import com.flowmessage.data.model.useSolidPaletteStyle

import android.content.Context
import androidx.core.content.ContextCompat
import com.flowmessage.R
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.local.ProfilePhotos
import com.flowmessage.data.model.AppLanguageOption
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.FontSizeOption
import com.flowmessage.data.model.HomeHeaderLayout
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.data.repository.impl.inboxSenders
import com.flowmessage.data.model.homeTabs
import com.flowmessage.data.model.withOptionalHomeTabs
import com.flowmessage.data.model.ImportedFont
import com.flowmessage.data.model.QuickMessage
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.UserProfile
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.PrivacyController
import com.flowmessage.translation.translationIdentity
import com.flowmessage.data.repository.WallpaperRepository
import com.flowmessage.system.AppLocales
import com.flowmessage.system.SystemNavigator
import com.flowmessage.system.BlockAddress
import com.flowmessage.system.withAllowedSenders
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val smsRepository: dagger.Lazy<SmsRepository>,
    private val privacyController: PrivacyController,
    private val wallpaperRepository: WallpaperRepository,
    private val hapticController: HapticController,
    private val systemNavigator: SystemNavigator
) : ViewModel() {

    // Resolve names only while the preferences list is open. Never persist chat titles.
    internal val translationTitles by lazy {
        combine(smsRepository.get().observeConversations(), privacyController.state) { chats, privacy ->
            if (!privacy.ready || privacy.unavailable || privacy.appLocked) emptyMap()
            else chats.asSequence()
                .filterNot { it.isArchived || it.isBlocked || privacy.isChatLocked(it.id, it.phoneNumber) }
                .mapNotNull { chat -> chat.translationIdentity()?.let { it to chat.title } }
                .toMap()
        }.flowOn(Dispatchers.Default)
    }

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = settingsRepository.getInitialSettings()
        )

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var wallpaperChange: Job? = null

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun setStyle(style: SurfaceStyle) {
        hapticController.tick()
        val isWallpaperSupported =
            style == SurfaceStyle.BLUR || style == SurfaceStyle.MICA || style == SurfaceStyle.FROSTED_BLUR
        updateSettings { previous ->
            if (previous.activeCustomTheme != null) return@updateSettings previous
            val appearance = if (style != SurfaceStyle.SOLID) {
                previous.copy(collectionThemeId = null)
            } else {
                previous
            }
            val current = if (style == appearance.style) appearance else appearance.copy(retroIconsOverride = null, launcherIcon = appearance.resolvedLauncherIcon)
            val withWallpaper = if (!isWallpaperSupported && current.wallpaperBackground) {
                current.copy(style = style, wallpaperBackground = false)
            } else {
                current.copy(style = style)
            }
            when {
                style == SurfaceStyle.RETRO && current.style != SurfaceStyle.RETRO -> {
                    val savedNonRetro = current.copy(
                        nonRetroFontFamily = current.fontFamily,
                        nonRetroCustomFontName = current.customFontName,
                        nonRetroCustomFontUri = current.customFontUri
                    )
                    if (!current.retroFontOverridden) {
                        savedNonRetro.copy(
                            style = style,
                            wallpaperBackground = withWallpaper.wallpaperBackground,
                            fontFamily = "Monospace",
                            customFontName = null,
                            customFontUri = null
                        )
                    } else {
                        savedNonRetro.copy(
                            style = style,
                            wallpaperBackground = withWallpaper.wallpaperBackground
                        )
                    }
                }
                style != SurfaceStyle.RETRO && current.style == SurfaceStyle.RETRO -> {
                    withWallpaper.copy(
                        fontFamily = "System",
                        customFontName = null,
                        customFontUri = null,
                        retroFontOverridden = false,
                        nonRetroFontFamily = null,
                        nonRetroCustomFontName = null,
                        nonRetroCustomFontUri = null
                    )
                }
                style == SurfaceStyle.SOLID && current.style != SurfaceStyle.SOLID -> {
                    withWallpaper.copy(
                        fontFamily = "System",
                        customFontName = null,
                        customFontUri = null,
                        retroFontOverridden = false
                    )
                }
                else -> withWallpaper
            }
        }
    }

    internal fun setWallpaperBackground(
        enabled: Boolean,
        restart: suspend (saveSetting: suspend () -> Unit) -> Unit
    ) {
        val currentStyle = settings.value.style
        val isWallpaperSupported =
            currentStyle == SurfaceStyle.BLUR ||
                currentStyle == SurfaceStyle.MICA ||
                currentStyle == SurfaceStyle.FROSTED_BLUR
        if (!isWallpaperSupported) return
        if (settings.value.wallpaperBackground == enabled) return
        hapticController.tick()
        changeWallpaper {
            restart {
                settingsRepository.updateSettings { it.copy(wallpaperBackground = enabled) }
            }
        }
    }

    fun importCustomWallpaper(uri: Uri) {
        hapticController.tick()
        changeWallpaper {
            wallpaperRepository.importCustomWallpaper(uri)
                .onSuccess {
                    restartForWallpaperChange(restoreCustomWallpaper = true, message = "Custom wallpaper applied")
                }
                .onFailure { err ->
                    _toastMessage.value = "Couldn't load image: ${err.message ?: "invalid image"}"
                }
        }
    }

    fun selectWallpaperSource(useSystem: Boolean) {
        val current = settings.value
        val hasActiveCustomPicture = !current.activeCustomWallpaperUri.isNullOrBlank()
        if (!useSystem && current.customWallpaperUri.isNullOrBlank()) return
        val alreadySelected = if (useSystem) !hasActiveCustomPicture else hasActiveCustomPicture
        if (current.wallpaperBackground && alreadySelected) return
        hapticController.tick()
        changeWallpaper {
            wallpaperRepository.selectWallpaperSource(useSystem)
            restartForWallpaperChange(restoreCustomWallpaper = !useSystem)
        }
    }

    fun clearCustomWallpaper() {
        hapticController.tick()
        changeWallpaper {
            wallpaperRepository.clearCustomWallpaper()
            restartForWallpaperChange(restoreCustomWallpaper = true, message = "Restored system wallpaper mode")
        }
    }

    private fun changeWallpaper(action: suspend () -> Unit) {
        if (wallpaperChange?.isActive == true) return
        wallpaperChange = viewModelScope.launch { action() }
    }

    private fun restartForWallpaperChange(restoreCustomWallpaper: Boolean = false, message: String? = null) {
        if (!systemNavigator.smoothRestart(true, message, restoreCustomWallpaper) && message != null) {
            _toastMessage.value = message
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        hapticController.tick()
        updateSettings { it.copy(themeMode = mode, collectionThemeId = null, activeCustomThemeId = null) }
    }

    fun setCollectionTheme(theme: CollectionTheme) {
        hapticController.tick()
        updateSettings { it.useSolidPaletteStyle().copy(collectionThemeId = theme.id, activeCustomThemeId = null) }
    }

    fun saveCustomTheme(theme: CustomAppTheme, apply: Boolean, onSaved: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val updated = settingsRepository.updateSettings { current ->
                    val name = uniqueThemeName(theme.name, current.customThemes.filterNot { it.id == theme.id })
                    val saved = theme.copy(name = name)
                    val existing = current.customThemes.indexOfFirst { it.id == saved.id }
                    val items = current.customThemes.toMutableList()
                    if (existing >= 0) items[existing] = saved else items.add(saved)
                    current.copy(
                        customThemes = items,
                        activeCustomThemeId = if (apply) saved.id else current.activeCustomThemeId,
                        collectionThemeId = if (apply) null else current.collectionThemeId
                    )
                }
                onSaved(Result.success(updated.customThemes.first { it.id == theme.id }.name))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                onSaved(Result.failure(exception))
            }
        }
    }

    fun deleteCustomTheme(id: String) {
        updateSettings {
            it.copy(
                customThemes = it.customThemes.filterNot { theme -> theme.id == id },
                activeCustomThemeId = it.activeCustomThemeId.takeUnless { active -> active == id }
            )
        }
    }

    private fun uniqueThemeName(name: String, existing: List<CustomAppTheme>): String {
        val names = existing.map { it.name }.toSet()
        var unique = name
        var index = 2
        while (names.any { it.equals(unique, ignoreCase = true) }) {
            val suffix = " ($index)"
            unique = name.take(ThemeFiles.MAX_NAME_LENGTH - suffix.length).trimEnd() + suffix
            index++
        }
        return unique
    }

    fun setAccentColor(name: String, hex: String) {
        hapticController.tick()
        updateSettings { it.copy(accentName = name, accentColor = hex) }
    }

    fun setMaterialYouEnabled(enabled: Boolean) {
        if (settings.value.style != SurfaceStyle.SOLID || settings.value.activeThemePalette != null) {
            _toastMessage.value = "Select Solid style"
            return
        }
        hapticController.tick()
        updateSettings { it.copy(materialYouEnabled = enabled) }
    }

    fun setRetroThemeId(retroThemeId: String) {
        hapticController.tick()
        updateSettings { current ->
            val base = current.copy(collectionThemeId = null, activeCustomThemeId = null)
            if (!base.retroFontOverridden) {
                base.copy(
                    retroThemeId = retroThemeId,
                    fontFamily = "Monospace",
                    customFontName = null,
                    customFontUri = null
                )
            } else {
                base.copy(retroThemeId = retroThemeId)
            }
        }
    }

    fun setFontPreset(family: String) {
        hapticController.tick()
        updateSettings {
            it.copy(
                fontFamily = family,
                customFontName = null,
                customFontUri = null,
                retroFontOverridden = if (it.style == SurfaceStyle.RETRO) true else it.retroFontOverridden
            )
        }
    }

    fun selectImportedFont(font: ImportedFont) {
        hapticController.tick()
        updateSettings {
            it.copy(
                fontFamily = font.name,
                customFontName = font.name,
                customFontUri = font.uri,
                retroFontOverridden = if (it.style == SurfaceStyle.RETRO) true else it.retroFontOverridden
            )
        }
    }

    fun importCustomFont(uri: Uri, rawFileName: String) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.importCustomFont(uri, rawFileName)
                .onSuccess { imported ->
                    settingsRepository.updateSettings { current ->
                        val updatedImports = if (current.importedFonts.any { it.name == imported.name }) {
                            current.importedFonts.map {
                                if (it.name == imported.name) imported else it
                            }
                        } else {
                            current.importedFonts + imported
                        }
                        current.copy(
                            fontFamily = imported.name,
                            customFontName = imported.name,
                            customFontUri = imported.uri,
                            importedFonts = updatedImports,
                            retroFontOverridden = if (current.style == SurfaceStyle.RETRO) true else current.retroFontOverridden
                        )
                    }
                    hapticController.success()
                    _toastMessage.value = AppLocales.localizedContext(context)
                        .getString(R.string.typography_applied, imported.name)
                }
                .onFailure {
                    hapticController.error()
                    _toastMessage.value = ContextCompat.getString(context, R.string.typography_import_error)
                }
        }
    }

    fun setContactAvatarStyle(style: ContactAvatarStyle) {
        hapticController.tick()
        updateSettings { it.copy(contactAvatarStyle = style) }
    }

    fun setFontSize(option: FontSizeOption, customScale: Float?) {
        hapticController.tick()
        updateSettings {
            it.copy(
                fontSize = option,
                customFontScale = customScale
            )
        }
    }

    fun setHomeHeaderLayout(layout: HomeHeaderLayout) {
        hapticController.tick()
        updateSettings { it.copy(homeHeaderLayout = layout) }
    }

    fun setLeftSwipeAction(action: SwipeAction) {
        hapticController.tick()
        updateSettings { it.copy(leftSwipeAction = action) }
    }

    fun setRightSwipeAction(action: SwipeAction) {
        hapticController.tick()
        updateSettings { it.copy(rightSwipeAction = action) }
    }

    fun setDateFormat(format: DateFormatOption) {
        hapticController.tick()
        updateSettings { it.copy(dateFormat = format) }
    }

    fun setUse24HourTime(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(use24HourTime = enabled) }
    }

    fun setShowProfilePhotos(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(showProfilePhotos = enabled) }
    }

    fun setAssignContactPhotos(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(assignContactPhotos = enabled) }
    }

    fun setShowLinkPreviews(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(showLinkPreviews = enabled) }
    }

    fun setLockScreenNotifications(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(lockScreenNotifications = enabled) }
    }

    fun setDeliveryReportsEnabled(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(deliveryReportsEnabled = enabled) }
    }

    fun setSmartMessaging(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(smartMessaging = enabled) }
    }

    fun setNotificationsGroup(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(notificationsGroup = enabled) }
    }

    fun setShowBlockedSms(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(showBlockedSms = enabled) }
    }

    fun addExceptionEntry(rawNumber: String, name: String?): Boolean {
        val addresses = BlockAddress.split(rawNumber)
        if (addresses.isEmpty() || addresses.any { BlockAddress.number(it) == null && !BlockAddress.isSender(it) }) {
            _toastMessage.value = exceptionMessage(R.string.blocking_exception_invalid)
            return false
        }
        val region = BlockAddress.region(context)
        val current = settings.value
        if (current.withAllowedSenders(addresses, name, region) == current) {
            _toastMessage.value = exceptionMessage(R.string.blocking_exception_duplicate)
            return false
        }
        hapticController.click()
        updateSettings { it.withAllowedSenders(addresses, name, region) }
        hapticController.success()
        _toastMessage.value = exceptionMessage(R.string.blocking_exception_added)
        return true
    }

    fun removeExceptionEntry(id: String) {
        removeExceptionEntries(setOf(id))
    }

    fun removeExceptionEntries(ids: Set<String>) {
        hapticController.heavyClick()
        updateSettings { it.copy(exceptionEntries = it.exceptionEntries.filterNot { e -> e.id in ids }) }
        _toastMessage.value = exceptionMessage(R.string.blocking_exception_removed)
    }

    private fun exceptionMessage(resource: Int): String =
        AppLocales.localizedContext(context, SenderPageSystemLanguages).getString(resource)

    fun setBlocklistNotificationPolicy(policy: BlocklistNotificationOption) {
        hapticController.tick()
        updateSettings { it.copy(blocklistNotifications = policy) }
    }

    fun setAppLanguage(language: AppLanguageOption) {
        hapticController.tick()
        AppLocales.select(context, language)
    }

    internal suspend fun homeTabSimCards() =
        smsRepository.get().getSimCards().filter { it.subId >= 0 }

    fun setSwipeBetweenHomeTabs(enabled: Boolean) {
        updateSettings { it.copy(swipeBetweenHomeTabs = enabled) }
    }

    fun setDefaultHomeTab(tab: HomeMessageFilter) {
        hapticController.tick()
        updateSettings { if (tab in it.homeTabs) it.copy(defaultHomeTab = tab) else it }
    }

    internal suspend fun inboxContacts() = smsRepository.get().inboxSenders(privacyController.state.value)

    suspend fun saveHomeTabs(selection: com.flowmessage.data.model.InboxSelection) {
        settingsRepository.updateSettings { selection.applyTo(it) }
    }

    fun setConfirmBeforeDeleting(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(confirmBeforeDeleting = enabled) }
    }

    fun setConfirmBeforeBlocking(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(confirmBeforeBlocking = enabled) }
    }

    fun setUseUnreadDot(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(useUnreadDot = enabled) }
    }

    internal suspend fun saveQuickMessage(draft: QuickMessage): String? {
        val message = draft.copy(shortcut = draft.shortcut.trim(), label = draft.label.trim())
        if (message.shortcut.isEmpty()) return "Enter a shortcut."
        if (message.shortcut.any(Char::isWhitespace)) return "Shortcuts can’t contain spaces."
        if (message.message.isBlank()) return "Enter a full message."

        var duplicate = false
        settingsRepository.updateSettings { current ->
            duplicate = current.quickMessages.any {
                it.id != message.id && it.shortcut.equals(message.shortcut, ignoreCase = true)
            }
            if (duplicate) {
                current
            } else {
                val previous = current.quickMessages.indexOfFirst { it.id == message.id }
                val ordered = current.quickMessages.toMutableList()
                if (previous < 0) ordered += message else ordered[previous] = message
                current.copy(quickMessages = ordered)
            }
        }
        return if (duplicate) "This shortcut is already in use." else null
    }

    internal fun deleteQuickMessage(id: String) {
        hapticController.click()
        updateSettings { current -> current.copy(quickMessages = current.quickMessages.filterNot { it.id == id }) }
    }

    internal fun moveQuickMessage(id: String, step: Int) {
        hapticController.tick()
        updateSettings { current ->
            val from = current.quickMessages.indexOfFirst { it.id == id }
            val to = from + step
            if (from < 0 || to !in current.quickMessages.indices) {
                current
            } else {
                val ordered = current.quickMessages.toMutableList()
                ordered.add(to, ordered.removeAt(from))
                current.copy(quickMessages = ordered)
            }
        }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(keepScreenAwake = enabled) }
    }

    fun setGroupMessagesByDate(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(groupMessagesByDate = enabled) }
    }

    fun setRememberChatPosition(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(rememberChatPosition = enabled) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(animationsEnabled = enabled) }
    }

    fun setReduceMotion(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(reduceMotion = enabled) }
    }

    fun setMessageSendAnimationEnabled(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(messageSendAnimationEnabled = enabled) }
    }

    fun setUseStaticBannerDesign(enabled: Boolean) {
        hapticController.tick()
        updateSettings { it.copy(useStaticBannerDesign = enabled) }
    }

    internal suspend fun loadUserProfile(): UserProfile = settingsRepository.getSettings().userProfile

    internal suspend fun saveUserProfile(profile: UserProfile, selectedPhoto: Uri?) {
        // Keep the photo file and its settings reference together once the user commits the edit.
        withContext(Dispatchers.IO + NonCancellable) {
            val newPhoto = selectedPhoto?.let { ProfilePhotos.import(context, it) }
            val updated = profile.copy(photoFileName = newPhoto?.name ?: profile.photoFileName)
            var previousPhoto: String? = null
            try {
                settingsRepository.updateSettings { current ->
                    previousPhoto = current.userProfile.photoFileName
                    current.copy(userProfile = updated)
                }
            } catch (failure: Exception) {
                newPhoto?.delete()
                throw failure
            }
            if (previousPhoto != updated.photoFileName) {
                ProfilePhotos.file(context, previousPhoto)?.delete()
            }
        }
    }

    fun triggerClickHaptic() {
        hapticController.click()
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }

}
