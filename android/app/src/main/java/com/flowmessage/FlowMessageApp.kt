package com.flowmessage

import androidx.core.view.doOnPreDraw
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.impl.AutoBackupScheduler
import dagger.Lazy
import com.flowmessage.system.AppLocales
import com.flowmessage.system.AppShortcutManager
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.OtpCleanupWorker
import com.flowmessage.system.SmsForegroundState
import com.flowmessage.system.SystemBlocklist
import com.flowmessage.ui.screens.settings.DeviceContactProfileStore
import com.flowmessage.util.StartupProfiler
import com.flowmessage.widget.ReminderWidgets
import com.flowmessage.widget.WidgetKind
import com.flowmessage.widget.WidgetUpdates
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltAndroidApp
class FlowMessageApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var smsRepositoryProvider: Lazy<SmsRepository>
    val smsRepository: SmsRepository get() = smsRepositoryProvider.get()

    @Inject lateinit var settingsRepositoryProvider: Lazy<SettingsRepository>
    val settingsRepository: SettingsRepository get() = settingsRepositoryProvider.get()
    @Inject internal lateinit var reminderWidgetsProvider: Lazy<ReminderWidgets>
    internal val reminderWidgets: ReminderWidgets get() = reminderWidgetsProvider.get()
    @Inject internal lateinit var catalogWidgetsProvider: Lazy<WidgetUpdates>
    internal val catalogWidgets: WidgetUpdates get() = catalogWidgetsProvider.get()
    @Inject internal lateinit var appShortcutsProvider: Lazy<AppShortcutManager>
    internal val appShortcuts: AppShortcutManager get() = appShortcutsProvider.get()
    @Inject internal lateinit var systemBlocklistProvider: Lazy<SystemBlocklist>

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Inject lateinit var voiceProvider: Lazy<com.flowmessage.voice.VoicePacks>

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::voiceProvider.isInitialized && (level in 10..15 || level >= 40)) applicationScope.launch {
            if (settingsRepository.getSettings().offlineVoice != null)
                voiceProvider.get().engine.trim()
        }
    }
    internal val deviceContactProfile by lazy { DeviceContactProfileStore(this, applicationScope) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun attachBaseContext(base: Context?) {
        StartupProfiler.markProcessStart()
        super.attachBaseContext(base)
        StartupProfiler.logStage("attachBaseContext")
    }

    override fun onCreate() {
        val t0 = SystemClock.elapsedRealtime()
        super.onCreate()
        val hiltMs = SystemClock.elapsedRealtime() - t0
        applicationScope.launch { com.flowmessage.ui.theme.FontRegistry.warmFonts(this@FlowMessageApp) }
        applicationScope.launch { appShortcuts.start(applicationScope) }
        applicationScope.launch {
            if (settingsRepositoryProvider.get().getSettings().offlineVoice != null)
                voiceProvider.get().validateSelection()
        }
        StartupProfiler.logStage("app_hilt_super_onCreate", hiltMs)
        if (Build.VERSION.SDK_INT >= 33) {
            AppLocales.reconcilePreference(this) { settingsRepository.getInitialSettings().appLanguage }
        }
        applicationScope.launch {
            if (ReminderWidgets.installedIds(this@FlowMessageApp).isNotEmpty()) {
                reminderWidgets.watchInstalledWidgets()
            }
            if (WidgetKind.entries.any { it.provider != null && it.ids(this@FlowMessageApp).isNotEmpty() }) {
                catalogWidgets.watch()
            }
        }
        applicationScope.launch {
            AutoBackupScheduler.sync(this@FlowMessageApp, settingsRepository.getSettings().autoBackup)
        }
        applicationScope.launch {
            settingsRepository.settings.map { it.otpRetention }.distinctUntilChanged().collect { retention ->
                OtpCleanupWorker.schedule(this@FlowMessageApp, retention)
            }
        }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var startedCount = 0

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

            override fun onActivityStarted(activity: Activity) {
                startedCount++
                SmsForegroundState.isAppInForeground = startedCount > 0
                if (startedCount == 1 && activity is MainActivity) {
                    appShortcuts.refreshLauncher()
                    applicationScope.launch {
                        AutoBackupScheduler.onAppLaunch(this@FlowMessageApp, settingsRepository.getSettings().autoBackup)
                    }
                }
            }

            private var firstWindow = true

            override fun onActivityResumed(activity: Activity) {
                if (firstWindow && activity is MainActivity) {
                    firstWindow = false
                    activity.window.decorView.doOnPreDraw { view ->
                        view.post {
                            applicationScope.launch {
                                val id = settingsRepository.getSettings().offlineVoice ?: return@launch
                                val packs = voiceProvider.get()
                                packs.awaitCatalog()
                                if (SmsForegroundState.isAppInForeground) packs.prewarm(id)
                            }
                        }
                    }
                }
                SmsForegroundState.isAppInForeground = true
            }

            override fun onActivityPaused(activity: Activity) {}

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
                SmsForegroundState.isAppInForeground = startedCount > 0
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applicationScope.launch {
            if (NotificationHelper.isDefaultSmsApp(this@FlowMessageApp)) {
                NotificationHelper.createNotificationChannels(this@FlowMessageApp)
            }
        }
        applicationScope.launch {
            if (WidgetUpdates.anyInstalled(this@FlowMessageApp)) {
                catalogWidgets.refresh()
                reminderWidgets.refresh()
            }
        }
    }
}
