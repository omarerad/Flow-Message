package com.flowmessage.ui.screens.onboarding

import android.content.Context
import android.content.SharedPreferences
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.ui.guide.FeatureGuideProgress.Companion.startFeatureGuide

internal enum class OnboardingPage {
    WELCOME, PERSONALIZATION, PLAN_AHEAD, PRIVACY, WIDGETS, MESSAGING, NOTIFICATIONS, COMPLETE
}

internal class OnboardingProgress private constructor(private val preferences: SharedPreferences) {
    val darkAppearance: Boolean?
        get() = if (preferences.contains(DARK)) preferences.getBoolean(DARK, false) else null

    fun selectAppearance(dark: Boolean) {
        preferences.edit().putBoolean(DARK, dark).apply()
    }

    fun complete(skipped: Boolean) {
        preferences.edit().putBoolean(COMPLETE, true).putBoolean(HOME_PERMISSION_REQUEST, skipped)
            .putBoolean(SKIPPED, skipped)
            .remove(STARTED).remove(LEGACY_PAGE).remove(DARK).startFeatureGuide().apply()
    }

    companion object {
        private const val STARTED = "started"
        private const val LEGACY_PAGE = "page"
        private const val DARK = "dark_appearance"
        private const val COMPLETE = "complete"
        private const val HOME_PERMISSION_REQUEST = "home_permission_request"
        private const val SKIPPED = "skipped"
        private const val PREFERENCES = "first_run_onboarding"

        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

        fun hasHomePermissionRequest(context: Context): Boolean =
            preferences(context).getBoolean(HOME_PERMISSION_REQUEST, false)

        fun skippedSetup(context: Context): Boolean =
            preferences(context).getBoolean(SKIPPED, false) || hasHomePermissionRequest(context)

        fun acknowledgeHomePermissionRequest(context: Context) {
            preferences(context).edit().putBoolean(SKIPPED, true).remove(HOME_PERMISSION_REQUEST).apply()
        }

        fun open(context: Context): OnboardingProgress? {
            val preferences = preferences(context)
            if (preferences.getBoolean(COMPLETE, false)) return null
            if (!preferences.getBoolean(STARTED, false)) {
                if (!preferences.contains(LEGACY_PAGE) && hasLegacySetup(context)) {
                    preferences.edit().putBoolean(COMPLETE, true).apply()
                    return null
                }
                preferences.edit().putBoolean(STARTED, true).remove(LEGACY_PAGE).apply()
            }
            return OnboardingProgress(preferences)
        }

        private fun hasLegacySetup(context: Context): Boolean {
            val legacySetup = context.getSharedPreferences("sms_setup", Context.MODE_PRIVATE)
            val savedSettings = context.getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
            return legacySetup.getBoolean("role_checked", false) ||
                savedSettings.contains(SettingsDataStore.KEY_SETTINGS_SNAPSHOT_JSON)
        }
    }
}
