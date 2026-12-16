package com.flowmessage.system

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.icu.util.ULocale
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.model.AppLanguageOption
import java.util.Locale

internal object AppLocales {
    private const val LEGACY_MIGRATED = "app_language_migrated"

    fun selected(context: Context): AppLanguageOption = languageFor(requestedLocales(context)[0])

    fun select(context: Context, language: AppLanguageOption) {
        context.getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(LEGACY_MIGRATED, true).apply()
        applyLocales(context, language)
    }

    private fun requestedLocales(context: Context): LocaleListCompat =
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleManagerCompat.getApplicationLocales(context)
        } else {
            AppCompatDelegate.getApplicationLocales()
        }

    fun localizedContext(context: Context): Context {
        val requested = if (Build.VERSION.SDK_INT >= 33 || context !is Activity) {
            LocaleManagerCompat.getApplicationLocales(context)
        } else {
            requestedLocales(context)
        }
        val explicit = languageFor(requested[0])
        val system = LocaleManagerCompat.getSystemLocales(context)[0] ?: Locale.US
        val locale = when {
            explicit != AppLanguageOption.SYSTEM -> Locale.forLanguageTag(explicit.tag)
            else -> when (languageFor(system)) {
                AppLanguageOption.SYSTEM, AppLanguageOption.ENGLISH_US -> Locale.US
                AppLanguageOption.ENGLISH_UK -> Locale.UK
                else -> system
            }
        }
        val current = context.resources.configuration
        if (current.locales.size() == 1 && current.locales[0] == locale) return context

        // Keep the window's layout direction, even when its device language falls back to English.
        val override = Configuration().apply {
            setLocale(locale)
            setLayoutDirection(current.locales[0] ?: system)
        }
        return context.createConfigurationContext(override)
    }

    private fun languageFor(locale: Locale?): AppLanguageOption {
        if (locale == null) return AppLanguageOption.SYSTEM
        val tag = when (locale.language) {
            "en" -> if (locale.country == "GB") "en-GB" else "en-US"
            "pt" -> if (locale.country == "BR") "pt-BR" else return AppLanguageOption.SYSTEM
            "zh" -> "zh-" + ULocale.addLikelySubtags(ULocale.forLocale(locale)).script
            else -> locale.language
        }
        return AppLanguageOption.entries.firstOrNull { it.tag == tag } ?: AppLanguageOption.SYSTEM
    }

    private fun applyLocales(context: Context, language: AppLanguageOption) {
        val locales = if (language == AppLanguageOption.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.tag)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(locales.toLanguageTags())
        } else {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun reconcilePreference(context: Context, legacyTag: () -> String) {
        val prefs = context.getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
        val requested = requestedLocales(context)
        if (requested.isEmpty) {
            if (prefs.getBoolean(LEGACY_MIGRATED, false)) return
            val legacy = languageFor(Locale.forLanguageTag(legacyTag()))
            if (legacy != AppLanguageOption.SYSTEM) applyLocales(context, legacy)
        } else {
            val language = languageFor(requested[0])
            // An update can leave a previously supported locale in the saved override.
            if (language == AppLanguageOption.SYSTEM) {
                applyLocales(context, AppLanguageOption.SYSTEM)
            }
        }
        prefs.edit().putBoolean(LEGACY_MIGRATED, true).apply()
    }
}
