package com.flowmessage.ui.guide

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.flowmessage.R

internal enum class GuideStep(
    val number: Int,
    @StringRes val title: Int = 0,
    @StringRes val description: Int = 0
) {
    TABS(1, R.string.guide_tabs_title, R.string.guide_tabs_description),
    CONVERSATION(2, R.string.guide_chat_title, R.string.guide_chat_description),
    QUICK_MESSAGES(3, R.string.guide_quick_messages_title, R.string.guide_quick_messages_description),
    TRANSLATE(4, R.string.guide_translate_title, R.string.guide_translate_description),
    TRANSLATE_ATTACHMENT(5, R.string.guide_translate_attachment_title, R.string.guide_translate_attachment_description),
    SCHEDULE(6, R.string.guide_schedule_title, R.string.guide_schedule_description),
    REMINDER(7, R.string.guide_reminder_title, R.string.guide_reminder_description),
    NOTE(8, R.string.guide_note_title, R.string.guide_note_description),
    COMPLETE(0, R.string.guide_complete_title, R.string.guide_complete_description),
    FINISHED(0),
    SKIPPED(0);

    val isActive: Boolean get() = title != 0
    val previous: GuideStep? get() = when (this) {
        TABS, FINISHED, SKIPPED -> null
        else -> entries[ordinal - 1]
    }

    companion object {
        val numberedStepCount = entries.count { it.number > 0 }
    }
}

internal class FeatureGuideProgress(private val preferences: SharedPreferences) {
    var step by mutableStateOf(GuideStep.entries.find { it.name == preferences.getString(KEY, null) })
        private set

    fun advance(expected: GuideStep) {
        if (step == expected && expected.isActive) set(GuideStep.entries[expected.ordinal + 1])
    }

    fun back(expected: GuideStep) {
        if (step == expected && expected.isActive) expected.previous?.let(::set)
    }

    fun skip() {
        if (step?.isActive == true) set(GuideStep.SKIPPED)
    }

    fun replay() = set(GuideStep.TABS)

    private fun set(value: GuideStep) {
        preferences.edit().putString(KEY, value.name).apply()
        step = value
    }

    companion object {
        private const val KEY = "feature_guide_step"

        fun SharedPreferences.Editor.startFeatureGuide(): SharedPreferences.Editor =
            putString(KEY, GuideStep.TABS.name)
    }
}

internal val LocalFeatureGuide = compositionLocalOf<FeatureGuideProgress?> { null }
