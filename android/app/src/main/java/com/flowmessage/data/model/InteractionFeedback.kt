package com.flowmessage.data.model

import androidx.annotation.StringRes
import com.flowmessage.R
import kotlinx.serialization.Serializable

data class SmsFeedbackBatch(val id: String, val index: Int, val size: Int)

fun attachmentFeedback(attachments: List<PendingAttachment>): HapticAction = when {
    attachments.size > 1 -> HapticAction.SELECT_MULTIPLE_FILES
    attachments.firstOrNull()?.mimeType?.startsWith("image/") == true -> HapticAction.SELECT_IMAGE
    attachments.firstOrNull()?.mimeType?.startsWith("video/") == true -> HapticAction.SELECT_VIDEO
    else -> HapticAction.SELECT_DOCUMENT
}

@Serializable
enum class HapticStyle(@param:StringRes val labelRes: Int) {
    NATIVE(R.string.haptic_label_native),
    PIXEL(R.string.haptic_label_pixel),
    NOTHING(R.string.haptic_label_nothing),
    CUSTOM(R.string.haptic_label_custom)
}

enum class HapticCategory(@param:StringRes val labelRes: Int) {
    COMPOSER(R.string.haptic_label_composer),
    MESSAGES(R.string.haptic_label_messages),
    CONVERSATIONS(R.string.haptic_label_conversations),
    MEDIA(R.string.haptic_label_media),
    INTERFACE(R.string.haptic_label_interface),
    PROFILE(R.string.haptic_label_profile),
    BACKUP(R.string.haptic_label_backup),
    RESULTS(R.string.haptic_label_results)
}

enum class HapticPattern(val shares: List<Int>, val scales: List<Float>, val gapMs: Int) {
    SINGLE_TICK(listOf(1), listOf(1f), 0),
    SOFT_CLICK(listOf(1), listOf(1f), 0),
    FIRM_CLICK(listOf(1), listOf(1f), 0),
    DOUBLE_TICK(listOf(1, 1), listOf(1f, 0.72f), 45),
    SUCCESS_PATTERN(listOf(1, 2), listOf(0.62f, 1f), 55),
    WARNING_PATTERN(listOf(1, 1), listOf(1f, 0.78f), 65)
}

@Serializable
data class HapticConfig(
    val enabled: Boolean = true,
    val intensity: Int = 30,
    val durationMs: Int = 18,
    // Zero uses the action's original pattern.
    val pulseCount: Int = 0,
    val gapMs: Int? = null
) {
    fun normalized() = copy(
        intensity = intensity.coerceIn(0, 100),
        durationMs = durationMs.coerceIn(5, 200),
        pulseCount = pulseCount.coerceIn(0, 3),
        gapMs = gapMs?.coerceIn(0, 100)
    )
}

/** Names are persisted keys. Add new names without renaming existing actions. */
enum class HapticAction(
    @param:StringRes val labelRes: Int,
    val category: HapticCategory,
    val pattern: HapticPattern = HapticPattern.SINGLE_TICK,
    private val pixel: Pair<Int, Int> = 30 to 18,
    private val nothing: Pair<Int, Int> = 55 to 22,
    val outcome: Boolean = false,
    val hasInteraction: Boolean = true
) {
    OPEN_COMPOSER(R.string.haptic_label_open_composer, HapticCategory.COMPOSER),
    ATTACHMENT_BUTTON(R.string.haptic_label_attachment_button, HapticCategory.COMPOSER, HapticPattern.SOFT_CLICK, 28 to 18, 48 to 24),
    TEXT_SELECTION(R.string.haptic_label_text_selection, HapticCategory.COMPOSER),
    SEND_PRESS(R.string.haptic_label_send_press, HapticCategory.COMPOSER),
    MESSAGE_SENT(R.string.haptic_label_message_sent, HapticCategory.COMPOSER, HapticPattern.DOUBLE_TICK, 45 to 35, 70 to 45, true),
    LONG_PRESS_MESSAGE(R.string.haptic_label_long_press_message, HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 48 to 45, 75 to 65),
    MESSAGE_SELECTED(R.string.haptic_label_message_selected, HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    MESSAGE_DESELECTED(R.string.haptic_label_message_deselected, HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    SELECT_MULTIPLE_MESSAGES(R.string.haptic_label_select_multiple_messages, HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    MESSAGE_COPIED(R.string.haptic_label_message_copied, HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK, 35 to 25, 58 to 35),
    FORWARD_MESSAGE(R.string.haptic_label_forward_message, HapticCategory.MESSAGES),
    MESSAGE_DELETED(R.string.haptic_label_message_deleted, HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    DELETE_MULTIPLE_MESSAGES(R.string.haptic_label_delete_multiple_messages, HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    STAR_MESSAGE(R.string.haptic_label_star_message, HapticCategory.MESSAGES),
    UNSTAR_MESSAGE(R.string.haptic_label_unstar_message, HapticCategory.MESSAGES),
    MARK_READ(R.string.haptic_label_mark_read, HapticCategory.MESSAGES),
    MARK_UNREAD(R.string.haptic_label_mark_unread, HapticCategory.MESSAGES),
    OPEN_MESSAGE_DETAILS(R.string.haptic_label_open_message_details, HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK),
    MESSAGE_RECEIVED(R.string.haptic_label_message_received, HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK, 38 to 30, 60 to 35, true),
    REACTION_SELECTED(R.string.haptic_label_reaction_selected, HapticCategory.CONVERSATIONS, pixel = 30 to 18, nothing = 52 to 24, hasInteraction = false),
    OPEN_CONVERSATION(R.string.haptic_label_open_conversation, HapticCategory.CONVERSATIONS),
    RETURN_CONVERSATIONS(R.string.haptic_label_return_conversations, HapticCategory.CONVERSATIONS),
    SWIPE_CONVERSATION(R.string.haptic_label_swipe_conversation, HapticCategory.CONVERSATIONS),
    SEARCH_CONVERSATION(R.string.haptic_label_search_conversation, HapticCategory.CONVERSATIONS),
    ARCHIVE_CONVERSATION(R.string.haptic_label_archive_conversation, HapticCategory.CONVERSATIONS, HapticPattern.SUCCESS_PATTERN, outcome = true),
    UNARCHIVE_CONVERSATION(R.string.haptic_label_unarchive_conversation, HapticCategory.CONVERSATIONS, HapticPattern.SUCCESS_PATTERN, outcome = true),
    MUTE_CONVERSATION(R.string.haptic_label_mute_conversation, HapticCategory.CONVERSATIONS, HapticPattern.SOFT_CLICK),
    UNMUTE_CONVERSATION(R.string.haptic_label_unmute_conversation, HapticCategory.CONVERSATIONS, HapticPattern.SOFT_CLICK),
    PIN_CONVERSATION(R.string.haptic_label_pin_conversation, HapticCategory.CONVERSATIONS),
    UNPIN_CONVERSATION(R.string.haptic_label_unpin_conversation, HapticCategory.CONVERSATIONS),
    DELETE_CONVERSATION(R.string.haptic_label_delete_conversation, HapticCategory.CONVERSATIONS, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    SELECT_CONVERSATIONS(R.string.haptic_label_select_conversations, HapticCategory.CONVERSATIONS),
    SELECT_IMAGE(R.string.haptic_label_select_image, HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    SELECT_VIDEO(R.string.haptic_label_select_video, HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    SELECT_DOCUMENT(R.string.haptic_label_select_document, HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    OPEN_CAMERA(R.string.haptic_label_open_camera, HapticCategory.MEDIA, HapticPattern.SOFT_CLICK),
    CAPTURE_PHOTO(R.string.haptic_label_capture_photo, HapticCategory.MEDIA, HapticPattern.SUCCESS_PATTERN, outcome = true),
    SELECT_MULTIPLE_FILES(R.string.haptic_label_select_multiple_files, HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    REMOVE_ATTACHMENT(R.string.haptic_label_remove_attachment, HapticCategory.MEDIA),
    SHARE_LOCATION(R.string.haptic_label_share_location, HapticCategory.MEDIA),
    BUTTON_TAP(R.string.haptic_label_button_tap, HapticCategory.INTERFACE),
    LONG_PRESS(R.string.haptic_label_long_press, HapticCategory.INTERFACE, HapticPattern.FIRM_CLICK, 48 to 45, 75 to 65),
    BOTTOM_NAVIGATION(R.string.haptic_label_bottom_navigation, HapticCategory.INTERFACE, pixel = 30 to 20, nothing = 55 to 25, hasInteraction = false),
    OPEN_SETTINGS(R.string.haptic_label_open_settings, HapticCategory.INTERFACE),
    OPEN_SUBMENU(R.string.haptic_label_open_submenu, HapticCategory.INTERFACE),
    BACK_NAVIGATION(R.string.haptic_label_back_navigation, HapticCategory.INTERFACE),
    MODAL_OPEN(R.string.haptic_label_modal_open, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 35 to 30, 60 to 45),
    MODAL_CLOSE(R.string.haptic_label_modal_close, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 25 to 18, 42 to 25),
    OPEN_DROPDOWN(R.string.haptic_label_open_dropdown, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK),
    DROPDOWN_SELECTION(R.string.haptic_label_dropdown_selection, HapticCategory.INTERFACE, pixel = 28 to 18, nothing = 48 to 24),
    TOGGLE_ON(R.string.haptic_label_toggle_on, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 38 to 25, 65 to 32),
    TOGGLE_OFF(R.string.haptic_label_toggle_off, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 32 to 20, 55 to 25),
    CHECKBOX_SELECTION(R.string.haptic_label_checkbox_selection, HapticCategory.INTERFACE, pixel = 25 to 15, nothing = 45 to 20),
    RADIO_SELECTION(R.string.haptic_label_radio_selection, HapticCategory.INTERFACE, pixel = 27 to 18, nothing = 48 to 22),
    SLIDER_MOVEMENT(R.string.haptic_label_slider_movement, HapticCategory.INTERFACE, pixel = 25 to 15, nothing = 45 to 20),
    DATE_FILTER_TICK(R.string.haptic_label_date_filter_tick, HapticCategory.INTERFACE, pixel = 18 to 12, nothing = 24 to 14),
    SLIDER_LIMIT(R.string.haptic_label_slider_limit, HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK),
    EXPAND_SECTION(R.string.haptic_label_expand_section, HapticCategory.INTERFACE),
    COLLAPSE_SECTION(R.string.haptic_label_collapse_section, HapticCategory.INTERFACE),
    PULL_TO_REFRESH(R.string.haptic_label_pull_to_refresh, HapticCategory.INTERFACE),
    REFRESH_COMPLETED(R.string.haptic_label_refresh_completed, HapticCategory.INTERFACE, HapticPattern.SUCCESS_PATTERN, outcome = true),
    TAB_CHANGE(R.string.haptic_label_tab_change, HapticCategory.INTERFACE),
    OPEN_PROFILE(R.string.haptic_label_open_profile, HapticCategory.PROFILE, HapticPattern.SOFT_CLICK),
    PROFILE_SAVED(R.string.haptic_label_profile_saved, HapticCategory.PROFILE, HapticPattern.SUCCESS_PATTERN, 42 to 35, 68 to 45, true),
    SELECT_AVATAR(R.string.haptic_label_select_avatar, HapticCategory.PROFILE),
    CHANGE_PROFILE_PHOTO(R.string.haptic_label_change_profile_photo, HapticCategory.PROFILE),
    PROFILE_SHARED(R.string.haptic_label_profile_shared, HapticCategory.PROFILE, HapticPattern.DOUBLE_TICK, 40 to 30, 65 to 40,
        outcome = true, hasInteraction = false),
    GENERATE_VCARD(R.string.haptic_label_generate_vcard, HapticCategory.PROFILE, HapticPattern.SUCCESS_PATTERN, outcome = true),
    BACKUP_STARTED(R.string.haptic_label_backup_started, HapticCategory.BACKUP, pixel = 30 to 20, nothing = 48 to 25),
    BACKUP_COMPLETED(R.string.haptic_label_backup_completed, HapticCategory.BACKUP, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    BACKUP_FAILED(R.string.haptic_label_backup_failed, HapticCategory.BACKUP, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    IMPORT_STARTED(R.string.haptic_label_import_started, HapticCategory.BACKUP, pixel = 30 to 20, nothing = 48 to 25),
    IMPORT_COMPLETED(R.string.haptic_label_import_completed, HapticCategory.BACKUP, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    IMPORT_FAILED(R.string.haptic_label_import_failed, HapticCategory.BACKUP, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    RESTORE_CONFIRMATION(R.string.haptic_label_restore_confirmation, HapticCategory.BACKUP, HapticPattern.SOFT_CLICK),
    STORAGE_FOLDER(R.string.haptic_label_storage_folder, HapticCategory.BACKUP),
    SUCCESS(R.string.haptic_label_success, HapticCategory.RESULTS, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    GENERAL_ERROR(R.string.haptic_label_general_error, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    INVALID_PHONE(R.string.haptic_label_invalid_phone, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    MESSAGE_SEND_FAILED(R.string.haptic_label_message_send_failed, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    UNSUPPORTED_FILE(R.string.haptic_label_unsupported_file, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    STORAGE_UNAVAILABLE(R.string.haptic_label_storage_unavailable, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    PERMISSION_DENIED(R.string.haptic_label_permission_denied, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 50 to 50, 75 to 70, true),
    CORRUPTED_BACKUP(R.string.haptic_label_corrupted_backup, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    RESTORE_FAILED(R.string.haptic_label_restore_failed, HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true);

    fun preset(style: HapticStyle): HapticConfig {
        val (intensity, duration) = if (style == HapticStyle.NOTHING) nothing else pixel
        return HapticConfig(intensity = intensity, durationMs = duration)
    }

    val customDefault: HapticConfig get() = preset(HapticStyle.PIXEL)
}
