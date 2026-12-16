package com.flowmessage.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.flowmessage.R

// Maps the app’s Material icon identifiers to bundled Hugeicons Stroke Rounded assets.
@DrawableRes
internal fun hugeIconResource(icon: ImageVector): Int = when (icon.name) {
    "Filled.Star" -> R.drawable.hi_star_filled
    "Filled.PushPin" -> R.drawable.hi_pin_filled
    else -> when (icon.name.substringAfterLast('.')) {
        "AccountBox" -> R.drawable.hi_user_square
        "AccountCircle" -> R.drawable.hi_user_circle
        "Add" -> R.drawable.hi_add01
        "Animation" -> R.drawable.hi_motion01
        "Apps" -> R.drawable.hi_grid_view
        "Archive" -> R.drawable.hi_archive01
        "ArrowBack" -> R.drawable.hi_arrow_left02
        "ArrowForward" -> R.drawable.hi_arrow_right02
        "ArrowUpward" -> R.drawable.hi_arrow_up02
        "AttachFile" -> R.drawable.hi_attachment01
        "AudioFile" -> R.drawable.hi_file_audio
        "AutoAwesome" -> R.drawable.hi_magic_wand01
        "AutoDelete" -> R.drawable.hi_delete01
        "Backup" -> R.drawable.hi_database_restore
        "Block" -> R.drawable.hi_unavailable
        "BookmarkBorder" -> R.drawable.hi_bookmark01
        "CalendarMonth" -> R.drawable.hi_calendar03
        "CalendarToday" -> R.drawable.hi_calendar01
        "Call" -> R.drawable.hi_call02
        "Cancel" -> R.drawable.hi_cancel_circle
        "ChatBubbleOutline" -> R.drawable.hi_message01
        "Check" -> R.drawable.hi_tick01
        "CheckBox" -> R.drawable.hi_checkmark_square02
        "CheckCircle" -> R.drawable.hi_checkmark_circle02
        "CleaningServices" -> R.drawable.hi_cleaning_bucket
        "Close" -> R.drawable.hi_cancel01
        "CloudDownload" -> R.drawable.hi_cloud_download
        "Code" -> R.drawable.hi_code
        "Collections" -> R.drawable.hi_album01
        "Contacts" -> R.drawable.hi_contact01
        "ContentCopy" -> R.drawable.hi_copy01
        "DarkMode" -> R.drawable.hi_moon02
        "Dashboard" -> R.drawable.hi_dashboard_square01
        "DataUsage" -> R.drawable.hi_pie_chart02
        "DeleteOutline" -> R.drawable.hi_delete02
        "Description" -> R.drawable.hi_file01
        "DoneAll" -> R.drawable.hi_tick_double01
        "Download" -> R.drawable.hi_download01
        "Edit" -> R.drawable.hi_pencil_edit02
        "ErrorOutline" -> R.drawable.hi_alert_circle
        "Face" -> R.drawable.hi_smile
        "FolderOpen" -> R.drawable.hi_folder_open
        "FormatSize" -> R.drawable.hi_text_font
        "Forward" -> R.drawable.hi_arrow_turn_forward
        "GraphicEq" -> R.drawable.hi_audio_wave01
        "Group" -> R.drawable.hi_user_group
        "Groups" -> R.drawable.hi_user_multiple02
        "Home" -> R.drawable.hi_home01
        "Image" -> R.drawable.hi_image01
        "Info" -> R.drawable.hi_information_circle
        "InsertDriveFile" -> R.drawable.hi_file02
        "KeyboardArrowRight" -> R.drawable.hi_arrow_right01
        "KeyboardArrowUp" -> R.drawable.hi_arrow_up01
        "Language" -> R.drawable.hi_language_circle
        "Layers" -> R.drawable.hi_layers01
        "Lightbulb" -> R.drawable.hi_bulb
        "LocationOn" -> R.drawable.hi_location01
        "Lock" -> R.drawable.hi_square_lock01
        "MoreVert" -> R.drawable.hi_more_vertical
        "MyLocation" -> R.drawable.hi_gps01
        "NavigateBefore" -> R.drawable.hi_arrow_left01
        "Notifications" -> R.drawable.hi_notification01
        "NotificationsOff" -> R.drawable.hi_notification_off01
        "OpenInNew" -> R.drawable.hi_arrow_up_right01
        "Palette" -> R.drawable.hi_paint_board
        "Pause" -> R.drawable.hi_pause
        "Person" -> R.drawable.hi_user
        "PersonSearch" -> R.drawable.hi_user_search01
        "PhotoCamera" -> R.drawable.hi_camera01
        "PhotoLibrary" -> R.drawable.hi_image02
        "PlayArrow" -> R.drawable.hi_play
        "Public" -> R.drawable.hi_global
        "PushPin" -> R.drawable.hi_pin
        "RecordVoiceOver" -> R.drawable.hi_voice
        "Refresh" -> R.drawable.hi_refresh
        "Remove" -> R.drawable.hi_minus_sign
        "RestartAlt" -> R.drawable.hi_rotate_clockwise
        "SaveAlt" -> R.drawable.hi_download04
        "Schedule" -> R.drawable.hi_clock01
        "ScreenLockPortrait" -> R.drawable.hi_phone_lock
        "Search" -> R.drawable.hi_search01
        "Send" -> R.drawable.hi_sent
        "Settings" -> R.drawable.hi_settings01
        "SettingsVoice" -> R.drawable.hi_mic01
        "Share" -> R.drawable.hi_share01
        "Shield" -> R.drawable.hi_shield01
        "Shuffle" -> R.drawable.hi_shuffle
        "SlowMotionVideo" -> R.drawable.hi_motion02
        "SmartDisplay" -> R.drawable.hi_play_square
        "Sms" -> R.drawable.hi_message02
        "Speed" -> R.drawable.hi_dashboard_speed01
        "Star" -> R.drawable.hi_star
        "StarBorder" -> R.drawable.hi_star
        "Stop" -> R.drawable.hi_stop
        "Storage" -> R.drawable.hi_database
        "SwapHoriz" -> R.drawable.hi_arrow_left_right
        "TableChart" -> R.drawable.hi_table
        "Terminal" -> R.drawable.hi_computer_terminal01
        "TextFields" -> R.drawable.hi_text
        "Title" -> R.drawable.hi_text_align_left
        "Tune" -> R.drawable.hi_sliders_horizontal
        "Unarchive" -> R.drawable.hi_archive_restore
        "UploadFile" -> R.drawable.hi_file_upload
        "VerifiedUser" -> R.drawable.hi_shield_check
        "Videocam" -> R.drawable.hi_video01
        "Visibility" -> R.drawable.hi_view
        "VolumeUp" -> R.drawable.hi_volume_high
        "Wallpaper" -> R.drawable.hi_wallpaper
        "WarningAmber" -> R.drawable.hi_alert02
        "WbSunny" -> R.drawable.hi_sun01
        else -> 0
    }
}
