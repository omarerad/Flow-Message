package com.flowmessage.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.flowmessage.MainActivity
import com.flowmessage.R
import java.time.Instant
import java.time.ZoneId
import java.util.Date

internal class ReminderWidgetViews(
    private val context: Context,
    private val id: Int,
    private val data: ReminderWidgetData,
    appearance: WidgetAppearance? = null,
    private val previewExtent: WidgetExtent? = null
) {
    private val options = data.options
    private val appearance = (appearance ?: WidgetStore(context).get(id).appearance.copy(style = options.style)).let {
        if (it.image.isBlank() && it.style == ReminderWidgetStyle.BLURRED && data.blurredWallpaper != null)
            it.copy(image = data.blurredWallpaper) else it
    }
    private val palette = WidgetPalette(context, this.appearance)
    private val colors = ReminderWidgetPalette(palette, data)
    private val preview = previewExtent != null
    private val listMode = options.mode == ReminderWidgetMode.LIST
    val usesCollectionService = !preview && listMode && data.rows.isNotEmpty() &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || data.rows.size > INLINE_LIST_LIMIT)

    fun render(size: Bundle, requestedReminder: String? = null): RemoteViews {
        val result = views(R.layout.widget_reminders)
        val extent = previewExtent ?: WidgetExtent.from(context, id, WidgetKind.REMINDERS)
        result.tint(R.id.reminder_widget_root, Color.TRANSPARENT)
        result.visible(R.id.reminder_widget_backdrop, true)
        result.setImageViewBitmap(R.id.reminder_widget_backdrop, WidgetBitmaps.background(context, extent.width, extent.height, palette))
        result.textColors(colors.text, R.id.reminder_widget_title, R.id.reminder_widget_empty_title)
        result.textColors(colors.secondary, R.id.reminder_widget_count, R.id.reminder_widget_empty_hint)
        result.iconTint(colors.accent, R.id.reminder_widget_bell, R.id.reminder_widget_manage)
        result.iconTint(colors.secondary, R.id.reminder_widget_empty_bell)
        if (!preview) result.setOnClickPendingIntent(
            R.id.reminder_widget_manage, PendingIntent.getActivity(
                context, id, Intent(context, MainActivity::class.java).apply {
                    data = Uri.parse("flowmessage://reminders")
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }, PendingIntent.FLAG_IMMUTABLE
            )
        )
        result.setTextViewText(R.id.reminder_widget_count, data.rows.size.toString())
        result.visible(R.id.reminder_widget_count, data.rows.isNotEmpty())
        result.visible(R.id.reminder_widget_empty, data.rows.isEmpty())
        result.visible(R.id.reminder_widget_list, listMode && !preview && data.rows.isNotEmpty())
        result.visible(R.id.reminder_widget_cards, (!listMode || preview) && data.rows.isNotEmpty())
        result.removeAllViews(R.id.reminder_widget_cards)
        result.setTextViewText(
            R.id.reminder_widget_empty_title,
            context.getString(data.unavailable ?: R.string.widget_reminders_empty)
        )
        result.visible(R.id.reminder_widget_empty_hint, data.unavailable == null)
        if (data.rows.isEmpty()) return result

        if (listMode) {
            if (preview) {
                val stack = views(R.layout.widget_catalog_stack)
                data.rows.take(2).forEach { stack.addView(R.id.catalog_stack, listRow(it)) }
                result.addView(R.id.reminder_widget_cards, stack)
                return result
            }
            val template = Intent(context, ReminderWidgetClickActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            result.setPendingIntentTemplate(
                R.id.reminder_widget_list,
                PendingIntent.getActivity(context, id, template, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !usesCollectionService) {
                val items = RemoteViews.RemoteCollectionItems.Builder()
                data.rows.forEachIndexed { index, row -> items.addItem(index.toLong(), listRow(row)) }
                result.setRemoteAdapter(R.id.reminder_widget_list, items.build())
            } else {
                @Suppress("DEPRECATION")
                result.setRemoteAdapter(R.id.reminder_widget_list, Intent(context, ReminderWidgetListService::class.java)
                    .setData(Uri.fromParts("reminder-widget-list", id.toString(), null))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            }
        } else {
            val lines = when (size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)) {
                in 1..169 -> 1
                in 170..219 -> 2
                else -> 4
            }
            val ordered = if (options.mode == ReminderWidgetMode.UPCOMING) {
                listOf(data.rows.firstOrNull { it.status == ReminderWidgetStatus.OVERDUE } ?: data.rows.first())
            } else data.rows
            val preferences = ReminderWidgetOptions.prefs(context, id)
            val selected = requestedReminder ?: preferences.getString("selectedReminder", null)
            val start = ordered.indexOfFirst { it.reminder.id == selected }.coerceAtLeast(0)
            if (requestedReminder != null) {
                preferences.edit().putString("selectedReminder", ordered[start].reminder.id).apply()
            }
            if (options.mode == ReminderWidgetMode.SLIDING && ordered.size > 1 && options.autoRotate) {
                val flipper = views(R.layout.widget_reminder_rotation)
                flipper.setInt(R.id.reminder_widget_flipper, "setFlipInterval", options.rotationMillis)
                repeat(minOf(ordered.size, ROTATION_LIMIT)) { offset ->
                    val index = (start + offset) % ordered.size
                    flipper.addView(R.id.reminder_widget_flipper, card(
                        ordered[index], lines, ordered[(index + 1) % ordered.size].reminder.id
                    ))
                }
                result.addView(R.id.reminder_widget_cards, flipper)
            } else {
                val next = if (ordered.size > 1) ordered[(start + 1) % ordered.size].reminder.id else null
                result.addView(R.id.reminder_widget_cards, card(ordered[start], lines, next))
            }
        }
        return result
    }

    fun listRow(row: ReminderWidgetOccurrence): RemoteViews = card(row, 2, null)

    private fun card(row: ReminderWidgetOccurrence, maxLines: Int, next: String?): RemoteViews {
        val reminder = row.reminder
        val conversation = data.conversations[reminder.threadId]
        val name = conversation?.title?.takeIf { it.isNotBlank() } ?: reminder.sender
        val canSnooze = reminder.alertToken != null && reminder.schedulingError == null
        return views(if (listMode) R.layout.widget_reminder_card else R.layout.widget_reminder_detailed).apply {
            tint(R.id.reminder_card, colors.card)
            textColors(colors.text, R.id.reminder_name, R.id.reminder_preview)
            textColors(colors.secondary, R.id.reminder_time)
            textColors(colors.accent, R.id.reminder_view, R.id.reminder_done, R.id.reminder_snooze)
            listOf(R.id.reminder_view, R.id.reminder_done, R.id.reminder_snooze).forEach {
                tint(it, if (appearance.filledButtons) palette.accent else Color.TRANSPARENT)
                setTextColor(it, palette.buttonText)
                setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, 12f * appearance.textScale / 100)
            }
            setTextViewTextSize(R.id.reminder_name, TypedValue.COMPLEX_UNIT_SP, 14f * appearance.textScale / 100)
            setTextViewTextSize(R.id.reminder_preview, TypedValue.COMPLEX_UNIT_SP, 14f * appearance.textScale / 100)
            setTextViewTextSize(R.id.reminder_time, TypedValue.COMPLEX_UNIT_SP, 12f * appearance.textScale / 100)
            val statusLabel = when (row.status) {
                ReminderWidgetStatus.UPCOMING -> null
                ReminderWidgetStatus.DUE -> R.string.widget_reminders_due
                ReminderWidgetStatus.OVERDUE -> R.string.widget_reminders_overdue
            }
            visible(R.id.reminder_status, statusLabel != null)
            if (statusLabel != null) {
                setTextViewText(R.id.reminder_status, context.getString(statusLabel))
                setTextColor(R.id.reminder_status, if (row.status == ReminderWidgetStatus.DUE) colors.due else colors.overdue)
            }
            setTextViewText(R.id.reminder_name, name)
            setTextViewText(R.id.reminder_preview, reminder.body.takeUnless { com.flowmessage.system.OtpExtractor.detectOtp(it).isOtp }.orEmpty().take(400)
                .ifBlank { context.getString(R.string.widget_reminders_attachment) })
            setInt(R.id.reminder_preview, "setMaxLines", maxLines)
            setTextViewText(R.id.reminder_time, timeLabel(row.at))
            visible(R.id.reminder_avatar, options.showPhoto)
            visible(R.id.reminder_preview, options.showPreview)
            visible(R.id.reminder_time, options.showTime)
            visible(R.id.reminder_actions, options.showActions)
            visible(R.id.reminder_snooze, canSnooze)
            visible(R.id.reminder_next, next != null)
            if (options.showPhoto) {
                val photo = conversation?.photoUri?.let { bitmap(it, PHOTO_SIZE) }
                setImageViewBitmap(R.id.reminder_avatar, avatar(photo, name))
            }
            click(R.id.reminder_card, ReminderWidgetClickActivity.OPEN, row)
            click(R.id.reminder_preview, ReminderWidgetClickActivity.OPEN, row)
            click(R.id.reminder_name, ReminderWidgetClickActivity.CONVERSATION, row)
            click(R.id.reminder_avatar, ReminderWidgetClickActivity.CONVERSATION, row)
            click(R.id.reminder_view, ReminderWidgetClickActivity.OPEN, row)
            click(R.id.reminder_done, ReminderWidgetClickActivity.DONE, row)
            if (canSnooze) click(R.id.reminder_snooze, ReminderWidgetClickActivity.SNOOZE, row)
            if (next != null && !preview) {
                iconTint(colors.accent, R.id.reminder_next)
                val intent = Intent(context, ReminderWidgetProvider::class.java)
                    .setAction(ReminderWidgetProvider.NEXT)
                    .setData(Uri.fromParts("reminder-widget-next", "$id/$next", null))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(ReminderWidgetProvider.REMINDER, next)
                setOnClickPendingIntent(R.id.reminder_next, PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE))
            }
        }
    }

    private fun RemoteViews.click(viewId: Int, action: String, row: ReminderWidgetOccurrence) {
        if (preview) return
        val reminder = row.reminder
        val intent = Intent(action)
            .putExtra(ReminderWidgetClickActivity.ID, reminder.id)
            .putExtra(ReminderWidgetClickActivity.GENERATION, reminder.generation)
            .putExtra(ReminderWidgetClickActivity.TOKEN, reminder.alertToken)
        if (listMode) {
            setOnClickFillInIntent(viewId, intent)
        } else {
            intent.setClass(context, ReminderWidgetClickActivity::class.java)
                .setData(Uri.fromParts("reminder-widget-action", "$id/${reminder.id}", null))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            setOnClickPendingIntent(viewId, PendingIntent.getActivity(
                context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ))
        }
    }

    private fun timeLabel(at: Long): String {
        val zone = ZoneId.systemDefault()
        val today = Instant.now().atZone(zone).toLocalDate()
        val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val time = DateFormat.getTimeFormat(context).format(Date(at))
        return when (date) {
            today -> context.getString(R.string.widget_reminders_today, time)
            today.plusDays(1) -> context.getString(R.string.widget_reminders_tomorrow, time)
            else -> "${DateFormat.getMediumDateFormat(context).format(Date(at))} · $time"
        }
    }

    private fun avatar(photo: Bitmap?, name: String): Bitmap {
        val size = PHOTO_SIZE.toFloat()
        val center = size / 2f
        val badge = Bitmap.createBitmap(PHOTO_SIZE, PHOTO_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(badge)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (photo != null) {
            val scale = size / minOf(photo.width, photo.height)
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate((size - photo.width * scale) / 2, (size - photo.height * scale) / 2)
                })
            }
            canvas.drawCircle(center, center, center, paint)
        } else {
            paint.color = colors.accent
            canvas.drawCircle(center, center, center, paint)
            paint.color = if (ColorUtils.calculateLuminance(colors.accent) < 0.18) Color.WHITE else Color.BLACK
            paint.textSize = size * 0.49f
            paint.textAlign = Paint.Align.CENTER
            val initial = name.firstOrNull()?.takeIf(Char::isLetter)?.uppercase()
            if (initial != null) {
                canvas.drawText(initial, center, center - (paint.ascent() + paint.descent()) / 2, paint)
            } else {
                val inset = PHOTO_SIZE / 5
                context.getDrawable(R.drawable.hi_user)?.mutate()?.apply {
                    setTint(paint.color)
                    setBounds(inset, inset, PHOTO_SIZE - inset, PHOTO_SIZE - inset)
                    draw(canvas)
                }
            }
        }
        return badge
    }

    private fun bitmap(rawUri: String, max: Int): Bitmap? = try {
        val uri = Uri.parse(rawUri)
        val decode = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decode) }
        val longest = maxOf(decode.outWidth, decode.outHeight)
        if (longest < 1) null else {
            decode.inJustDecodeBounds = false
            decode.inSampleSize = Integer.highestOneBit(maxOf(1, longest / max))
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decode) }?.let {
                val scale = max.toFloat() / maxOf(it.width, it.height)
                if (scale >= 1f) it else Bitmap.createScaledBitmap(it,
                    (it.width * scale).toInt().coerceAtLeast(1), (it.height * scale).toInt().coerceAtLeast(1), true)
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun views(layout: Int) = RemoteViews(context.packageName, layout)

    private fun RemoteViews.visible(id: Int, show: Boolean) = setViewVisibility(id, if (show) View.VISIBLE else View.GONE)
    private fun RemoteViews.textColors(color: Int, vararg ids: Int) = ids.forEach { setTextColor(it, color) }
    private fun RemoteViews.iconTint(color: Int, vararg ids: Int) = ids.forEach {
        setInt(it, "setColorFilter", if (appearance.icons.isNotBlank()) palette.icons else color)
    }
    private fun RemoteViews.tint(id: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(color))
        } else {
            setInt(id, "setBackgroundColor", color)
        }
    }

    private companion object {
        const val PHOTO_SIZE = 48
        const val INLINE_LIST_LIMIT = 24
        const val ROTATION_LIMIT = 24
    }
}

private class ReminderWidgetPalette(palette: WidgetPalette, data: ReminderWidgetData) {
    private val dark = palette.dark
    val text = palette.primary
    val secondary = palette.secondary
    val accent = palette.accent
    val card = palette.card
    val due = when (data.options.statusColors) {
        ReminderWidgetStatusColors.STANDARD -> if (dark) 0xFFFFD285.toInt() else 0xFF774500.toInt()
        ReminderWidgetStatusColors.COOL -> if (dark) 0xFFB7D7FF.toInt() else 0xFF184E89.toInt()
        ReminderWidgetStatusColors.MONOCHROME -> text
    }
    val overdue = when (data.options.statusColors) {
        ReminderWidgetStatusColors.STANDARD -> if (dark) 0xFFFFB4AB.toInt() else 0xFF9C2825.toInt()
        ReminderWidgetStatusColors.COOL -> if (dark) 0xFFE3BBFF.toInt() else 0xFF66258A.toInt()
        ReminderWidgetStatusColors.MONOCHROME -> text
    }
}
