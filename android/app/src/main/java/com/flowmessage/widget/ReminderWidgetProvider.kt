package com.flowmessage.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.flowmessage.FlowMessageApp
import com.flowmessage.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class ReminderWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NEXT -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    update(context, intArrayOf(id), intent.getStringExtra(REMINDER))
                }
            }
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED -> update(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        update(context, intArrayOf(id))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = WidgetStore(context)
        appWidgetIds.forEach {
            ReminderWidgetOptions.delete(context, it)
            store.remove(it)
        }
        (context.applicationContext as FlowMessageApp).reminderWidgets.watchInstalledWidgets()
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val options = oldWidgetIds.map { ReminderWidgetOptions.read(context, it) }
        oldWidgetIds.forEach { ReminderWidgetOptions.delete(context, it) }
        newWidgetIds.zip(options).forEach { (id, config) -> config.save(context, id) }
        WidgetStore(context).restore(oldWidgetIds, newWidgetIds)
    }

    private fun update(context: Context, ids: IntArray? = null, next: String? = null) {
        val widgets = (context.applicationContext as FlowMessageApp).reminderWidgets
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                widgets.watchInstalledWidgets()
                widgets.refresh(ids ?: widgets.ids(), next)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val NEXT = "com.flowmessage.widget.reminders.NEXT"
        internal const val REMINDER = "reminder"
    }
}

class ReminderWidgetListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        return object : RemoteViewsFactory {
            private var snapshot: ReminderWidgetData? = null

            override fun onCreate() = Unit

            override fun onDataSetChanged() {
                val widgets = (application as FlowMessageApp).reminderWidgets
                snapshot = if (id in widgets.ids()) {
                    val options = ReminderWidgetOptions.read(this@ReminderWidgetListService, id)
                    if (options.mode != ReminderWidgetMode.LIST) null else runBlocking(Dispatchers.IO) {
                        widgets.load(setOf(options)).getValue(options)
                    }
                } else null
            }

            override fun onDestroy() { snapshot = null }
            override fun getCount() = snapshot?.rows?.size ?: 0
            override fun getViewAt(position: Int): RemoteViews? {
                val data = snapshot ?: return null
                val row = data.rows.getOrNull(position) ?: return null
                return ReminderWidgetViews(this@ReminderWidgetListService, id, data).listRow(row)
            }
            override fun getLoadingView() = RemoteViews(packageName, R.layout.widget_reminder_card)
            override fun getViewTypeCount() = 1
            override fun getItemId(position: Int) = position.toLong()
            override fun hasStableIds() = false
        }
    }
}
