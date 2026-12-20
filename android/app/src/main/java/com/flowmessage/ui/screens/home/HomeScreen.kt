package com.flowmessage.ui.screens.home

import com.flowmessage.ui.guide.CoachMark
import com.flowmessage.ui.guide.CoachTargets
import com.flowmessage.ui.guide.GuideSkipButton
import com.flowmessage.ui.guide.GuideStep
import com.flowmessage.ui.guide.GuideTarget
import com.flowmessage.ui.guide.LocalFeatureGuide
import com.flowmessage.ui.guide.copyForCoach
import androidx.compose.ui.zIndex

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import com.flowmessage.R
import com.flowmessage.ui.screens.settings.BlockingSheet
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.ui.components.LocalPrivacyController
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.components.PrivacyPinModal

import com.flowmessage.ui.theme.rememberLoadingPulse
import com.flowmessage.ui.theme.rememberMotionPullToRefreshState
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.withResumed
import com.flowmessage.ui.screens.onboarding.OnboardingProgress
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Update
import androidx.core.app.NotificationManagerCompat
import com.flowmessage.system.NotificationHelper
import androidx.compose.material3.ExperimentalMaterial3Api
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import com.flowmessage.ui.navigation.LocalAdaptivePaneBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.system.HyperOsPermissionHelper
import com.flowmessage.ui.screens.onboarding.hasBackgroundAccess
import com.flowmessage.ui.screens.onboarding.hasRuntimePermission
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.InboxMessageMatch
import com.flowmessage.data.model.HomeHeaderLayout
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.data.model.OtpMessage
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.CollapsibleHomeHeader
import com.flowmessage.ui.components.HOME_TIMELINE_BACKDROP
import com.flowmessage.ui.components.HomeHeaderGlassFadeHeight
import com.flowmessage.ui.components.fadeTimelineUnderAdaptiveGlass
import com.flowmessage.ui.components.homeHeaderGlassStrength
import com.flowmessage.ui.components.headerHazeSource
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ContextMenuPopup
import com.flowmessage.ui.components.ConversationRow
import com.flowmessage.ui.components.ConversationSkeleton
import com.flowmessage.ui.components.EXPANDED_COLLAPSE_DISTANCE
import com.flowmessage.ui.components.HEADER_COLLAPSED_HEIGHT
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.OverflowMenuPopup
import com.flowmessage.ui.components.REGULAR_COLLAPSE_DISTANCE
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.LocalButtonWallpaper
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import androidx.compose.ui.semantics.Role
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberHomeHeaderCollapseProgress
import com.flowmessage.ui.components.softTopClipFade
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MaxListItemExitDurationMillis
import com.flowmessage.ui.theme.contentEnter
import com.flowmessage.ui.theme.contentExit
import com.flowmessage.ui.theme.expandEnter
import com.flowmessage.ui.theme.expandExit
import com.flowmessage.ui.theme.removableListItem
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.clearLiquidGlassFaceTint
import com.flowmessage.ui.theme.accentForeground
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.RecipientUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class HomeConfirmDialogState(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val icon: ConfirmIconType = ConfirmIconType.TRASH,
    val isDestructive: Boolean = true,
    val onConfirm: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onOpenChat: (threadId: String) -> Unit,
    onOpenOtpMessage: (OtpMessage) -> Unit,
    onOpenCompose: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenArchived: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenSettings: () -> Unit,
    availableUpdateVersion: String? = null,
    onOpenUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onOpenPrivacy: (String) -> Unit = {},
    onShowToast: (String, ToastType) -> Unit,
    requestSearch: Boolean = false,
    onSearchRequested: () -> Unit = {},
    activeThreadId: String? = null,
    keepSearchOpenOnResult: Boolean = false,
    onOpenSearchMessage: ((String, InboxMessageMatch) -> Unit)? = null,
    guideActive: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val guide = LocalFeatureGuide.current
    val guideStep = guide?.step?.takeIf { guideActive }
    val guideTargets = remember { CoachTargets() }
    var exploringTabs by remember { mutableStateOf(false) }
    val privacy = LocalPrivacyState.current
    val privacyController = LocalPrivacyController.current
    var confirmRemoveLock by remember { mutableStateOf<Conversation?>(null) }
    var authenticateRemoveLock by remember { mutableStateOf<Conversation?>(null) }
    val searchKeyboardVisible = WindowInsets.isImeVisible ||
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    com.flowmessage.util.StartupProfiler.logFirstComposeIfNeeded()
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.activity.compose.ReportDrawnWhen { uiState.isReady }
    LaunchedEffect(uiState.isReady, uiState.conversations.size) {
        if (uiState.isReady && uiState.conversations.isNotEmpty()) {
            com.flowmessage.util.StartupProfiler.logListPopulatedIfNeeded(uiState.conversations.size)
            view.post {
                com.flowmessage.util.StartupProfiler.logCleanFrameIfNeeded()
                android.view.Choreographer.getInstance().postFrameCallback {
                    com.flowmessage.util.StartupProfiler.logInteractiveIfNeeded(uiState.conversations.size)
                }
            }
        }
    }
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var homeTop by remember { mutableStateOf(0f) }
    var launcherTop by remember { mutableStateOf<Float?>(null) }
    var searchOrigin by remember { mutableStateOf<Float?>(null) }
    val searchTransition = updateTransition(searchActive, label = "homeSearch")
    val searchProgress = searchTransition.animateFloat(
        transitionSpec = {
            if (motion.allowsMovement) tween(if (targetState) 290 else 240, easing = FastOutSlowInEasing)
            else motion.effects(210)
        },
        label = "searchTravel"
    ) { active -> if (active) 1f else 0f }
    val searchShowing = searchTransition.currentState || searchTransition.targetState
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val currentLocale by rememberUpdatedState(locale)
    var showTabsModal by remember { mutableStateOf(false) }

    val activity = LocalActivity.current
    var setupRevision by remember { mutableIntStateOf(0) }
    val hasSmsReadPermission = remember(context, setupRevision, uiState.isDefaultSms) {
        hasRuntimePermission(context, Manifest.permission.READ_SMS)
    }
    val isDefaultSms = remember(context, setupRevision, uiState.isDefaultSms) {
        NotificationHelper.isDefaultSmsApp(context)
    }
    val systemNotificationsEnabled = remember(context, setupRevision, isDefaultSms) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val hasPostNotificationPermission = remember(context, setupRevision, isDefaultSms) {
        NotificationHelper.hasPostPermission(context)
    }
    val needsBackgroundAccess = remember(context, setupRevision) { !hasBackgroundAccess(context) }
    val needsHyperOsReview = remember(context, setupRevision) { HyperOsPermissionHelper.needsReview(context) }
    val needsContacts = remember(context, setupRevision, isDefaultSms) {
        !hasRuntimePermission(context, Manifest.permission.READ_CONTACTS)
    }
    val needsPhoneState = remember(context, setupRevision, isDefaultSms) {
        !hasRuntimePermission(context, Manifest.permission.READ_PHONE_STATE)
    }
    val skippedSetup = remember(context) { OnboardingProgress.skippedSetup(context) }
    var attemptedStartupRole by rememberSaveable { mutableStateOf(false) }
    var startupRoleInFlight by rememberSaveable { mutableStateOf(false) }
    var setupPermissionsInFlight by rememberSaveable { mutableStateOf(false) }
    var requestedPermissions by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val setupPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        setupPermissionsInFlight = false
        setupRevision++
    }

    fun requestSetupPermission(permission: String) {
        if (setupPermissionsInFlight || hasRuntimePermission(context, permission)) return
        if (permission == Manifest.permission.READ_SMS && !NotificationHelper.isDefaultSmsApp(context)) return
        if (permission in requestedPermissions && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        ) {
            if (permission == Manifest.permission.POST_NOTIFICATIONS) viewModel.openAppNotificationSettings()
            else viewModel.openAppDetailsSettings()
        } else {
            requestedPermissions = ArrayList(requestedPermissions + permission)
            setupPermissionsInFlight = true
            setupPermissionLauncher.launch(arrayOf(permission))
        }
    }

    var notifBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var optionalSetupDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasSmsReadPermission) {
        viewModel.onReadPermissionChanged(hasSmsReadPermission)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResume(currentLocale)
                setupRevision++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(locale) { viewModel.onCalendarChanged(locale) }

    DisposableEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                viewModel.onCalendarChanged(currentLocale)
            }
        }
        val clockChanges = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, clockChanges, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeUiEvent.ShowToast -> {
                    val toastType = when (event.kind) {
                        HomeToastKind.DELETE -> ToastType.DELETE
                        HomeToastKind.ERROR -> ToastType.ERROR
                        HomeToastKind.SUCCESS -> ToastType.SUCCESS
                        HomeToastKind.INFO -> ToastType.INFO
                    }
                    onShowToast(event.message, toastType)
                }
            }
        }
    }

    val tabs = uiState.tabs
    val pagerState = if (uiState.settings.swipeBetweenHomeTabs) {
        key(tabs) {
            rememberPagerState(initialPage = tabs.indexOf(uiState.activeFilter).coerceAtLeast(0)) { tabs.size }
        }
    } else null
    if (pagerState != null) {
        LaunchedEffect(pagerState, tabs) {
            val initialPage = tabs.indexOf(uiState.activeFilter).coerceAtLeast(0)
            if (pagerState.settledPage != initialPage) pagerState.scrollToPage(initialPage)
            snapshotFlow { pagerState.settledPage }.collect { page ->
                tabs.getOrNull(page)?.let(viewModel::setFilter)
            }
        }
    }
    val settledTab = pagerState?.let { tabs.getOrNull(it.settledPage) }
    var pendingTapFilter by remember { mutableStateOf<HomeMessageFilter?>(null) }
    LaunchedEffect(pendingTapFilter, uiState.activeFilter, tabs, pagerState, motion.allowsMovement) {
        val target = pendingTapFilter ?: return@LaunchedEffect
        if (pagerState == null && motion.allowsMovement && target in tabs) {
            if (uiState.activeFilter != target) return@LaunchedEffect
            // LazyColumn keeps removed rows visible until their staggered exits finish.
            withFrameNanos { }
            delay(MaxListItemExitDurationMillis.toLong())
            withFrameNanos { }
        }
        pendingTapFilter = null
    }
    val listStates = remember { mutableMapOf<HomeMessageFilter?, LazyListState>() }
    fun stateFor(tab: HomeMessageFilter?): LazyListState = listStates.getOrPut(tab) {
        val (index, offset) = viewModel.savedScrollPosition(tab)
        LazyListState(index, offset)
    }
    val listState = stateFor(settledTab)
    val otpItems = remember(uiState.otpItems, privacy) {
        if (privacy.hasLockedChats) uiState.otpItems.filterNot {
            privacy.isChatLocked(it.message.threadId, it.conversation.phoneNumber)
        } else uiState.otpItems
    }
    var isFabExpanded by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                viewModel.updateSavedScrollPosition(settledTab, index, offset)
                if (index == 0 && offset < 40) {
                    isFabExpanded = true
                } else if (index > prevIndex || (index == prevIndex && offset > prevOffset + 12)) {
                    isFabExpanded = false
                } else if (index < prevIndex || (index == prevIndex && offset < prevOffset - 12)) {
                    isFabExpanded = true
                }
                prevIndex = index
                prevOffset = offset
            }
    }
    val showScrollToTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 1 || listState.firstVisibleItemScrollOffset > 300
        }
    }
    val headerLayout = uiState.settings.homeHeaderLayout
    val collapseDistance = if (headerLayout == HomeHeaderLayout.EXPANDED) {
        EXPANDED_COLLAPSE_DISTANCE
    } else {
        REGULAR_COLLAPSE_DISTANCE
    }
    val collapseProgress = rememberHomeHeaderCollapseProgress(listState, headerLayout)

    var appliedHeaderLayout by rememberSaveable { mutableStateOf(headerLayout) }
    LaunchedEffect(headerLayout) {
        if (appliedHeaderLayout != headerLayout) {
            appliedHeaderLayout = headerLayout
            listStates.values.forEach { it.requestScrollToItem(0) }
            viewModel.updateSavedScrollPosition(settledTab, 0, 0)
            listState.scrollToItem(0)
        }
    }

    val dateEditor = rememberHomeDateFilterEditor()
    val expenseState = remember { ExpenseState() }
    val expensePage = uiState.inbox?.takeIf {
        it.tab == HomeMessageFilter.TRANSACTIONS && uiState.settings.expenseSummary && !it.failed && !it.loading
    }
    val oldestMessageYear by viewModel.oldestMessageYear.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val closeSearch = {
        keyboardController?.hide()
        focusManager.clearFocus()
        searchActive = false
    }
    LaunchedEffect(requestSearch, uiState.isSelectionMode) {
        if (requestSearch && !uiState.isSelectionMode) {
            searchOrigin = launcherTop?.takeIf { collapseProgress.value < 0.25f }?.minus(homeTop)
            searchActive = true
            onSearchRequested()
        }
    }
    val openDateFilter = {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (!dateEditor.visible) dateEditor.load(uiState.dateFilter)
        dateEditor.visible = true
        coroutineScope.launch { listState.scrollToItem(0) }
        Unit
    }
    LaunchedEffect(dateEditor.visible) {
        if (dateEditor.visible) viewModel.loadDateHistory()
    }

    var overflowAnchor by remember { mutableStateOf<Rect?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var infoContact by remember { mutableStateOf<Conversation?>(null) }
    var contextConv by remember { mutableStateOf<Conversation?>(null) }
    var contextAnchor by remember { mutableStateOf<Rect?>(null) }
    var showBlockingSelection by remember { mutableStateOf(false) }
    var blockingSelection by remember { mutableStateOf<List<Conversation>>(emptyList()) }
    var confirmState by remember { mutableStateOf<HomeConfirmDialogState?>(null) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        startupRoleInFlight = false
        viewModel.onDefaultSmsRoleResult()
        setupRevision++
    }

    val showDefaultSmsFallbackDialog: () -> Unit = {
        confirmState = HomeConfirmDialogState(
            title = resources.getString(R.string.default_sms_app),
            description = resources.getString(R.string.default_sms_banner),
            confirmLabel = resources.getString(R.string.common_open_settings),
            icon = ConfirmIconType.ALERT,
            isDestructive = false,
            onConfirm = {
                confirmState = null
                viewModel.openDefaultAppsSettings()
            }
        )
    }

    val triggerDefaultSmsRequest: () -> Unit = {
        val intent = viewModel.buildDefaultSmsRoleIntent()
        if (intent != null) {
            runCatching { roleLauncher.launch(intent) }.onFailure {
                showDefaultSmsFallbackDialog()
            }
        } else {
            showDefaultSmsFallbackDialog()
        }
    }
    LaunchedEffect(context, lifecycleOwner, startupRoleInFlight) {
        if (startupRoleInFlight) return@LaunchedEffect
        lifecycleOwner.lifecycle.withResumed {
            if (!OnboardingProgress.hasHomePermissionRequest(context)) return@withResumed
            val defaultSms = NotificationHelper.isDefaultSmsApp(context)
            if (!defaultSms && !attemptedStartupRole) {
                attemptedStartupRole = true
                val intent = viewModel.buildDefaultSmsRoleIntent()
                if (intent != null) {
                    startupRoleInFlight = true
                    if (runCatching { roleLauncher.launch(intent) }.isSuccess) return@withResumed
                    startupRoleInFlight = false
                }
            }
            val missing = buildList {
                if (defaultSms) {
                    add(Manifest.permission.READ_SMS)
                    add(Manifest.permission.SEND_SMS)
                    add(Manifest.permission.RECEIVE_SMS)
                    add(Manifest.permission.RECEIVE_MMS)
                }
                add(Manifest.permission.READ_CONTACTS)
                add(Manifest.permission.READ_PHONE_STATE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            }.filterNot { hasRuntimePermission(context, it) }
            if (missing.isNotEmpty()) {
                requestedPermissions = ArrayList((requestedPermissions + missing).distinct())
                setupPermissionsInFlight = true
                setupPermissionLauncher.launch(missing.toTypedArray())
            }
            OnboardingProgress.acknowledgeHomePermissionRequest(context)
        }
    }

    LaunchedEffect(setupRevision, isDefaultSms) {
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        if (!isDefaultSms) {
            notifBannerDismissed = false
            optionalSetupDismissed = false
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) { NotificationHelper.createNotificationChannels(context) }
    }

    BackHandler(
        enabled = searchActive || searchKeyboardVisible || uiState.isSelectionMode ||
            contextConv != null || showOverflowMenu || dateEditor.visible
    ) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            contextConv != null -> contextConv = null
            uiState.isSelectionMode -> viewModel.clearSelection()
            dateEditor.visible -> dateEditor.visible = false
            searchActive -> closeSearch()
            searchKeyboardVisible -> {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        }
    }

    val executeSwipeAction: (SwipeAction, Conversation) -> Unit = { action, conv ->
        when (action) {
            SwipeAction.CALL -> {
                RecipientUtils.openDialer(context, conv) { msg -> onShowToast(msg, ToastType.ERROR) }
            }
            SwipeAction.SMS -> {
                viewModel.openConversation(conv.id, fromSwipe = true)
                onOpenChat(conv.id)
            }
            SwipeAction.BLOCK -> {
                if (!conv.isBlocked && uiState.settings.confirmBeforeBlocking) {
                    val numberLabel = conv.phoneNumber?.takeIf { it.isNotBlank() } ?: conv.title
                    confirmState = HomeConfirmDialogState(
                        title = resources.getString(R.string.blocking_add),
                        description = resources.getString(R.string.home_block_number_prompt, numberLabel),
                        confirmLabel = resources.getString(R.string.blocking_block),
                        icon = ConfirmIconType.ALERT,
                        isDestructive = true,
                        onConfirm = {
                            confirmState = null
                            viewModel.toggleBlock(conv)
                        }
                    )
                } else {
                    viewModel.toggleBlock(conv, fromSwipe = true)
                }
            }
            SwipeAction.FAVORITE -> viewModel.toggleFavorite(conv, fromSwipe = true)
            SwipeAction.VIEW_CONTACT -> {
                RecipientUtils.openContact(context, conv) { msg -> onShowToast(msg, ToastType.ERROR) }
            }
            SwipeAction.WHATSAPP -> {
                RecipientUtils.openWhatsApp(context, conv) { msg -> onShowToast(msg, ToastType.ERROR) }
            }
            SwipeAction.MARK_AS_READ -> viewModel.setConversationRead(conv.id, true, fromSwipe = true)
            SwipeAction.ARCHIVE -> viewModel.archiveConversation(conv, fromSwipe = true)
            SwipeAction.PIN -> viewModel.togglePin(conv, fromSwipe = true)
            SwipeAction.MUTE -> viewModel.toggleMute(conv, fromSwipe = true)
            SwipeAction.DELETE -> {
                if (uiState.settings.confirmBeforeDeleting) {
                    confirmState = HomeConfirmDialogState(
                        title = resources.getString(R.string.chat_delete_conversation),
                        description = resources.getString(R.string.home_delete_named_thread, conv.title),
                        confirmLabel = resources.getString(R.string.chat_delete_conversation),
                        icon = ConfirmIconType.TRASH,
                        isDestructive = true,
                        onConfirm = {
                            confirmState = null
                            viewModel.deleteConversation(conv.id)
                        }
                    )
                } else {
                    viewModel.deleteConversation(conv.id, fromSwipe = true)
                }
            }
            SwipeAction.NONE -> Unit
        }
    }

    val pullToRefreshState = rememberMotionPullToRefreshState()
    val loadingPulse = rememberLoadingPulse(
        if (uiState.activeFilter == HomeMessageFilter.OTP) !uiState.otpReady
        else !uiState.isReady && uiState.conversations.isEmpty()
    )

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val paneHeightPx = LocalAdaptivePaneBounds.current?.height ?: LocalWindowInfo.current.containerSize.height
    val paneHeight = with(LocalDensity.current) { paneHeightPx.toDp() }
    val emptyStateTopPadding = if (paneHeight in 1.dp..<480.dp) 12.dp else 110.dp
    val listClipTop = statusBarTop + HEADER_COLLAPSED_HEIGHT
    val listDrawsBehindHeader = !uiState.isSelectionMode
    val showDefaultSmsBanner = !isDefaultSms && !uiState.bannerDismissed &&
        !uiState.isSelectionMode && !searchKeyboardVisible
    val needsSmsAccess = isDefaultSms && !hasSmsReadPermission
    val timelineFade = if (listDrawsBehindHeader) {
        Modifier.fadeTimelineUnderAdaptiveGlass(listClipTop + HomeHeaderGlassFadeHeight) {
            homeHeaderGlassStrength(collapseProgress.value)
        }
    } else Modifier

    val wallpaper = LocalButtonWallpaper.current
    val timeline = if (wallpaper != null) rememberLayerBackdrop() else null
    val buttonBackdrop = if (wallpaper != null && timeline != null) rememberCombinedBackdrop(wallpaper, timeline) else null
    val inboxContent: @Composable BoxScope.() -> Unit = {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = uiState.isRefreshing,
                    color = theme.accentForeground,
                    containerColor = theme.surfaceSolid,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (listDrawsBehindHeader) listClipTop + 8.dp else 8.dp)
                        .graphicsLayer {
                            translationY = (collapseDistance.toPx() * (1f - collapseProgress.value)).coerceAtLeast(0f)
                        }
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (listDrawsBehindHeader) 0.dp else listClipTop)
                .then(if (searchShowing) Modifier else Modifier.imePadding())
                .clipToBounds()
                .then(
                    if (!listDrawsBehindHeader) {
                        Modifier.softTopClipFade(10.dp)
                    } else {
                        Modifier
                    }
                )
                .then(timelineFade)
                .then(if (timeline != null) Modifier.layerBackdrop(timeline) else Modifier)
                .headerHazeSource(key = HOME_TIMELINE_BACKDROP)
        ) {
            val conversationPage: @Composable (HomeMessageFilter, LazyListState) -> Unit = { tab, pageListState ->
                val otpTab = tab == HomeMessageFilter.OTP
                val activePage = tab == uiState.activeFilter
                val pageConversations = if (activePage) uiState.conversations else uiState.adjacentConversations[tab]
                val pageReady = pageConversations != null
                val otpReady = activePage && uiState.otpReady
                val showEmptyState = uiState.isReady && if (otpTab) {
                    otpReady && otpItems.isEmpty()
                } else {
                    pageConversations?.isEmpty() == true && uiState.inbox?.loading != true && uiState.inbox?.failed != true
                }
                val showActiveDateFilter = !uiState.isSelectionMode && !dateEditor.visible
                val firstConversationIndex = if (showActiveDateFilter && uiState.dateFilter != null) 6 else 5
                val conversations = pageConversations.orEmpty()
                LazyColumn(
                    state = pageListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = if (listDrawsBehindHeader) listClipTop else 0.dp,
                        bottom = 104.dp
                    )
                ) {
                    item(key = "header_collapse_spacer") {
                        Spacer(modifier = Modifier.height(collapseDistance + 4.dp))
                    }

                    item(key = "default_sms_banner") {
                        AnimatedVisibility(
                            visible = showDefaultSmsBanner,
                            enter = motion.expandEnter(),
                            exit = motion.expandExit()
                        ) {
                            DefaultSmsBanner(
                                onSetDefault = triggerDefaultSmsRequest,
                                onOpenSettings = { viewModel.openDefaultAppsSettings() },
                                onDismiss = viewModel::dismissDefaultBanner
                            )
                        }
                    }

                    item(key = "home_date_filter") {
                        AnimatedVisibility(
                            visible = dateEditor.visible && !uiState.isSelectionMode,
                            enter = motion.expandEnter(),
                            exit = motion.expandExit()
                        ) {
                            HomeDateFilterCard(
                                editor = dateEditor,
                                oldestYear = oldestMessageYear,
                                onTick = viewModel::dateFilterTick,
                                onApply = { range ->
                                    dateEditor.visible = false
                                    viewModel.setDateFilter(range)
                                },
                                onReset = {
                                    dateEditor.load(null)
                                    viewModel.setDateFilter(null)
                                }
                            )
                        }
                    }
                    if (showActiveDateFilter) {
                        uiState.dateFilter?.let { range ->
                            item(key = "home_active_date_filter") {
                                ActiveHomeDateFilter(
                                    range = range,
                                    onEdit = openDateFilter,
                                    onClear = {
                                        viewModel.dateFilterTick()
                                        viewModel.setDateFilter(null)
                                    }
                                )
                            }
                        }
                    }

                    item(key = "setup_permissions_banner") {
                        val showOptional = isDefaultSms && !optionalSetupDismissed &&
                            (needsHyperOsReview || skippedSetup && (needsContacts || needsPhoneState || needsBackgroundAccess))
                        AnimatedVisibility(
                            visible = !uiState.isSelectionMode && (needsSmsAccess || showOptional),
                            enter = motion.expandEnter(),
                            exit = motion.expandExit()
                        ) {
                            SetupPermissionsBanner(
                                needsSmsAccess = needsSmsAccess,
                                needsContacts = showOptional && skippedSetup && needsContacts,
                                needsPhoneState = showOptional && skippedSetup && needsPhoneState,
                                needsBackgroundAccess = showOptional && skippedSetup && needsBackgroundAccess,
                                needsHyperOsReview = showOptional && needsHyperOsReview,
                                onPermission = ::requestSetupPermission,
                                onOpenBattery = { viewModel.openBatterySettings() },
                                onOpenHyperOs = { viewModel.openHyperOsPermissions() },
                                onOpenNotifications = { viewModel.openAppNotificationSettings() },
                                onDismiss = { optionalSetupDismissed = true }
                            )
                        }
                    }

                    item(key = "notifications_banner") {
                        val needsNotificationEnable =
                            uiState.isReady && isDefaultSms &&
                                !notifBannerDismissed &&
                                (!hasPostNotificationPermission || !systemNotificationsEnabled)
                        AnimatedVisibility(
                            visible = needsNotificationEnable,
                            enter = motion.expandEnter(),
                            exit = motion.expandExit()
                        ) {
                            NotificationEnableBanner(
                                onEnable = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotificationPermission) {
                                        requestSetupPermission(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.openAppNotificationSettings()
                                    }
                                },
                                onDismiss = { notifBannerDismissed = true }
                            )
                        }
                    }

                    if (availableUpdateVersion != null && !uiState.isSelectionMode) {
                        item(key = "app_update_banner") {
                            HomeStatusBanner(
                                icon = Icons.Outlined.Update,
                                title = stringResource(R.string.about_version_available, availableUpdateVersion)
                            ) {
                                HomeBannerAction(R.string.about_update_action, primary = true, onClick = onOpenUpdate)
                                HomeBannerAction(R.string.cancel, onClick = onDismissUpdate)
                            }
                        }
                    }

                    if (activePage && expensePage != null) {
                        item(key = "expenses") {
                            ExpenseSummary(expensePage, expenseState, uiState.settings.hideAmounts, viewModel::hideAmounts)
                        }
                    }
                    if (activePage && (uiState.inbox?.loading == true || uiState.inbox?.failed == true)) {
                        item(key = "organizing") {
                            Text(stringResource(if (uiState.inbox?.failed == true) R.string.inbox_error else R.string.inbox_loading),
                                Modifier.padding(16.dp), color = theme.textSecondary)
                        }
                    }
                    when {
                        otpTab && !otpReady -> {
                            items(3, key = { idx -> "otp_skeleton_$idx" }) { idx ->
                                ConversationSkeleton(index = idx, pulseAlpha = loadingPulse)
                            }
                        }

                        otpTab -> {
                            items(otpItems, key = { it.message.id }, contentType = { "otp_message" }) { item ->
                                OtpMessageRow(
                                    item = item,
                                    settings = uiState.settings,
                                    onOpen = {
                                        viewModel.openConversation(item.message.threadId)
                                        onOpenOtpMessage(item.message)
                                    },
                                    onHide = {
                                        confirmState = HomeConfirmDialogState(
                                            title = resources.getString(R.string.home_hide_otp_prompt),
                                            description = resources.getString(R.string.home_hide_otp_hint),
                                            confirmLabel = resources.getString(R.string.common_hide),
                                            icon = ConfirmIconType.HIDE,
                                            isDestructive = false,
                                            onConfirm = {
                                                confirmState = null
                                                viewModel.hideOtpMessage(item.message)
                                            }
                                        )
                                    },
                                    onCopied = { onShowToast(resources.getString(R.string.notification_copied), ToastType.COPY) }
                                )
                            }
                        }

                        (!uiState.isReady || !pageReady) && conversations.isEmpty() -> {
                            items(8, key = { idx -> "skel_$idx" }) { idx ->
                                ConversationSkeleton(index = idx, pulseAlpha = loadingPulse)
                            }
                        }

                        else -> {
                            items(
                                count = conversations.size,
                                key = { conversations[it].id },
                                contentType = { "conversation" }
                            ) { index ->
                                val conv = conversations[index]
                                com.flowmessage.util.StartupProfiler.logFirstConvItemIfNeeded(conv.id)
                                val isSelected = conv.id in uiState.selectedIds || contextConv?.id == conv.id
                                val locked = privacy.isChatLocked(conv.id, conv.phoneNumber)
                                val onRowClick = {
                                    if (!locked) viewModel.openConversation(conv.id)
                                    val match = uiState.inbox?.targets?.get(conv.id)
                                    if (!locked && match != null && onOpenSearchMessage != null) {
                                        onOpenSearchMessage(conv.id, InboxMessageMatch(match, conv.lastMessage, conv.lastMessageTimestamp))
                                    } else onOpenChat(conv.id)
                                }
                                val onRowToggleSelect = remember(conv.id) {
                                    { viewModel.toggleSelect(conv.id) }
                                }
                                ConversationRow(
                                    conversation = conv,
                                    modifier = removableListItem(
                                        motion = motion,
                                        viewportIndex = firstConversationIndex + index - pageListState.firstVisibleItemIndex,
                                        stagger = conversations.size >= 6,
                                        animatePlacement = true
                                    ).then(if (guideStep == GuideStep.CONVERSATION && activePage) {
                                        guideTargets.target(GuideTarget.CONVERSATION, index)
                                    } else Modifier),
                                    showProfilePhotos = uiState.settings.showProfilePhotos,
                                    useUnreadDot = uiState.settings.useUnreadDot,
                                    smartMessaging = uiState.settings.smartMessaging,
                                    use24HourTime = uiState.settings.use24HourTime,
                                    leftSwipeAction = uiState.settings.leftSwipeAction,
                                    rightSwipeAction = uiState.settings.rightSwipeAction,
                                    conversationSwipeEnabled = pagerState == null,
                                    isSelected = isSelected,
                                    activeConversation = conv.id == activeThreadId,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isContextMenuOpen = contextConv?.id == conv.id,
                                    onClick = onRowClick,
                                    onAvatarClick = { infoContact = conv },
                                    onLongPress = { anchor ->
                                        if (uiState.isSelectionMode) {
                                            viewModel.toggleSelect(conv.id)
                                        } else {
                                            contextAnchor = anchor
                                            contextConv = conv
                                        }
                                    },
                                    onToggleSelect = onRowToggleSelect,
                                    onExecuteSwipeAction = executeSwipeAction
                                )
                            }
                        }
                    }

                    if (showEmptyState && (pagerState != null || pendingTapFilter == null)) {
                        item(key = "empty_state_${tab.id}") {
                            HomeEmptyState(
                                hasDateFilter = uiState.dateFilter != null,
                                activeTab = tab,
                                topPadding = emptyStateTopPadding
                            )
                        }
                    }
                }
            }
            if (pagerState == null) {
                conversationPage(uiState.activeFilter, listState)
            } else {
                // Replace the pager layout with its state when the enabled tabs change.
                // Its previous measure pass can still reference the old page range.
                key(pagerState) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = !uiState.isSelectionMode && !dateEditor.visible,
                        key = { tabs.getOrNull(it)?.id ?: it }
                    ) { page ->
                        tabs.getOrNull(page)?.let { tab -> conversationPage(tab, stateFor(tab)) }
                    }
                }
            }
        }

        infoContact?.let { contact ->
            if (!privacy.isChatLocked(contact.id, contact.phoneNumber)) {
                com.flowmessage.ui.components.ContactInfoSheet(
                    contact, onShowToast, onHidden = { infoContact = null },
                    onMessage = {
                        if (activeThreadId != contact.id) {
                            viewModel.openConversation(contact.id)
                            onOpenChat(contact.id)
                        }
                    }
                )
            } else LaunchedEffect(contact.id) { infoContact = null }
        }

        if (blockingSelection.isNotEmpty()) {
            BlockingSheet(
                visible = showBlockingSelection,
                conversations = blockingSelection,
                onDismiss = { showBlockingSelection = false },
                onMessage = { message, success -> onShowToast(message, if (success) ToastType.INFO else ToastType.ERROR) }
            )
            LaunchedEffect(showBlockingSelection) {
                if (!showBlockingSelection) {
                    kotlinx.coroutines.delay(400)
                    blockingSelection = emptyList()
                }
            }
        }

        CollapsibleHomeHeader(
            headerLayout = headerLayout,
            collapseProgress = collapseProgress,
            unreadCount = uiState.unreadConversationCount,
            isSelectionMode = uiState.isSelectionMode,
            selectedCount = uiState.selectedIds.size,
            searchLauncher = { enabled ->
                HomeSearchLauncher(
                    enabled = enabled && !searchShowing,
                    onClick = {
                        searchOrigin = launcherTop?.minus(homeTop)
                        searchActive = true
                    },
                    modifier = Modifier.onGloballyPositioned { launcherTop = it.localToRoot(Offset.Zero).y }
                        .graphicsLayer { alpha = if (searchShowing) 0f else 1f }
                )
            },
            activeFilter = pagerState?.let { tabs.getOrNull(it.currentPage) } ?: uiState.activeFilter,
            tabs = tabs,
            onSelectFilter = { filter ->
                if (pagerState == null) {
                    if (motion.allowsMovement) pendingTapFilter = filter
                    viewModel.setFilter(filter)
                    coroutineScope.launch { listState.scrollToItem(0) }
                } else {
                    val target = tabs.indexOf(filter)
                    viewModel.prepareTab(filter)
                    coroutineScope.launch {
                        if (motion.allowsMovement) pagerState.animateScrollToPage(target)
                        else pagerState.scrollToPage(target)
                    }
                }
            },
            onManageTabs = {
                if (!showTabsModal) {
                    viewModel.onManageTabs()
                    if (guideStep == GuideStep.TABS) {
                        exploringTabs = true
                        guide?.advance(GuideStep.TABS)
                    }
                    showTabsModal = true
                }
            },
            manageTabsTarget = { tab ->
                if (guideStep == GuideStep.TABS && (tab == HomeMessageFilter.ALL || tab == HomeMessageFilter.UNREAD)) {
                    guideTargets.target(GuideTarget.TAB, if (tab == HomeMessageFilter.ALL) 0 else 1)
                } else Modifier
            },
            onCancelSelection = viewModel::clearSelection,
            onSelectAll = viewModel::selectAll,
            onDeleteSelected = {
                if (uiState.settings.confirmBeforeDeleting) {
                    val count = uiState.selectedIds.size
                    confirmState = HomeConfirmDialogState(
                        title = resources.getString(R.string.home_delete_selected_title),
                        description = resources.getString(R.string.home_delete_selected_threads, count),
                        confirmLabel = resources.getString(R.string.delete),
                        icon = ConfirmIconType.TRASH,
                        isDestructive = true,
                        onConfirm = {
                            confirmState = null
                            viewModel.deleteSelected()
                        }
                    )
                } else {
                    viewModel.deleteSelected()
                }
            },
            onMarkReadSelected = viewModel::markSelectedAsRead,
            onArchiveSelected = viewModel::archiveSelected,
            onBlockSelected = {
                blockingSelection = uiState.conversations.filter { it.id in uiState.selectedIds }
                if (blockingSelection.isNotEmpty()) showBlockingSelection = true
            },
            onMarkAllAsRead = viewModel::markAllAsRead,
            onMarkAllAsReadLongPress = { onShowToast(resources.getString(R.string.read_all), ToastType.INFO) },
            onOpenOverflow = { rect ->
                overflowAnchor = rect
                showOverflowMenu = true
            },
            modifier = Modifier.align(Alignment.TopCenter).hazeSourceContent(zIndex = 1f)
        )

        AnimatedVisibility(
            visible = !uiState.isSelectionMode && !showTabsModal,
            enter = motion.contentEnter(scale = 0.97f),
            exit = motion.contentExit(scale = 0.97f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(end = 20.dp, bottom = 20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedVisibility(
                    visible = showScrollToTop,
                    enter = motion.contentEnter(scale = 0.97f),
                    exit = motion.contentExit(scale = 0.97f)
                ) {
                    ThemedMaterial(
                        variant = MaterialVariant.SURFACE,
                        allowLiquidGlass = true,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                coroutineScope.launch {
                                    if (motion.allowsMovement) listState.animateScrollToItem(0)
                                    else listState.scrollToItem(0)
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.scroll_to_top),
                                tint = theme.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !searchKeyboardVisible,
                    enter = motion.contentEnter(scale = 0.97f),
                    exit = motion.contentExit(scale = 0.97f)
                ) {
                    val fabForeground = if (
                        LocalGlassTier.current == GlassTier.OFF ||
                        LocalLiquidGlassStyle.current == LiquidGlassStyle.ACCENTED
                    ) theme.accentText else theme.textPrimary
                    val horizontalPad by animateDpAsState(
                        targetValue = if (isFabExpanded) 24.dp else 18.dp,
                        animationSpec = motion.spatial(MotionSprings.settle()),
                        label = "New message padding"
                    )
                    val labelEnter = if (motion.allowsMovement) {
                        expandHorizontally(MotionSprings.settle(), expandFrom = Alignment.Start) +
                            fadeIn(motion.defaultEffects())
                    } else if (motion.allowsEffects) {
                        fadeIn(motion.fastEffects())
                    } else {
                        EnterTransition.None
                    }
                    val labelExit = if (motion.allowsMovement) {
                        shrinkHorizontally(MotionSprings.settle(), shrinkTowards = Alignment.Start) +
                            fadeOut(motion.fastEffects())
                    } else {
                        ExitTransition.None
                    }
                    val newMessage = stringResource(R.string.new_message)
                    val fabContent: @Composable () -> Unit = {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = newMessage,
                            tint = fabForeground,
                            modifier = Modifier.size(24.dp)
                        )
                        AnimatedVisibility(
                            visible = isFabExpanded,
                            enter = labelEnter,
                            exit = labelExit
                        ) {
                            Text(
                                text = newMessage,
                                modifier = Modifier.padding(start = 10.dp),
                                color = fabForeground,
                                fontSize = scaledSp(16.5f),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    if (buttonBackdrop != null) {
                        LiquidButton(
                            onClick = onOpenCompose,
                            backdrop = buttonBackdrop,
                            isInteractive = motion.allowsMovement,
                            surfaceColor = theme.clearLiquidGlassFaceTint,
                            height = 58.dp,
                            horizontalPadding = horizontalPad,
                            contentSpacing = 0.dp,
                        ) {
                            fabContent()
                        }
                    } else {
                    val fabInteraction = remember { MutableInteractionSource() }
                    val fabPressed by fabInteraction.collectIsPressedAsState()
                    val fabScale by animateFloatAsState(
                        targetValue = if (fabPressed) motion.pressScale(MotionScales.BUTTON_PRESS) else 1f,
                        animationSpec = motion.spatial(MotionSprings.interactive()),
                        label = "fabScale"
                    )
                    val clearFab = LocalGlassTier.current != GlassTier.OFF &&
                        LocalLiquidGlassStyle.current == LiquidGlassStyle.CLEAR
                    val fabShape = CircleShape
                    ThemedMaterial(
                        variant = MaterialVariant.ACCENT,
                        allowLiquidGlass = true,
                        shape = fabShape,
                        modifier = Modifier.graphicsLayer {
                                scaleX = fabScale
                                scaleY = fabScale
                            }
                            .then(if (clearFab) Modifier else Modifier.clip(fabShape))
                            .clickable(
                                interactionSource = fabInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenCompose
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = horizontalPad, vertical = 17.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            fabContent()
                        }
                    }
                    }
                }
            }
        }

        OverflowMenuPopup(
            visible = showOverflowMenu,
            anchorRect = overflowAnchor,
            onDismiss = { showOverflowMenu = false },
            onSelectNotes = onOpenNotes,
            onSelectScheduled = onOpenScheduled,
            onSelectArchived = onOpenArchived,
            onSelectTrash = onOpenTrash,
            onSelectSettings = onOpenSettings,
            onSelectDateFilter = openDateFilter
        )

        ContextMenuPopup(
            visible = contextConv != null,
            conversation = contextConv,
            isLocked = contextConv?.let { privacy.isChatLocked(it.id, it.phoneNumber) } == true,
            onChangeChatLock = privacyController?.let { controller ->
                { conversation ->
                    when {
                        privacy.isChatLocked(conversation.id, conversation.phoneNumber) -> confirmRemoveLock = conversation
                        !privacy.chatEnabled -> onOpenPrivacy(conversation.id)
                        else -> coroutineScope.launch {
                            if (controller.lockChat(conversation)) onShowToast(resources.getString(R.string.privacy_conversation_locked), ToastType.SUCCESS)
                            else onShowToast(resources.getString(R.string.privacy_lock_chat_failed), ToastType.ERROR)
                        }.let { Unit }
                    }
                }
            },
            anchorRect = contextAnchor,
            onDismiss = { contextConv = null },
            onTogglePin = { id ->
                uiState.conversations.firstOrNull { it.id == id }?.let(viewModel::togglePin)
            },
            onSetRead = viewModel::setConversationRead,
            onSelect = { id ->
                viewModel.startSelection(id)
            },
            onToggleArchive = { id ->
                uiState.conversations.firstOrNull { it.id == id }?.let(viewModel::archiveConversation)
            },
            onDelete = { id ->
                if (uiState.settings.confirmBeforeDeleting) {
                    val target = uiState.conversations.firstOrNull { it.id == id }
                    val name = target?.title ?: "this contact"
                    confirmState = HomeConfirmDialogState(
                        title = resources.getString(R.string.chat_delete_conversation),
                        description = resources.getString(R.string.home_delete_named_thread, name),
                        confirmLabel = resources.getString(R.string.chat_delete_conversation),
                        icon = ConfirmIconType.TRASH,
                        isDestructive = true,
                        onConfirm = {
                            confirmState = null
                            viewModel.deleteConversation(id)
                        }
                    )
                } else {
                    viewModel.deleteConversation(id)
                }
            },
            onToast = { msg -> onShowToast(msg, ToastType.ERROR) }
        )

        ActionConfirmDialog(
            visible = confirmRemoveLock != null,
            title = stringResource(R.string.privacy_remove_chat_lock_prompt),
            description = stringResource(R.string.privacy_remove_chat_lock_summary),
            confirmLabel = resources.getString(R.string.continue_action),
            icon = ConfirmIconType.ALERT,
            isDestructive = false,
            onConfirm = { authenticateRemoveLock = confirmRemoveLock; confirmRemoveLock = null },
            onDismiss = { confirmRemoveLock = null }
        )
        val lockedConversation = authenticateRemoveLock
        if (lockedConversation != null && privacyController != null) {
            PrivacyPinModal(
                privacyController, PrivacyCredential.CHAT, stringResource(R.string.privacy_remove_chat_lock),
                onCancel = { authenticateRemoveLock = null }
            ) {
                authenticateRemoveLock = null
                coroutineScope.launch {
                    if (privacyController.unlockChatPermanently(lockedConversation.id)) {
                        onShowToast(resources.getString(R.string.privacy_chat_lock_removed), ToastType.SUCCESS)
                    } else {
                        onShowToast(resources.getString(R.string.privacy_remove_chat_failed), ToastType.ERROR)
                    }
                }
            }
        }

        val activeConfirm = confirmState
        ActionConfirmDialog(
            visible = activeConfirm != null,
            title = activeConfirm?.title.orEmpty(),
            description = activeConfirm?.description.orEmpty(),
            confirmLabel = activeConfirm?.confirmLabel ?: "Confirm",
            isDestructive = activeConfirm?.isDestructive ?: true,
            icon = activeConfirm?.icon ?: ConfirmIconType.TRASH,
            onConfirm = { activeConfirm?.onConfirm?.invoke() },
            onDismiss = { confirmState = null }
        )

        if (expensePage != null && (expenseState.expanded || expenseState.choosingPeriod || expenseState.editor.visible)) {
            ExpenseSummary(expensePage, expenseState, uiState.settings.hideAmounts, viewModel::hideAmounts, true, viewModel::editExpense) {
                viewModel.openConversation(it.thread)
                if (onOpenSearchMessage != null) onOpenSearchMessage(it.thread, InboxMessageMatch(it.message, "", it.time))
                else onOpenChat(it.thread)
            }
        }
        HomeTabsModal(
            visible = showTabsModal,
            enabledTabs = tabs,
            loadSims = viewModel::searchSimCards,
            swipeBetweenTabs = uiState.settings.swipeBetweenHomeTabs,
            onSwipeBetweenTabsChange = viewModel::setSwipeBetweenHomeTabs,
            settings = uiState.settings,
            loadContacts = viewModel::inboxContacts,
            onSave = viewModel::saveHomeTabs,
            onDismiss = { showTabsModal = false },
            onHidden = { exploringTabs = false }
        )

        val homeStep = guideStep?.takeIf {
            uiState.isReady && !showTabsModal && !exploringTabs && !uiState.isSelectionMode &&
                contextConv == null && !showOverflowMenu && !dateEditor.visible &&
                !showDefaultSmsBanner && !needsSmsAccess && !startupRoleInFlight && !setupPermissionsInFlight &&
                (it == GuideStep.TABS || it == GuideStep.CONVERSATION || it == GuideStep.COMPLETE)
        }
        if (guide != null) {
            CoachMark(
                copy = homeStep?.copyForCoach(
                    if (homeStep == GuideStep.CONVERSATION && uiState.conversations.isEmpty()) R.string.guide_chat_waiting else 0
                ),
                targets = guideTargets,
                role = when (homeStep) {
                    GuideStep.TABS -> GuideTarget.TAB
                    GuideStep.CONVERSATION -> GuideTarget.CONVERSATION
                    else -> null
                },
                demonstrateHold = homeStep == GuideStep.TABS,
                allowUnanchored = homeStep == GuideStep.CONVERSATION && uiState.conversations.isEmpty(),
                targetTopInsetPx = with(LocalDensity.current) {
                    if (homeStep == GuideStep.CONVERSATION) listClipTop.roundToPx() else 0
                },
                onBack = homeStep?.takeIf { it.previous != null }?.let { step -> { guide.back(step) } },
                onNext = { homeStep?.let(guide::advance) },
                onSkip = guide::skip
            )
            if (exploringTabs && guideStep?.isActive == true) {
                GuideSkipButton(guide::skip, Modifier.align(Alignment.TopCenter).statusBarsPadding().zIndex(101f))
            }
        }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { homeTop = it.localToRoot(Offset.Zero).y }) {
        Box(
            modifier = Modifier.matchParentSize().then(
                if (searchShowing) Modifier.clearAndSetSemantics {} else Modifier
            ),
            content = inboxContent
        )
        if (searchShowing) {
            HomeSearchOverlay(
                visible = searchActive,
                progress = searchProgress,
                launchFieldTopPx = searchOrigin,
                viewModel = viewModel,
                settings = uiState.settings,
                onClose = closeSearch,
                onResult = { result ->
                    if (searchActive) {
                        val conversation = result.conversation
                        val locked = privacy.isChatLocked(conversation.id, conversation.phoneNumber)
                        if (!keepSearchOpenOnResult) closeSearch()
                        if (!locked) viewModel.openConversation(conversation.id)
                        if (!locked && result.message != null && onOpenSearchMessage != null) {
                            onOpenSearchMessage(conversation.id, result.message)
                        } else onOpenChat(conversation.id)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupPermissionsBanner(
    needsSmsAccess: Boolean,
    needsContacts: Boolean,
    needsPhoneState: Boolean,
    needsBackgroundAccess: Boolean,
    needsHyperOsReview: Boolean,
    onPermission: (String) -> Unit,
    onOpenBattery: () -> Unit,
    onOpenHyperOs: () -> Unit,
    onOpenNotifications: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val bannerBg = when {
        theme.isMonochrome -> theme.surfaceSolid
        theme.isDark -> Color(0xFF1E293B)
        else -> Color(0xFFF1F5F9)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp)).background(bannerBg).padding(14.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.VerifiedUser, null, tint = theme.accent, modifier = Modifier.size(18.dp))
            val title = when {
                needsSmsAccess -> R.string.onboarding_read_sms
                needsHyperOsReview -> R.string.home_xiaomi_permission_title
                else -> R.string.home_finish_permission_setup
            }
            Text(stringResource(title), Modifier.weight(1f), color = theme.textPrimary,
                fontSize = scaledSp(13.5f), fontWeight = FontWeight.Bold)
            if (!needsSmsAccess) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Outlined.Close, stringResource(R.string.dismiss_banner),
                        tint = theme.textMuted, modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        if (needsSmsAccess || needsHyperOsReview) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(if (needsSmsAccess) R.string.onboarding_read_sms_description else R.string.notification_xiaomi_help),
                color = theme.textSecondary, fontSize = scaledSp(12f), lineHeight = scaledSp(17f)
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (needsSmsAccess) {
                HomeBannerAction(R.string.home_allow_sms_access, primary = true) { onPermission(Manifest.permission.READ_SMS) }
            }
            if (needsHyperOsReview) {
                HomeBannerAction(R.string.home_xiaomi_permission_action, primary = true, onClick = onOpenHyperOs)
                HomeBannerAction(R.string.notifications, onClick = onOpenNotifications)
            }
            if (needsContacts) {
                HomeBannerAction(R.string.home_allow_contacts) { onPermission(Manifest.permission.READ_CONTACTS) }
            }
            if (needsPhoneState) {
                HomeBannerAction(R.string.home_allow_sim_access) { onPermission(Manifest.permission.READ_PHONE_STATE) }
            }
            if (needsBackgroundAccess) {
                HomeBannerAction(R.string.onboarding_background_action, onClick = onOpenBattery)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DefaultSmsBanner(
    onSetDefault: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    HomeStatusBanner(
        icon = Icons.Outlined.VerifiedUser,
        title = stringResource(R.string.default_sms_app),
        description = stringResource(R.string.default_sms_banner),
        onDismiss = onDismiss
    ) {
        HomeBannerAction(R.string.set_default_sms, primary = true, onClick = onSetDefault)
        HomeBannerAction(R.string.settings, onClick = onOpenSettings)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeStatusBanner(
    icon: ImageVector,
    title: String,
    description: String? = null,
    onDismiss: (() -> Unit)? = null,
    actions: @Composable () -> Unit
) {
    val theme = LocalFlowTheme.current
    val bannerBg = when {
        theme.isMonochrome -> if (theme.isDark) Color(0xFF141416) else Color.White
        theme.isDark -> Color(0xFF1E293B)
        else -> Color(0xFFF0FDF4)
    }
    val bannerBorder = when {
        theme.isMonochrome -> theme.border
        theme.isDark -> Color(0xFF334155)
        else -> Color(0xFFBBF7D0)
    }
    val iconTint = when {
        theme.isMonochrome -> if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
        else -> Color(0xFF10B981)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bannerBg)
            .border(1.dp, bannerBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontSize = scaledSp(13.5f),
                    fontWeight = FontWeight.Bold
                )
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.dismiss_banner),
                        tint = theme.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (description != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                color = theme.textSecondary,
                fontSize = scaledSp(12f),
                lineHeight = scaledSp(17f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            actions()
        }
    }
}

@Composable
private fun HomeBannerAction(label: Int, primary: Boolean = false, onClick: () -> Unit) {
    val theme = LocalFlowTheme.current
    Text(
        text = stringResource(label),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (primary) theme.accent else theme.surfaceSolid)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        color = if (primary) theme.accentText else theme.textPrimary,
        fontSize = scaledSp(12f),
        fontWeight = if (primary) FontWeight.Bold else FontWeight.SemiBold
    )
}

@Composable
private fun NotificationEnableBanner(
    onEnable: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val bannerBg = when {
        theme.isMonochrome -> if (theme.isDark) Color(0xFF141416) else Color.White
        theme.isDark -> Color(0xFF1E293B)
        else -> Color(0xFFFFFBEB)
    }
    val iconTint = when {
        theme.isMonochrome -> if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
        else -> Color(0xFFF59E0B)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bannerBg)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.message_notifications_off),
                    color = theme.textPrimary,
                    fontSize = scaledSp(13.5f),
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.dismiss_banner),
                    tint = theme.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.message_notifications_banner),
            color = theme.textSecondary,
            fontSize = scaledSp(12f),
            lineHeight = scaledSp(17f)
        )
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(theme.accent)
                .clickable(onClick = onEnable)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = stringResource(R.string.message_notifications_enable),
                color = theme.accentText,
                fontSize = scaledSp(12f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HomeEmptyState(
    hasDateFilter: Boolean,
    activeTab: HomeMessageFilter,
    topPadding: Dp
) {
    val theme = LocalFlowTheme.current
    val dateTabMessage = activeTab.emptyMessageRes?.let { stringResource(it) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                hasDateFilter -> stringResource(R.string.home_empty_date_filter)
                dateTabMessage != null -> dateTabMessage
                activeTab == HomeMessageFilter.OTP -> stringResource(R.string.home_empty_verification)
                activeTab == HomeMessageFilter.UNREAD -> stringResource(R.string.home_empty_unread)
                activeTab != HomeMessageFilter.ALL -> stringResource(R.string.inbox_empty)
                else -> stringResource(R.string.home_empty_conversations)
            },
            color = theme.textPrimary,
            fontSize = scaledSp(16f),
            fontWeight = FontWeight.Bold
        )
        val hint = when {
            hasDateFilter -> stringResource(R.string.home_empty_adjust_filters)
            dateTabMessage != null -> null
            activeTab == HomeMessageFilter.OTP -> null
            activeTab == HomeMessageFilter.UNREAD -> stringResource(R.string.home_empty_caught_up)
            activeTab != HomeMessageFilter.ALL -> null
            else -> stringResource(R.string.home_empty_start_conversation)
        }
        if (hint != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = hint,
                color = theme.textSecondary,
                fontSize = scaledSp(13f),
                lineHeight = scaledSp(18f),
                textAlign = TextAlign.Center
            )
        }
    }
}
