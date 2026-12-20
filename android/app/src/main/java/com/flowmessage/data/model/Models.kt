package com.flowmessage.data.model

import android.net.Uri
import androidx.annotation.StringRes
import com.flowmessage.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(
    val id: String,
    val displayName: String,
    @get:StringRes val titleRes: Int,
    @get:StringRes val descriptionRes: Int,
    val isDark: Boolean,
    val bgHex: String,
    val surfaceHex: String,
    val searchBgHex: String,
    val headerBgHex: String,
    val cardBgHex: String,
    val hoverBgHex: String,
    val borderHex: String,
    val colorSwatchHex: String
) {
    @SerialName("light")
    LIGHT(
        id = "light",
        displayName = "Light",
        titleRes = R.string.theme_light,
        descriptionRes = R.string.theme_light_desc,
        isDark = false,
        bgHex = "#F8F9FC",
        surfaceHex = "#FFFFFF",
        searchBgHex = "#E8EDF5",
        headerBgHex = "#F2F8F9FC",
        cardBgHex = "#FFFFFF",
        hoverBgHex = "#EDF1F7",
        borderHex = "#E2E6EF",
        colorSwatchHex = "#F8F9FC"
    ),

    @SerialName("warm-cream")
    WARM_CREAM(
        id = "warm-cream",
        displayName = "Warm / Cream",
        titleRes = R.string.theme_cream,
        descriptionRes = R.string.theme_cream_desc,
        isDark = false,
        bgHex = "#F7F4EE",
        surfaceHex = "#FFFDF9",
        searchBgHex = "#EAE4D8",
        headerBgHex = "#F2F7F4EE",
        cardBgHex = "#FFFDF9",
        hoverBgHex = "#EFEAE0",
        borderHex = "#E6DFD3",
        colorSwatchHex = "#F7F4EE"
    ),

    @SerialName("soft-gray")
    SOFT_GRAY(
        id = "soft-gray",
        displayName = "Soft Gray",
        titleRes = R.string.theme_soft_gray,
        descriptionRes = R.string.theme_soft_gray_desc,
        isDark = false,
        bgHex = "#E8EAF0",
        surfaceHex = "#F7F8FC",
        searchBgHex = "#DADFE8",
        headerBgHex = "#F2E8EAF0",
        cardBgHex = "#F7F8FC",
        hoverBgHex = "#DFE3EC",
        borderHex = "#D5D9E2",
        colorSwatchHex = "#E8EAF0"
    ),

    @SerialName("soft-sage")
    SOFT_SAGE(
        id = "soft-sage",
        displayName = "Soft Sage",
        titleRes = R.string.theme_soft_sage,
        descriptionRes = R.string.theme_soft_sage_desc,
        isDark = false,
        bgHex = "#F0F4F0",
        surfaceHex = "#FAFCF9",
        searchBgHex = "#DFE7DF",
        headerBgHex = "#F2F0F4F0",
        cardBgHex = "#FAFCF9",
        hoverBgHex = "#E6ECE6",
        borderHex = "#DCE4DC",
        colorSwatchHex = "#F0F4F0"
    ),

    @SerialName("dark")
    DARK(
        id = "dark",
        displayName = "Dark",
        titleRes = R.string.theme_dark,
        descriptionRes = R.string.theme_dark_desc,
        isDark = true,
        bgHex = "#0F172A",
        surfaceHex = "#151F35",
        searchBgHex = "#19253F",
        headerBgHex = "#F20F172A",
        cardBgHex = "#151F35",
        hoverBgHex = "#1E2D4A",
        borderHex = "#223354",
        colorSwatchHex = "#0F172A"
    ),

    @SerialName("midnight-blue")
    MIDNIGHT_BLUE(
        id = "midnight-blue",
        displayName = "Midnight Blue",
        titleRes = R.string.theme_midnight_blue,
        descriptionRes = R.string.theme_midnight_blue_desc,
        isDark = true,
        bgHex = "#202B36",
        surfaceHex = "#273340",
        searchBgHex = "#2C3A48",
        headerBgHex = "#F2202B36",
        cardBgHex = "#273340",
        hoverBgHex = "#324252",
        borderHex = "#38495A",
        colorSwatchHex = "#202B36"
    ),

    @SerialName("charcoal")
    CHARCOAL(
        id = "charcoal",
        displayName = "Charcoal",
        titleRes = R.string.theme_charcoal,
        descriptionRes = R.string.theme_charcoal_desc,
        isDark = true,
        bgHex = "#29272F",
        surfaceHex = "#312F37",
        searchBgHex = "#37343E",
        headerBgHex = "#F229272F",
        cardBgHex = "#312F37",
        hoverBgHex = "#3E3A46",
        borderHex = "#46424F",
        colorSwatchHex = "#29272F"
    ),

    @SerialName("pitch-black")
    PITCH_BLACK(
        id = "pitch-black",
        displayName = "Pitch Black",
        titleRes = R.string.theme_black,
        descriptionRes = R.string.theme_black_desc,
        isDark = true,
        bgHex = "#000000",
        surfaceHex = "#0C0C0E",
        searchBgHex = "#131316",
        headerBgHex = "#F2000000",
        cardBgHex = "#0C0C0E",
        hoverBgHex = "#1A1A1E",
        borderHex = "#222226",
        colorSwatchHex = "#000000"
    );

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: LIGHT
    }
}

@Serializable
enum class SurfaceStyle(val id: String, val displayName: String) {
    @SerialName("solid")
    SOLID("solid", "Solid"),

    @SerialName("mica")
    MICA("mica", "Mica"),

    @SerialName("blur")
    BLUR("blur", "Blur"),

    @SerialName("frosted-blur")
    FROSTED_BLUR("frosted-blur", "Frosted Blur"),

    @SerialName("monochrome")
    MONOCHROME("monochrome", "Monochrome"),

    @SerialName("retro")
    RETRO("retro", "Retro");

    companion object {
        fun fromId(id: String?): SurfaceStyle =
            entries.firstOrNull { it.id == id } ?: SOLID
    }
}

@Serializable
enum class SwipeAction(
    val id: String,
    val label: String,
    val colorHex: String
) {
    @SerialName("call")
    CALL("call", "Call (Call contact)", "#10B981"),

    @SerialName("sms")
    SMS("sms", "SMS (Open chat)", "#3B82F6"),

    @SerialName("block")
    BLOCK("block", "Block (Block SMS)", "#EF4444"),

    @SerialName("favorite")
    FAVORITE("favorite", "Favorite (Add to favorites)", "#F59E0B"),

    @SerialName("view-contact")
    VIEW_CONTACT("view-contact", "View Contact (Prompt contact app)", "#6366F1"),

    @SerialName("whatsapp")
    WHATSAPP("whatsapp", "WhatsApp (Open WhatsApp)", "#16A34A"),

    @SerialName("mark-as-read")
    MARK_AS_READ("mark-as-read", "Mark as read", "#0EA5E9"),

    @SerialName("archive")
    ARCHIVE("archive", "Archive", "#A855F7"),

    @SerialName("pin")
    PIN("pin", "Pin (Pin on top)", "#14B8A6"),

    @SerialName("mute")
    MUTE("mute", "Mute (Mute notifications)", "#64748B"),

    @SerialName("delete")
    DELETE("delete", "Delete", "#DC2626"),

    @SerialName("none")
    NONE("none", "No action", "#94A3B8");

    companion object {
        fun fromId(id: String?): SwipeAction =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

@Serializable
enum class DateFormatOption(
    val id: String,
    val label: String,
    val example: String
) {
    @SerialName("DD.MM.YYYY")
    DD_DOT_MM_DOT_YYYY("DD.MM.YYYY", "DD.MM.YYYY", "15.02.2023"),

    @SerialName("DD/MM/YYYY")
    DD_SLASH_MM_SLASH_YYYY("DD/MM/YYYY", "DD/MM/YYYY", "15/02/2023"),

    @SerialName("MM/DD/YYYY")
    MM_SLASH_DD_SLASH_YYYY("MM/DD/YYYY", "MM/DD/YYYY", "02/15/2023"),

    @SerialName("DD-MM-YYYY")
    DD_DASH_MM_DASH_YYYY("DD-MM-YYYY", "DD-MM-YYYY", "15-02-2023"),

    @SerialName("MM-DD-YYYY")
    MM_DASH_DD_DASH_YYYY("MM-DD-YYYY", "MM-DD-YYYY", "02-15-2023"),

    @SerialName("YYYY-MM-DD")
    YYYY_DASH_MM_DASH_DD("YYYY-MM-DD", "YYYY-MM-DD (ISO 8601)", "2023-02-15"),

    @SerialName("DD Month YYYY")
    DD_MONTH_YYYY("DD Month YYYY", "DD Month YYYY", "15 February 2023"),

    @SerialName("Month DD, YYYY")
    MONTH_DD_YYYY("Month DD, YYYY", "Month DD, YYYY", "February 15, 2023");

    companion object {
        fun fromId(id: String?): DateFormatOption =
            entries.firstOrNull { it.id == id } ?: DD_SLASH_MM_SLASH_YYYY
    }
}

@Serializable
enum class FontSizeOption(
    val id: String,
    val label: String,
    val description: String,
    val scale: Float
) {
    @SerialName("small")
    SMALL("small", "Small", "Compact size (88%)", 0.88f),

    @SerialName("default")
    DEFAULT("default", "Default", "Standard system size (100%)", 1.0f),

    @SerialName("medium")
    MEDIUM("medium", "Medium", "Slightly enlarged text (108%)", 1.08f),

    @SerialName("large")
    LARGE("large", "Large", "Comfortable reading size (118%)", 1.18f),

    @SerialName("extra-large")
    EXTRA_LARGE("extra-large", "Extra Large", "Maximum visibility size (128%)", 1.28f);

    companion object {
        fun fromId(id: String?): FontSizeOption =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

@Serializable
enum class ReadOutLoudOption(val id: String, val label: String, val description: String) {
    @SerialName("off")
    OFF("off", "Off", "Never read messages aloud"),

    @SerialName("always")
    ALWAYS("always", "Always", "Read incoming messages aloud"),

    @SerialName("headphones")
    HEADPHONES("headphones", "Headphones Only", "Read aloud only when audio accessories are connected")
}

@Serializable
enum class BlocklistNotificationOption(val id: String) {
    @SerialName("all")
    ALL("all"),

    @SerialName("blocked-only")
    BLOCKED_ONLY("blocked-only"),

    @SerialName("none")
    NONE("none")
}

@Serializable
enum class BackupFrequency(val id: String) {
    @SerialName("daily")
    DAILY("daily"),

    @SerialName("weekly")
    WEEKLY("weekly"),

    @SerialName("monthly")
    MONTHLY("monthly"),

    @SerialName("every-app-launch")
    EVERY_APP_LAUNCH("every-app-launch")
}

@Serializable
enum class ExportFormat(val id: String) {
    @SerialName("xml")
    XML("xml"),

    @SerialName("csv")
    CSV("csv"),
    @SerialName("xlsx") XLSX("xlsx"),
    @SerialName("json") JSON("json")
}

@Serializable
enum class DuplicateHandlingOption(val id: String) {
    @SerialName("skip")
    SKIP("skip"),

    @SerialName("overwrite")
    OVERWRITE("overwrite"),

    @SerialName("import-all")
    IMPORT_ALL("import-all")
}

@Serializable
enum class HomeHeaderLayout(val id: String) {
    @SerialName("regular")
    REGULAR("regular"),

    @SerialName("expanded")
    EXPANDED("expanded")
}

@Serializable
enum class ScheduledMessageStatus(val id: String) {
    @SerialName("scheduled")
    SCHEDULED("scheduled"),

    @SerialName("sending")
    SENDING("sending"),

    @SerialName("sent")
    SENT("sent"),

    @SerialName("delivered")
    DELIVERED("delivered"),

    @SerialName("failed")
    FAILED("failed"),

    @SerialName("missed")
    MISSED("missed"),

    @SerialName("cancelled")
    CANCELLED("cancelled");

    companion object {
        fun fromId(id: String?): ScheduledMessageStatus =
            entries.firstOrNull { it.id == id } ?: SCHEDULED
    }
}

@Serializable
enum class MessageSender(val id: String) {
    @SerialName("me")
    ME("me"),

    @SerialName("them")
    THEM("them")
}

@Serializable
enum class MessageStatus(val id: String) {
    @SerialName("sent")
    SENT("sent"),

    @SerialName("delivered")
    DELIVERED("delivered"),

    @SerialName("read")
    READ("read"),

    @SerialName("scheduled")
    SCHEDULED("scheduled"),

    @SerialName("sending")
    SENDING("sending"),

    @SerialName("failed")
    FAILED("failed"),

    @SerialName("missed")
    MISSED("missed")
}

@Serializable
data class Note(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class ScheduledMessage(
    val id: String,
    val conversationId: String,
    val recipientAddress: String,
    val recipientName: String? = null,
    val messageBody: String,
    val simSlot: Int = 1,
    val subId: Int = -1,
    val scheduledTime: Long,
    val status: ScheduledMessageStatus = ScheduledMessageStatus.SCHEDULED,
    val attemptCount: Int = 0,
    val maxAttempts: Int = 6,
    val nextRetryTime: Long = 0L,
    val lastError: String? = null,
    val sentTime: Long? = null,
    val deliveredTime: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
enum class MmsRetrievalStatus(val id: String) {
    @SerialName("pending")
    PENDING("pending"),

    @SerialName("downloading")
    DOWNLOADING("downloading"),

    @SerialName("success")
    SUCCESS("success"),

    @SerialName("failed")
    FAILED("failed");

    companion object {
        fun fromId(id: String?): MmsRetrievalStatus? =
            entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class MmsAttachment(
    val id: String,
    val mimeType: String,
    val uri: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long = 0L,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null
)

internal class StoredSendFailure(val storedId: String, val storedBody: String?, cause: Throwable) :
    Exception(cause.message, cause)

data class PendingAttachment(
    val id: String,
    val stagedUri: Uri,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val contactText: String? = null
)

@Serializable
data class Message(
    val id: String,
    val sender: MessageSender,
    val text: String,
    val timestamp: String,
    val dateTimestamp: Long = 0L,
    val dateLabel: String? = null,
    val simSlot: Int? = null,
    val isOtp: Boolean = false,
    val otpCode: String? = null,
    val otpWarning: String? = null,
    val status: MessageStatus? = null,
    val isScheduled: Boolean = false,
    val scheduledTime: Long? = null,
    val scheduledId: String? = null,
    val scheduledStatus: ScheduledMessageStatus? = null,
    val lastError: String? = null,
    val attemptCount: Int? = null,
    val isMms: Boolean = false,
    val mmsId: String? = null,
    val attachments: List<MmsAttachment> = emptyList(),
    val subject: String? = null,
    val groupRecipients: List<String> = emptyList(),
    val mmsSize: Long? = null,
    val mmsRetrievalStatus: MmsRetrievalStatus? = null,
    val mmsErrorReason: String? = null,
    @kotlinx.serialization.Transient val outgoingRecipients: List<String> = emptyList(),
    @kotlinx.serialization.Transient val localSendId: String? = null,
    @kotlinx.serialization.Transient val localContactText: String? = null,
    @kotlinx.serialization.Transient val senderAddress: String? = null
)

@Serializable
data class Conversation(
    val id: String,
    val tempId: String? = null,
    val title: String,
    val subtitle: String? = null,
    val phoneNumber: String? = null,
    val photoUri: String? = null,
    val avatarBg: String? = null,
    val avatarIcon: String? = null,
    val lastMessage: String = "",
    val lastMessageMediaType: String? = null,
    val timestamp: String = "",
    val lastMessageTimestamp: Long = 0L,
    val unreadCount: Int = 0,
    val simSlot: Int = 1,
    val isPinned: Boolean = false,
    val isBlocked: Boolean = false,
    val isMuted: Boolean = false,
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val messages: List<Message> = emptyList(),
    val latestValidMessageTimestamp: Long? = null,
    val isGroup: Boolean = false,
    val hasSavedContact: Boolean = false,
    val participantAddresses: List<String> = emptyList()
)

@Serializable
data class ImportedFont(
    val id: String,
    val name: String,
    val uri: String
)

@Serializable
data class AutoBackupSettings(
    val enabled: Boolean = true,
    val frequency: BackupFrequency = BackupFrequency.WEEKLY,
    val destination: String = "/Internal Storage/Backups/HyperSMS",
    val includeReceived: Boolean = true,
    val includeSent: Boolean = true,
    val includeDrafts: Boolean = false,
    val preserveStatus: Boolean = true,
    val lastAttempt: String? = null,
    val lastStatus: String? = null,
    val lastFileName: String? = null,
    val consecutiveFailures: Int = 0
)

@Serializable
data class BlockedEntry(
    val id: String,
    val number: String,
    val name: String? = null,
    val addedAt: String,
    val e164: String? = null
)

@Serializable
data class ExceptionEntry(
    val id: String,
    val number: String,
    val name: String? = null,
    val addedAt: String
)

@Serializable
enum class ContactAvatarStyle(val id: String, @StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    @SerialName("initials")
    INITIALS("initials", R.string.avatar_initials, R.string.avatar_initials_description),

    @SerialName("abstract")
    ABSTRACT("abstract", R.string.avatar_abstract, R.string.avatar_abstract_description),

    @SerialName("illustrated")
    ILLUSTRATED("illustrated", R.string.avatar_illustrated, R.string.avatar_illustrated_description),

    @SerialName("minimal")
    MINIMAL("minimal", R.string.avatar_minimal, R.string.avatar_minimal_description),

    @SerialName("avataaars")
    AVATAAARS("avataaars", R.string.avatar_avataaars, R.string.avatar_avataaars_description),

    @SerialName("lorelei")
    LORELEI("lorelei", R.string.avatar_lorelei, R.string.avatar_lorelei_description),

    @SerialName("personas")
    PERSONAS("personas", R.string.avatar_personas, R.string.avatar_personas_description),

    @SerialName("notionists")
    NOTIONISTS("notionists", R.string.avatar_notionists, R.string.avatar_notionists_description),

    @SerialName("adventurer")
    ADVENTURER("adventurer", R.string.avatar_adventurer, R.string.avatar_adventurer_description),

    @SerialName("bottts")
    BOTTTS("bottts", R.string.avatar_bottts, R.string.avatar_bottts_description),

    @SerialName("pixel-art")
    PIXEL_ART("pixel-art", R.string.avatar_pixel_art, R.string.avatar_pixel_art_description),

    @SerialName("randomized")
    RANDOMIZED("randomized", R.string.avatar_randomized, R.string.avatar_randomized_description);

    val isGeneratedIllustrationStyle: Boolean
        get() = this != INITIALS && this != ABSTRACT && this != ILLUSTRATED && this != MINIMAL

    companion object {
        val ADDITIONAL_ILLUSTRATION_STYLES: List<ContactAvatarStyle> by lazy {
            listOf(
                AVATAAARS,
                LORELEI,
                PERSONAS,
                NOTIONISTS,
                ADVENTURER,
                BOTTTS,
                PIXEL_ART
            )
        }
    }
}

@Serializable
data class UserProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val avatarStyle: ContactAvatarStyle = ContactAvatarStyle.PERSONAS,
    val photoFileName: String? = null,
    val company: String = "",
    val jobTitle: String = "",
    val website: String = "",
    val socialLinks: String = "",
    val additionalInfo: String = ""
)

@Serializable
enum class ShortcutSelection { RECENT, FREQUENT }

internal object BubbleTextSize {
    const val DEFAULT = 15
    val range = 10..25
}

@Serializable
data class AppSettings(
    val chatBubbleAppearance: ChatBubbleAppearance = ChatBubbleAppearance(),
    val recentConversationShortcuts: Boolean = true,
    val shortcutSelection: ShortcutSelection = ShortcutSelection.RECENT,
    val shortcutContactPhotos: Boolean = true,
    val collectionThemeId: String? = null,
    val activeCustomThemeId: String? = null,
    val customThemes: List<CustomAppTheme> = emptyList(),
    val style: SurfaceStyle = SurfaceStyle.SOLID,
    val wallpaperBackground: Boolean = false,
    val accentColor: String = "#2563eb",
    val accentName: String = "Blue",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val fontFamily: String = "System",
    val customFontName: String? = null,
    val customFontUri: String? = null,
    val customFontScale: Float? = null,
    val bubbleTextSizeSp: Int = BubbleTextSize.DEFAULT,
    val importedFonts: List<ImportedFont> = emptyList(),
    val showProfilePhotos: Boolean = true,
    val assignContactPhotos: Boolean = true,
    val contactAvatarStyle: ContactAvatarStyle = ContactAvatarStyle.ABSTRACT,
    val notificationsGroup: Boolean = false,
    val showBlockedSms: Boolean = true,
    val smartMessaging: Boolean = true,
    val notificationSound: String = "Waterdrop (MIUI)",
    val hapticEnabled: Boolean = true,
    val hapticStyle: HapticStyle = HapticStyle.NATIVE,
    val customHaptics: Map<String, HapticConfig> = emptyMap(),
    val homeHeaderLayout: HomeHeaderLayout = HomeHeaderLayout.REGULAR,
    val leftSwipeAction: SwipeAction = SwipeAction.CALL,
    val rightSwipeAction: SwipeAction = SwipeAction.DELETE,
    val dateFormat: DateFormatOption = DateFormatOption.DD_SLASH_MM_SLASH_YYYY,
    val use24HourTime: Boolean = false,
    val fontSize: FontSizeOption = FontSizeOption.DEFAULT,
    val showLinkPreviews: Boolean = true,
    val lockScreenNotifications: Boolean = true,
    val deliveryReportsEnabled: Boolean = true,
    val deliverySoundEnabled: Boolean = true,
    val readOutLoud: ReadOutLoudOption = ReadOutLoudOption.OFF,
    val ttsRate: Float = 1.0f,
    val offlineVoice: String? = null,
    val voiceWifiOnly: Boolean = false,
    // Legacy voice overrides are retained for compatibility with existing settings and backups.
    val ttsVoice: String? = null,
    val ttsVoiceName: String? = null,
    val ttsLanguage: String = "en-US",
    val ttsPitch: Float = 1.0f,
    val ttsEngine: String? = null,
    val blockedEntries: List<BlockedEntry> = emptyList(),
    val exceptionEntries: List<ExceptionEntry> = emptyList(),
    val blocklistNotifications: BlocklistNotificationOption = BlocklistNotificationOption.ALL,
    val translation: TranslationOptions = TranslationOptions(),
    val spamProtection: Boolean = false,
    val spamSensitivity: SpamSensitivity = SpamSensitivity.CONSERVATIVE,
    val lastBackupTimestamp: String? = null,
    val lastImportTimestamp: String? = null,
    val autoBackup: AutoBackupSettings = AutoBackupSettings(),
    val mmsAutoRetrieve: Boolean = true,
    val mmsAutoRetrieveRoaming: Boolean = false,
    val mmsMaxSizeKb: Int = 0, // 0 = Automatic (use carrier limit)
    val mmsGroupMessaging: Boolean = true,
    val mmsShowSubjectField: Boolean = false,
    val customWallpaperUri: String? = null,
    val materialYouEnabled: Boolean = false,
    val retroThemeId: String = "0x96f",
    val retroFontOverridden: Boolean = false,
    val nonRetroFontFamily: String? = null,
    val nonRetroCustomFontName: String? = null,
    val nonRetroCustomFontUri: String? = null,
    val appLanguage: String = "system",
    val defaultHomeTab: HomeMessageFilter = HomeMessageFilter.ALL,
    val otpTabEnabled: Boolean = false,
    val otpRetention: OtpRetention = OtpRetention.OFF,
    val smsSignatureEnabled: Boolean = false,
    val smsSignature: String = "",
    val swipeBetweenHomeTabs: Boolean = false,
    val enabledHomeDateTabs: Set<String> = emptySet(),
    val inboxRules: List<InboxRule> = emptyList(),
    val expenseSummary: Boolean = false,
    val hideAmounts: Boolean = true,
    val inboxStart: Long? = null,
    val inboxEnd: Long? = null,
    val inboxOverrides: Map<String, String> = emptyMap(),
    val expenseExclusions: Set<String> = emptySet(),
    val expenseEdits: Map<String, ExpenseEdit> = emptyMap(),

    val useUnreadDot: Boolean = false,
    val textShortcutsEnabled: Boolean = true,
    val quickMessageBarEnabled: Boolean = true,
    val quickMessages: List<QuickMessage> = emptyList(),
    val hiddenOtpMessages: Set<String> = emptySet(),
    val confirmBeforeDeleting: Boolean = true,
    val confirmBeforeBlocking: Boolean = true,
    val keepScreenAwake: Boolean = false,
    val rememberChatPosition: Boolean = true,
    val groupMessagesByDate: Boolean = true,
    val animationsEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val messageSendAnimationEnabled: Boolean = true,
    val userProfile: UserProfile = UserProfile(),
    val useStaticBannerDesign: Boolean = false,
    val retroIconsOverride: Boolean? = null,
    val launcherIcon: LauncherIconStyle? = null,
    val launcherName: LauncherAppName = LauncherAppName.MESSAGING,
    @SerialName("useLiquidGlass") val liquidGlassEnabled: Boolean = false,
    val liquidGlassStyle: LiquidGlassStyle = LiquidGlassStyle.ACCENTED,
    val profileMessageFormat: ProfileMessageFormat = ProfileMessageFormat.FORMATTED,
    val useSystemWallpaper: Boolean = false
) {
    val activeCustomWallpaperUri: String?
        get() = customWallpaperUri.takeUnless { useSystemWallpaper }

    val resolvedLauncherIcon: LauncherIconStyle
        get() = launcherIcon ?: if (usesRetroIcons) LauncherIconStyle.RETRO else LauncherIconStyle.DEFAULT

    val usesRetroIcons: Boolean
        get() = retroIconsOverride ?: (style == SurfaceStyle.RETRO)
}

@Serializable
enum class LiquidGlassStyle {
    @SerialName("accented") ACCENTED,
    @SerialName("clear") CLEAR,
    @SerialName("frosted") FROSTED
}

@Serializable
enum class LauncherIconStyle {
    DEFAULT, RETRO, CORAL_WAVE, LIME_WAVE, OCEAN_WAVE, CREAM_WAVE,
    TANGERINE, EMBER, MINT, SUNSET, LAGOON
}

@Serializable
enum class LauncherAppName(@get:StringRes val labelRes: Int, val aliasSuffix: String) {
    MESSAGING(R.string.launcher_name_messaging, ""),
    MESSAGES(R.string.launcher_name_messages, "Messages"),
    SMS(R.string.launcher_name_sms, "Sms"),
    CHATS(R.string.launcher_name_chats, "Chats"),
    FLOW_MESSAGE(R.string.launcher_name_flow_message, "FlowMessage")
}

enum class AppLanguageOption(val tag: String, val label: String) {
    SYSTEM("system", ""),
    ENGLISH_US("en-US", "English (US)"),
    ENGLISH_UK("en-GB", "English (UK)"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    PORTUGUESE_BRAZIL("pt-BR", "Português (Brasil)"),
    CHINESE_SIMPLIFIED("zh-Hans", "简体中文"),
    CHINESE_TRADITIONAL("zh-Hant", "繁體中文"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    MALAY("ms-MY", "Bahasa Melayu"),
    INDONESIAN("id-ID", "Bahasa Indonesia"),
    FILIPINO("fil-PH", "Filipino"),
    PERSIAN("fa-IR", "فارسی"),
    ARABIC("ar", "العربية"),
    TURKISH("tr", "Türkçe"),
    RUSSIAN("ru", "Русский"),
    GERMAN("de", "Deutsch"),
    ITALIAN("it", "Italiano"),
    POLISH("pl", "Polski"),
    VIETNAMESE("vi", "Tiếng Việt"),
    UKRAINIAN("uk", "Українська"),
    THAI("th", "ไทย"),
    DUTCH("nl", "Nederlands"),
    ROMANIAN("ro", "Română");

    private val searchTerms by lazy {
        val locale = java.util.Locale.forLanguageTag(tag)
        listOf(tag, label, locale.getDisplayName(java.util.Locale.ENGLISH))
    }

    fun matchesLanguage(query: String): Boolean =
        this == SYSTEM || query.isBlank() || searchTerms.any { it.contains(query.trim(), ignoreCase = true) }
}

@Serializable
data class SimCardInfo(
    val slotIndex: Int,
    val carrierName: String,
    val phoneNumber: String,
    val subId: Int
)

@Serializable
data class DeviceContact(
    val id: String,
    val name: String,
    val phoneNumber: String? = null,
    val photoUri: String? = null
)

@Serializable
data class TrashedItem(
    val id: String,
    val threadId: String,
    val title: String,
    val subtitle: String? = null,
    val previewText: String,
    val simSlot: Int? = null,
    val messageTimestampMs: Long,
    val deletedAt: Long,
    val expiresAt: Long,
    val canRestore: Boolean = false
)

@Serializable
enum class ChannelImportanceLevel(val id: String) {
    @SerialName("none")
    NONE("none"),

    @SerialName("min")
    MIN("min"),

    @SerialName("low")
    LOW("low"),

    @SerialName("default")
    DEFAULT("default"),

    @SerialName("high")
    HIGH("high"),

    @SerialName("xlsx") XLSX("xlsx"),
    @SerialName("json") JSON("json"),
    @SerialName("unknown")
    UNKNOWN("unknown")
}

@Serializable
data class NotificationDiagnostics(
    val areNotificationsEnabled: Boolean,
    val hasPostNotificationPermission: Boolean,
    val isDefaultSms: Boolean,
    val channelId: String,
    val channelExists: Boolean,
    val channelImportance: Int,
    val channelImportanceLevel: ChannelImportanceLevel,
    val channelSoundUri: String? = null,
    val channelSoundConfigured: Boolean,
    val channelVibration: Boolean,
    val channelVibrationPattern: String? = null,
    val headsUpEligible: Boolean,
    val isXiaomi: Boolean,
    val manufacturer: String,
    val isOppoFamily: Boolean,
    val badge: Boolean?,
    val lockscreenVisibility: Int?,
    val groupBlocked: Boolean?,
    val batteryExempt: Boolean?,
    val backgroundRestricted: Boolean?,
    val interruptionFilter: Int?,
    val ringerMode: Int?,
    val userSetImportance: Boolean?,
    val userSetSound: Boolean?,
    val oemBanners: Boolean? = null,
    val oemLockScreen: Boolean? = null,
    val oemAutostart: Boolean? = null,
    val model: String,
    val sdkInt: Int
)

@Serializable
data class LinkPreviewData(
    val url: String,
    val domain: String,
    val title: String,
    val description: String,
    val image: String? = null,
    val siteName: String? = null
)

@Serializable
enum class RoleRequestStatus(val id: String) {
    @SerialName("granted")
    GRANTED("granted"),

    @SerialName("denied")
    DENIED("denied"),

    @SerialName("already_default")
    ALREADY_DEFAULT("already_default"),

    @SerialName("role_unavailable")
    ROLE_UNAVAILABLE("role_unavailable"),

    @SerialName("no_activity")
    NO_ACTIVITY("no_activity")
}

@Serializable
data class RoleRequestResult(
    val isDefault: Boolean,
    val success: Boolean,
    val status: RoleRequestStatus,
    val canOpenSettings: Boolean? = null,
    val reason: String? = null,
    val resultCode: Int? = null
)

@Serializable
enum class ExportScope(val id: String) {
    @SerialName("all")
    ALL("all"),

    @SerialName("conversations")
    CONVERSATIONS("conversations"),

    @SerialName("contacts")
    CONTACTS("contacts"),

    @SerialName("date-range")
    DATE_RANGE("date-range")
}

@Serializable
data class ExportFilterOptions(
    val scope: ExportScope = ExportScope.ALL,
    val selectedConvIds: List<String> = emptyList(),
    val selectedNumbers: List<String> = emptyList(),
    val dateRangeDays: Int? = null,
    val includeReceived: Boolean = true,
    val includeSent: Boolean = true,
    val includeDrafts: Boolean = false
)

@Serializable
data class ParsedBackupSms(
    val address: String,
    val contactName: String? = null,
    val date: Long,
    val readableDate: String,
    val type: Int, // 1 = received, 2 = sent, 3 = draft
    val body: String,
    val read: Boolean
)

@Serializable
enum class BackupFormat(val id: String) {
    @SerialName("xml")
    XML("xml"),

    @SerialName("csv")
    CSV("csv"),

    @SerialName("unknown")
    UNKNOWN("unknown")
}

@Serializable
data class BackupPreviewData(
    val fileName: String,
    val fileSizeBytes: Long,
    val format: BackupFormat,
    val isValid: Boolean,
    val totalMessages: Int,
    val receivedCount: Int,
    val sentCount: Int,
    val conversationCount: Int,
    val dateSpan: String,
    val compatibilityStatus: String,
    val parsedMessages: List<ParsedBackupSms> = emptyList()
)

@Serializable
enum class WallpaperMethod(val id: String) {
    @SerialName("bitmap")
    BITMAP("bitmap"),

    @SerialName("window")
    WINDOW("window")
}

@Serializable
data class WallpaperInfo(
    val supported: Boolean,
    val hasBitmap: Boolean,
    val uri: String? = null,
    val monochromeUri: String? = null,
    val blurredUri: String? = null,
    val frostedBlurredUri: String? = null,
    val isCustomWallpaper: Boolean = false,
    val isLiveWallpaper: Boolean = false,
    val method: WallpaperMethod = WallpaperMethod.WINDOW,
    val sdkVersion: Int? = null,
    val message: String? = null,
    val isDarkWallpaper: Boolean? = null,
    val luminance: Float? = null,
    val supportsDarkText: Boolean? = null,
    val headerTintColorArgb: Int? = null,
    val adaptiveHeaderTintColorArgb: Int? = null,
    val dominantColorArgb: Int? = null,
    val frostedModalUri: String? = null
)

data class AccentPalette(
    val name: String,
    val hex: String,
    val hoverHex: String
)

data class FontPreset(
    val name: String,
    val family: String,
    val description: String,
    val legacyNames: List<String> = emptyList()
) {
    fun matches(savedFamily: String): Boolean =
        savedFamily.equals(family, ignoreCase = true) ||
            savedFamily.equals(name, ignoreCase = true) ||
            legacyNames.any { savedFamily.equals(it, ignoreCase = true) }
}

object DesignPresets {
    const val CLASSIC_SANS_NAME = "Classic Sans"

    val ACCENT_PALETTES: List<AccentPalette> = listOf(
        AccentPalette("Green", "#10b981", "#059669"),
        AccentPalette("Blue", "#2563eb", "#1d4ed8"),
        AccentPalette("Purple", "#8b5cf6", "#7c3aed"),
        AccentPalette("Amber", "#f59e0b", "#d97706"),
        AccentPalette("Pink", "#ec4899", "#db2777"),
        AccentPalette("Cyan", "#06b6d4", "#0891b2"),
        AccentPalette("Red", "#ef4444", "#dc2626"),
        AccentPalette("Indigo", "#6366f1", "#4f46e5"),
        AccentPalette("Teal", "#14b8a6", "#0d9488"),
        AccentPalette("Black", "#18181b", "#27272a")
    )

    val FONT_PRESETS: List<FontPreset> = listOf(
        FontPreset("System Font", "System", "Device default system font"),
        FontPreset("Google Sans", "Google Sans", "Official Google product typeface"),
        FontPreset("MiSans", "MiSans", "Xiaomi HyperOS clean, modern typography"),
        FontPreset("Roboto", "Roboto", "Official Android material typeface"),
        FontPreset(CLASSIC_SANS_NAME, "SF-Pro", "Clean sans-serif typography", legacyNames = listOf("SF Pro")),
        FontPreset("Plus Jakarta Sans", "Plus Jakarta Sans", "Contemporary clean typography"),
        FontPreset("JetBrains Mono", "JetBrains Mono", "Technical monospace font"),
        FontPreset("Dot Matrix", "Dot Matrix", "LED dot-matrix typeface"),
        FontPreset("Lexend", "Lexend", "Sans-serif typeface designed for reading"),
        FontPreset("Monospace", "Monospace", "System terminal-style monospace font")
    )

    val NOTIFICATION_SOUNDS: List<String> = listOf(
        "Waterdrop (MIUI)",
        "Crystal Bell",
        "Subtle Ping",
        "Classic Chime",
        "Bubble Pop",
        "Mute"
    )
}
