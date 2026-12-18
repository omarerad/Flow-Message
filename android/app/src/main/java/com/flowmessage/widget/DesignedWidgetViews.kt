package com.flowmessage.widget

import java.text.SimpleDateFormat
import java.util.Calendar
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.util.SizeF
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.StyleSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import com.flowmessage.MainActivity
import com.flowmessage.R
import java.util.Date
import java.util.Locale
import java.text.NumberFormat
import kotlin.math.max
import kotlin.math.roundToInt

internal val WidgetKind.designWidth get() = if (this == WidgetKind.COUNTER) 170 else 320
internal val WidgetKind.designHeight get() = when (this) {
    WidgetKind.COUNTER -> 170
    WidgetKind.ACTIONS -> 96
    WidgetKind.INBOX -> 268
    WidgetKind.CONVERSATION -> 210
    else -> 200
}

internal val WidgetKind.artwork get() = when (this) {
    WidgetKind.PROFILE -> R.drawable.hi_contact01
    WidgetKind.SLIDING -> R.drawable.hi_message_notification01
    WidgetKind.INBOX -> R.drawable.hi_inbox_download
    WidgetKind.FAVORITES -> R.drawable.hi_star
    WidgetKind.CONVERSATION -> R.drawable.hi_message02
    WidgetKind.REMINDERS -> R.drawable.hi_notification01
    WidgetKind.COUNTER -> R.drawable.hi_message01
    else -> R.drawable.hi_grid_view
}

internal class DesignedWidgetViews(
    private val context: Context,
    private val kind: WidgetKind,
    private val config: WidgetConfig,
    private val content: WidgetContent,
    extent: WidgetExtent,
    private val id: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    private val reminder: ReminderWidgetOccurrence? = null
) {
    private val design = checkNotNull(config.design)
    private val mono = design == WidgetDesign.MONOCHROME
    private val blur = design == WidgetDesign.BLUR
    private val frost = design == WidgetDesign.FROSTED
    private val material = design == WidgetDesign.MATERIAL
    private val solid = design == WidgetDesign.SOLID
    private val dark = config.dark
    private val width = kind.designWidth
    private val height = kind.designHeight
    private val density = context.resources.displayMetrics.density
    private val totalW = (extent.width * density).roundToInt()
    private val totalH = (extent.height * density).roundToInt()
    private val scale = minOf(totalW.toFloat() / width, totalH.toFloat() / height)
    private val insetX = ((totalW - width * scale) / 2).roundToInt()
    private val insetY = ((totalH - height * scale) / 2).roundToInt()
    private val preview = id == AppWidgetManager.INVALID_APPWIDGET_ID
    private val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    private val numberFormat = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).apply {
        isGroupingUsed = false
    }
    private val colors = WidgetDesignColors(context, kind, design, dark)
    private val root = RemoteViews(context.packageName, R.layout.widget_design)

    fun render(): RemoteViews = root.apply {
        image(background(), 0, 0, width, height)
        if (!preview) setOnClickPendingIntent(R.id.widget_design_root, route(when (kind) {
            WidgetKind.PROFILE -> "profile"
            WidgetKind.REMINDERS -> "reminders"
            else -> "home"
        }))
        when (kind) {
            WidgetKind.PROFILE -> profile()
            WidgetKind.SLIDING -> sliding()
            WidgetKind.INBOX -> inbox()
            WidgetKind.FAVORITES -> favourites()
            WidgetKind.CONVERSATION -> conversation()
            WidgetKind.REMINDERS -> reminder()
            WidgetKind.COUNTER -> counter()
            WidgetKind.ACTIONS -> quickActions()
            else -> Unit
        }
    }

    private fun profile() {
        val row = content.rows.firstOrNull()
        val materialLeft = material || !mono
        val textLeft = if (materialLeft) 20 else 139
        val avatarX = when { material -> 211; mono -> 19; else -> 20 }
        val avatarY = when { material -> 16; mono -> 26; else -> 76 }
        val avatarSize = if (material) 83 else if (mono) 99 else 81
        if (mono) divider(130, 17, 1, 130)
        val greeting = if (preview) context.getString(R.string.greeting_afternoon) else content.heading.orEmpty()
        text(greeting, textLeft, 14, 161, 21, 13, if (material) colors.accent else colors.secondary)
        if (!mono) {
            val date = if (preview) Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.DECEMBER, 6, 15, 42)
            }.time else Date()
            val stamp = DateFormat.getTimeFormat(context).format(date)
            if (frost) pill(stamp, null, 220, 15, 82, 24, colors.tile, colors.ink, font = 11)
            else if (!material) text(stamp, 232, 14, 68, 21, 12, colors.secondary, align = Gravity.RIGHT)
            else {
                val dateFormat = if (preview) {
                    val locale = context.resources.configuration.locales[0]
                    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEE MMM d"), locale)
                } else DateFormat.getMediumDateFormat(context)
                text(dateFormat.format(date), 20, 34, 154, 19, 12, colors.secondary)
            }
        }
        text(row?.title.orEmpty().ifBlank { content.empty.orEmpty() }, textLeft, if (material) 55 else 35,
            if (material) 188 else width - textLeft - 16, 35, if (mono) 19 else 25, bold = !mono)
        if (row == null) {
            pill(context.getString(R.string.widget_profile_set_up), R.drawable.hi_user, 20, 126, 153, 34, colors.tile, colors.ink, route("profile"))
            return
        }
        avatar(row, avatarX, avatarY, avatarSize, dot = !mono, online = true)
        if (content.shareText.isBlank()) {
            val actionX = when { material -> 20; mono -> 139; else -> 120 }
            pill(context.getString(R.string.widget_profile_set_up), R.drawable.hi_user, actionX, 122, 153, 34, colors.tile, colors.ink, route("profile"))
            return
        }
        val fieldX = when { material -> 20; mono -> 139; else -> 121 }
        val fieldY = if (material) 91 else 78
        val fields = if (preview) row.body.lines().mapIndexed { i, value ->
            listOf(R.drawable.hi_call02, R.drawable.widget_icon_mail, R.drawable.hi_location01)[i] to value
        } else with(content.settings.userProfile) {
            listOf(R.drawable.hi_call02 to phone, R.drawable.widget_icon_mail to email, R.drawable.hi_location01 to address)
                .filter { it.second.isNotBlank() }
        }
        fields.forEachIndexed { i, (glyph, value) ->
            val y = fieldY + i * 23
            if (frost) shape(fieldX - 4, y - 1, 22, 22, 8, colors.tile)
            icon(glyph, fieldX, y + 2, 14, colors.ink)
            text(value, fieldX + 23, y, width - fieldX - 38, 20, if (mono) 12 else 13)
        }
        if (content.shareText.isNotBlank()) {
            if (solid || blur) {
                pill("", R.drawable.hi_copy01, 220, 151, 38, 37, colors.tile, colors.ink, rowAction("copy", row), context.getString(R.string.copy))
                pill("", R.drawable.hi_share01, 269, 151, 38, 37, colors.tile, colors.ink, rowAction("share", row), context.getString(R.string.share))
            } else {
                if (mono) divider(15, 151, 290, 1)
                val hasPhone = preview || content.settings.userProfile.phone.isNotBlank()
                val copyNumber = frost && hasPhone
                pill(if (copyNumber) context.getString(R.string.notification_copy_number) else context.getString(R.string.copy), R.drawable.hi_copy01, 17, 160, 136, 29,
                    colors.tile, colors.ink, rowAction(if (copyNumber) "copyNumber" else "copy", row))
                pill(if (frost) context.getString(R.string.share_contact) else context.getString(R.string.share), R.drawable.hi_share01, 163, 160, 140, 29,
                    colors.tile, colors.ink, rowAction("share", row))
            }
        }
    }

    private fun sliding() {
        val rows = content.rows
        if (rows.isEmpty()) { empty(kind.artwork); return }
        val selected = if (preview) 0 else rows.indexOfFirst { it.key == WidgetStore(context).selection(id) }.coerceAtLeast(0)
        val row = rows[selected]
        val stacked = blur || frost || material
        if (rows.size > 1 && (stacked || solid)) {
            val sliver = if (frost) 34 else 24
            shape(width - sliver - 2, 32, sliver, 116, 18, colors.accentTile)
        }
        if (stacked) shape(9, 17, if (material) 283 else 290, 150, if (material) 28 else 20, colors.tile)
        val avatarX = if (stacked) 24 else 18
        val avatarY = if (frost) 36 else if (mono) 25 else 34
        avatar(row, avatarX, avatarY, if (mono) 60 else 51, dot = mono || frost)
        val textX = if (mono) 91 else 88
        text(row.title, textX, 32, 130, 23, 17, bold = true)
        text(time(row), 215, 31, 70, 24, 11, colors.secondary, align = Gravity.RIGHT)
        text(row.body, textX, 61, 189, 48, 15, lines = 2)
        if (mono) { shape(16, 119, 288, 38, 10, colors.tile); divider(160, 124, 1, 28) }
        pill(context.getString(R.string.widget_mark_read_short), R.drawable.hi_tick_double01, 21, 120, 130, 34, if (mono || solid) Color.TRANSPARENT else colors.accentTile,
            colors.ink, rowAction("read", row))
        pill(context.getString(R.string.reply), R.drawable.widget_icon_reply, 167, 120, 115, 34, if (mono || solid) Color.TRANSPARENT else colors.accent,
            if (mono || solid) colors.ink else colors.onAccent, rowAction("reply", row))
        val shown = minOf(rows.size, 5)
        val start = (selected - shown / 2).coerceIn(0, rows.size - shown)
        repeat(shown) { offset ->
            val index = start + offset
            val x = (width - shown * 20) / 2 + offset * 20
            shape(x + 6, 176, 8, 8, 4, if (index == selected) colors.activeDot else colors.divider)
            click(x, 165, 20, 30, context.getString(R.string.widget_unread_at_position, index + 1), page(rows[index]))
        }
        if (rows.size > 1) {
            if (mono) icon(R.drawable.hi_arrow_right01, 277, 169, 20, colors.secondary)
            click(281, 24, 39, if (mono) 171 else 137, context.getString(R.string.widget_unread_next), page(rows[(selected + 1) % rows.size]))
        }
        click(textX, 26, 180, 88, context.getString(R.string.widget_open_from_sender, row.title), rowAction("open", row))
    }

    private fun inbox() {
        heading(context.getString(R.string.catalog_widget_inbox))
        val count = content.total.toString()
        when {
            material || frost -> pill("$count unread", null, 219, 14, 83, 26, colors.accentTile, colors.ink, font = 12)
            else -> {
                text(count, 242, 15, 57, 25, 20, colors.secondary, align = Gravity.RIGHT)
                if (mono || blur) shape(241, 23, 7, 7, 4, colors.accent)
            }
        }
        divider(20, 48, 280, 1)
        if (content.rows.isEmpty()) { empty(kind.artwork, headingShown = true); return }
        content.rows.take(3).forEachIndexed { index, row ->
            val y = 54 + index * 69
            if (index != 0) divider(20, y, 280, 1)
            avatar(row, 20, y + 9, 46)
            text(row.title, 77, y + 7, 154, 23, 16, bold = true)
            text(row.body, 77, y + 32, 165, 20, 13, colors.secondary)
            text(time(row, relative = !mono && !material), 230, y + 5, 70, 20, 12, colors.secondary, align = Gravity.RIGHT)
            if (row.count > 0) {
                val badgeWidth = if (solid) 28 else 22
                pill(row.count.coerceAtMost(99).toString(), null, 300 - badgeWidth, y + 28, badgeWidth, 20,
                    colors.accent, colors.onAccent, font = 12)
            }
            click(14, y + 1, 292, 66, context.getString(R.string.widget_open_named_conversation, row.title), rowAction("open", row))
        }
    }

    private fun favourites() {
        heading(context.getString(R.string.catalog_widget_favorites))
        icon(R.drawable.hi_star, 272, 19, 25, colors.ink)
        if (!solid && !blur) divider(20, 51, 280, 1)
        if (content.rows.isEmpty()) { empty(kind.artwork, headingShown = true, configLink = true); return }
        content.rows.take(4).forEachIndexed { i, row ->
            val x = 14 + i * 74
            val avatarY = if (mono) 77 else if (material) 69 else 76
            avatar(row, x + 8, avatarY, if (mono) 53 else 57, dot = if (preview) i % 2 == 0 else row.count > 0)
            text(row.title.substringBefore(' '), x, 139, 73, 26, 13, align = Gravity.CENTER_HORIZONTAL)
            click(x, 65, 73, 106, context.getString(R.string.widget_open_named_conversation, row.title), rowAction("open", row))
        }
    }

    private fun conversation() {
        val rows = content.rows.take(2).asReversed()
        val last = rows.lastOrNull()
        val name = content.heading.orEmpty().ifBlank { context.getString(R.string.catalog_widget_conversation) }
        val showAvatar = frost || material
        if (showAvatar && last != null) avatar(last, 19, 16, 40)
        val left = if (showAvatar) 69 else if (blur) 55 else 21
        if (blur) {
            val backArrow = if (isRtl) R.drawable.hi_arrow_right01 else R.drawable.hi_arrow_left01
            icon(backArrow, 20, 23, 19, colors.ink)
        }
        text(name, left, 14, 173, 27, 18, bold = true)
        if (last != null) {
            val status = if (preview) context.getString(R.string.widget_preview_online) else last.address
            if (preview && !mono && (blur || material)) shape(left, 46, 8, 8, 4, colors.online)
            text(status, left + if (preview && (blur || material)) 13 else 0, 42, 163, 20, 12, colors.secondary)
            val call = last.address.takeIf { it.isNotBlank() }?.let { dial(it) }
            if (frost || material || blur) pill("", R.drawable.hi_call02, 254, 17, 36, 36, colors.tile, colors.ink, call, context.getString(R.string.widget_call))
            else icon(R.drawable.hi_call02, 260, 24, 20, colors.ink)
            if (!frost) {
                if (!blur && !material) click(250, 15, 35, 39, context.getString(R.string.widget_call), call)
                icon(R.drawable.hi_more_vertical, 291, 22, 17, colors.ink)
                click(285, 12, 34, 42, context.getString(R.string.widget_reminders_contact), rowAction("open", last))
            }
        }
        if (mono || material) divider(17, 66, 286, 1)
        if (last == null) { empty(kind.artwork, headingShown = true, configLink = true); return }
        rows.forEachIndexed { index, row ->
            val y = 70 + index * 41
            val stamp = time(row)
            val message = if (mono) row.body.uppercase(Locale.ROOT) else row.body
            val metrics = Paint().apply {
                typeface = if (mono) Typeface.MONOSPACE else Typeface.DEFAULT
                textSize = 10f
            }
            val timeWidth = (metrics.measureText(stamp).roundToInt() + if (row.outgoing) 30 else 16).coerceAtLeast(16)
            metrics.textSize = 13f
            val bubbleWidth = if (material && !row.outgoing) 280
                else (metrics.measureText(message).roundToInt() + timeWidth + 24).coerceIn(125, 280)
            val x = if (row.outgoing) 301 - bubbleWidth else 19
            shape(x, y, bubbleWidth, 36, if (mono) 11 else 17, if (row.outgoing) colors.outgoing else colors.tile,
                tail = if (material) 0 else if (row.outgoing) 1 else -1)
            val ink = if (row.outgoing) colors.onOutgoing else colors.ink
            text(row.body, x + 10, y + 1, bubbleWidth - timeWidth - 12, 34, 13, ink)
            text(stamp, x + bubbleWidth - timeWidth, y + 1, timeWidth - if (row.outgoing) 23 else 9, 34, 10, ink, align = Gravity.RIGHT)
            if (row.outgoing) icon(R.drawable.hi_tick_double01, x + bubbleWidth - 20, y + 12, 11, ink)
            click(x, y, bubbleWidth, 36, context.getString(R.string.widget_reminders_view), rowAction("open", row))
        }
        shape(16, 158, 288, 39, if (mono) 12 else 20, colors.tile)
        if (mono) outline(16, 158, 288, 39, 12)
        icon(R.drawable.hi_message02, 27, 169, 17, colors.secondary)
        val replyHint = context.getString(R.string.widget_reply_to, name.substringBefore(' '))
        text("$replyHint…", 52, 159, 201, 36, 14, colors.secondary)
        pill("", R.drawable.hi_sent, 264, 160, 37, 35, if (mono || solid) Color.TRANSPARENT else colors.accent,
            if (mono || solid) colors.ink else colors.onAccent, rowAction("reply", last), context.getString(R.string.reply))
        click(16, 158, 245, 39, context.getString(R.string.widget_reply_to, name), rowAction("reply", last))
    }

    private fun reminder() {
        val row = content.rows.firstOrNull()
        if (mono) {
            icon(R.drawable.hi_calendar01, 18, 17, 24, colors.ink)
            dotText(context.getString(R.string.widget_reminder_heading).uppercase(context.resources.configuration.locales[0]), 55, 13, 165, 30, 20)
            divider(17, 53, 285, 1)
        } else if (!solid) {
            pill("", R.drawable.hi_notification01, 18, 14, 37, 34, if (blur) Color.TRANSPARENT else colors.accentTile, colors.ink)
            text(context.getString(R.string.widget_reminder_heading), 66, 14, 150, 34, 18, bold = true)
        } else pill("", R.drawable.hi_calendar01, 18, 14, 38, 37, colors.accent, colors.onAccent)

        if (row == null) { empty(kind.artwork, headingShown = true); return }
        val status = row.title.takeUnless { preview }.orEmpty().ifBlank {
            context.getString(if (mono) R.string.widget_reminder_pending else R.string.widget_reminder_upcoming)
        }
        if (solid || mono || material) pill(status, null,
            216, 16, 86, 24, colors.accentTile, colors.ink, font = 11)
        else pill(status, null, 216, 111, 86, 24, colors.accentTile, colors.ink, font = 11)
        if (blur) shape(20, 60, 3, 42, 2, colors.accent)
        text(row.body, if (blur) 37 else 21, 56, 279, 50, if (solid) 20 else 17, bold = solid || frost, lines = 2)
        icon(R.drawable.hi_calendar01, 21, 114, 17, colors.secondary)
        text(reminderTime(row), 47, 108, 166, 29, 14, colors.secondary)
        click(18, 56, 282, 52, context.getString(R.string.widget_reminder_open), reminderAction(ReminderWidgetClickActivity.OPEN))
        if (mono) divider(17, 146, 286, 1)
        val done = reminderAction(ReminderWidgetClickActivity.DONE)
        val open = reminderAction(ReminderWidgetClickActivity.OPEN)
        val snooze = reminder?.reminder?.alertToken?.let { reminderAction(ReminderWidgetClickActivity.SNOOZE) }
        when {
            material || solid -> {
                pill("", R.drawable.hi_tick02, 211, 148, 41, 39, colors.tile, colors.ink, done, context.getString(R.string.widget_mark_done_short))
                pill("", if (solid) R.drawable.hi_more_vertical else R.drawable.hi_pencil_edit02,
                    262, 148, 41, 39, colors.tile, colors.ink, open, context.getString(R.string.widget_reminder_open))
            }
            frost -> {
                pill("", R.drawable.hi_tick02, 40, 148, 48, 39, colors.tile, colors.ink, done, context.getString(R.string.widget_mark_done_short))
                pill("", R.drawable.hi_pencil_edit02, 135, 148, 48, 39, colors.tile, colors.ink, open, context.getString(R.string.widget_reminder_open))
                pill("", if (snooze != null || preview) R.drawable.hi_clock01 else R.drawable.hi_arrow_right01,
                    229, 148, 48, 39, colors.tile, colors.ink, snooze ?: open, if (snooze != null || preview) context.getString(R.string.widget_reminders_snooze) else context.getString(R.string.widget_reminder_open))
            }
            else -> {
                pill(if (mono) context.getString(R.string.done) else context.getString(R.string.widget_mark_done_short), R.drawable.hi_tick02, 18, 149, 123, 37, colors.tile, colors.ink, done)
                pill(if (mono) { if (preview || snooze != null) context.getString(R.string.widget_reminders_snooze) else context.getString(R.string.widget_open) } else context.getString(R.string.reschedule),
                    R.drawable.hi_calendar_clock, 151, 149, 151, 37, colors.tile, colors.ink, if (mono) snooze ?: open else open)
            }
        }
    }

    private fun counter() {
        val count = if (content.total > 99) {
            "${numberFormat.format(99)}+"
        } else {
            numberFormat.minimumIntegerDigits = 2
            numberFormat.format(content.total)
        }
        if (mono) dotText(count, 17, 17, 139, 75, if (count.length == 2) 73 else 57)
        else text(count, 16, if (material) 35 else 17, 139, 71, if (count.length > 2) 42 else 62, bold = solid || frost || material)
        val labelMaxWidth = if (isRtl && !mono && !material) 91 else 144
        text(if (content.accessRequired) {
            context.getString(R.string.widget_unlock_counter)
        } else context.getString(R.string.widget_counter_label),
            19, if (material) 99 else 93, labelMaxWidth, 55, if (mono) 15 else 17, colors.secondary, lines = 2)
        if (mono || solid) shape(142, 15, 10, 10, 5, colors.accent)
        if (!mono) pill("", R.drawable.hi_message02, if (material) 110 else 113, if (material) 15 else 113,
            43, 41, colors.accent, colors.onAccent, route("home"), context.getString(R.string.widget_open_inbox))
    }

    private fun quickActions() {
        val icons = listOf(R.drawable.hi_pencil_edit02, R.drawable.hi_search01, R.drawable.widget_icon_archive, R.drawable.hi_user)
        val labels = listOf(context.getString(R.string.widget_compose), context.getString(R.string.widget_search), context.getString(R.string.archived), context.getString(R.string.widget_profile))
        val routes = listOf("compose", "search", "archived", "profile")
        labels.forEachIndexed { i, label ->
            val x = 9 + 77 * i
            if (mono || material || frost || blur && i == 0) {
                shape(x, 12, 70, 72, if (material) 19 else 13, if (i == 0 && !mono) colors.accentTile else colors.tile)
            } else if (solid && i == 0) shape(x + 12, 11, 46, 45, 13, colors.accent)
            if ((mono || blur) && i > 0) divider(x - 3, 17, 1, 62)
            icon(icons[i], x + 22, 23, 26, if (solid && i == 0) colors.onAccent else colors.ink)
            text(label, x, 55, 70, 24, if (mono) 11 else 13, align = Gravity.CENTER_HORIZONTAL)
            click(x, 10, 70, 76, label, route(routes[i]))
        }
    }

    private fun heading(value: String) {
        if (mono) dotText(value.uppercase(Locale.ROOT), 19, 14, 198, 30, 22)
        else text(value, 20, 12, 197, 31, 23, bold = !blur)
    }

    private fun empty(glyph: Int, headingShown: Boolean = false, configLink: Boolean = false) {
        val y = if (headingShown) height / 2 - 18 else height / 2 - 44
        icon(glyph, width / 2 - 13, y, 26, colors.secondary)
        text(content.empty.orEmpty().ifBlank { context.getString(R.string.widget_nothing_to_show) }, 18, y + 33, width - 36, 42, 15,
            colors.secondary, align = Gravity.CENTER_HORIZONTAL, lines = 2)
        if (configLink) click(17, y, width - 34, 77, context.getString(R.string.widget_configure_named, context.getString(kind.titleRes)), configure())
    }

    private fun reminderTime(row: WidgetEntry): String {
        if (preview) {
            val sample = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 16)
                set(Calendar.MINUTE, 30)
            }
            return context.getString(R.string.widget_reminders_today, DateFormat.getTimeFormat(context).format(sample.time))
        }
        val date = Date(row.at)
        val clock = DateFormat.getTimeFormat(context).format(date)
        val formatter = DateFormat.getMediumDateFormat(context)
        return if (formatter.format(date) == formatter.format(Date())) context.getString(R.string.widget_reminders_today, clock)
        else "${formatter.format(date)} · $clock"
    }

    private fun time(row: WidgetEntry, relative: Boolean = false): String {
        if (preview) return row.route.ifBlank { "10:24 AM" }
        if (row.at <= 0) return ""
        val minutes = (System.currentTimeMillis() - row.at) / 60_000
        if (relative && minutes >= 0) return when {
            minutes < 1 -> context.getString(R.string.widget_now)
            minutes < 60 -> context.getString(R.string.widget_relative_minutes, minutes)
            minutes < 1440 -> context.getString(R.string.widget_relative_hours, minutes / 60)
            else -> context.getString(R.string.widget_relative_days, minutes / 1440)
        }
        return DateFormat.getTimeFormat(context).format(Date(row.at))
    }

    private fun pill(label: String, glyph: Int?, x: Int, y: Int, w: Int, h: Int, fill: Int, ink: Int,
                     action: PendingIntent? = null, description: String = label, font: Int = 13) {
        if (fill != Color.TRANSPARENT) shape(x, y, w, h, h / 2, fill)
        if (glyph != null) {
            val size = if (label.isBlank()) 19 else 16
            icon(glyph, if (label.isBlank()) x + (w - size) / 2 else x + 10, y + (h - size) / 2, size, ink)
        }
        if (label.isNotBlank()) {
            val space = if (glyph == null) 0 else 23
            text(label, x + space, y, w - space, h, font, ink, align = Gravity.CENTER_HORIZONTAL)
        }
        if (action != null) click(x, y, w, h, description, action)
    }

    private fun text(value: String, x: Int, y: Int, w: Int, h: Int, font: Int, ink: Int = colors.ink,
                     bold: Boolean = false, lines: Int = 1, align: Int = Gravity.LEFT) {
        if (value.isBlank()) return
        val label = if (mono) value.uppercase(Locale.ROOT) else value
        val styled = if (bold && !mono) SpannableString(label).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else label
        val layout = when (align) {
            Gravity.CENTER_HORIZONTAL -> if (mono) R.layout.widget_design_mono_center else R.layout.widget_design_text_center
            Gravity.RIGHT -> if (mono) R.layout.widget_design_mono_end else R.layout.widget_design_text_end
            else -> if (mono) R.layout.widget_design_mono else R.layout.widget_design_text
        }
        layer(layout, x, y, w, h) {
            if (isRtl && align != Gravity.CENTER_HORIZONTAL) {
                val gravity = if (align == Gravity.RIGHT) Gravity.LEFT else Gravity.RIGHT
                setInt(R.id.widget_element, "setGravity", gravity or Gravity.CENTER_VERTICAL)
            }
            setTextViewText(R.id.widget_element, styled)
            setTextColor(R.id.widget_element, ink)
            setTextViewTextSize(R.id.widget_element, TypedValue.COMPLEX_UNIT_PX, max(1f, font * scale))
            setInt(R.id.widget_element, "setMaxLines", lines)
        }
    }

    private fun dotText(value: String, x: Int, y: Int, w: Int, h: Int, font: Int) {
        if (isRtl) {
            text(value, x, y, w, h, font)
            return
        }
        val bitmap = cachedArt("dots/$value/$w/$h/$font/${colors.ink}", w * 2, h * 2) { canvas, paint ->
            canvas.scale(2f, 2f)
            val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val fontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = font.toFloat()
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                color = Color.WHITE
            }
            Canvas(mask).drawText(value, 0f, (h - fontPaint.descent() - fontPaint.ascent()) / 2, fontPaint)
            paint.color = colors.ink
            val step = if (font > 30) 5 else 3
            for (dy in step / 2 until h step step) for (dx in step / 2 until w step step) {
                if (Color.alpha(mask.getPixel(dx, dy)) > 125) canvas.drawCircle(dx.toFloat(), dy.toFloat(), step * 0.37f, paint)
            }
            mask.recycle()
        }
        image(bitmap, x, y, w, h, value)
    }

    private fun icon(glyph: Int, x: Int, y: Int, size: Int, tint: Int) {
        layer(R.layout.widget_design_image, x, y, size, size) {
            setImageViewResource(R.id.widget_element, glyph)
            setInt(R.id.widget_element, "setColorFilter", tint)
        }
    }

    private fun avatar(row: WidgetEntry, x: Int, y: Int, size: Int, dot: Boolean = false, online: Boolean = false) {
        val profilePhoto = content.profileAvatar.takeIf { kind == WidgetKind.PROFILE }
        val lookup = if (preview && profilePhoto == null) when (row.key) {
            "profile" -> R.drawable.widget_demo_profile
            "ayon" -> R.drawable.widget_demo_ayon
            "mirza" -> R.drawable.widget_demo_mirza
            "nabil" -> R.drawable.widget_demo_nabil
            else -> R.drawable.widget_demo_sarah
        } else null
        val photo = profilePhoto ?: if (lookup != null) BitmapFactory.decodeResource(context.resources, lookup) else loadPhoto(row.photo)
        val bmp = cachedArt("avatar/${lookup ?: photo?.generationId}/${row.title}/$mono/${colors.tile}/${colors.ink}", 112, 112) { canvas, paint ->
            if (photo != null) {
                val crop = centerCrop(photo.width, photo.height, 112, 112)
                canvas.clipPath(Path().apply { addCircle(56f, 56f, 56f, Path.Direction.CW) })
                if (mono) {
                    val sample = Bitmap.createBitmap(28, 28, Bitmap.Config.ARGB_8888)
                    Canvas(sample).drawBitmap(photo, crop, Rect(0, 0, 28, 28), paint)
                    for (dy in 0 until 28) for (dx in 0 until 28) {
                        val pixel = sample.getPixel(dx, dy)
                        val lum = (Color.red(pixel) * 3 + Color.green(pixel) * 6 + Color.blue(pixel)) / 10
                        paint.color = Color.rgb(lum, lum, lum)
                        canvas.drawCircle(dx * 4f + 2, dy * 4f + 2, 1.45f, paint)
                    }
                    sample.recycle()
                } else canvas.drawBitmap(photo, crop, Rect(0, 0, 112, 112), paint)
            } else {
                paint.color = colors.accentTile
                canvas.drawCircle(56f, 56f, 56f, paint)
                paint.color = colors.ink
                paint.typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.DEFAULT, Typeface.BOLD)
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 43f
                val initials = row.title.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1) }.uppercase(Locale.ROOT)
                canvas.drawText(initials, 56f, 56f - (paint.ascent() + paint.descent()) / 2, paint)
            }
        }
        image(bmp, x, y, size, size, if (kind == WidgetKind.PROFILE) context.getString(R.string.widget_profile_picture) else null)
        if (dot) {
            val dx = x + size - 11
            val dy = if (mono || blur) y + 1 else y + size - 11
            shape(dx - 2, dy - 2, 15, 15, 8, colors.base)
            shape(dx, dy, 11, 11, 6, if (online) colors.online else colors.accent)
        }
    }

    private fun loadPhoto(raw: String): Bitmap? {
        if (raw.isBlank()) return null
        return try {
            val uri = Uri.parse(raw)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (_: Exception) { null }
    }

    private fun divider(x: Int, y: Int, w: Int, h: Int) {
        if (!mono) { shape(x, y, w, h, 0, colors.divider); return }
        val key = "divider/$w/$h/${colors.divider}"
        val bitmap = cachedArt(key, w * 2, h * 2) { canvas, paint ->
            paint.color = colors.divider
            if (w > h) for (i in 1 until w * 2 step 8) canvas.drawCircle(i.toFloat(), h.toFloat(), 1f, paint)
            else for (i in 1 until h * 2 step 8) canvas.drawCircle(w.toFloat(), i.toFloat(), 1f, paint)
        }
        image(bitmap, x, y, w, h)
    }

    private fun outline(x: Int, y: Int, w: Int, h: Int, radius: Int) {
        val bitmap = cachedArt("outline/$w/$h/$radius/${colors.divider}", 2 * w, 2 * h) { canvas, paint ->
            paint.color = colors.divider
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f, 4f), 0f)
            canvas.drawRoundRect(RectF(1f, 1f, w * 2f - 1, h * 2f - 1), radius * 2f, radius * 2f, paint)
        }
        image(bitmap, x, y, w, h)
    }

    private fun shape(x: Int, y: Int, w: Int, h: Int, radius: Int, fill: Int, tail: Int = 0) {
        if (fill == Color.TRANSPARENT) return
        val tailDirection = if (isRtl) -tail else tail
        val bitmap = cachedArt("shape/$w/$h/$radius/$fill/$tailDirection", w * 2, h * 2) { canvas, paint ->
            canvas.scale(2f, 2f)
            paint.color = fill
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius.toFloat(), radius.toFloat(), paint)
            if (tailDirection != 0) {
                val edge = if (tailDirection < 0) 0f else w.toFloat()
                canvas.drawPath(Path().apply {
                    moveTo(edge, h.toFloat())
                    lineTo(edge, h - 15f)
                    lineTo(edge - tailDirection * 15, h - 4f)
                    close()
                }, paint)
            }
        }
        image(bitmap, x, y, w, h)
    }

    private fun background(): Bitmap {
        val edge = if (mono) 18 else if (material || frost) 26 else 23
        val w = minOf(650, max(width, (width * scale).roundToInt()))
        val h = (w.toFloat() * height / width).roundToInt()
        val key = "surface/$kind/$design/$dark/$w/${colors.base}/${colors.accent}"
        return cachedArt(key, w, h) { canvas, paint ->
            canvas.scale(w.toFloat() / width, h.toFloat() / height)
            val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
            val corners = Path().apply { addRoundRect(rect, edge.toFloat(), edge.toFloat(), Path.Direction.CW) }
            canvas.clipPath(corners)
            paint.color = colors.base
            canvas.drawRect(rect, paint)
            val imageId = when {
                blur -> if (dark) R.drawable.widget_blur_dark else R.drawable.widget_blur_light
                frost -> if (dark) R.drawable.widget_frosted_dark else R.drawable.widget_frosted_light
                else -> 0
            }
            if (imageId != 0) {
                val source = gradientCache[imageId] ?: BitmapFactory.decodeResource(context.resources, imageId).also {
                    gradientCache.put(imageId, it)
                }
                canvas.drawBitmap(source, centerCrop(source.width, source.height, width, height), rect, paint)
                paint.color = if (blur && dark) 0x30131736 else if (blur) 0x14ffffff
                    else if (dark) 0x203a305a else 0x30ffffff
                canvas.drawRect(rect, paint)
            }
            if ((material && kind in materialShapes) || (frost || blur) && kind == WidgetKind.COUNTER || blur && kind == WidgetKind.PROFILE) {
                paint.color = colors.decor
                val location = if (kind == WidgetKind.COUNTER && (blur || frost)) -height * .74f else height * .55f
                canvas.drawOval(width * .54f, location, width * 1.5f, location + height * 1.2f, paint)
                paint.alpha /= 2
                canvas.drawOval(width * .14f, height * 0.86f, width * 1.1f, height * 2.1f, paint)
            }
            if (mono || frost || blur) {
                paint.color = colors.edge
                paint.strokeWidth = 1.4f
                paint.style = Paint.Style.STROKE
                canvas.drawRoundRect(RectF(.75f, .75f, width - .75f, height - .75f), edge.toFloat(), edge.toFloat(), paint)
            }
        }
    }

    private fun image(bitmap: Bitmap, x: Int, y: Int, w: Int, h: Int, description: String? = null) {
        layer(R.layout.widget_design_image, x, y, w, h) {
            setImageViewBitmap(R.id.widget_element, bitmap)
            description?.let { setContentDescription(R.id.widget_element, it) }
        }
    }

    private fun click(x: Int, y: Int, w: Int, h: Int, description: String, action: PendingIntent?) {
        if (action == null || preview) return
        layer(R.layout.widget_design_action, x, y, w, h) {
            setContentDescription(R.id.widget_element, description)
            setOnClickPendingIntent(R.id.widget_element, action)
        }
    }

    private fun layer(layout: Int, x: Int, y: Int, w: Int, h: Int, configure: RemoteViews.() -> Unit) {
        val layer = RemoteViews(context.packageName, layout)
        val left = if (isRtl) width - x - w else x
        fun horizontal(value: Int) = (insetX + value * scale).roundToInt()
        fun vertical(value: Int) = (insetY + value * scale).roundToInt()
        layer.setViewPadding(R.id.widget_layer, horizontal(left), vertical(y),
            (totalW - horizontal(left + w)).coerceAtLeast(0), (totalH - vertical(y + h)).coerceAtLeast(0))
        layer.configure()
        root.addView(R.id.widget_design_root, layer)
    }

    private fun rowAction(operation: String, row: WidgetEntry): PendingIntent? {
        if (preview) return null
        val intent = Intent(context, CatalogWidgetActionActivity::class.java)
            .setAction("com.flowmessage.widget.$operation")
            .setData(Uri.fromParts("flow-widget", "$id/$operation/${row.key}", null))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("key", row.key)
            .putExtra("thread", row.thread).putExtra("time", row.at)
        return activity(intent)
    }

    private fun reminderAction(action: String): PendingIntent? {
        val entry = reminder?.reminder ?: return null
        return activity(Intent(context, ReminderWidgetClickActivity::class.java).setAction(action)
            .setData(Uri.fromParts("reminder-widget-action", "$id/${entry.id}", null))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(ReminderWidgetClickActivity.ID, entry.id)
            .putExtra(ReminderWidgetClickActivity.GENERATION, entry.generation)
            .putExtra(ReminderWidgetClickActivity.TOKEN, entry.alertToken))
    }

    private fun configure() = activity(Intent(context, CatalogWidgetConfigActivity::class.java)
        .setData(Uri.fromParts("flow-widget-config", id.toString(), null)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))

    private fun page(row: WidgetEntry): PendingIntent? = if (preview) null else PendingIntent.getBroadcast(context, id,
        Intent(context, checkNotNull(kind.provider))
            .setAction(CatalogWidgetProvider.PAGE).setData(Uri.fromParts("widget-page", "$id/${row.key}", null))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("key", row.key),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun dial(number: String): PendingIntent? = if (preview) null else activity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    private fun route(destination: String): PendingIntent? = if (preview) null else activity(
        Intent(context, MainActivity::class.java).setData(Uri.parse("flowmessage://$destination"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )
    private fun activity(intent: Intent) = PendingIntent.getActivity(context, id, intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        fun forHost(context: Context, kind: WidgetKind, id: Int, render: (WidgetExtent) -> RemoteViews): RemoteViews {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
            if (Build.VERSION.SDK_INT >= 31) {
                @Suppress("DEPRECATION")
                val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    .orEmpty().filter { it.width >= 1f && it.height >= 1f }.distinct().take(4)
                if (sizes.isNotEmpty()) {
                    return RemoteViews(sizes.associateWith { size ->
                        render(WidgetExtent(size.width.roundToInt(), size.height.roundToInt()))
                    })
                }
            }
            val minimum = WidgetExtent.from(context, id, kind)
            val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).coerceAtLeast(minimum.width)
            val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).coerceAtLeast(minimum.height)
            if (maxWidth != minimum.width || maxHeight != minimum.height) {
                return RemoteViews(render(WidgetExtent(maxWidth, minimum.height)), render(WidgetExtent(minimum.width, maxHeight)))
            }
            return render(minimum)
        }

        private val materialShapes = setOf(WidgetKind.PROFILE, WidgetKind.FAVORITES, WidgetKind.REMINDERS, WidgetKind.COUNTER)
        private val artCache = object : LruCache<String, Bitmap>(7 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }
        // RemoteViews has no public launcher backdrop-blur capability or effect hook.
        private val gradientCache = LruCache<Int, Bitmap>(4)

        private fun cachedArt(key: String, w: Int, h: Int, draw: (Canvas, Paint) -> Unit): Bitmap =
            artCache[key] ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                draw(Canvas(it), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                artCache.put(key, it)
            }

        private fun centerCrop(w: Int, h: Int, targetW: Int, targetH: Int): Rect {
            val factor = max(targetW.toFloat() / w, targetH.toFloat() / h)
            val cropW = (targetW / factor).roundToInt().coerceIn(1, w)
            val cropH = (targetH / factor).roundToInt().coerceIn(1, h)
            return Rect((w - cropW) / 2, (h - cropH) / 2, (w + cropW) / 2, (h + cropH) / 2)
        }
    }
}

private class WidgetDesignColors(context: Context, kind: WidgetKind, design: WidgetDesign, dark: Boolean) {
    private fun rgb(hex: Int) = hex or 0xff000000.toInt()
    private val violet = kind in setOf(WidgetKind.SLIDING, WidgetKind.FAVORITES, WidgetKind.REMINDERS)
    private val solidBlue = kind in setOf(WidgetKind.SLIDING, WidgetKind.CONVERSATION, WidgetKind.REMINDERS, WidgetKind.FAVORITES)
    private val light = !dark
    private val lightMonochrome = light && design == WidgetDesign.MONOCHROME
    val base = rgb(when (design) {
        WidgetDesign.MONOCHROME -> if (dark) 0x080808 else 0xffffff
        WidgetDesign.SOLID -> if (dark) when (kind) {
            WidgetKind.SLIDING -> 0x0b327d; WidgetKind.REMINDERS -> 0x0a3588
            WidgetKind.CONVERSATION -> 0x122549; WidgetKind.FAVORITES -> 0x211950
            else -> 0x131313
        } else if (solidBlue) 0xe4edff else 0xf8f8fa
        WidgetDesign.BLUR -> if (dark) 0x21213f else 0x9daaea
        WidgetDesign.FROSTED -> if (dark) 0x464976 else 0xdedcf5
        WidgetDesign.MATERIAL -> if (dark) {
            if (violet) 0x302339 else 0x292b20
        } else if (violet) 0xefe3f5 else if (kind == WidgetKind.COUNTER) 0xefefdb else 0xf8f2e8
    })
    val ink = rgb(if (light) {
        when (design) {
            WidgetDesign.MONOCHROME -> 0x161616
            WidgetDesign.FROSTED -> 0x111033
            WidgetDesign.BLUR -> 0x15112e
            WidgetDesign.MATERIAL -> 0x171811
            else -> 0x111826
        }
    } else 0xf8f7fc)
    val secondary = rgb(when {
        lightMonochrome -> 0x565656
        light -> 0x3a3b59
        design == WidgetDesign.MONOCHROME -> 0xb7b7b7
        else -> 0xd2d4eb
    })
    val accent = if (design == WidgetDesign.MATERIAL && Build.VERSION.SDK_INT >= 31) {
        val platformAccent = if (violet) {
            if (dark) android.R.color.system_accent2_200 else android.R.color.system_accent2_700
        } else if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_700
        androidx.core.graphics.ColorUtils.blendARGB(rgb(if (violet) {
            if (dark) 0xd4b2fa else 0x7848a1
        } else if (dark) 0xbfda79 else 0x537426), context.getColor(platformAccent), .25f)
    } else rgb(when (design) {
        WidgetDesign.MONOCHROME -> if (dark) 0xe43233 else 0x383838
        WidgetDesign.SOLID -> if (dark) 0x0761fa else 0x1257bf
        WidgetDesign.BLUR -> if (dark) 0x9861c7 else 0x65439b
        WidgetDesign.FROSTED -> if (dark) 0xc3abff else 0x7655e6
        WidgetDesign.MATERIAL -> if (violet) { if (dark) 0xd4b2fa else 0x7848a1 } else if (dark) 0xbfda79 else 0x537426
    })
    val onAccent = rgb(if (dark && design in setOf(WidgetDesign.FROSTED, WidgetDesign.MATERIAL)) 0x211332 else 0xffffff)
    val tile = when (design) {
        WidgetDesign.MONOCHROME -> rgb(if (dark) 0x1b1b1b else 0xf2f2f2)
        WidgetDesign.SOLID -> if (dark) 0x28ffffff else 0x1a23416f
        WidgetDesign.BLUR -> if (dark) 0x3bdfc5f5 else 0x4fece2fb
        WidgetDesign.FROSTED -> if (dark) 0x40c7b2fa else 0x65ffffff
        WidgetDesign.MATERIAL -> if (dark) 0x4a868167 else 0x75ffffff
    }
    val accentTile = when (design) {
        WidgetDesign.MONOCHROME -> rgb(if (dark) 0x252525 else 0xe9e9e9)
        WidgetDesign.MATERIAL -> rgb(if (dark) { if (violet) 0x4e3a58 else 0x41492d } else if (violet) 0xe2d0ef else 0xe1e7c5)
        else -> (accent and 0xffffff) or if (dark) 0x64000000 else 0x30000000
    }
    val divider = when {
        lightMonochrome -> rgb(0xa0a0a0)
        design == WidgetDesign.MONOCHROME -> rgb(0x8a8a8a)
        light -> 0x40373463
        else -> 0x42ffffff
    }
    val edge = when {
        lightMonochrome -> rgb(0xd2d2d2)
        design == WidgetDesign.MONOCHROME -> rgb(0x9e9e9e)
        light -> 0x94ffffff.toInt()
        else -> 0x659f94e2
    }
    val online = rgb(when {
        lightMonochrome -> 0x626262
        design == WidgetDesign.MATERIAL -> 0x729d4a
        else -> 0x2fbe79
    })
    val activeDot = if (light) accent else Color.WHITE
    val outgoing = if (design == WidgetDesign.MONOCHROME) rgb(0xe4e4e4) else accent
    val onOutgoing = if (design == WidgetDesign.MONOCHROME) rgb(0x0d0d0d) else onAccent
    val decor = (accent and 0xffffff) or 0x43000000
}
