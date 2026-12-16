package com.flowmessage.widget

import android.content.Context
import kotlin.enums.EnumEntries

internal enum class ReminderWidgetMode(val label: String) {
    UPCOMING("Upcoming Reminder"),
    LIST("Reminder List"),
    SLIDING("Sliding Reminders")
}

internal enum class ReminderWidgetFilter(val label: String) {
    ACTIVE("All active reminders"),
    TODAY("Today’s reminders"),
    UPCOMING("Upcoming reminders"),
    TRIGGERED("Triggered and unresolved"),
    OVERDUE("Overdue reminders"),
    CONVERSATIONS("Selected conversations")
}

internal enum class ReminderWidgetStyle(val label: String) {
    SOLID("Solid"),
    MATERIAL_YOU("Material You"),
    LIQUID_GLASS("Liquid Glass"),
    BLURRED("Blurred Background")
}

internal enum class ReminderWidgetStatusColors(val label: String) {
    STANDARD("Amber and red"),
    COOL("Blue and purple"),
    MONOCHROME("Monochrome")
}

internal data class ReminderWidgetOptions(
    val mode: ReminderWidgetMode = ReminderWidgetMode.UPCOMING,
    val filter: ReminderWidgetFilter = ReminderWidgetFilter.ACTIVE,
    val style: ReminderWidgetStyle = ReminderWidgetStyle.SOLID,
    val statusColors: ReminderWidgetStatusColors = ReminderWidgetStatusColors.STANDARD,
    val conversations: Set<String> = emptySet(),
    val showPhoto: Boolean = true,
    val showPreview: Boolean = true,
    val showTime: Boolean = true,
    val showActions: Boolean = true,
    val autoRotate: Boolean = true,
    val rotationMillis: Int = 5500
) {
    fun save(context: Context, id: Int) {
        prefs(context, id).edit()
            .putString("mode", mode.name)
            .putString("filter", filter.name)
            .putString("style", style.name)
            .putString("statusColors", statusColors.name)
            .putStringSet("conversations", conversations)
            .putBoolean("photo", showPhoto)
            .putBoolean("preview", showPreview)
            .putBoolean("time", showTime)
            .putBoolean("actions", showActions)
            .putBoolean("autoRotate", autoRotate)
            .putInt("rotation", rotationMillis)
            .apply()
    }

    companion object {
        val intervals = listOf(5000, 5500, 6000, 8000, 10000, 15000)

        fun prefs(context: Context, id: Int) =
            context.getSharedPreferences("reminders_widget_$id", Context.MODE_PRIVATE)

        fun read(context: Context, id: Int): ReminderWidgetOptions = with(prefs(context, id)) {
            ReminderWidgetOptions(
                mode = ReminderWidgetMode.entries.saved(getString("mode", null)),
                filter = ReminderWidgetFilter.entries.saved(getString("filter", null)),
                style = ReminderWidgetStyle.entries.saved(getString("style", null)),
                statusColors = ReminderWidgetStatusColors.entries.saved(getString("statusColors", null)),
                conversations = getStringSet("conversations", null)?.toSet().orEmpty(),
                showPhoto = getBoolean("photo", true),
                showPreview = getBoolean("preview", true),
                showTime = getBoolean("time", true),
                showActions = getBoolean("actions", true),
                autoRotate = getBoolean("autoRotate", true),
                rotationMillis = getInt("rotation", 5500).takeIf { it in intervals } ?: 5500
            )
        }

        fun delete(context: Context, id: Int) {
            context.deleteSharedPreferences("reminders_widget_$id")
        }

        private fun <T : Enum<T>> EnumEntries<T>.saved(name: String?): T =
            firstOrNull { it.name == name } ?: first()
    }
}
