package com.flowmessage.widget

import androidx.annotation.StringRes
import com.flowmessage.R
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class WidgetKind(
    @get:StringRes val titleRes: Int, @get:StringRes val descriptionRes: Int, val width: Int, val height: Int,
    val provider: Class<out CatalogWidgetProvider>?
) {
    PROFILE(R.string.catalog_widget_profile, R.string.widget_profile_desc, 4, 2, ProfileWidgetProvider::class.java),
    SLIDING(R.string.catalog_widget_sliding, R.string.widget_sliding_desc, 4, 2, SlidingWidgetProvider::class.java),
    FAVORITES(R.string.catalog_widget_favorites, R.string.widget_favorites_desc, 4, 2, FavoritesWidgetProvider::class.java),
    CONVERSATION(R.string.catalog_widget_conversation, R.string.widget_conversation_desc, 4, 3, ConversationWidgetProvider::class.java),
    INBOX(R.string.catalog_widget_inbox, R.string.widget_inbox_desc, 4, 3, InboxWidgetProvider::class.java),
    ACTIONS(R.string.catalog_widget_actions, R.string.widget_actions_desc, 4, 1, ActionsWidgetProvider::class.java),
    COUNTER(R.string.catalog_widget_counter, R.string.widget_counter_desc, 2, 2, CounterWidgetProvider::class.java),
    PINNED(R.string.catalog_widget_pinned, R.string.widget_pinned_desc, 4, 2, PinnedWidgetProvider::class.java),
    CONTACT(R.string.catalog_widget_contact, R.string.widget_contact_desc, 2, 2, ContactWidgetProvider::class.java),
    SAVED(R.string.catalog_widget_saved, R.string.widget_saved_desc, 4, 3, SavedWidgetProvider::class.java),
    MEDIA(R.string.catalog_widget_media, R.string.widget_media_desc, 4, 3, MediaWidgetProvider::class.java),
    DRAFTS(R.string.catalog_widget_drafts, R.string.widget_drafts_desc, 4, 2, DraftsWidgetProvider::class.java),
    SCHEDULED(R.string.catalog_widget_scheduled, R.string.widget_scheduled_desc, 4, 2, ScheduledWidgetProvider::class.java),
    REMINDERS(R.string.notification_message_reminder, R.string.widget_reminder_desc, 4, 2, null);

    companion object {
        val gallery = listOf(PROFILE, SLIDING, INBOX, FAVORITES, CONVERSATION, REMINDERS, COUNTER, ACTIONS)
    }

    fun component(context: Context) = ComponentName(context, provider ?: ReminderWidgetProvider::class.java)
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))

    val isCollection get() = this in setOf(CONVERSATION, INBOX, SAVED, MEDIA, DRAFTS, SCHEDULED)
    val usesMessages get() = this in setOf(SLIDING, CONVERSATION, INBOX, COUNTER, PINNED, SAVED, MEDIA, DRAFTS)
}

internal enum class WidgetShortcut(val label: String, val icon: Int, val route: String) {
    COMPOSE("Compose", com.flowmessage.R.drawable.hi_message_edit01, "compose"),
    INBOX("Messages", com.flowmessage.R.drawable.hi_message01, "home"),
    ARCHIVED("Archived", com.flowmessage.R.drawable.hi_archive01, "archived"),
    PROFILE("Profile", com.flowmessage.R.drawable.hi_user, "settings"),
    SCHEDULED("Scheduled", com.flowmessage.R.drawable.hi_calendar_clock, "scheduled"),
    REMINDERS("Reminders", com.flowmessage.R.drawable.hi_notification01, "reminders")
}

@Serializable
internal data class WidgetAppearance(
    val style: ReminderWidgetStyle = ReminderWidgetStyle.SOLID,
    val colorMode: String = "System",
    val background: String = "",
    val primary: String = "",
    val secondary: String = "",
    val accent: String = "",
    val icons: String = "",
    val opacity: Int = 100,
    val radius: Int = 25,
    val border: Boolean = false,
    val borderWidth: Int = 1,
    val borderOpacity: Int = 45,
    val textScale: Int = 100,
    val filledButtons: Boolean = false,
    val image: String = "",
    val blur: Int = 55,
    val saturation: Int = 100,
    val brightness: Int = 100,
    val light: Int = 35
)

@Serializable
internal enum class WidgetDesign(@get:StringRes val labelRes: Int) {
    SOLID(R.string.style_solid), BLUR(R.string.style_blur), FROSTED(R.string.style_frosted),
    MONOCHROME(R.string.style_mono), MATERIAL(R.string.widget_material_you)
}

@Serializable
internal data class WidgetConfig(
    val appearance: WidgetAppearance = WidgetAppearance(),
    val design: WidgetDesign? = null,
    val dark: Boolean = false,
    val ids: List<String> = emptyList(),
    val messageId: String = "",
    val messageTime: Long = 0,
    val showPhoto: Boolean = true,
    val showName: Boolean = true,
    val showPreview: Boolean = true,
    val showTime: Boolean = true,
    val showActions: Boolean = true,
    val showCount: Boolean = true,
    val showAddress: Boolean = false,
    val showType: Boolean = true,
    val showLabels: Boolean = true,
    val photoSize: Int = 52,
    val max: Int = 8,
    val descending: Boolean = true,
    val hours: Int = 72,
    val automatic: Boolean = true,
    val interval: Int = 6000,
    val profileFields: Set<String> = setOf("NAME", "PHONE", "EMAIL", "ADDRESS"),
    val shortcuts: List<String> = listOf("COMPOSE", "INBOX", "ARCHIVED", "PROFILE"),
    val media: String = "Images only",
    val reminderMode: ReminderWidgetMode = ReminderWidgetMode.UPCOMING,
    val reminderFilter: ReminderWidgetFilter = ReminderWidgetFilter.ACTIVE,
    val reminderColors: ReminderWidgetStatusColors = ReminderWidgetStatusColors.STANDARD
)

internal fun WidgetConfig.fixedDesign(kind: WidgetKind, context: Context): WidgetConfig {
    if (design != null) return this
    val legacyDesign = when (appearance.style) {
        ReminderWidgetStyle.SOLID -> WidgetDesign.SOLID
        ReminderWidgetStyle.MATERIAL_YOU -> WidgetDesign.MATERIAL
        ReminderWidgetStyle.BLURRED -> WidgetDesign.BLUR
        ReminderWidgetStyle.LIQUID_GLASS -> WidgetDesign.FROSTED
    }
    val legacyDark = when (appearance.colorMode) {
        "Dark" -> true
        "Light" -> false
        else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    return WidgetConfig(
        design = legacyDesign,
        dark = legacyDark,
        ids = when (kind) {
            WidgetKind.CONVERSATION -> ids.take(1)
            WidgetKind.FAVORITES -> ids.take(4)
            else -> emptyList()
        },
        max = when (kind) {
            WidgetKind.CONVERSATION -> 2
            WidgetKind.INBOX -> 3
            WidgetKind.FAVORITES -> 4
            else -> 8
        }
    )
}

internal class WidgetStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("widget_catalog", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    fun encode(config: WidgetConfig) = json.encodeToString(WidgetConfig.serializer(), config)
    fun decode(raw: String?) = raw?.let { runCatching { json.decodeFromString(WidgetConfig.serializer(), it) }.getOrNull() }
    fun get(id: Int) = decode(prefs.getString("widget_$id", null)) ?: defaults()
    fun put(id: Int, config: WidgetConfig) {
        val previous = decode(prefs.getString("widget_$id", null))?.appearance?.image
        prefs.edit().putString("widget_$id", encode(config)).apply()
        if (previous != config.appearance.image) releaseUnused(previous)
    }
    fun remove(id: Int) {
        val previous = decode(prefs.getString("widget_$id", null))?.appearance?.image
        prefs.edit().remove("widget_$id").apply()
        releaseUnused(previous)
    }
    fun has(id: Int) = prefs.contains("widget_$id")
    fun defaults() = decode(prefs.getString("defaults", null)) ?: WidgetConfig()
    fun saveDefaults(appearance: WidgetAppearance) {
        val previous = defaults().appearance.image
        prefs.edit().putString("defaults", encode(WidgetConfig(appearance = appearance))).apply()
        if (previous != appearance.image) releaseUnused(previous)
    }

    fun releaseUnused(image: String?) {
        if (image.isNullOrBlank() || !image.startsWith("content://")) return
        val referenced = prefs.all.any { (key, stored) ->
            (key == "defaults" || key.startsWith("widget_")) && decode(stored as? String)?.appearance?.image == image
        }
        if (!referenced) runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(image), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun restore(oldIds: IntArray, newIds: IntArray) {
        val configurations = oldIds.map { get(it) }
        val transaction = prefs.edit()
        oldIds.forEach { transaction.remove("widget_$it") }
        newIds.zip(configurations).forEach { (id, config) -> transaction.putString("widget_$id", encode(config)) }
        transaction.apply()
    }

    fun select(id: Int, key: String?) =
        prefs.edit().putString("selected_$id", key).apply()
    fun selection(id: Int): String? = prefs.getString("selected_$id", null)
}
