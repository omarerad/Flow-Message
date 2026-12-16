package com.flowmessage.data.model

import kotlinx.serialization.Serializable

data class SmsFeedbackBatch(val id: String, val index: Int, val size: Int)

fun attachmentFeedback(attachments: List<PendingAttachment>): HapticAction = when {
    attachments.size > 1 -> HapticAction.SELECT_MULTIPLE_FILES
    attachments.firstOrNull()?.mimeType?.startsWith("image/") == true -> HapticAction.SELECT_IMAGE
    attachments.firstOrNull()?.mimeType?.startsWith("video/") == true -> HapticAction.SELECT_VIDEO
    else -> HapticAction.SELECT_DOCUMENT
}

@Serializable
enum class HapticStyle(val label: String) {
    NATIVE("System Default"),
    PIXEL("Soft Touch"),
    NOTHING("Dynamic Pulse"),
    CUSTOM("Custom")
}

enum class HapticCategory(val label: String) {
    COMPOSER("Message Composer & Typing"),
    MESSAGES("Messages"),
    CONVERSATIONS("Reactions & Conversations"),
    MEDIA("Attachments & Media"),
    INTERFACE("Navigation & Interface"),
    PROFILE("Profile & Personal Information"),
    BACKUP("Backup & Restore"),
    RESULTS("Errors & Confirmations")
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
    val label: String,
    val category: HapticCategory,
    val pattern: HapticPattern = HapticPattern.SINGLE_TICK,
    private val pixel: Pair<Int, Int> = 30 to 18,
    private val nothing: Pair<Int, Int> = 55 to 22,
    val outcome: Boolean = false,
    val hasInteraction: Boolean = true
) {
    OPEN_COMPOSER("Open message composer", HapticCategory.COMPOSER),
    ATTACHMENT_BUTTON("Attachment button", HapticCategory.COMPOSER, HapticPattern.SOFT_CLICK, 28 to 18, 48 to 24),
    TEXT_SELECTION("Text selection", HapticCategory.COMPOSER),
    SEND_PRESS("Send button press", HapticCategory.COMPOSER),
    MESSAGE_SENT("Message successfully sent", HapticCategory.COMPOSER, HapticPattern.DOUBLE_TICK, 45 to 35, 70 to 45, true),
    LONG_PRESS_MESSAGE("Long press message", HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 48 to 45, 75 to 65),
    MESSAGE_SELECTED("Select message", HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    MESSAGE_DESELECTED("Deselect message", HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    SELECT_MULTIPLE_MESSAGES("Select multiple messages", HapticCategory.MESSAGES, pixel = 25 to 15, nothing = 45 to 20),
    MESSAGE_COPIED("Copy message", HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK, 35 to 25, 58 to 35),
    FORWARD_MESSAGE("Forward message", HapticCategory.MESSAGES),
    MESSAGE_DELETED("Delete message", HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    DELETE_MULTIPLE_MESSAGES("Delete multiple messages", HapticCategory.MESSAGES, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    STAR_MESSAGE("Star message", HapticCategory.MESSAGES),
    UNSTAR_MESSAGE("Unstar message", HapticCategory.MESSAGES),
    MARK_READ("Mark as read", HapticCategory.MESSAGES),
    MARK_UNREAD("Mark as unread", HapticCategory.MESSAGES),
    OPEN_MESSAGE_DETAILS("Open message details", HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK),
    MESSAGE_RECEIVED("Message received in open conversation", HapticCategory.MESSAGES, HapticPattern.SOFT_CLICK, 38 to 30, 60 to 35, true),
    REACTION_SELECTED("Select reaction", HapticCategory.CONVERSATIONS, pixel = 30 to 18, nothing = 52 to 24, hasInteraction = false),
    OPEN_CONVERSATION("Open conversation", HapticCategory.CONVERSATIONS),
    RETURN_CONVERSATIONS("Return to conversations", HapticCategory.CONVERSATIONS),
    SWIPE_CONVERSATION("Swipe conversation", HapticCategory.CONVERSATIONS),
    SEARCH_CONVERSATION("Search conversation", HapticCategory.CONVERSATIONS),
    ARCHIVE_CONVERSATION("Archive conversation", HapticCategory.CONVERSATIONS, HapticPattern.SUCCESS_PATTERN, outcome = true),
    UNARCHIVE_CONVERSATION("Unarchive conversation", HapticCategory.CONVERSATIONS, HapticPattern.SUCCESS_PATTERN, outcome = true),
    MUTE_CONVERSATION("Mute conversation", HapticCategory.CONVERSATIONS, HapticPattern.SOFT_CLICK),
    UNMUTE_CONVERSATION("Unmute conversation", HapticCategory.CONVERSATIONS, HapticPattern.SOFT_CLICK),
    PIN_CONVERSATION("Pin conversation", HapticCategory.CONVERSATIONS),
    UNPIN_CONVERSATION("Unpin conversation", HapticCategory.CONVERSATIONS),
    DELETE_CONVERSATION("Delete conversation", HapticCategory.CONVERSATIONS, HapticPattern.FIRM_CLICK, 55 to 45, 78 to 70, true),
    SELECT_CONVERSATIONS("Select multiple conversations", HapticCategory.CONVERSATIONS),
    SELECT_IMAGE("Select image", HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    SELECT_VIDEO("Select video", HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    SELECT_DOCUMENT("Select document", HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    OPEN_CAMERA("Open camera", HapticCategory.MEDIA, HapticPattern.SOFT_CLICK),
    CAPTURE_PHOTO("Capture photo", HapticCategory.MEDIA, HapticPattern.SUCCESS_PATTERN, outcome = true),
    SELECT_MULTIPLE_FILES("Select multiple files", HapticCategory.MEDIA, pixel = 28 to 18, nothing = 48 to 24),
    REMOVE_ATTACHMENT("Remove attachment", HapticCategory.MEDIA),
    SHARE_LOCATION("Share location", HapticCategory.MEDIA),
    BUTTON_TAP("Button tap", HapticCategory.INTERFACE),
    LONG_PRESS("Long press", HapticCategory.INTERFACE, HapticPattern.FIRM_CLICK, 48 to 45, 75 to 65),
    BOTTOM_NAVIGATION("Bottom navigation", HapticCategory.INTERFACE, pixel = 30 to 20, nothing = 55 to 25, hasInteraction = false),
    OPEN_SETTINGS("Open settings", HapticCategory.INTERFACE),
    OPEN_SUBMENU("Open submenu", HapticCategory.INTERFACE),
    BACK_NAVIGATION("Back navigation", HapticCategory.INTERFACE),
    MODAL_OPEN("Open modal", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 35 to 30, 60 to 45),
    MODAL_CLOSE("Close modal", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 25 to 18, 42 to 25),
    OPEN_DROPDOWN("Open dropdown", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK),
    DROPDOWN_SELECTION("Select dropdown item", HapticCategory.INTERFACE, pixel = 28 to 18, nothing = 48 to 24),
    TOGGLE_ON("Toggle on", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 38 to 25, 65 to 32),
    TOGGLE_OFF("Toggle off", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK, 32 to 20, 55 to 25),
    CHECKBOX_SELECTION("Checkbox selection", HapticCategory.INTERFACE, pixel = 25 to 15, nothing = 45 to 20),
    RADIO_SELECTION("Radio selection", HapticCategory.INTERFACE, pixel = 27 to 18, nothing = 48 to 22),
    SLIDER_MOVEMENT("Slider movement", HapticCategory.INTERFACE, pixel = 25 to 15, nothing = 45 to 20),
    DATE_FILTER_TICK("Schedule picker wheel", HapticCategory.INTERFACE, pixel = 18 to 12, nothing = 24 to 14),
    SLIDER_LIMIT("Slider reaches limit", HapticCategory.INTERFACE, HapticPattern.SOFT_CLICK),
    EXPAND_SECTION("Expand section", HapticCategory.INTERFACE),
    COLLAPSE_SECTION("Collapse section", HapticCategory.INTERFACE),
    PULL_TO_REFRESH("Pull to refresh", HapticCategory.INTERFACE),
    REFRESH_COMPLETED("Refresh completed", HapticCategory.INTERFACE, HapticPattern.SUCCESS_PATTERN, outcome = true),
    TAB_CHANGE("Change tab", HapticCategory.INTERFACE),
    OPEN_PROFILE("Open profile card editor", HapticCategory.PROFILE, HapticPattern.SOFT_CLICK),
    PROFILE_SAVED("Save profile", HapticCategory.PROFILE, HapticPattern.SUCCESS_PATTERN, 42 to 35, 68 to 45, true),
    SELECT_AVATAR("Select avatar", HapticCategory.PROFILE),
    CHANGE_PROFILE_PHOTO("Change profile photo", HapticCategory.PROFILE),
    PROFILE_SHARED("Share profile", HapticCategory.PROFILE, HapticPattern.DOUBLE_TICK, 40 to 30, 65 to 40,
        outcome = true, hasInteraction = false),
    GENERATE_VCARD("Generate vCard", HapticCategory.PROFILE, HapticPattern.SUCCESS_PATTERN, outcome = true),
    BACKUP_STARTED("Start backup", HapticCategory.BACKUP, pixel = 30 to 20, nothing = 48 to 25),
    BACKUP_COMPLETED("Backup completed", HapticCategory.BACKUP, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    BACKUP_FAILED("Backup failed", HapticCategory.BACKUP, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    IMPORT_STARTED("Start import", HapticCategory.BACKUP, pixel = 30 to 20, nothing = 48 to 25),
    IMPORT_COMPLETED("Import completed", HapticCategory.BACKUP, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    IMPORT_FAILED("Import failed", HapticCategory.BACKUP, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    RESTORE_CONFIRMATION("Confirm restore", HapticCategory.BACKUP, HapticPattern.SOFT_CLICK),
    STORAGE_FOLDER("Select storage folder", HapticCategory.BACKUP),
    SUCCESS("Successful operation", HapticCategory.RESULTS, HapticPattern.SUCCESS_PATTERN, 48 to 55, 72 to 65, true),
    GENERAL_ERROR("General error", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    INVALID_PHONE("Invalid phone number", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    MESSAGE_SEND_FAILED("Message sending failed", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    UNSUPPORTED_FILE("Unsupported file", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    STORAGE_UNAVAILABLE("Storage unavailable", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    PERMISSION_DENIED("Permission denied", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 50 to 50, 75 to 70, true),
    CORRUPTED_BACKUP("Corrupted backup", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true),
    RESTORE_FAILED("Restore failed", HapticCategory.RESULTS, HapticPattern.WARNING_PATTERN, 55 to 65, 82 to 90, true);

    fun preset(style: HapticStyle): HapticConfig {
        val (intensity, duration) = if (style == HapticStyle.NOTHING) nothing else pixel
        return HapticConfig(intensity = intensity, durationMs = duration)
    }

    val customDefault: HapticConfig get() = preset(HapticStyle.PIXEL)
}
