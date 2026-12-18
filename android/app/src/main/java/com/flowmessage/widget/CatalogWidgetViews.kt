package com.flowmessage.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.flowmessage.MainActivity
import com.flowmessage.R
import java.util.Date

internal data class WidgetExtent(val width: Int, val height: Int) {
    companion object {
        fun from(context: Context, id: Int, kind: WidgetKind): WidgetExtent {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
            return WidgetExtent(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: kind.width * 68,
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 } ?: kind.height * 66)
        }
    }
}

internal class CatalogWidgetViews(
    private val context: Context,
    private val kind: WidgetKind,
    private val config: WidgetConfig,
    private val content: WidgetContent,
    private val extent: WidgetExtent,
    private val id: Int = AppWidgetManager.INVALID_APPWIDGET_ID
) {
    private val palette = WidgetPalette(context, config.appearance)
    private val preview = id == AppWidgetManager.INVALID_APPWIDGET_ID
    private val store = WidgetStore(context)
    private val compact = extent.height < 150
    private val icon get() = when (kind) {
        WidgetKind.PROFILE -> if (content.heading == "Good night") R.drawable.hi_moon02 else R.drawable.hi_sun01
        WidgetKind.FAVORITES -> R.drawable.hi_star
        WidgetKind.CONTACT -> R.drawable.hi_contact01
        WidgetKind.PINNED -> R.drawable.hi_pin
        WidgetKind.SAVED -> R.drawable.hi_bookmark01
        WidgetKind.MEDIA -> R.drawable.hi_image01
        WidgetKind.DRAFTS -> R.drawable.hi_message_edit01
        WidgetKind.SCHEDULED -> R.drawable.hi_calendar_clock
        WidgetKind.REMINDERS -> R.drawable.hi_notification01
        else -> R.drawable.hi_message01
    }

    val useLegacyCollection = !preview && kind.isCollection && Build.VERSION.SDK_INT < 31 && content.rows.isNotEmpty()

    fun render(): RemoteViews = view(R.layout.widget_catalog).apply {
        setImageViewBitmap(R.id.catalog_background, WidgetBitmaps.background(context, extent.width, extent.height, palette))
        val header = kind !in setOf(WidgetKind.ACTIONS, WidgetKind.CONTACT) && !(kind == WidgetKind.COUNTER && extent.height < 100)
        shown(R.id.catalog_header, header)
        shown(R.id.catalog_icon, kind != WidgetKind.COUNTER || config.showPhoto)
        setImageViewResource(R.id.catalog_icon, icon)
        colorIcon(R.id.catalog_icon)
        colorIcon(R.id.catalog_arrow)
        setContentDescription(R.id.catalog_arrow, context.getString(R.string.widget_open_named, context.getString(kind.titleRes)))
        val title = when (kind) {
            WidgetKind.SLIDING -> context.getString(R.string.messages)
            WidgetKind.CONVERSATION -> content.heading?.takeIf { config.showName } ?: context.getString(kind.titleRes)
            else -> content.heading ?: context.getString(kind.titleRes)
        }
        label(R.id.catalog_title, title, palette.primary, 15f)
        val headerCount = config.showCount && content.total > 0 && kind == WidgetKind.INBOX
        shown(R.id.catalog_total, headerCount)
        label(R.id.catalog_total, content.total.toString(), palette.secondary, 12f)
        val empty = content.rows.isEmpty() && (kind != WidgetKind.COUNTER || content.total == 0)
        shown(R.id.catalog_empty, empty)
        shown(R.id.catalog_list, kind.isCollection && !preview && !empty)
        shown(R.id.catalog_body, (preview || !kind.isCollection) && !empty)
        removeAllViews(R.id.catalog_body)
        if (empty) {
            shown(R.id.catalog_empty_icon, kind != WidgetKind.COUNTER || config.showPhoto)
            colorIcon(R.id.catalog_empty_icon)
            label(R.id.catalog_empty_title, content.empty.orEmpty(), palette.primary, 14f)
            label(R.id.catalog_empty_detail, content.detail.orEmpty(), palette.secondary, 12f)
            shown(R.id.catalog_empty_detail, !content.detail.isNullOrBlank())
            if (!preview && kind in setOf(WidgetKind.FAVORITES, WidgetKind.CONTACT, WidgetKind.PINNED, WidgetKind.CONVERSATION, WidgetKind.ACTIONS)) {
                setOnClickPendingIntent(R.id.catalog_empty, configIntent())
            }
        } else when {
            kind.isCollection && !preview -> collection(this)
            kind.isCollection -> {
                val stack = view(R.layout.widget_catalog_stack)
                content.rows.take(if (extent.height < 135) 1 else 2).forEach {
                    stack.addView(R.id.catalog_stack, listItem(it))
                }
                addView(R.id.catalog_body, stack)
            }
            kind == WidgetKind.COUNTER -> addView(R.id.catalog_body, counter())
            kind in setOf(WidgetKind.FAVORITES, WidgetKind.CONTACT, WidgetKind.ACTIONS) -> addView(R.id.catalog_body, tiles())
            kind == WidgetKind.SLIDING -> sliding(this)
            else -> addView(R.id.catalog_body, card(content.rows.first(), !kind.isCollection))
        }
        if (!preview) {
            val route = when (kind) {
                WidgetKind.PROFILE -> "settings"
                WidgetKind.SCHEDULED -> "scheduled"
                WidgetKind.REMINDERS -> "reminders"
                else -> "home"
            }
            val conversation = kind == WidgetKind.CONVERSATION && content.rows.isNotEmpty()
            setOnClickPendingIntent(R.id.catalog_arrow,
                if (conversation) action("open", content.rows.first()) else routeIntent(route))
            if (kind == WidgetKind.COUNTER) setOnClickPendingIntent(R.id.catalog_root, routeIntent("home"))
        }
    }

    private fun collection(root: RemoteViews) {
        val template = Intent(context, CatalogWidgetActionActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        root.setPendingIntentTemplate(R.id.catalog_list, PendingIntent.getActivity(
            context, id, template, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        ))
        if (Build.VERSION.SDK_INT >= 31) {
            val items = RemoteViews.RemoteCollectionItems.Builder()
            content.rows.forEachIndexed { index, row -> items.addItem(index.toLong(), listItem(row)) }
            root.setRemoteAdapter(R.id.catalog_list, items.build())
        } else {
            @Suppress("DEPRECATION")
            root.setRemoteAdapter(R.id.catalog_list, Intent(context, CatalogWidgetCollection::class.java)
                .setData(Uri.fromParts("catalog-widget-collection", id.toString(), null))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }
    }

    fun listItem(row: WidgetEntry) = card(row, false)

    private fun sliding(root: RemoteViews) {
        val rows = content.rows
        val index = rows.indexOfFirst { it.key == store.selection(id) }.coerceAtLeast(0)
        fun frame(i: Int) = card(rows[i], true,
            rows.takeIf { it.size > 1 }?.get((i - 1 + rows.size) % rows.size)?.key,
            rows.takeIf { it.size > 1 }?.get((i + 1) % rows.size)?.key)
        if (rows.size > 1 && config.automatic) {
            val flipper = view(R.layout.widget_catalog_flipper)
            flipper.setInt(R.id.catalog_flipper, "setFlipInterval", config.interval.coerceIn(3000, 15000))
            repeat(rows.size) { flipper.addView(R.id.catalog_flipper, frame((index + it) % rows.size)) }
            root.addView(R.id.catalog_body, flipper)
        } else root.addView(R.id.catalog_body, frame(index))
    }

    private fun card(row: WidgetEntry, detailed: Boolean, previous: String? = null, next: String? = null): RemoteViews =
        view(if (detailed) R.layout.widget_catalog_detailed else R.layout.widget_catalog_card).apply {
            val profile = kind == WidgetKind.PROFILE
            val visibleName = if (row.title.isBlank() || !config.showName) "" else row.title
            val timestamp = if (config.showTime && row.at > 0) {
                val date = Date(row.at)
                val time = DateFormat.getTimeFormat(context).format(date)
                if (java.time.Instant.ofEpochMilli(row.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now()) time
                else "${DateFormat.getDateFormat(context).format(date)} · $time"
            } else ""
            val type = if (config.showType && kind == WidgetKind.SLIDING) if (row.mms) "MMS" else "SMS" else ""
            val address = if (config.showAddress && visibleName != row.address) row.address else ""
            val metadata = listOf(timestamp, type, address).filter(String::isNotBlank).joinToString("  ·  ")
            val image = config.showPhoto && (kind != WidgetKind.CONVERSATION || !row.outgoing) || row.media.isNotBlank() && config.showPreview
            val profileBody = profile && row.body.isNotBlank()
            tint(R.id.catalog_card, if (row.outgoing && kind == WidgetKind.CONVERSATION) palette.card else
                if (config.appearance.style in setOf(ReminderWidgetStyle.LIQUID_GLASS, ReminderWidgetStyle.BLURRED))
                    androidx.core.graphics.ColorUtils.setAlphaComponent(palette.base, 206) else palette.card)
            shown(R.id.catalog_name, visibleName.isNotBlank())
            label(R.id.catalog_name, visibleName, palette.primary, if (profile && !compact) 22f else 15f)
            shown(R.id.catalog_meta, metadata.isNotBlank())
            label(R.id.catalog_meta, metadata, palette.secondary, 12f)
            shown(R.id.catalog_profile_fields, profileBody)
            label(R.id.catalog_profile_fields, row.body.take(270), palette.secondary, 13f)
            shown(R.id.catalog_avatar, image)
            if (image) {
                val thumb = if (row.media.isNotBlank() && config.showPreview) WidgetBitmaps.thumbnail(context, row.media) else null
                setImageViewBitmap(R.id.catalog_avatar, thumb ?: WidgetBitmaps.photo(
                    context, row.photo, visibleName, palette.accent, if (profile) 86 else 52
                ))
                if (Build.VERSION.SDK_INT >= 31 && profile && !compact) {
                    setViewLayoutWidth(R.id.catalog_avatar, 55f, TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(R.id.catalog_avatar, 55f, TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            val badge = config.showCount && kind == WidgetKind.INBOX && row.count > 0
            shown(R.id.catalog_badge, badge)
            label(R.id.catalog_badge, row.count.toString(), palette.accent, 13f)
            shown(R.id.catalog_text, row.body.isNotBlank() && config.showPreview && !profile)
            label(R.id.catalog_text, row.body.take(380), palette.primary, 14f)
            setInt(R.id.catalog_text, "setMaxLines", if (!detailed) 2 else if (compact) 2 else 5)
            if (kind == WidgetKind.CONVERSATION) {
                setInt(R.id.catalog_text, "setGravity",
                    if (row.outgoing) android.view.Gravity.END else android.view.Gravity.START)
            }
            val actions = if (!config.showActions) emptyList() else when (kind) {
                WidgetKind.PROFILE -> if (content.shareText.isBlank()) emptyList() else listOf("copy" to context.getString(R.string.copy), "share" to context.getString(R.string.share))
                WidgetKind.SLIDING -> listOf("read" to context.getString(R.string.widget_mark_read_short), "reply" to context.getString(R.string.reply))
                WidgetKind.PINNED -> listOfNotNull(("copy" to context.getString(R.string.copy)).takeIf { config.showPreview }, "open" to context.getString(R.string.widget_open))
                WidgetKind.CONVERSATION -> listOf("reply" to context.getString(R.string.reply))
                else -> emptyList()
            }
            shown(R.id.catalog_actions, actions.isNotEmpty() || previous != null || next != null)
            shown(R.id.catalog_previous, previous != null)
            shown(R.id.catalog_next, next != null)
            setTextColor(R.id.catalog_previous, palette.accent)
            setTextColor(R.id.catalog_next, palette.accent)
            if (!preview) {
                previous?.let { setOnClickPendingIntent(R.id.catalog_previous, page(it)) }
                next?.let { setOnClickPendingIntent(R.id.catalog_next, page(it)) }
            }
            listOf(R.id.catalog_first_action, R.id.catalog_second_action).forEachIndexed { index, target ->
                val action = actions.getOrNull(index)
                shown(target, action != null)
                if (action != null) {
                    label(target, action.second, palette.buttonText, 13f)
                    tint(target, if (config.appearance.filledButtons) palette.accent else Color.TRANSPARENT)
                    click(target, action.first, row)
                }
            }
            click(R.id.catalog_card, "open", row)
            click(R.id.catalog_avatar, if (row.thread.isNotBlank()) "reply" else "open", row)
        }

    private fun tiles(): RemoteViews = view(R.layout.widget_catalog_grid).apply {
        val count = minOf(content.rows.size, maxOf(1, extent.width / if (kind == WidgetKind.ACTIONS) 49 else 60))
        val width = (extent.width - 20).coerceAtLeast(44) / count
        content.rows.take(count).forEach { item ->
            val tile = view(R.layout.widget_catalog_tile).apply {
                if (Build.VERSION.SDK_INT >= 31) setViewLayoutWidth(R.id.catalog_tile, width.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                val icon = item.icon
                if (icon != null) {
                    setImageViewResource(R.id.catalog_tile_image, icon)
                    colorIcon(R.id.catalog_tile_image)
                } else {
                    val displayedName = if (config.showName) item.title else ""
                    val photo = if (config.showPhoto) item.photo else ""
                    val size = if (kind == WidgetKind.CONTACT) config.photoSize.coerceIn(28, 78) else 42
                    setImageViewBitmap(R.id.catalog_tile_image, WidgetBitmaps.photo(context, photo, displayedName, palette.accent, size * 2))
                    if (Build.VERSION.SDK_INT >= 31) {
                        setViewLayoutWidth(R.id.catalog_tile_image, size.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.catalog_tile_image, size.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    }
                }
                shown(R.id.catalog_tile_title, if (icon != null) config.showLabels else config.showName)
                label(R.id.catalog_tile_title, item.title, palette.primary, 11f)
                shown(R.id.catalog_tile_badge, icon == null && config.showCount && item.count > 0)
                label(R.id.catalog_tile_badge, "${item.count} unread", palette.accent, 10f)
                setContentDescription(R.id.catalog_tile, if (config.showName || icon != null) item.title else context.getString(R.string.widget_reminders_contact))
                click(R.id.catalog_tile, "open", item)
            }
            addView(R.id.catalog_grid, tile)
        }
    }

    private fun counter(): RemoteViews = view(R.layout.widget_catalog_counter).apply {
        label(R.id.catalog_counter_number, content.total.toString(), palette.accent, if (extent.height < 100) 24f else 35f)
        label(R.id.catalog_counter_label, context.getString(R.string.widget_counter_label), palette.primary, 12f)
        label(R.id.catalog_counter_threads, "${content.threads} conversations", palette.secondary, 11f)
        shown(R.id.catalog_counter_label, config.showLabels)
        shown(R.id.catalog_counter_threads, config.showCount)
        if (!preview) setOnClickPendingIntent(R.id.catalog_counter, routeIntent("home"))
    }

    private fun RemoteViews.click(view: Int, operation: String, entry: WidgetEntry) {
        if (preview) return
        if (kind.isCollection) setOnClickFillInIntent(view, fill(operation, entry))
        else setOnClickPendingIntent(view, action(operation, entry))
    }

    private fun fill(operation: String, entry: WidgetEntry) = Intent("com.flowmessage.widget.$operation")
        .putExtra("key", entry.key).putExtra("thread", entry.thread).putExtra("time", entry.at)
    private fun action(operation: String, entry: WidgetEntry) = PendingIntent.getActivity(context, id, fill(operation, entry)
        .setClass(context, CatalogWidgetActionActivity::class.java)
        .setData(Uri.fromParts("catalog-widget-action", "$id/${entry.thread}/${entry.key}/${entry.at}", null))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun page(key: String) = PendingIntent.getBroadcast(context, id,
        Intent(context, SlidingWidgetProvider::class.java).setAction(CatalogWidgetProvider.PAGE)
            .setData(Uri.fromParts("catalog-widget-page", "$id/$key", null))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("key", key), PendingIntent.FLAG_IMMUTABLE)
    private fun routeIntent(route: String) = PendingIntent.getActivity(context, id,
        Intent(context, MainActivity::class.java).setData(Uri.parse("flowmessage://$route"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    private fun configIntent() = PendingIntent.getActivity(context, id,
        Intent(context, CatalogWidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_IMMUTABLE)
    private fun view(layout: Int) = RemoteViews(context.packageName, layout)
    private fun RemoteViews.shown(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
    private fun RemoteViews.colorIcon(id: Int) = setInt(id, "setColorFilter", palette.icons)
    private fun RemoteViews.label(id: Int, value: String, color: Int, sp: Float) {
        setTextViewText(id, value)
        setTextColor(id, color)
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * config.appearance.textScale.coerceIn(80, 135) / 100)
    }
    private fun RemoteViews.tint(id: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= 31) setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(color))
        else setInt(id, "setBackgroundColor", color)
    }
}
