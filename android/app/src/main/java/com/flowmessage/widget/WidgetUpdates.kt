package com.flowmessage.widget

import androidx.core.content.ContextCompat
import com.flowmessage.system.AppLocales

import android.appwidget.AppWidgetManager
import android.app.WallpaperManager
import android.content.Context
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.os.Build
import com.flowmessage.FlowMessageApp
import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.ThreadMetadataDao
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.system.PrivacyController
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
internal class WidgetUpdates @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val data: WidgetData,
    private val settings: SettingsRepository,
    private val privacy: PrivacyController,
    private val metadata: ThreadMetadataDao,
    private val tombstones: DeletedTombstoneDao,
    private val scheduled: ScheduledSmsRepository
) {
    private val store = WidgetStore(context)
    private val manager = AppWidgetManager.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var watcher: Job? = null
    private var paletteListener: WallpaperManager.OnColorsChangedListener? = null

    fun kind(id: Int): WidgetKind? = WidgetKind.entries.firstOrNull { id in it.ids(context) }

    @Synchronized
    fun watch() {
        val instances = WidgetKind.gallery.filter { it.provider != null && it.ids(context).isNotEmpty() }
        if (instances.isEmpty()) {
            watcher?.cancel()
            watcher = null
            if (Build.VERSION.SDK_INT >= 31) {
                paletteListener?.let { listener ->
                    runCatching { WallpaperManager.getInstance(context).removeOnColorsChangedListener(listener) }
                }
            }
            paletteListener = null
            if (!anyInstalled(context)) ReminderWidgetChanges.cancel(context)
            return
        }
        ReminderWidgetChanges.watch(context)
        if (watcher?.isActive == true) return
        if (Build.VERSION.SDK_INT >= 31) {
            val listener = WallpaperManager.OnColorsChangedListener { _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) scope.launch {
                    val widgets = WidgetKind.entries.filter { it.provider != null }.flatMap { it.ids(context).toList() }
                        .filter { store.get(it).let { config ->
                            config.design == WidgetDesign.MATERIAL || config.design == null && config.appearance.style == ReminderWidgetStyle.MATERIAL_YOU
                        } }.toSet()
                    refresh(widgets)
                    (context as FlowMessageApp).reminderWidgets.refresh()
                }
            }
            runCatching {
                WallpaperManager.getInstance(context).addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
                paletteListener = listener
            }
        }
        watcher = scope.launch {
            combine(settings.settings, privacy.state, metadata.observeAll(), tombstones.observeAll(),
                scheduled.observeScheduledMessages()) { _, _, _, _, _ -> Unit }.conflate().collect { refresh() }
        }
    }

    suspend fun configure(kind: WidgetKind, id: Int, config: WidgetConfig): Boolean = withContext(Dispatchers.IO) {
        if (id !in kind.ids(context) || config.design == null) return@withContext false
        if (kind == WidgetKind.REMINDERS) {
            return@withContext (context as FlowMessageApp).reminderWidgets.configure(id, config)
        }
        mutex.withLock {
            try {
                val content = data.snapshot(kind, config)
                val views = DesignedWidgetViews.forHost(context, kind, id) { extent ->
                    DesignedWidgetViews(context, kind, config, content, extent, id).render()
                }
                if (id !in kind.ids(context)) return@withLock false
                manager.updateAppWidget(id, views)
                store.put(id, config)
                store.select(id, null)
                watch()
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("FlowWidgets", "Could not configure widget " + id, failure)
                false
            }
        }
    }

    suspend fun refresh(ids: Set<Int>? = null, providerChange: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val instances = WidgetKind.entries.filter { it.provider != null &&
                (!providerChange || it !in setOf(WidgetKind.ACTIONS, WidgetKind.PROFILE)) }.flatMap { kind ->
                kind.ids(context).filter { store.has(it) && (ids == null || it in ids) }.map { id -> kind to id }
            }
            if (instances.isEmpty()) return@withLock
            try {
                val saved = instances.map { store.get(it.second) }
                val configs = instances.mapIndexed { index, (kind, _) -> saved[index].fixedDesign(kind, context) }
                val contents = data.snapshots(instances.mapIndexed { i, item -> item.first to configs[i] })
                val localizedContext = AppLocales.localizedContext(context)
                instances.forEachIndexed { i, (kind, id) ->
                    val config = configs[i]
                    manager.updateAppWidget(id, DesignedWidgetViews.forHost(context, kind, id) { extent ->
                        DesignedWidgetViews(localizedContext, kind, config, contents[i], extent, id).render()
                    })
                    if (saved[i].design == null) store.put(id, config)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("FlowWidgets", "Could not refresh the widgets", failure)
            }
        }
    }

    companion object {
        fun anyInstalled(context: Context) = WidgetKind.entries.any { it.ids(context).isNotEmpty() }
    }
}
