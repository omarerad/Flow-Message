package com.flowmessage.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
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

abstract class CatalogWidgetProvider : AppWidgetProvider() {
    internal val kind: WidgetKind get() = WidgetKind.entries.first { it.provider == javaClass }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PAGE) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (id in kind.ids(context)) {
                WidgetStore(context).select(id, intent.getStringExtra("key"))
                update(context, intArrayOf(id))
            }
        } else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = update(context, appWidgetIds)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, intArrayOf(id))

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = WidgetStore(context)
        appWidgetIds.forEach {
            store.select(it, null)
            store.remove(it)
        }
        (context.applicationContext as FlowMessageApp).catalogWidgets.watch()
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        WidgetStore(context).restore(oldWidgetIds, newWidgetIds)
    }

    private fun update(context: Context, ids: IntArray) {
        val pending = goAsync()
        val widgets = (context.applicationContext as FlowMessageApp).catalogWidgets
        CoroutineScope(Dispatchers.IO).launch {
            try {
                widgets.watch()
                widgets.refresh(ids.toSet())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val PAGE = "com.flowmessage.widget.PAGE"
    }
}

class ProfileWidgetProvider : CatalogWidgetProvider()
class SlidingWidgetProvider : CatalogWidgetProvider()
class FavoritesWidgetProvider : CatalogWidgetProvider()
class ConversationWidgetProvider : CatalogWidgetProvider()
class InboxWidgetProvider : CatalogWidgetProvider()
class ActionsWidgetProvider : CatalogWidgetProvider()
class CounterWidgetProvider : CatalogWidgetProvider()
class PinnedWidgetProvider : CatalogWidgetProvider()
class ContactWidgetProvider : CatalogWidgetProvider()
class SavedWidgetProvider : CatalogWidgetProvider()
class MediaWidgetProvider : CatalogWidgetProvider()
class DraftsWidgetProvider : CatalogWidgetProvider()
class ScheduledWidgetProvider : CatalogWidgetProvider()

class CatalogWidgetCollection : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        return object : RemoteViewsFactory {
            private var rows: List<WidgetEntry> = emptyList()
            private var views: CatalogWidgetViews? = null
            override fun onCreate() = Unit
            override fun onDataSetChanged() {
                val app = application as FlowMessageApp
                val kind = app.catalogWidgets.kind(id)?.takeIf { it.isCollection } ?: return
                val config = WidgetStore(this@CatalogWidgetCollection).get(id)
                val content = runCatching { runBlocking(Dispatchers.IO) {
                    app.catalogWidgets.data.snapshot(kind, config)
                } }.getOrDefault(WidgetContent())
                rows = content.rows
                views = CatalogWidgetViews(this@CatalogWidgetCollection, kind, config, content,
                    WidgetExtent.from(this@CatalogWidgetCollection, id, kind), id)
            }
            override fun onDestroy() { rows = emptyList(); views = null }
            override fun getCount() = rows.size
            override fun getViewAt(position: Int) = rows.getOrNull(position)?.let { views?.listItem(it) }
            override fun getLoadingView() = RemoteViews(packageName, R.layout.widget_catalog_card)
            override fun getViewTypeCount() = 1
            override fun getItemId(position: Int) = position.toLong()
            override fun hasStableIds() = false
        }
    }
}

class WidgetPinResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val kind = WidgetKind.entries.firstOrNull { it.name == intent.getStringExtra("kind") } ?: return
        if (id !in kind.ids(context)) return
        val store = WidgetStore(context)
        val config = store.decode(intent.getStringExtra("configuration")) ?: return
        if (store.has(id)) return
        val app = context.applicationContext as FlowMessageApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!app.catalogWidgets.configure(kind, id, config)) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(context, "Could not configure widget. Touch and hold it to reconfigure.",
                            android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class WidgetEnvironmentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }
        val app = context.applicationContext as FlowMessageApp
        if (!WidgetUpdates.anyInstalled(context)) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.catalogWidgets.watch()
                app.catalogWidgets.refresh()
                app.reminderWidgets.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
