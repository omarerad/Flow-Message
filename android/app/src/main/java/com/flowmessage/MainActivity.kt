package com.flowmessage

import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.compose.runtime.CompositionLocalProvider
import com.flowmessage.system.AppLocales
import com.flowmessage.system.PrivacyController
import com.flowmessage.ui.components.AppPrivacyGate
import com.flowmessage.ui.components.LocalPrivacyController
import com.flowmessage.ui.components.LocalPrivacyState

import com.flowmessage.data.model.activeThemePalette
import com.flowmessage.data.model.effectiveSurfaceStyle
import com.flowmessage.ui.theme.CollectionColors

import com.flowmessage.system.MessageReminderManager
import com.flowmessage.system.MessageReminderReceiver
import com.flowmessage.system.ReminderNotifications

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import com.flowmessage.data.repository.HapticController
import com.flowmessage.ui.components.ProvideInteractionFeedback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.rememberNavController
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.WallpaperRepository
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.LauncherIcon
import com.flowmessage.system.SystemNavigator
import com.flowmessage.system.WallpaperRenderMode
import com.flowmessage.system.WallpaperBlur
import com.flowmessage.system.WallpaperViewport
import com.flowmessage.system.resolveWallpaperRenderMode
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.WallpaperBackground
import com.flowmessage.ui.components.LocalButtonWallpaper
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.navigation.FlowNavGraph
import com.flowmessage.ui.guide.FeatureGuideProgress
import com.flowmessage.ui.guide.LocalFeatureGuide
import com.flowmessage.ui.navigation.Route
import com.flowmessage.ui.screens.onboarding.OnboardingProgress
import com.flowmessage.ui.screens.onboarding.OnboardingScreen
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.ProvideFrostedWallpaper
import com.flowmessage.ui.theme.FlowMessagesTheme
import com.flowmessage.util.StartupProfiler
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.function.Consumer
import javax.inject.Inject
import kotlin.math.abs

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    wallpaperRepository: WallpaperRepository,
    private val smsEventBus: SmsEventBus
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = settingsRepository.getInitialSettings()
    )

    private val wallpaperViewport = MutableStateFlow<WallpaperViewport?>(null)
    private var wallpaperResize: Job? = null

    fun updateWallpaperViewport(size: IntSize, density: Float) {
        if (size.width <= 0 || size.height <= 0) return
        wallpaperResize?.cancel()
        val next = WallpaperViewport(size.width, size.height, density)
        val previous = wallpaperViewport.value
        if (previous == null || size.width / density < 600) {
            wallpaperViewport.value = next
        } else if (previous != next) {
            wallpaperResize = viewModelScope.launch {
                delay(120)
                wallpaperViewport.value = next
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val wallpaperInfo: StateFlow<WallpaperInfo?> = settings
        .map {
            val style = it.effectiveSurfaceStyle
            val enabled = it.wallpaperBackground &&
                (style == SurfaceStyle.MICA || style == SurfaceStyle.BLUR || style == SurfaceStyle.FROSTED_BLUR)
            it.activeCustomWallpaperUri to enabled
        }
        .distinctUntilChanged()
        .combine(wallpaperViewport) { (customUri, enabled), viewport ->
            viewport?.takeIf { enabled }?.let { it to customUri }
        }
        .distinctUntilChanged()
        .flatMapLatest { selection ->
            if (selection == null) flowOf(null) else wallpaperRepository.observeWallpaperChanged(selection.first)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _notificationRouteEvents = MutableSharedFlow<Route>(extraBufferCapacity = 8)
    val notificationRouteEvents = _notificationRouteEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            smsEventBus.events.collect { event ->
                if (event is SmsEvent.NotificationClicked && event.threadId.isNotBlank()) {
                    _notificationRouteEvents.tryEmit(Route.Chat(threadId = event.threadId))
                }
            }
        }
    }
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private companion object {
        const val STATE_INCOMING_INTENT_CONSUMED = "incoming_intent_consumed"
        const val WALLPAPER_SPLASH_LIMIT_MS = 1_250L
    }

    @Inject lateinit var updates: com.flowmessage.update.UpdateManager

    @Inject lateinit var interactionFeedback: HapticController
    @Inject lateinit var reminders: MessageReminderManager
    @Inject lateinit var privacy: PrivacyController
    @Inject lateinit var systemNavigator: SystemNavigator
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) privacy.screenOff()
        }
    }

    private val mainViewModel: MainViewModel by viewModels()
    private val pendingRouteState = mutableStateOf<Route?>(null)
    private val pendingToastState = mutableStateOf<String?>(null)
    private val isCrossWindowBlurEnabledState = mutableStateOf(false)
    private var crossWindowBlurListener: Consumer<Boolean>? = null
    private var wallpaperBeforeRestart by mutableStateOf<WallpaperSnapshot?>(null)

    private data class WallpaperSnapshot(val enabled: Boolean, val info: WallpaperInfo?)

    internal suspend fun restartForWallpaperToggle(saveSetting: suspend () -> Unit) {
        // Keep the outgoing window stable while DataStore publishes the new preference.
        if (wallpaperBeforeRestart != null) return
        wallpaperBeforeRestart = WallpaperSnapshot(
            enabled = mainViewModel.settings.value.wallpaperBackground,
            info = mainViewModel.wallpaperInfo.value
        )
        var restartRequested = false
        try {
            saveSetting()
            if (!isFinishing && !isDestroyed) {
                if (!systemNavigator.smoothRestart(restoreAppearance = true, activity = this)) {
                    intent.putExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, true)
                    recreate()
                }
                restartRequested = true
            }
        } finally {
            if (!restartRequested) wallpaperBeforeRestart = null
        }
    }

    private fun queryCrossWindowBlurEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
        } else {
            false
        }
    }

    private fun registerCrossWindowBlurMonitor() {
        isCrossWindowBlurEnabledState.value = queryCrossWindowBlurEnabled()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && crossWindowBlurListener == null) {
            val listener = Consumer<Boolean> { enabled ->
                isCrossWindowBlurEnabledState.value = enabled
            }
            crossWindowBlurListener = listener
            runCatching {
                windowManager.addCrossWindowBlurEnabledListener(
                    ContextCompat.getMainExecutor(this),
                    listener
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val t0 = android.os.SystemClock.elapsedRealtime()
        StartupProfiler.logStage("main_activity_onCreate_start")
        val isSmoothRestart = intent?.getBooleanExtra(SystemNavigator.EXTRA_SMOOTH_RESTART, false) == true
        val restoreAppearance = intent?.getBooleanExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, false) == true
        val restartToast = intent?.getStringExtra(SystemNavigator.EXTRA_RESTART_TOAST)
        if (!restartToast.isNullOrBlank()) {
            pendingToastState.value = restartToast
        }
        val initialStartDestination: Route = if (restoreAppearance) {
            Route.SettingsAppearance
        } else {
            Route.Home
        }

        val splashScreen = installSplashScreen()

        registerCrossWindowBlurMonitor()
        val initialDark = applySynchronousWindowSetupFromMirrorPrefs()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 33) {
            // AppCompat has loaded its saved override by this point.
            AppLocales.reconcilePreference(this) {
                (application as FlowMessageApp).settingsRepository.getInitialSettings().appLanguage
            }
        }
        val onboarding = OnboardingProgress.open(this)
        val app = application as FlowMessageApp
        val initialSettings = app.settingsRepository.getInitialSettings()
        var wallpaperStarting by mutableStateOf(
            onboarding == null && initialSettings.wallpaperBackground &&
                WallpaperBlur.forStyle(initialSettings.effectiveSurfaceStyle) != null
        )
        splashScreen.setKeepOnScreenCondition {
            wallpaperStarting && android.os.SystemClock.elapsedRealtime() - t0 < WALLPAPER_SPLASH_LIMIT_MS
        }
        fullyDrawnReporter.addOnReportDrawnListener { StartupProfiler.logStage("fully_drawn_reported") }
        if (initialStartDestination == Route.Home && onboarding == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                app.smsRepository.warmUpConversationSummaries()
            }
        }

        if (isSmoothRestart && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.smooth_restart_enter,
                R.anim.smooth_restart_exit
            )
        }

        enableEdgeToEdge(
            statusBarStyle = if (initialDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
            navigationBarStyle = if (initialDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        )

        if (savedInstanceState?.getBoolean(STATE_INCOMING_INTENT_CONSUMED) != true) {
            handleIncomingIntent(intent)
        }

        lifecycleScope.launch {
            mainViewModel.settings.map { it.resolvedLauncherIcon to it.launcherName }
                .distinctUntilChanged().collect { (icon, name) ->
                    LauncherIcon.apply(applicationContext, icon, name)
                    app.appShortcuts.refreshLauncher()
                }
        }

        ContextCompat.registerReceiver(this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            var showOnboarding by remember { mutableStateOf(onboarding != null) }
            var finishingOnboarding by remember { mutableStateOf(false) }
            val savedSettings by mainViewModel.settings.collectAsStateWithLifecycle()
            val wallpaperSnapshot = wallpaperBeforeRestart
            val settings = if (wallpaperSnapshot == null) savedSettings
                else savedSettings.copy(wallpaperBackground = wallpaperSnapshot.enabled)
            val protection by privacy.state.collectAsStateWithLifecycle()
            val loadedWallpaper by mainViewModel.wallpaperInfo.collectAsStateWithLifecycle()
            val renderedWallpaper = if (wallpaperSnapshot == null) loadedWallpaper else wallpaperSnapshot.info
            val wallpaperInfo = renderedWallpaper?.takeUnless {
                it.isCustomWallpaper && settings.activeCustomWallpaperUri.isNullOrBlank()
            }
            val isCrossWindowBlurEnabled by isCrossWindowBlurEnabledState
            val pendingRoute by pendingRouteState
            val pendingToast by pendingToastState

            LaunchedEffect(
                protection.ready, protection.unavailable, protection.appEnabled,
                protection.appLocked, protection.hasLockedChats, protection.options
            ) {
                val hideRecents = !protection.ready || protection.unavailable ||
                    (protection.appEnabled || protection.hasLockedChats ||
                        protection.options.privatePagesLocked) &&
                    protection.options.hideRecents
                val secure = !protection.ready || protection.unavailable || protection.appLocked ||
                    protection.options.blockScreenshots || (Build.VERSION.SDK_INT < 33 && hideRecents)
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hideRecents)
            }

            LaunchedEffect(
                showOnboarding,
                settings.themeMode,
                settings.effectiveSurfaceStyle,
                settings.activeThemePalette,
                settings.retroThemeId,
                settings.materialYouEnabled,
                settings.wallpaperBackground,
                settings.activeCustomWallpaperUri,
                wallpaperInfo?.uri,
                isCrossWindowBlurEnabled
            ) {
                if (showOnboarding) return@LaunchedEffect
                applyDynamicWindowFlags(
                    settings = settings,
                    hasWallpaperBitmap = (wallpaperInfo?.hasBitmap == true && !wallpaperInfo.uri.isNullOrBlank()) ||
                        !settings.activeCustomWallpaperUri.isNullOrBlank(),
                    isCrossWindowBlurEnabled = isCrossWindowBlurEnabled
                )
            }

            val configuration = LocalConfiguration.current
            val localizedResources = remember(configuration) { AppLocales.localizedContext(this).resources }
            val layoutDirection = if (localizedResources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) {
                androidx.compose.ui.unit.LayoutDirection.Rtl
            } else {
                androidx.compose.ui.unit.LayoutDirection.Ltr
            }
            CompositionLocalProvider(
                LocalResources provides localizedResources,
                LocalConfiguration provides localizedResources.configuration,
                LocalLayoutDirection provides layoutDirection
            ) {
                ProvideInteractionFeedback(interactionFeedback) {
                    RootApp(
                        settings = settings,
                        wallpaperInfo = wallpaperInfo,
                        isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
                        wallpaperStarting = wallpaperStarting,
                        onWallpaperReady = { wallpaperStarting = false },
                        startDestination = initialStartDestination,
                        isSmoothRestart = isSmoothRestart,
                        pendingRoute = pendingRoute,
                        onConsumePendingRoute = { pendingRouteState.value = null },
                        pendingToast = pendingToast,
                        onConsumePendingToast = { pendingToastState.value = null },
                        viewModel = mainViewModel,
                        updates = updates,
                        privacy = privacy,
                        onboarding = if (showOnboarding && onboarding != null) {
                            {
                                OnboardingScreen(this, onboarding, app.smsRepository, systemNavigator) { dark, skipped ->
                                    if (!finishingOnboarding) {
                                        finishingOnboarding = true
                                        lifecycleScope.launch {
                                            if (dark != null) {
                                                app.settingsRepository.updateSettings {
                                                    it.copy(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                                                }
                                            }
                                            onboarding.complete(skipped)
                                            showOnboarding = false
                                        }
                                        lifecycleScope.launch(Dispatchers.IO) { app.smsRepository.warmUpConversationSummaries() }
                                    }
                                }
                            }
                        } else null,
                        onExitLocked = { moveTaskToBack(true) }
                    )
                }
            }
        }
        StartupProfiler.logStage("main_activity_onCreate_end", android.os.SystemClock.elapsedRealtime() - t0)
        window.decorView.post {
            StartupProfiler.logFirstActivityFrameIfNeeded()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // The navigation stack already includes any route that consumed this intent.
        outState.putBoolean(STATE_INCOMING_INTENT_CONSUMED, pendingRouteState.value == null)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        privacy.foreground()
        super.onResume()
        (application as FlowMessageApp).deviceContactProfile.updatePermission()
        updates.foreground()
        lifecycleScope.launch(Dispatchers.IO) {
            (application as FlowMessageApp).smsRepository.refreshDefaultSmsStatus()
        }
        interactionFeedback.attach(window.decorView)
        lifecycleScope.launch {
            try {
                reminders.restorePending()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.util.Log.w("MessageReminders", "Could not restore pending reminders")
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        (application as FlowMessageApp).deviceContactProfile.updatePermission()
    }

    override fun onPause() {
        interactionFeedback.detach(window.decorView)
        super.onPause()
    }

    override fun onStart() {
        privacy.foreground()
        super.onStart()
    }

    override fun onStop() {
        if (!isChangingConfigurations) privacy.background()
        super.onStop()
    }

    override fun onUserLeaveHint() {
        privacy.background()
        super.onUserLeaveHint()
    }

    override fun onDestroy() {
        unregisterReceiver(screenOffReceiver)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            crossWindowBlurListener?.let { listener ->
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
            crossWindowBlurListener = null
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun applySynchronousWindowSetupFromMirrorPrefs(): Boolean {
        val prefs = getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
        val savedTheme = prefs.getString(SettingsDataStore.KEY_THEME_MODE, null)
        val isSystemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val isDark = when (savedTheme) {
            "dark", "pitch-black", "midnight-blue", "charcoal" -> true
            "light", "warm-cream", "soft-gray", "soft-sage" -> false
            else -> isSystemDark
        }

        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )

        val bgHex = com.flowmessage.data.model.ThemeMode.fromId(savedTheme).let { resolved ->
            if (savedTheme != null) resolved.bgHex
            else if (isDark) "#0F172A" else "#F8F9FC"
        }

        val savedStyle = SurfaceStyle.fromId(prefs.getString(SettingsDataStore.KEY_STYLE, "solid"))
        val wallpaperEnabled = prefs.getBoolean(SettingsDataStore.KEY_WALLPAPER_ENABLED, false)
        val hasMirroredBitmap = prefs.getBoolean(SettingsDataStore.KEY_WALLPAPER_HAS_BITMAP, false) ||
            prefs.getBoolean(SettingsDataStore.KEY_CUSTOM_WALLPAPER_SET, false)
        val supportsWallpaper = WallpaperBlur.forStyle(savedStyle) != null
        applyWallpaperWindowAttributes(
            isWallpaperActive = wallpaperEnabled && supportsWallpaper,
            style = savedStyle,
            fallbackBgHex = bgHex,
            hasWallpaperBitmap = hasMirroredBitmap,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabledState.value
        )

        return isDark
    }

    private fun applyDynamicWindowFlags(
        settings: AppSettings,
        hasWallpaperBitmap: Boolean,
        isCrossWindowBlurEnabled: Boolean
    ) {
        val style = settings.effectiveSurfaceStyle
        val palette = settings.activeThemePalette
        val isDark = if (style == SurfaceStyle.RETRO) {
            com.flowmessage.ui.theme.RetroThemes.fromId(settings.retroThemeId).isDark
        } else {
            palette?.let { CollectionColors(it).isDark } ?: settings.themeMode.isDark
        }
        enableEdgeToEdge(
            statusBarStyle = if (isDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
            navigationBarStyle = if (isDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        )
        val supportsWallpaper = style == SurfaceStyle.BLUR || style == SurfaceStyle.MICA || style == SurfaceStyle.FROSTED_BLUR
        applyWallpaperWindowAttributes(
            isWallpaperActive = settings.wallpaperBackground && supportsWallpaper,
            style = style,
            fallbackBgHex = palette?.colors?.get(com.flowmessage.data.model.ThemeColor.BACKGROUND)
                ?: palette?.base?.bgHex ?: settings.themeMode.bgHex,
            hasWallpaperBitmap = hasWallpaperBitmap,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled
        )
    }

    private fun applyWallpaperWindowAttributes(
        isWallpaperActive: Boolean,
        style: SurfaceStyle,
        fallbackBgHex: String,
        hasWallpaperBitmap: Boolean,
        isCrossWindowBlurEnabled: Boolean
    ) {
        val renderMode = resolveWallpaperRenderMode(
            isWallpaperActive = isWallpaperActive,
            hasBitmap = hasWallpaperBitmap,
            sdkInt = Build.VERSION.SDK_INT,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled
        )
        val showWallpaper = renderMode.usesSystemWallpaper
        if (showWallpaper) {
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        } else {
            val colorInt = runCatching { AndroidColor.parseColor(fallbackBgHex) }
                .getOrDefault(AndroidColor.BLACK)
            window.setBackgroundDrawable(ColorDrawable(colorInt))
        }

        window.attributes = window.attributes.apply {
            // Keep the system surface attached behind custom images. Some wallpaper
            // engines stop drawing when this flag is dropped during a source switch.
            flags = if (isWallpaperActive) flags or WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                else flags and WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER.inv()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && renderMode == WallpaperRenderMode.WINDOW_CROSS_BLUR) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                val blurRadiusDp = WallpaperBlur.forStyle(style)?.radiusDp ?: 36f
                blurBehindRadius = (blurRadiusDp * resources.displayMetrics.density).toInt().coerceAtLeast(1)
            } else {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) blurBehindRadius = 0
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.action == com.flowmessage.system.NEW_MESSAGE_SHORTCUT_ACTION) {
            pendingRouteState.value = Route.Compose(fromLauncherShortcut = true)
            return
        }
        if (intent.action == com.flowmessage.system.OPEN_CONVERSATION_SHORTCUT_ACTION) {
            val uri = intent.data
            val thread = uri?.takeIf { it.scheme == "flowmessage" && it.authority == "shortcut" }
                ?.pathSegments?.singleOrNull()?.takeIf { it.toLongOrNull()?.let { id -> id > 0 } == true }
            pendingRouteState.value = if (thread == null) Route.Home else Route.Chat(thread, fromLauncherShortcut = true)
            return
        }

        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: return
            val shortcut = intent.getStringExtra(Intent.EXTRA_SHORTCUT_ID)
            lifecycleScope.launch {
                val recipient = withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT < 30 || shortcut == null ||
                        !NotificationHelper.isDefaultSmsApp(this@MainActivity)) return@withContext null
                    val saved = runCatching {
                        getSystemService(android.content.pm.ShortcutManager::class.java)
                            .dynamicShortcuts.firstOrNull { it.id == shortcut }
                    }.getOrNull()
                    val thread = saved?.intent?.data?.lastPathSegment
                    val canOpen = thread != null && (application as FlowMessageApp).appShortcuts.canOpen(thread)
                    saved?.intent?.getStringExtra("shareRecipient")?.takeIf { canOpen }
                }
                pendingRouteState.value = Route.Compose(prefillText = text, prefillRecipient = recipient)
            }
            return
        }

        if (intent.action == ReminderNotifications.OPEN) {
            val id = intent.getStringExtra(MessageReminderReceiver.ID) ?: return
            lifecycleScope.launch {
                var reminderId: String? = null
                val chat = try {
                    reminders.get(id)?.let {
                        reminderId = it.id
                        reminders.originalRoute(it)
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                pendingRouteState.value = chat ?: Route.Reminders(detailsId = reminderId)
            }
            return
        }

        val threadIdExtra = intent.getStringExtra("threadId")?.trim()
        if (!threadIdExtra.isNullOrEmpty()) {
            dismissConversationNotification(threadIdExtra)
            pendingRouteState.value = Route.Chat(threadId = threadIdExtra)
            return
        }

        if (intent.getBooleanExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, false)) {
            pendingRouteState.value = Route.SettingsAppearance
            return
        }

        val dataUri = intent.data ?: return
        val scheme = dataUri.scheme?.lowercase().orEmpty()

        when (scheme) {
            "flowmessage", "hyper-messages" -> {
                val route = parseAppDeepLink(dataUri)
                if (route != null) {
                    // Older launcher pins used a bare ACTION_VIEW chat URI.
                    pendingRouteState.value = if (intent.action == Intent.ACTION_VIEW && route is Route.Chat &&
                        dataUri.query == null && route.threadId.toLongOrNull() != null
                    ) route.copy(fromLauncherShortcut = true) else route
                }
            }
            "sms", "smsto", "mms", "mmsto" -> {
                val rawPart = dataUri.encodedSchemeSpecificPart.orEmpty()
                val recipientPart = rawPart.substringBefore("?").let(Uri::decode).trim()
                val queryBody = runCatching {
                    val q = rawPart.substringAfter("?", "")
                    if (q.isNotBlank()) {
                        Uri.parse("https://placeholder.local?$q").getQueryParameter("body")
                    } else {
                        null
                    }
                }.getOrNull()
                val extraBody = intent.getStringExtra("sms_body")
                    ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: queryBody

                pendingRouteState.value = Route.Compose(
                    prefillText = extraBody?.takeIf { it.isNotBlank() },
                    prefillRecipient = recipientPart.takeIf { it.isNotBlank() }
                )
            }
        }
    }

    private fun parseAppDeepLink(uri: Uri): Route? {
        val host = uri.host?.lowercase().orEmpty()
        val pathSegments = uri.pathSegments.orEmpty()

        return when (host) {
            "chat" -> {
                val threadId = pathSegments.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
                val messageId = uri.getQueryParameter("widgetMessage")
                val messageTime = uri.getQueryParameter("widgetTime")?.toLongOrNull()
                Route.Chat(threadId = threadId, focusMessageId = messageId, focusMessageTime = messageTime)
            }
            "home" -> Route.Home
            "archived" -> Route.Archived
            "compose" -> {
                val text = uri.getQueryParameter("text") ?: uri.getQueryParameter("body")
                val recipient = uri.getQueryParameter("recipient") ?: uri.getQueryParameter("address")
                Route.Compose(prefillText = text, prefillRecipient = recipient)
            }
            "scheduled" -> Route.Scheduled
            "reminders" -> Route.Reminders()
            "notes" -> {
                val noteId = pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
                if (noteId != null) Route.NoteEditor(noteId = noteId) else Route.NotesList
            }
            "search" -> Route.WidgetSearch
            "profile", "settings" -> Route.SettingsHome
            else -> null
        }
    }

    private fun dismissConversationNotification(threadId: String) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val convoTag = "conversation_$threadId"
            val convoId = NotificationHelper.BASE_NOTIFICATION_ID + (abs(threadId.hashCode()) % 10_000)
            nm.cancel(convoTag, convoId)
            nm.cancel(threadId.hashCode())
            NotificationHelper.updateGroupSummary(this, nm)
        }
    }
}

@Composable
fun RootApp(
    settings: AppSettings,
    wallpaperInfo: WallpaperInfo?,
    isCrossWindowBlurEnabled: Boolean = false,
    wallpaperStarting: Boolean = false,
    onWallpaperReady: () -> Unit = {},
    startDestination: Route = Route.Home,
    isSmoothRestart: Boolean = false,
    pendingRoute: Route?,
    onConsumePendingRoute: () -> Unit,
    pendingToast: String? = null,
    onConsumePendingToast: () -> Unit = {},
    viewModel: MainViewModel,
    updates: com.flowmessage.update.UpdateManager,
    privacy: PrivacyController,
    onboarding: (@Composable () -> Unit)? = null,
    onExitLocked: () -> Unit
) {
    val navController = rememberNavController()
    val toastState = rememberToastState()
    val protection by privacy.state.collectAsStateWithLifecycle()
    val locked = !protection.ready || protection.unavailable || protection.appLocked
    var deferredNotificationRoute by remember { mutableStateOf<Route?>(null) }

    LaunchedEffect(pendingToast, locked) {
        if (locked) return@LaunchedEffect
        val msg = pendingToast ?: return@LaunchedEffect
        toastState.show(msg, ToastType.SUCCESS)
        onConsumePendingToast()
    }

    LaunchedEffect(viewModel) {
        viewModel.notificationRouteEvents.collect { route ->
            deferredNotificationRoute = route
        }
    }

    FlowMessagesTheme(
        settings = settings,
        wallpaperInfo = wallpaperInfo,
        isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
        animateThemeColors = !wallpaperStarting
    ) {
        if (!locked && onboarding != null) {
            onboarding()
            return@FlowMessagesTheme
        }
        val guideContext = androidx.compose.ui.platform.LocalContext.current
        val featureGuide = remember(guideContext, onboarding == null) {
            FeatureGuideProgress(OnboardingProgress.preferences(guideContext))
        }
        val motion = LocalMotionConfig.current
        var revealed by remember { mutableStateOf(!isSmoothRestart) }
        LaunchedEffect(Unit) { revealed = true }
        val rootAlpha by animateFloatAsState(
            targetValue = if (revealed || !motion.allowsEffects) 1f else 0f,
            animationSpec = motion.defaultEffects(),
            label = "smoothRestartAlpha"
        )
        ProvideFrostedWallpaper(wallpaperInfo) { wallpaperBounds ->
            var wallpaperSize by remember { mutableStateOf(IntSize.Zero) }
            val wallpaperDensity = LocalDensity.current.density
            LaunchedEffect(wallpaperSize, wallpaperDensity) {
                viewModel.updateWallpaperViewport(wallpaperSize, wallpaperDensity)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(wallpaperBounds)
                    .graphicsLayer { alpha = if (locked) 1f else rootAlpha }
            ) {
                val buttonWallpaper = if (com.flowmessage.ui.theme.LocalGlassTier.current == com.flowmessage.ui.theme.GlassTier.REFRACTION &&
                    com.flowmessage.ui.theme.LocalLiquidGlassStyle.current == com.flowmessage.data.model.LiquidGlassStyle.CLEAR
                ) rememberLayerBackdrop() else null
                WallpaperBackground(
                    wallpaperInfo,
                    Modifier.onSizeChanged { wallpaperSize = it }
                        .then(if (buttonWallpaper != null) Modifier.layerBackdrop(buttonWallpaper) else Modifier),
                    animateTint = !wallpaperStarting,
                    onReady = onWallpaperReady.takeIf { wallpaperStarting }
                )

                CompositionLocalProvider(
                    LocalButtonWallpaper provides buttonWallpaper,
                    LocalPrivacyController provides privacy,
                    LocalPrivacyState provides protection,
                    LocalFeatureGuide provides featureGuide
                ) {
                    if (locked) {
                        AppPrivacyGate(protection, privacy, onExitLocked)
                    } else {
                        FlowNavGraph(
                            navController = navController,
                            updates = updates,
                            onShowToast = { msg, type -> toastState.show(msg, type) },
                            modifier = Modifier.fillMaxSize(),
                            startDestination = startDestination,
                            pendingRoute = pendingRoute,
                            onConsumePendingRoute = onConsumePendingRoute,
                            notificationRoute = deferredNotificationRoute,
                            onConsumeNotificationRoute = { deferredNotificationRoute = null }
                        )
                        ToastHost(toastState = toastState)
                    }
                }
            }
        }
    }
}
