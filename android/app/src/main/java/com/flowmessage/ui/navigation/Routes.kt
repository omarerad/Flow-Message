package com.flowmessage.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface Route {
    @Serializable
    data object Home : Route

    @Serializable
    data object WidgetSearch : Route

    @Serializable
    data class Chat(
        val threadId: String,
        val fromCompose: Boolean = false,
        val reminderMessageId: String? = null,
        val reminderMessageTime: Long? = null,
        val focusMessageId: String? = null,
        val focusMessageTime: Long? = null,
        val fromLauncherShortcut: Boolean = false,
        val sentMessageId: String? = null
    ) : Route

    @Serializable
    data class Compose(
        val prefillText: String? = null,
        val prefillRecipient: String? = null,
        val protectedDraft: Boolean = false,
        val fromLauncherShortcut: Boolean = false
    ) : Route

    @Serializable
    data object Scheduled : Route

    @Serializable
    data object Archived : Route

    @Serializable
    data object Trash : Route

    @Serializable
    data object NotesList : Route

    @Serializable
    data class Reminders(val detailsId: String? = null) : Route

    @Serializable
    data class ReminderDetail(val reminderId: String, val fromReminders: Boolean) : Route

    @Serializable
    data class NoteEditor(
        val noteId: String = "new"
    ) : Route

    @Serializable
    data object SettingsHome : Route

    @Serializable
    data object SettingsGeneral : Route

    @Serializable
    data object SettingsQuickMessages : Route

    @Serializable
    data object SettingsAppearance : Route

    @Serializable
    data object SettingsWidgets : Route

    @Serializable
    data object SettingsChatBubbles : Route

    @Serializable
    data class SettingsThemeMaker(val themeId: String? = null) : Route

    @Serializable
    data class SettingsPrivacy(val threadIdToLock: String? = null) : Route

    @Serializable
    data object LockedChats : Route

    @Serializable
    data object SettingsSound : Route

    @Serializable
    data object SettingsGestures : Route

    @Serializable
    data object SettingsDisplay : Route

    @Serializable
    data object SettingsAdditional : Route

    @Serializable
    data object SettingsMms : Route

    @Serializable
    data object SettingsBlocklist : Route

    @Serializable
    data object SettingsSpamProtection : Route

    @Serializable
    data object Spam : Route

    @Serializable
    data object SettingsAllowedSenders : Route

    @Serializable
    data class SettingsTranslate(val openPacks: Boolean = false) : Route

    @Serializable
    data object SettingsStorage : Route

    @Serializable
    data object SettingsAdvanced : Route

    @Serializable
    data object SettingsAbout : Route

    @Serializable
    data object AppUpdate : Route
}
