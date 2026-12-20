package com.flowmessage.ui.screens.chat

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.flowmessage.data.model.Note
import com.flowmessage.ui.guide.CoachMark
import com.flowmessage.ui.guide.CoachTargets
import com.flowmessage.ui.guide.GuideSkipButton
import com.flowmessage.ui.guide.GuideStep
import com.flowmessage.ui.guide.GuideTarget
import com.flowmessage.ui.guide.LocalFeatureGuide
import com.flowmessage.ui.guide.copyForCoach
import com.flowmessage.ui.screens.notes.NoteEditorScreen
import com.flowmessage.ui.screens.notes.NotesViewModel


import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.material.icons.outlined.Notifications
import com.flowmessage.data.local.ReminderSource
import com.flowmessage.ui.components.ReminderFlow
import com.flowmessage.ui.components.ReminderPage
import com.flowmessage.ui.navigation.Route


import com.flowmessage.R
import com.flowmessage.ui.screens.settings.BlockingSheet
import com.flowmessage.ui.theme.expandExit
import com.flowmessage.ui.theme.expandEnter
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import com.flowmessage.ui.navigation.LocalAdaptivePaneBounds
import com.flowmessage.ui.navigation.localAnchor
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.flowmessage.ui.theme.catalogGlassSurface
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Translate
import com.flowmessage.translation.original
import com.flowmessage.translation.eligible
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.model.QuickMessage
import androidx.compose.ui.text.input.TextFieldValue
import com.flowmessage.data.model.ReadOutLoudOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.AnchoredMenuSurface
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.rememberBubbleAvatarColor
import com.flowmessage.ui.components.HeaderGradientBackdrop
import com.flowmessage.ui.components.AdaptiveGlassHeader
import com.flowmessage.ui.components.CHAT_TIMELINE_BACKDROP
import com.flowmessage.ui.components.ChatHeaderBottomPadding
import com.flowmessage.ui.components.ChatHeaderContentHeight
import com.flowmessage.ui.components.ChatHeaderContentOverlap
import com.flowmessage.ui.components.ChatHeaderEdgeFadeHeight
import com.flowmessage.ui.components.ChatHeaderTopPadding
import com.flowmessage.ui.components.fadeTimelineUnderAdaptiveGlass
import com.flowmessage.ui.components.hasBlurredSurfaces
import com.flowmessage.ui.components.headerHazeSource
import com.flowmessage.ui.components.softTopClipFade
import com.flowmessage.ui.components.LinkPreviewCard
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.MessageBubble
import com.flowmessage.ui.components.ComposerSendLayout
import com.flowmessage.ui.components.MessageSendMotion
import com.flowmessage.ui.components.MessageSendOverlay
import com.flowmessage.ui.components.SendSurface
import com.flowmessage.ui.components.MmsMediaViewer
import com.flowmessage.ui.components.PendingAttachmentsStrip
import com.flowmessage.ui.components.ScheduleSheet
import com.flowmessage.ui.components.SimSelectDialog
import com.flowmessage.ui.components.ComposerSimButton
import com.flowmessage.ui.components.SubjectComposerField
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.formatAttachmentSize
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.contentEnter
import com.flowmessage.ui.theme.contentExit
import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.accentForeground
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.OverlayMenu
import com.flowmessage.ui.theme.OverlayScrim
import com.flowmessage.ui.theme.OverlaySurface
import com.flowmessage.ui.theme.contextMenuPlacement
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.resolveGlassBlurRadius
import com.flowmessage.ui.theme.resolveGlassBorderColor
import com.flowmessage.ui.theme.resolveGlassFallbackAlpha
import com.flowmessage.ui.theme.resolveGlassTintAlpha
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.system.ReplyComposerState
import com.flowmessage.util.GoogleKeepHelper
import com.flowmessage.util.KeepNotePayload
import com.flowmessage.util.RecipientType
import com.flowmessage.util.RecipientUtils
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.hazeEffect
import com.flowmessage.ui.theme.WALLPAPER_BACKDROP
import com.flowmessage.ui.theme.hazeSourceContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private data class ChatConfirmDialogState(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val icon: ConfirmIconType = ConfirmIconType.TRASH,
    val isDestructive: Boolean = true,
    val onConfirm: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onBackToHome: () -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenQuickMessages: () -> Unit,
    onOpenTranslate: (Boolean) -> Unit,
    onForwardMessage: (String) -> Unit,
    onOpenReminderChat: (Route.Chat) -> Unit,
    onShowToast: (String, ToastType) -> Unit,
    allowPreviewUpdates: Boolean = true,
    guideActive: Boolean = false,
    onGuideInbox: () -> Unit = onBackToHome,
    viewModel: ChatViewModel = hiltViewModel()
) {
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val spamFlow = remember(viewModel, uiState.threadId) { viewModel.spamMetadata(uiState.threadId) }
    val spamRows by spamFlow.collectAsStateWithLifecycle(initialValue = null)
    val spamMetadata = remember(spamRows) { spamRows.orEmpty().associateBy { it.messageId to it.messageTime } }
    val editorValue by viewModel.editorValue.collectAsStateWithLifecycle()
    val guide = LocalFeatureGuide.current
    val guideStep = guide?.step?.takeIf { guideActive }
    val savedBarMessages = remember(uiState.settings.quickMessages) {
        uiState.settings.quickMessages.filter { it.showInBar }
    }
    val barMessages = if (guideStep == GuideStep.QUICK_MESSAGES && savedBarMessages.isEmpty()) {
        val example = stringResource(R.string.guide_quick_messages_example)
        remember(example) { listOf(QuickMessage(id = "guide-example", shortcut = "", message = example)) }
    } else savedBarMessages
    val latestGuideStep by rememberUpdatedState(guideStep)
    val guideTargets = remember { CoachTargets() }
    var guideNoteDraft by remember { mutableStateOf<Note?>(null) }
    var exploringSchedule by remember { mutableStateOf(false) }
    var exploringReminder by remember { mutableStateOf(false) }
    var messageMenuPresent by remember { mutableStateOf(false) }
    LaunchedEffect(guideStep, uiState.isLoaded) {
        if (guideStep == GuideStep.CONVERSATION && uiState.isLoaded) guide?.advance(GuideStep.CONVERSATION)
    }
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val mmsUnavailable = stringResource(R.string.mms_unavailable)
    val haptic = LocalHapticFeedback.current
    val interactionFeedback = LocalInteractionFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val reminderStream = remember(uiState.threadId) { viewModel.reminders.observeActive(uiState.threadId) }
    val activeReminders by reminderStream.collectAsStateWithLifecycle(emptyMap())
    var reminderPage by remember { mutableStateOf<ReminderPage?>(null) }
    var reminderClosing by remember { mutableStateOf(false) }
    var pendingReminderPage by remember { mutableStateOf<ReminderPage?>(null) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var openedFocusedMessage by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = androidx.compose.ui.platform.LocalView.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    val listState = rememberLazyListState()
    val animateSends = uiState.settings.messageSendAnimationEnabled && motion.allowsEffects
    val sendMotion = remember(viewModel) {
        MessageSendMotion().apply {
            viewModel.takeEntrySendId()?.let { if (animateSends) start(it, source = null) }
        }
    }
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { sendMotion.finish() }
    val latestChatState by rememberUpdatedState(uiState)
    var followingOutgoing by remember(uiState.threadId) { mutableStateOf(false) }
    var hasSentInChat by remember(uiState.threadId) { mutableStateOf(false) }
    val nearBottomOffset = with(LocalDensity.current) { 112.dp.roundToPx() }
    var preSearchPosition by remember(uiState.threadId) { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(uiState.isSearchActive, uiState.searchQuery.isBlank()) {
        if (!uiState.isSearchActive && uiState.searchQuery.isBlank()) {
            preSearchPosition?.let { (index, offset) ->
                listState.requestScrollToItem(index, offset)
                preSearchPosition = null
            }
        }
    }

    // Keep screen awake only while viewing this conversation
    DisposableEffect(view, lifecycleOwner, uiState.settings.keepScreenAwake) {
        view.keepScreenOn = uiState.settings.keepScreenAwake
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    view.keepScreenOn = uiState.settings.keepScreenAwake
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    view.keepScreenOn = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view.keepScreenOn = false
        }
    }

    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showSimDialog by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var rescheduleTarget by remember { mutableStateOf<Message?>(null) }
    var contextAnchor by remember { mutableStateOf<Rect?>(null) }
    var contextMsg by remember { mutableStateOf<Message?>(null) }
    LaunchedEffect(uiState.settings.offlineVoice, uiState.invertedMessages.isNotEmpty()) {
        if (uiState.settings.offlineVoice != null && uiState.invertedMessages.isNotEmpty()) {
            // Skip transient visits and keep model I/O off the opening animation.
            kotlinx.coroutines.delay(350)
            viewModel.prepareReadAloud()
        }
    }
    LaunchedEffect(contextMsg?.id) {
        if (contextMsg?.text?.isNotBlank() == true) viewModel.prepareReadAloud()
    }
    var detailsMsg by remember { mutableStateOf<Message?>(null) }
    var showBlocking by rememberSaveable { mutableStateOf(false) }
    var confirmDialog by remember { mutableStateOf<ChatConfirmDialogState?>(null) }
    var failedOptions by remember(uiState.threadId, uiState.isSelectionMode) { mutableStateOf<Pair<String, Rect?>?>(null) }
    fun requestDelete(active: Message) {
        if (uiState.settings.confirmBeforeDeleting) {
            confirmDialog = ChatConfirmDialogState(
                title = resources.getString(R.string.chat_delete_message),
                description = resources.getString(R.string.chat_delete_message_prompt),
                confirmLabel = resources.getString(R.string.delete),
                icon = ConfirmIconType.TRASH,
                isDestructive = true,
                onConfirm = {
                    confirmDialog = null
                    viewModel.deleteMessage(active)
                }
            )
        } else {
            viewModel.deleteMessage(active)
        }
    }
    var showAttachmentPicker by remember { mutableStateOf(false) }
    var openAttachmentsAfterIme by remember { mutableStateOf(false) }
    val imeInsets = WindowInsets.ime
    val imeDensity = LocalDensity.current
    LaunchedEffect(openAttachmentsAfterIme) {
        if (openAttachmentsAfterIme) {
            withTimeoutOrNull(700) { snapshotFlow { imeInsets.getBottom(imeDensity) }.first { it == 0 } }
            showAttachmentPicker = true
            openAttachmentsAfterIme = false
        }
    }
    LaunchedEffect(uiState.replyComposer.disabled) {
        if (uiState.replyComposer.disabled) {
            openAttachmentsAfterIme = false
            showAttachmentPicker = false
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var mediaViewerState by remember { mutableStateOf<Pair<List<MmsAttachment>, Int>?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            showAttachmentPicker = false
            viewModel.addAttachments(listOf(uri), HapticAction.CAPTURE_PHOTO)
        }
    }

    val openCamera: () -> Unit = {
        runCatching {
            val uri = viewModel.createCameraCaptureUri()
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            onShowToast(resources.getString(R.string.chat_camera_launch_failed), ToastType.ERROR)
        }
    }

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            showAttachmentPicker = false
            viewModel.addAttachments(uris)
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            showAttachmentPicker = false
            viewModel.addAttachments(uris)
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                showAttachmentPicker = false
                viewModel.addAttachments(uris, HapticAction.SELECT_DOCUMENT)
            }
        }
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onScreenResumed()
                Lifecycle.Event.ON_PAUSE -> viewModel.onScreenPaused()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onScreenPaused()
        }
    }

    LaunchedEffect(viewModel) {
        var scrollJob: Job? = null
        viewModel.events.collect { event ->
            when (event) {
                is ChatUiEvent.ShowToast -> {
                    val toastType = when (event.kind) {
                        ChatToastKind.SEND -> ToastType.SEND
                        ChatToastKind.DELETE -> ToastType.DELETE
                        ChatToastKind.CLOCK -> ToastType.CLOCK
                        ChatToastKind.COPY -> ToastType.COPY
                        ChatToastKind.NOTE -> ToastType.NOTE
                        ChatToastKind.ERROR -> ToastType.ERROR
                        ChatToastKind.INFO -> ToastType.INFO
                    }
                    onShowToast(event.message, toastType)
                }
                ChatUiEvent.NavigateBackAfterDelete -> {
                    onBack()
                }
                is ChatUiEvent.ScrollToBottom -> {
                    if (event.localSendId != null && latestChatState.isSearchActive) {
                        preSearchPosition = null
                        viewModel.toggleSearch(false)
                    }
                    scrollJob?.cancelAndJoin()
                    followingOutgoing = true
                    if (event.localSendId != null) hasSentInChat = true
                    scrollJob = launch {
                        try {
                            val index = withTimeoutOrNull(1200) {
                                snapshotFlow {
                                    val messages = latestChatState.invertedMessages
                                    if (event.localSendId != null) {
                                        messages.indexOfFirst { it.localSendId == event.localSendId }
                                    } else if (messages.isNotEmpty()) 0 else -1
                                }.first { it >= 0 }
                            } ?: return@launch
                            // Override stable-key anchoring on the next measure so the new row is visible.
                            listState.requestScrollToItem(index)
                            withFrameNanos { }
                        } finally {
                            followingOutgoing = false
                        }
                    }
                }
                ChatUiEvent.TtsSpeakFailed -> {
                    confirmDialog = ChatConfirmDialogState(
                        title = resources.getString(R.string.chat_tts_error),
                        description = resources.getString(R.string.chat_tts_error_description),
                        confirmLabel = resources.getString(R.string.sound_voice_settings),
                        icon = ConfirmIconType.ALERT,
                        isDestructive = false,
                        onConfirm = {
                            confirmDialog = null
                            viewModel.openTtsSettings()
                        }
                    )
                }
            }
        }
    }

    LaunchedEffect(uiState.threadId, nearBottomOffset) {
        var previousFirstId: String? = null
        snapshotFlow {
            val state = latestChatState
            val messages = if (state.isSearchActive || state.searchQuery.isNotBlank()) {
                emptyList()
            } else state.invertedMessages
            val index = messages.indexOfFirst { !it.isScheduled }
            index to messages.getOrNull(index)
        }.collect { (index, newest) ->
            val previous = previousFirstId
            previousFirstId = newest?.id
            if (previous != null && newest != null && newest.id != previous &&
                newest.sender == MessageSender.THEM && !followingOutgoing &&
                listState.firstVisibleItemIndex <= index + 1 &&
                listState.firstVisibleItemScrollOffset <= nearBottomOffset
            ) {
                listState.requestScrollToItem(index)
            }
        }
    }

    val handleNavigateBack = {
        if (uiState.fromCompose) {
            onBackToHome()
        } else {
            onBack()
        }
    }

    var showSelectionMenu by remember { mutableStateOf(false) }
    var selectionMenuAnchor by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(uiState.isSelectionMode) {
        if (!uiState.isSelectionMode) showSelectionMenu = false
    }

    BackHandler(
        enabled = showMenu || showSelectionMenu || contextMsg != null || detailsMsg != null || uiState.isSelectionMode || uiState.isSearchActive || uiState.fromCompose
    ) {
        when {
            showMenu -> showMenu = false
            showSelectionMenu -> showSelectionMenu = false
            contextMsg != null -> contextMsg = null
            detailsMsg != null -> detailsMsg = null
            uiState.isSelectionMode -> viewModel.exitSelectionMode()
            uiState.isSearchActive -> viewModel.toggleSearch(false)
            uiState.fromCompose -> onBackToHome()
        }
    }

    var showContactInfo by remember(uiState.threadId) { mutableStateOf(false) }
    val conversation = uiState.conversation
    val translation = rememberChatTranslation(uiState.threadId, conversation, uiState.settings.translation, uiState.invertedMessages)
    LaunchedEffect(translation == null) {
        if (translation == null) viewModel.clearTranslationUndo()
    }
    val guideAttachment = guideStep == GuideStep.TRANSLATE_ATTACHMENT && !uiState.replyComposer.disabled
    LaunchedEffect(guideAttachment) {
        if (guideAttachment) {
            focusManager.clearFocus()
            keyboardController?.hide()
            openAttachmentsAfterIme = false
            showAttachmentPicker = false
        }
    }
    fun openTranslationSettings() {
        focusManager.clearFocus()
        keyboardController?.hide()
        onOpenTranslate(false)
    }
    // The shortcut can compose before the chat reaches RESUMED and creates its session.
    val currentTranslation by rememberUpdatedState(translation)
    val translateDraft: () -> Unit = {
        val session = currentTranslation
        showAttachmentPicker = false
        openAttachmentsAfterIme = false
        if (guideAttachment) guide?.advance(GuideStep.TRANSLATE_ATTACHMENT)
        when {
            !uiState.settings.translation.enabled -> openTranslationSettings()
            editorValue.text.isBlank() -> onShowToast(resources.getString(R.string.tr_enter), ToastType.INFO)
            session != null -> {
                focusManager.clearFocus()
                keyboardController?.hide()
                session.draft = editorValue.text
            }
        }
    }
    fun copyText(text: String) {
        clipboardManager.setText(AnnotatedString(text))
        interactionFeedback?.feedback(HapticAction.MESSAGE_COPIED)
        onShowToast(resources.getString(R.string.notification_copied), ToastType.COPY)
    }
    translation?.identity?.let { id ->
        if (translation.overrideOpen) com.flowmessage.ui.screens.settings.OverrideSheet(
            translation.prefs.overrides[id], { translation.overrideOpen = false }
        ) { value ->
            translation.overrideOpen = false
            viewModel.updateTranslation { it.copy(overrides = if (value == null) it.overrides - id else it.overrides + (id to value)) }
        }
    }
    translation?.draft?.let { original ->
        if (editorValue.text == original) {
            translation.DraftPreview(original, viewModel::replaceTranslation, openPacks = { onOpenTranslate(true) }) { code ->
                translation.identity?.let { id -> viewModel.updateTranslation { it.copy(outgoing = it.outgoing + (id to code)) } }
            }
        } else LaunchedEffect(original) { translation.draft = null }
    }
    translation?.VisibleMessages(listState, uiState.invertedMessages)
    translation?.Actions(::copyText, { onOpenTranslate(true) }) { onShowToast(resources.getString(it), ToastType.INFO) }
    val bubbleAppearance = uiState.settings.chatBubbleAppearance
    val avatarBubbleColor = rememberBubbleAvatarColor(
        enabled = bubbleAppearance.useAvatarColors && conversation != null,
        name = conversation?.title,
        address = conversation?.phoneNumber,
        photoUri = conversation?.photoUri,
        avatarBackground = conversation?.avatarBg,
        style = uiState.settings.contactAvatarStyle,
        assignGenerated = uiState.settings.assignContactPhotos
    )
    val analysis = uiState.recipientAnalysis
    val safeTitle = conversation?.title ?: analysis?.displayName ?: uiState.threadId
    val safeSubtitle = analysis?.secondaryText ?: when (analysis?.recipientType) {
        RecipientType.SERVICE -> "Service SMS"
        RecipientType.SHORTCODE -> resources.getString(R.string.chat_shortcode)
        else -> analysis?.dialableNumber ?: resources.getString(R.string.chat_mobile_number)
    }

    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val inputBarHeightPx = remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + ChatHeaderContentHeight
    val headerMode = when {
        uiState.isSelectionMode -> 1
        uiState.isSearchActive -> 2
        else -> 0
    }
    val timelineTopInset = (headerHeightDp - ChatHeaderContentOverlap).coerceAtLeast(0.dp)
    val messagesBehindHeader = headerMode == 0
    val timelinePadding = remember(density, messagesBehindHeader, timelineTopInset) {
        object : PaddingValues by PaddingValues(top = if (messagesBehindHeader) timelineTopInset + 24.dp else 24.dp) {
            override fun calculateBottomPadding() = with(density) {
                (inputBarHeightPx.intValue.takeIf { it > 0 }?.toDp() ?: 84.dp) + 12.dp
            }
        }
    }
    val timelineViewport = if (messagesBehindHeader) {
        Modifier.clipToBounds().fadeTimelineUnderAdaptiveGlass(headerHeightDp)
    } else {
        Modifier.padding(top = timelineTopInset).clipToBounds().softTopClipFade(ChatHeaderEdgeFadeHeight)
    }
    val guideCanSchedule = !uiState.replyComposer.disabled && uiState.pendingAttachments.isEmpty() && uiState.subjectText.isBlank()
    val guideNeedsText = uiState.inputText.isBlank()
    fun openMessageScheduler(fromAttachments: Boolean) {
        if (uiState.pendingAttachments.isNotEmpty() || uiState.subjectText.isNotBlank()) {
            onShowToast(resources.getString(R.string.compose_schedule_sms_only), ToastType.INFO)
        } else if (uiState.inputText.isBlank()) {
            onShowToast(resources.getString(R.string.chat_type_before_scheduling), ToastType.INFO)
        } else {
            if (fromAttachments) showAttachmentPicker = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            focusManager.clearFocus()
            keyboardController?.hide()
            coroutineScope.launch {
                delay(120L)
                showScheduleSheet = true
                if (latestGuideStep == GuideStep.SCHEDULE) {
                    exploringSchedule = true
                    guide?.advance(GuideStep.SCHEDULE)
                }
            }
        }
    }
    val guideMessageActions = guideStep == GuideStep.REMINDER || guideStep == GuideStep.NOTE
    val guideMenuAction = guideStep?.takeIf { step ->
        val message = contextMsg ?: return@takeIf false
        when (step) {
            GuideStep.REMINDER -> message.supportsChatReminder()
            GuideStep.NOTE -> message.text.isNotBlank()
            else -> false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (animateSends) Modifier.onGloballyPositioned { sendMotion.root = it } else Modifier)
            .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
    ) {
        // In normal chat, keep the start spacing inside the list so scrolling items can pass under glass.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(timelineViewport)
                .headerHazeSource(key = CHAT_TIMELINE_BACKDROP)
        ) {

            val visibleMessages = uiState.invertedMessages
            val calendar = if (uiState.settings.groupMessagesByDate) {
                rememberChatCalendar(uiState.settings.use24HourTime)
            } else null
            val latestVisibleMessages by rememberUpdatedState(visibleMessages)
            val searching by rememberUpdatedState(uiState.isSearchActive)

            // Remember & restore per-conversation scroll position
            var positionRestored by remember(uiState.threadId) { mutableStateOf(false) }
            LaunchedEffect(uiState.isLoaded, visibleMessages, positionRestored) {
                val messageId = viewModel.focusedMessageId ?: return@LaunchedEffect
                if (openedFocusedMessage || !uiState.isLoaded || (!positionRestored && visibleMessages.isNotEmpty())) return@LaunchedEffect
                openedFocusedMessage = true
                val index = visibleMessages.indexOfFirst {
                    it.id == messageId && it.dateTimestamp == viewModel.focusedMessageTime
                }
                if (index < 0) {
                    val notice = if (viewModel.openedFromReminder) R.string.chat_original_unavailable_reminder else R.string.chat_original_unavailable
                    onShowToast(resources.getString(notice), ToastType.INFO)
                } else {
                    listState.scrollToItem(index)
                    highlightedMessageId = messageId
                }
            }
            LaunchedEffect(highlightedMessageId) {
                if (highlightedMessageId != null) {
                    kotlinx.coroutines.delay(1_800)
                    highlightedMessageId = null
                }
            }
            LaunchedEffect(uiState.threadId, uiState.invertedMessages.size, uiState.settings.rememberChatPosition, hasSentInChat) {
                if (!uiState.settings.rememberChatPosition || hasSentInChat) {
                    positionRestored = true
                    return@LaunchedEffect
                }
                if (positionRestored || uiState.invertedMessages.isEmpty()) return@LaunchedEffect
                val saved = com.flowmessage.data.local.ChatScrollPositionStore.get(context, uiState.threadId)
                if (saved != null) {
                    val targetIndex = saved.anchorMessageId?.let { anchorId ->
                        uiState.invertedMessages.indexOfFirst { it.id == anchorId }.takeIf { it >= 0 }
                    } ?: saved.index.coerceIn(0, uiState.invertedMessages.lastIndex)

                    if (targetIndex > 0 || saved.offset > 0) {
                        listState.scrollToItem(targetIndex, saved.offset)
                    }
                }
                positionRestored = true
            }
            LaunchedEffect(listState, uiState.threadId, uiState.settings.rememberChatPosition, positionRestored) {
                if (!uiState.settings.rememberChatPosition || !positionRestored) return@LaunchedEffect
                androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
                    .collect { inProgress ->
                        if (!inProgress && !searching && latestVisibleMessages.isNotEmpty()) {
                            val idx = listState.firstVisibleItemIndex.coerceIn(0, latestVisibleMessages.lastIndex)
                            val anchorId = latestVisibleMessages.getOrNull(idx)?.id
                            com.flowmessage.data.local.ChatScrollPositionStore.save(
                                context = context,
                                threadId = uiState.threadId,
                                anchorMessageId = anchorId,
                                index = listState.firstVisibleItemIndex,
                                offset = listState.firstVisibleItemScrollOffset
                            )
                        }
                    }
            }
            DisposableEffect(uiState.threadId, uiState.settings.rememberChatPosition) {
                onDispose {
                    if (uiState.settings.rememberChatPosition && !searching && latestVisibleMessages.isNotEmpty()) {
                        val idx = listState.firstVisibleItemIndex.coerceIn(0, latestVisibleMessages.lastIndex)
                        val anchorId = latestVisibleMessages.getOrNull(idx)?.id
                        com.flowmessage.data.local.ChatScrollPositionStore.save(
                            context = context,
                            threadId = uiState.threadId,
                            anchorMessageId = anchorId,
                            index = listState.firstVisibleItemIndex,
                            offset = listState.firstVisibleItemScrollOffset
                        )
                    }
                }
            }
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = timelinePadding
            ) {
                itemsIndexed(
                    items = visibleMessages,
                    key = { _, item -> item.localSendId ?: item.id },
                    contentType = { _, _ -> "message" }
                ) { index, msg ->
                    val millis = if (calendar != null) messageMillis(msg) else 0L
                    val isSameSenderAsPrev = index < visibleMessages.lastIndex &&
                        visibleMessages[index + 1].sender == msg.sender
                    val sendFlight = if (animateSends && msg.sender == MessageSender.ME) {
                        val sendId = msg.localSendId ?: msg.id
                        val matchingFlight by remember(sendId) {
                            androidx.compose.runtime.derivedStateOf { sendMotion.active?.takeIf { it.id == sendId } }
                        }
                        matchingFlight
                    } else null
                    val isSelected = msg.id in uiState.selectedMessageIds
                    val isHighlighted = contextMsg?.id == msg.id || highlightedMessageId == msg.id
                    val reminderId = activeReminders[msg.id]?.id
                    val openReminder = remember(reminderId) {
                        reminderId?.let { id ->
                            {
                                interactionFeedback?.feedback(HapticAction.OPEN_MESSAGE_DETAILS)
                                reminderPage = ReminderPage.Details(id)
                            }
                        }
                    }
                    val assessment = spamMetadata[msg.id to msg.dateTimestamp]
                    val warn = assessment?.showWarning == true &&
                        (uiState.settings.spamProtection || assessment.feedback == com.flowmessage.data.local.SpamMetadata.REPORTED)
                    val previewEnabled = !msg.isOtp && uiState.settings.showLinkPreviews &&
                        (msg.sender == MessageSender.ME ||
                            (!uiState.settings.spamProtection || spamRows != null) &&
                            assessment?.showWarning != true)
                    val previewUrl = remember(msg.text, previewEnabled) {
                        if (previewEnabled) viewModel.messagePreviewUrl(msg.text) else null
                    }
                    var linkPreview by remember(previewUrl) {
                        mutableStateOf(previewUrl?.let(viewModel::cachedMessageLinkPreview))
                    }
                    if (allowPreviewUpdates && previewUrl != null && linkPreview == null) {
                        LaunchedEffect(previewUrl) {
                            linkPreview = viewModel.loadMessageLinkPreview(previewUrl)
                        }
                    }
                    if (warn) {
                        Text(
                            text = stringResource(
                                if ("DECEPTIVE_LINK" in assessment.indicators.split(',')) {
                                    R.string.spam_warning_link
                                } else R.string.spam_warning
                            ),
                            color = theme.warningColor,
                            fontSize = scaledSp(12f),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                        )
                    }
                    MessageBubble(
                            message = msg,
                            timeOnly = if (calendar == null) null else remember(calendar, millis) {
                                calendar.time(millis)
                            },
                            translation = translation,
                            sendFlight = sendFlight,
                            hasPendingLinkPreview = previewUrl != null,
                            dateFormat = uiState.settings.dateFormat,
                            use24HourTime = uiState.settings.use24HourTime,
                            smartMessaging = uiState.settings.smartMessaging,
                            showLinkPreviews = previewEnabled,
                            deliveryReportsEnabled = uiState.settings.deliveryReportsEnabled,
                            simSlot = uiState.activeSim,
                            isSelected = isHighlighted,
                            isBatchSelected = isSelected,
                            isFavorite = msg.id in uiState.favoriteMessageIds,
                            hasPreviousMessage = index < visibleMessages.lastIndex && !warn,
                            isSameSenderAsPrev = isSameSenderAsPrev,
                            hasFollowingMessageFromSameSender = index > 0 &&
                                visibleMessages[index - 1].sender == msg.sender,
                            appearance = bubbleAppearance,
                            bubbleTextSizeSp = uiState.settings.bubbleTextSizeSp,
                            coachTarget = if (guideMessageActions && when (guideStep) {
                                GuideStep.REMINDER -> msg.supportsChatReminder()
                                GuideStep.NOTE -> msg.text.isNotBlank()
                                else -> false
                            }) guideTargets.target(GuideTarget.MESSAGE, index) else Modifier,
                            avatarColor = avatarBubbleColor,
                            emailLinksEnabled = !uiState.isSelectionMode,
                            linkPreviewClicksEnabled = !uiState.isSelectionMode,
                            linkPreview = linkPreview,
                            allowLinkPreviewUpdates = linkPreview != null && allowPreviewUpdates,
                            onOpenReminder = openReminder.takeUnless { uiState.isSelectionMode },
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleMessageSelection(msg.id)
                                }
                            },
                            onLongPress = { anchor ->
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleMessageSelection(msg.id)
                                } else {
                                    contextAnchor = anchor
                                    messageMenuPresent = true
                                    contextMsg = msg
                                }
                            },
                            onCopyOtp = {
                                onShowToast(resources.getString(R.string.notification_copied), ToastType.COPY)
                            },
                            onOpenMediaViewer = { attachments, idx ->
                                mediaViewerState = attachments to idx
                            },
                            onRetryMmsDownload = viewModel::retryMmsDownload,
                            onFailedOptions = if (msg.status == MessageStatus.FAILED && !uiState.isSelectionMode) {
                                { anchor -> failedOptions = msg.id to anchor }
                            } else null,
                            onUseFailedContactText = if (msg.localContactText != null) {
                                { viewModel.addFailedContactAsText(msg) }
                            } else null,
                            onShowError = { err ->
                                onShowToast(err, ToastType.ERROR)
                            }
                    )
                    // reverseLayout also places children within a row bottom to top.
                    // Keep the date keyed inside its message to preserve every scroll index.
                    if (calendar != null) {
                        val older = visibleMessages.getOrNull(index + 1)
                        val day = calendar.day(millis)
                        if (older == null || calendar.day(messageMillis(older)) != day) {
                            androidx.compose.runtime.key("date", day) {
                                ChatDateSeparator(calendar, day, millis)
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = uiState.isLoaded && uiState.invertedMessages.isEmpty(),
                enter = motion.contentEnter(scale = 0.98f),
                exit = motion.contentExit(scale = 0.98f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = 32.dp,
                            end = 32.dp,
                            top = if (messagesBehindHeader) timelineTopInset + 16.dp else 16.dp,
                            bottom = timelinePadding.calculateBottomPadding() - 12.dp
                        ),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (uiState.isSearchActive && uiState.searchQuery.isNotBlank()) {
                            stringResource(R.string.chat_no_matches)
                        } else {
                            stringResource(R.string.widget_no_messages_yet)
                        },
                        color = theme.textPrimary,
                        fontSize = scaledSp(16f),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (uiState.isSearchActive && uiState.searchQuery.isNotBlank()) {
                            stringResource(R.string.chat_try_search)
                        } else {
                            stringResource(R.string.chat_start_message)
                        },
                        color = theme.textSecondary,
                        fontSize = scaledSp(13f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Layer 2: Floating Blurred Header & Active TTS Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(10f)
                .onSizeChanged { headerHeightPx = it.height }
                .hazeSourceContent(zIndex = 1f)
        ) {
            AnimatedContent(
                targetState = headerMode,
                transitionSpec = { motion.contentSwap(scale = 0.98f) },
                label = "chatHeaderMode"
            ) { mode ->
                when (mode) {
                    1 -> ChatSelectionHeader(
                        selectedCount = uiState.selectedMessageIds.size,
                        allSelected = uiState.invertedMessages.isNotEmpty() &&
                            uiState.selectedMessageIds.size == uiState.invertedMessages.size,
                        onClose = viewModel::exitSelectionMode,
                        onSelectAll = viewModel::selectAllMessages,
                        onDeleteSelected = {
                            if (uiState.settings.confirmBeforeDeleting) {
                                val count = uiState.selectedMessageIds.size
                                confirmDialog = ChatConfirmDialogState(
                                    title = resources.getString(R.string.chat_delete_messages),
                                    description = resources.getString(R.string.chat_delete_selected_prompt, count),
                                    confirmLabel = resources.getString(R.string.delete),
                                    icon = ConfirmIconType.TRASH,
                                    isDestructive = true,
                                    onConfirm = {
                                        confirmDialog = null
                                        viewModel.deleteSelectedMessages()
                                    }
                                )
                            } else {
                                viewModel.deleteSelectedMessages()
                            }
                        },
                        onOverflowClick = { rect ->
                            selectionMenuAnchor = rect
                            showSelectionMenu = !showSelectionMenu
                        }
                    )

                    2 -> ChatSearchHeader(
                        query = uiState.searchQuery,
                        resultCount = uiState.invertedMessages.size,
                        onQueryChange = viewModel::onSearchQueryChange,
                        onClose = { viewModel.toggleSearch(false) }
                    )

                    else -> ChatNormalHeader(
                        title = safeTitle,
                        subtitle = safeSubtitle,
                        address = conversation?.subtitle ?: conversation?.phoneNumber ?: uiState.threadId,
                        photoUri = conversation?.photoUri,
                        avatarBg = conversation?.avatarBg,
                        hasOtp = uiState.hasOtp,
                        smartMessaging = uiState.settings.smartMessaging,
                        activeSim = uiState.activeSim,
                        isBlocked = conversation?.isBlocked == true,
                        onBack = handleNavigateBack,
                        onAvatarClick = if (conversation == null || conversation.isGroup) null else ({ showContactInfo = true }),
                        onSimClick = { showSimDialog = true },
                        onSearchClick = {
                            interactionFeedback?.feedback(HapticAction.SEARCH_CONVERSATION)
                            preSearchPosition = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                            viewModel.toggleSearch(true)
                        },
                        onOverflowClick = { rect ->
                            interactionFeedback?.feedback(if (showMenu) HapticAction.MODAL_CLOSE else HapticAction.OPEN_DROPDOWN)
                            menuAnchor = rect
                            showMenu = !showMenu
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = uiState.isSpeakingTts,
                enter = motion.expandEnter(),
                exit = motion.expandExit()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(theme.surface)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val loading by viewModel.loadingVoice.collectAsStateWithLifecycle()
                            if (loading) androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp), color = theme.accent, strokeWidth = 2.dp
                            ) else Icon(
                                imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = null,
                                tint = theme.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.chat_reading_message),
                                color = theme.textPrimary,
                                fontSize = scaledSp(13f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(theme.hoverBg)
                                    .clickable { viewModel.openTtsSettings() }
                                    .padding(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = stringResource(R.string.sound_voice_settings),
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFEF4444))
                                    .clickable(onClick = viewModel::stopSpeaking)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = stringResource(R.string.chat_stop_reading),
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.chat_read_aloud_stop),
                                    color = Color.White,
                                    fontSize = scaledSp(11f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = theme.border, thickness = 0.5.dp)
                }
            }
        }

        // Layer 3: Floating Glass Bottom Composer Area
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .zIndex(10f)
                .then(
                    if (reminderPage != null || reminderClosing) {
                        Modifier.graphicsLayer { alpha = 0f }.semantics { hideFromAccessibility() }
                    } else Modifier
                )
                .onSizeChanged { inputBarHeightPx.intValue = it.height }
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        ) {
            if (uiState.replyComposer.disabled) OneWayComposer() else ChatInputBar(
                editorValue = editorValue,
                sendCoachTarget = if (guideStep == GuideStep.SCHEDULE && guideCanSchedule) {
                    guideTargets.target(GuideTarget.SEND)
                } else Modifier,
                quickMessageCoachTarget = if (guideStep == GuideStep.QUICK_MESSAGES) {
                    guideTargets.target(GuideTarget.QUICK_MESSAGE_OPTIONS)
                } else Modifier,
                onInputTextChange = viewModel::updateEditorValue,
                onCommitSpace = viewModel::commitQuickMessageSpace,
                quickMessageBarEnabled = uiState.settings.quickMessageBarEnabled || guideStep == GuideStep.QUICK_MESSAGES,
                quickMessages = barMessages,
                onTranslate = if (uiState.settings.translation.showShortcut) translateDraft else null,
                onTranslationSettings = ::openTranslationSettings,
                translateCoachTarget = if (guideStep == GuideStep.TRANSLATE) {
                    guideTargets.target(GuideTarget.TRANSLATE)
                } else Modifier,
                onOpenQuickMessages = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    guide?.advance(GuideStep.QUICK_MESSAGES)
                    onOpenQuickMessages()
                },
                onInsertQuickMessage = viewModel::insertSavedQuickMessage,
                translationUndo = viewModel.isTranslationUndo,
                onUndoQuickMessage = if (viewModel.canUndoQuickMessage) viewModel::undoQuickMessage else null,
                activeSim = uiState.activeSim,
                typingLinkPreview = uiState.typingLinkPreview,
                pendingAttachments = uiState.pendingAttachments,
                totalMmsBytes = uiState.totalPendingMmsBytes,
                mmsLimitBytes = uiState.effectiveMmsSizeLimitBytes,
                isStagingMedia = uiState.isStagingMedia,
                isSendingMms = uiState.isSendingMms,
                isMmsSupported = uiState.mmsCapabilities.isSupported,
                mmsUnsupportedReason = uiState.mmsCapabilities.reasonIfUnsupported,
                subjectText = uiState.subjectText,
                isSubjectExpanded = uiState.isSubjectExpanded,
                showSubjectToggle = !uiState.settings.mmsShowSubjectField || !uiState.isSubjectExpanded,
                onSubjectChange = viewModel::onSubjectTextChange,
                onToggleSubject = viewModel::toggleSubjectExpanded,
                onRemoveAttachment = viewModel::removeAttachment,
                onUseContactText = viewModel::replaceContactWithText,
                onAttachClick = {
                    interactionFeedback?.feedback(HapticAction.ATTACHMENT_BUTTON)
                    if (showAttachmentPicker || openAttachmentsAfterIme) {
                        openAttachmentsAfterIme = false
                        showAttachmentPicker = false
                    } else {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        openAttachmentsAfterIme = true
                    }
                },
                onEditorFocused = { showAttachmentPicker = false },
                onSimClick = { showSimDialog = true },
                onSendClick = { viewModel.sendMessage() },
                sendMotion = sendMotion.takeIf { animateSends },
                onSendLongPress = { openMessageScheduler(fromAttachments = false) }
            )
            ChatAttachmentPanel(
                translateCoachTarget = if (guideAttachment) guideTargets.target(GuideTarget.TRANSLATE_ATTACHMENT) else Modifier,
                onTranslate = if (translation != null || guideAttachment) translateDraft else null,
                visible = (showAttachmentPicker || guideAttachment) && !uiState.replyComposer.disabled,
                recipient = safeTitle,
                canAttachVCard = uiState.mmsCapabilities.isSupported,
                onDismiss = {
                    showAttachmentPicker = false
                    if (guideAttachment) guide?.advance(GuideStep.TRANSLATE_ATTACHMENT)
                },
                onCamera = {
                    interactionFeedback?.feedback(HapticAction.OPEN_CAMERA)
                    if (uiState.mmsCapabilities.isSupported) {
                        openCamera()
                    } else {
                        onShowToast(uiState.mmsCapabilities.reasonIfUnsupported ?: mmsUnavailable, ToastType.WARNING)
                    }
                },
                onFiles = {
                    if (uiState.mmsCapabilities.isSupported) {
                        runCatching { fileLauncher.launch(arrayOf("*/*")) }.onFailure {
                            onShowToast(resources.getString(R.string.chat_open_files_failed), ToastType.ERROR)
                        }
                    } else {
                        onShowToast(uiState.mmsCapabilities.reasonIfUnsupported ?: mmsUnavailable, ToastType.WARNING)
                    }
                },
                onMedia = {
                    if (uiState.mmsCapabilities.isSupported) {
                        runCatching {
                            mediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        }.onFailure { onShowToast(resources.getString(R.string.chat_open_media_failed), ToastType.ERROR) }
                    } else {
                        onShowToast(uiState.mmsCapabilities.reasonIfUnsupported ?: mmsUnavailable, ToastType.WARNING)
                    }
                },
                onAudio = {
                    if (uiState.mmsCapabilities.isSupported) {
                        runCatching { audioLauncher.launch("audio/*") }.onFailure {
                            onShowToast(resources.getString(R.string.chat_open_audio_failed), ToastType.ERROR)
                        }
                    } else {
                        onShowToast(uiState.mmsCapabilities.reasonIfUnsupported ?: mmsUnavailable, ToastType.WARNING)
                    }
                },
                loadContacts = viewModel::loadShareContacts,
                profile = uiState.settings.userProfile,
                messageFormat = uiState.settings.profileMessageFormat,
                onSaveMessageFormat = viewModel::saveProfileMessageFormat,
                onInsertProfileInfo = viewModel::insertProfileInfo,
                onShowToast = onShowToast,
                onContact = { contact, asVCard ->
                    if (viewModel.addSharedContact(contact, asVCard)) {
                        showAttachmentPicker = false
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                },
                onLocation = { location ->
                    if (uiState.isSendingMms) {
                        onShowToast(resources.getString(R.string.chat_wait_for_mms), ToastType.INFO)
                    } else {
                        showAttachmentPicker = false
                        viewModel.sendMessage(location.mapsUrl())?.let { id ->
                            if (animateSends) sendMotion.start(id, source = null)
                        }
                        interactionFeedback?.feedback(HapticAction.SHARE_LOCATION)
                    }
                },
                onKeep = {
                    showAttachmentPicker = false
                    val payload = KeepNotePayload(title = safeTitle, body = uiState.inputText)
                    GoogleKeepHelper.openInGoogleKeepOrShare(context, payload) { onShowToast(it, ToastType.ERROR) }
                },
                onSubject = if (uiState.settings.mmsShowSubjectField && uiState.isSubjectExpanded) null else {
                    {
                        showAttachmentPicker = false
                        viewModel.toggleSubjectExpanded()
                    }
                },
                subjectExpanded = uiState.isSubjectExpanded,
                onSchedule = { openMessageScheduler(fromAttachments = true) }
            )
        }

        if (animateSends) MessageSendOverlay(sendMotion, motion) { listState.isScrollInProgress }

    // Selection Toolbar Overflow Menu Popup
    ChatSelectionOverflowMenuPopup(
        visible = showSelectionMenu && uiState.selectedMessageIds.isNotEmpty(),
        anchorRect = selectionMenuAnchor,
        onDismiss = { showSelectionMenu = false },
        onAddToKeep = {
            showSelectionMenu = false
            val selected = uiState.invertedMessages.filter { it.id in uiState.selectedMessageIds }
            if (selected.isNotEmpty()) {
                val payload = GoogleKeepHelper.buildKeepNotePayload(
                    messages = selected,
                    conversationTitle = safeTitle,
                    conversationPhone = conversation?.phoneNumber ?: uiState.threadId
                )
                GoogleKeepHelper.openInGoogleKeepOrShare(
                    context = context,
                    payload = payload,
                    onError = { err -> onShowToast(err, ToastType.ERROR) }
                )
                viewModel.exitSelectionMode()
            }
        }
    )

    // Overflow Menu Popup
    val noBlockableSender = stringResource(R.string.blocking_no_matches)
    ChatOverflowMenuPopup(
        onTranslate = if (translation?.identity != null) ({
            showMenu = false
            translation.overrideOpen = true
        }) else null,
        anchorRect = menuAnchor,
        visible = showMenu,
        isDialable = analysis?.isDialable == true,
        isWhatsAppEligible = analysis?.isWhatsAppEligible == true,
        isBlocked = conversation?.isBlocked == true,
        isReadOutLoudEnabled = uiState.settings.readOutLoud != ReadOutLoudOption.OFF,
        replyComposer = uiState.replyComposer,
        onReplyOverride = { enabled ->
            showMenu = false
            viewModel.setManualReplyOverride(enabled)
        },
        onDismiss = { showMenu = false },
        onCall = {
            showMenu = false
            if (conversation != null) {
                RecipientUtils.openDialer(context, conversation) { msg -> onShowToast(msg, ToastType.ERROR) }
            } else {
                RecipientUtils.openDialer(context, uiState.threadId) { msg -> onShowToast(msg, ToastType.ERROR) }
            }
        },
        onWhatsApp = {
            showMenu = false
            if (conversation != null) {
                RecipientUtils.openWhatsApp(context, conversation) { msg -> onShowToast(msg, ToastType.ERROR) }
            } else {
                RecipientUtils.openWhatsApp(context, uiState.threadId) { msg -> onShowToast(msg, ToastType.ERROR) }
            }
        },
        onScheduled = {
            showMenu = false
            onOpenScheduled()
        },
        onSelectMessages = {
            showMenu = false
            viewModel.enterSelectionMode()
        },
        onToggleReadOutLoud = {
            showMenu = false
            viewModel.toggleReadOutLoud()
        },
        onToggleBlock = {
            showMenu = false
            if (conversation != null) showBlocking = true
            else onShowToast(noBlockableSender, ToastType.ERROR)
        },
        onClearMessages = {
            showMenu = false
            if (uiState.settings.confirmBeforeDeleting) {
                confirmDialog = ChatConfirmDialogState(
                    title = resources.getString(R.string.chat_clear_messages),
                    description = resources.getString(R.string.chat_clear_messages_prompt),
                    confirmLabel = resources.getString(R.string.chat_clear_messages),
                    icon = ConfirmIconType.CLEAR,
                    isDestructive = true,
                    onConfirm = {
                        confirmDialog = null
                        viewModel.clearAllMessages()
                    }
                )
            } else {
                viewModel.clearAllMessages()
            }
        },
        onDeleteConversation = {
            showMenu = false
            if (uiState.settings.confirmBeforeDeleting) {
                confirmDialog = ChatConfirmDialogState(
                    title = resources.getString(R.string.chat_delete_conversation),
                    description = resources.getString(R.string.chat_delete_conversation_prompt),
                    confirmLabel = resources.getString(R.string.chat_delete_conversation),
                    icon = ConfirmIconType.TRASH,
                    isDestructive = true,
                    onConfirm = {
                        confirmDialog = null
                        viewModel.deleteConversation()
                    }
                )
            } else {
                viewModel.deleteConversation()
            }
        }
    )

    if (showContactInfo && conversation != null) {
        com.flowmessage.ui.components.ContactInfoSheet(
            conversation, onShowToast, onHidden = { showContactInfo = false }
        )
    }

    var blockSession by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(showBlocking) {
        if (!showBlocking) {
            kotlinx.coroutines.delay(400)
            blockSession++
        }
    }
    androidx.compose.runtime.key(blockSession) {
        BlockingSheet(
            visible = showBlocking,
            conversations = conversation?.let(::listOf),
            singleConversation = true,
            onDismiss = { showBlocking = false },
            onMessage = { message, success -> onShowToast(message, if (success) ToastType.INFO else ToastType.ERROR) }
        )
    }

    ReminderFlow(
        selectedPage = reminderPage,
        manager = viewModel.reminders,
        onPage = {
            reminderClosing = it == null
            reminderPage = it
        },
        onOpenChat = onOpenReminderChat,
        onFlowHidden = {
            reminderClosing = false
            exploringReminder = false
        },
        onToast = onShowToast
    )

    // Message Long-Press Context Popup
    val spamSender = contextMsg?.let { it.senderAddress ?: conversation?.phoneNumber }?.takeIf {
        com.flowmessage.system.BlockAddress.number(it) != null || com.flowmessage.system.BlockAddress.isSender(it)
    }
    val spamUpdateFailed = stringResource(R.string.spam_update_failed)
    val senderAllowed = stringResource(R.string.blocking_exception_added)
    val failed = failedOptions?.let { (id, _) ->
        uiState.invertedMessages.firstOrNull { it.id == id && it.status == MessageStatus.FAILED }
    }
    FailedOptionsMenu(
        visible = failed != null, bounds = failedOptions?.second,
        dismiss = { failedOptions = null },
        resend = { failed?.let { viewModel.resendFailed(it.id) } },
        delete = { failed?.let { requestDelete(it) } }
    )

    MessageContextPopup(
        anchorRect = contextAnchor,
        visible = contextMsg != null,
        message = contextMsg,
        onTranslate = if (translation != null && contextMsg?.eligible() == true && !uiState.isSelectionMode) ({
            contextMsg?.let { translation.open(it.original()) }
            contextMsg = null
        }) else null,
        isSuspectedSpam = contextMsg?.let { spamMetadata[it.id to it.dateTimestamp]?.showWarning } == true,
        onAlwaysAllow = spamSender?.let { sender ->
            {
                contextMsg = null
                coroutineScope.launch {
                    try {
                        viewModel.alwaysAllowSender(sender, com.flowmessage.system.BlockAddress.region(context))
                        onShowToast(senderAllowed, ToastType.INFO)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        onShowToast(spamUpdateFailed, ToastType.ERROR)
                    }
                }
                Unit
            }
        },
        onSpamFeedback = { report ->
            val message = contextMsg
            val threadId = uiState.threadId
            val address = conversation?.phoneNumber
            contextMsg = null
            if (message != null) coroutineScope.launch {
                try {
                    viewModel.reviewSpam(threadId, message, address, report)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    onShowToast(spamUpdateFailed, ToastType.ERROR)
                }
            }
        },
        hasReminder = contextMsg?.id?.let(activeReminders::containsKey) == true,
        guideAction = guideMenuAction,
        guideTarget = guideTargets.target(GuideTarget.MESSAGE_ACTION),
        onClosed = {
            messageMenuPresent = false
            pendingReminderPage?.let {
                reminderPage = it
                if (latestGuideStep == GuideStep.REMINDER) {
                    exploringReminder = true
                    guide?.advance(GuideStep.REMINDER)
                }
            }
            pendingReminderPage = null
        },
        onReminder = {
            val message = contextMsg ?: return@MessageContextPopup
            interactionFeedback?.feedback(HapticAction.MODAL_OPEN)
            val existing = activeReminders[message.id]
            if (existing != null) {
                pendingReminderPage = ReminderPage.Details(existing.id)
                contextMsg = null
            } else {
                val outgoing = message.sender == MessageSender.ME
                val address = message.senderAddress ?: conversation?.phoneNumber
                val snapshot = listOfNotNull(
                    message.subject?.takeIf { it.isNotBlank() },
                    message.text.takeIf { it.isNotBlank() },
                    message.attachments.takeIf { it.isNotEmpty() }?.joinToString { part ->
                        part.fileName?.takeIf { it.isNotBlank() } ?: part.mimeType.substringBefore('/').replaceFirstChar { it.uppercase() }
                    }
                ).distinct().joinToString("\n").ifBlank {
                    if (message.isMms) resources.getString(R.string.chat_multimedia_message) else resources.getString(R.string.chat_empty_message)
                }
                coroutineScope.launch {
                    val sender = if (outgoing) resources.getString(R.string.notification_you) else address?.let {
                        viewModel.reminders.contactName(it)
                    } ?: address ?: safeTitle
                    if (contextMsg?.id == message.id) {
                        pendingReminderPage = ReminderPage.Add(ReminderSource(
                            uiState.threadId, message.id, sender, outgoing, snapshot, message.dateTimestamp, address
                        ))
                        contextMsg = null
                    }
                }
            }
        },
        onDismiss = { contextMsg = null },
        onSendNow = {
            val active = contextMsg ?: return@MessageContextPopup
            val schedId = active.scheduledId ?: active.id
            contextMsg = null
            viewModel.sendScheduledNow(schedId)
        },
        onReschedule = {
            val active = contextMsg ?: return@MessageContextPopup
            rescheduleTarget = active
            contextMsg = null
        },
        onCancelSchedule = {
            val active = contextMsg ?: return@MessageContextPopup
            val schedId = active.scheduledId ?: active.id
            contextMsg = null
            viewModel.cancelScheduledMessage(schedId)
        },
        onAddToKeep = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            val payload = GoogleKeepHelper.buildKeepNotePayload(
                messages = listOf(active),
                conversationTitle = safeTitle,
                conversationPhone = conversation?.phoneNumber ?: uiState.threadId
            )
            GoogleKeepHelper.openInGoogleKeepOrShare(
                context = context,
                payload = payload,
                onError = { err -> onShowToast(err, ToastType.ERROR) }
            )
        },
        onReadAloud = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            viewModel.readMessageAloud(active.text)
        },
        onAddToNote = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            if (latestGuideStep == GuideStep.NOTE) {
                viewModel.messageNoteDraft(active)?.let {
                    guideNoteDraft = it
                    guide?.advance(GuideStep.NOTE)
                }
            } else {
                viewModel.saveMessageToNote(active)
            }
        },
        onCopy = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            if (translation != null && translation.session[active.original()] != null)
                translation.open(active.original(), R.string.tr_copy)
            else copyText(active.text)
        },
        onForward = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            interactionFeedback?.feedback(HapticAction.FORWARD_MESSAGE)
            onForwardMessage(active.text)
        },
        onViewDetails = {
            val active = contextMsg ?: return@MessageContextPopup
            interactionFeedback?.feedback(HapticAction.OPEN_MESSAGE_DETAILS)
            detailsMsg = active
            contextMsg = null
        },
        onSelect = {
            val active = contextMsg ?: return@MessageContextPopup
            viewModel.enterSelectionMode(active.id)
            contextMsg = null
        },
        onDelete = {
            val active = contextMsg ?: return@MessageContextPopup
            contextMsg = null
            requestDelete(active)
        }
    )

    // View Message Details Dialog
    MessageDetailsDialog(
        visible = detailsMsg != null,
        message = detailsMsg,
        contactTitle = safeTitle,
        contactSubtitle = conversation?.subtitle,
        defaultSim = uiState.activeSim,
        inboxSettings = uiState.settings,
        correct = viewModel::correctInbox,
        onDismiss = { detailsMsg = null }
    )

    // SIM Select Dialog
    SimSelectDialog(
        visible = showSimDialog,
        activeSim = uiState.activeSim,
        simCards = uiState.simCards,
        onSelectSim = viewModel::selectSim,
        onDismiss = { showSimDialog = false }
    )

    // Schedule New Message Sheet
    ScheduleSheet(
        visible = showScheduleSheet,
        onDismiss = { showScheduleSheet = false },
        onSchedule = { timestampMs ->
            showScheduleSheet = false
            viewModel.scheduleMessage(timestampMs)
        },
        use24HourTime = uiState.settings.use24HourTime,
        onHidden = { exploringSchedule = false }
    )

    // Reschedule Existing Scheduled Message Sheet
    val activeReschedule = rescheduleTarget
    ScheduleSheet(
        visible = activeReschedule != null,
        onDismiss = { rescheduleTarget = null },
        onSchedule = { newTimestampMs ->
            val target = activeReschedule ?: return@ScheduleSheet
            val schedId = target.scheduledId ?: target.id
            rescheduleTarget = null
            viewModel.rescheduleMessage(schedId, newTimestampMs)
        },
        use24HourTime = uiState.settings.use24HourTime,
        initialTimestamp = activeReschedule?.scheduledTime
    )

    // Confirm Dialog
    val activeConfirm = confirmDialog
    ActionConfirmDialog(
        visible = activeConfirm != null,
        title = activeConfirm?.title.orEmpty(),
        description = activeConfirm?.description.orEmpty(),
        confirmLabel = activeConfirm?.confirmLabel ?: resources.getString(R.string.confirm),
        cancelLabel = resources.getString(R.string.back),
        isDestructive = activeConfirm?.isDestructive ?: true,
        icon = activeConfirm?.icon ?: ConfirmIconType.TRASH,
        onConfirm = { activeConfirm?.onConfirm?.invoke() },
        onDismiss = { confirmDialog = null }
    )


    // Full-screen Media Viewer
    mediaViewerState?.let { (attachments, initialIdx) ->
        MmsMediaViewer(
            attachments = attachments,
            initialIndex = initialIdx,
            onDismiss = { mediaViewerState = null },
            onShowToast = onShowToast
        )
    }

    if (guide != null) {
        val featureOpen = showScheduleSheet || exploringSchedule || reminderPage != null || reminderClosing ||
            rescheduleTarget != null || showSimDialog || showAttachmentPicker || guideNoteDraft != null ||
            translation?.draft != null || translation?.key != null
        val coachStep = guideStep?.takeIf {
            uiState.isLoaded && !featureOpen && (!messageMenuPresent || guideMenuAction != null) &&
                !showMenu && !uiState.isSearchActive && !uiState.isSelectionMode && detailsMsg == null &&
                mediaViewerState == null && confirmDialog == null && it.number != 1 && it.number != 2 && it.isActive
        }
        val coachRole = when (coachStep) {
            GuideStep.QUICK_MESSAGES -> GuideTarget.QUICK_MESSAGE_OPTIONS.takeUnless { uiState.replyComposer.disabled }
            GuideStep.TRANSLATE -> GuideTarget.TRANSLATE.takeIf {
                uiState.settings.translation.showShortcut && !uiState.replyComposer.disabled
            }
            GuideStep.TRANSLATE_ATTACHMENT -> GuideTarget.TRANSLATE_ATTACHMENT.takeIf { guideAttachment }
            GuideStep.SCHEDULE -> GuideTarget.SEND.takeIf { guideCanSchedule }
            GuideStep.REMINDER, GuideStep.NOTE ->
                if (guideMenuAction != null) GuideTarget.MESSAGE_ACTION else GuideTarget.MESSAGE
            else -> null
        }
        val reminderAvailable = coachStep == GuideStep.REMINDER && uiState.invertedMessages.any { it.supportsChatReminder() }
        val noteAvailable = coachStep == GuideStep.NOTE && uiState.invertedMessages.any { it.text.isNotBlank() }
        val instruction = when (coachStep) {
            GuideStep.QUICK_MESSAGES -> if (uiState.replyComposer.disabled) {
                R.string.guide_quick_messages_unavailable
            } else {
                R.string.guide_quick_messages_options
            }
            GuideStep.TRANSLATE -> if (uiState.settings.translation.enabled) 0 else R.string.guide_translate_setup
            GuideStep.TRANSLATE_ATTACHMENT -> R.string.guide_translate_received
            GuideStep.SCHEDULE -> when {
                !guideCanSchedule -> R.string.guide_schedule_unavailable
                guideNeedsText -> R.string.guide_schedule_type
                else -> 0
            }
            GuideStep.REMINDER -> when {
                guideMenuAction != null && contextMsg?.id in activeReminders -> R.string.guide_reminder_manage
                guideMenuAction != null -> R.string.guide_reminder_choose
                !reminderAvailable -> R.string.guide_reminder_unavailable
                else -> R.string.guide_reminder_hold
            }
            GuideStep.NOTE -> when {
                guideMenuAction != null -> R.string.guide_note_choose
                !noteAvailable -> R.string.guide_note_unavailable
                else -> R.string.guide_note_hold
            }
            else -> 0
        }
        CoachMark(
            copy = coachStep?.copyForCoach(instruction),
            targets = guideTargets,
            role = coachRole,
            demonstrateHold = coachRole == GuideTarget.SEND || coachRole == GuideTarget.MESSAGE,
            allowUnanchored = (coachStep == GuideStep.REMINDER && !reminderAvailable) ||
                (coachStep == GuideStep.NOTE && !noteAvailable),
            targetTopInsetPx = if (coachRole == GuideTarget.MESSAGE) headerHeightPx else 0,
            targetBottomInsetPx = if (coachRole == GuideTarget.MESSAGE) inputBarHeightPx.intValue else 0,
            onBack = coachStep?.let { step ->
                {
                    contextMsg = null
                    guide.back(step)
                    if (step == GuideStep.QUICK_MESSAGES) onGuideInbox()
                }
            },
            onNext = {
                contextMsg = null
                coachStep?.let(guide::advance)
            },
            onSkip = guide::skip
        )
        if (guideStep?.isActive == true && (exploringSchedule || exploringReminder || messageMenuPresent && coachStep == null)) {
            GuideSkipButton(guide::skip, Modifier.align(Alignment.TopCenter).statusBarsPadding().zIndex(101f))
        }
    }
    guideNoteDraft?.let { draft ->
        Dialog(
            onDismissRequest = { guideNoteDraft = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
        ) {
            NoteEditorScreen(
                noteId = draft.id,
                onBack = { guideNoteDraft = null },
                onSendAsMessage = {},
                viewModel = hiltViewModel<NotesViewModel>(key = "feature-guide-note"),
                manualDraft = draft,
                onSkipGuide = guide?.takeIf { it.step?.isActive == true }?.let { it::skip }
            )
        }
    }
    }
}

@Composable
private fun ChatNormalHeader(
    onAvatarClick: (() -> Unit)?,
    title: String,
    subtitle: String?,
    address: String?,
    photoUri: String?,
    avatarBg: String?,
    hasOtp: Boolean,
    smartMessaging: Boolean,
    activeSim: Int,
    isBlocked: Boolean,
    onBack: () -> Unit,
    onSimClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOverflowClick: (Rect?) -> Unit
) {
    val theme = LocalFlowTheme.current
    var overflowBounds by remember { mutableStateOf<Rect?>(null) }

    Box(modifier = Modifier.fillMaxWidth()) {
        AdaptiveGlassHeader(
            timelineSource = CHAT_TIMELINE_BACKDROP,
            modifier = Modifier.matchParentSize()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp)
                .padding(top = ChatHeaderTopPadding, bottom = ChatHeaderBottomPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                contentDescription = stringResource(R.string.back),
                tint = theme.textPrimary
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ContactAvatar(
                name = title,
                address = address,
                photoUri = photoUri,
                avatarBg = avatarBg,
                size = 38.dp,
                modifier = if (onAvatarClick == null) Modifier else Modifier.clickable(onClick = onAvatarClick),
                hasOtp = hasOtp,
                isSmartMessaging = smartMessaging
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = theme.textPrimary,
                        fontSize = scaledSp(14.5f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(theme.hoverBg)
                            .clickable(onClick = onSimClick)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chat_sim_number, activeSim),
                            color = theme.textSecondary,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (isBlocked) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFEF4444))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.blocked_status),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                val showSubtitle = !subtitle.isNullOrBlank() &&
                    !subtitle.trim().equals(title.trim(), ignoreCase = true) &&
                    subtitle.any { it.isDigit() }
                if (showSubtitle) {
                    Text(
                        text = subtitle!!,
                        color = theme.textMuted,
                        fontSize = scaledSp(10.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.search_messages),
                tint = theme.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = { onOverflowClick(overflowBounds) },
            modifier = Modifier.onGloballyPositioned { overflowBounds = it.boundsInWindow() }
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.conversation_options),
                tint = theme.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        }
    }
}

@Composable
private fun ChatSelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOverflowClick: (Rect?) -> Unit
) {
    val theme = LocalFlowTheme.current
    var overflowBounds by remember { mutableStateOf<Rect?>(null) }
    Box(modifier = Modifier.fillMaxWidth()) {
        HeaderGradientBackdrop(modifier = Modifier.matchParentSize())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp)
                .padding(top = 10.dp, bottom = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cancel_selection),
                        tint = theme.textPrimary
                    )
                }
                Text(
                    text = stringResource(R.string.blocking_selected, selectedCount),
                    color = theme.textPrimary,
                    fontSize = scaledSp(15f),
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x33969696))
                        .clickable(onClick = onSelectAll)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(if (allSelected) R.string.chat_deselect else R.string.home_all),
                        color = theme.textPrimary,
                        fontSize = scaledSp(11.5f),
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDeleteSelected,
                    enabled = selectedCount > 0
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_selected),
                        tint = theme.dangerColor
                    )
                }
                if (selectedCount > 0) {
                    IconButton(
                        onClick = { onOverflowClick(overflowBounds) },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            overflowBounds = coords.boundsInWindow()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.selection_options),
                            tint = theme.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSearchHeader(
    query: String,
    resultCount: Int,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val textColor = theme.textPrimary
    val hintColor = theme.textMuted

    Box(modifier = Modifier.fillMaxWidth()) {
        HeaderGradientBackdrop(modifier = Modifier.matchParentSize())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = hintColor,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_conversation),
                        color = hintColor,
                        fontSize = scaledSp(14f)
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = textColor, fontSize = scaledSp(14f)),
                    cursorBrush = SolidColor(theme.accentForeground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            if (query.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.chat_results_count, resultCount),
                    color = theme.textMuted,
                    fontSize = scaledSp(11.5f),
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.search_close),
                    tint = hintColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun OneWayComposer() {
    val theme = LocalFlowTheme.current
    val caption = stringResource(R.string.chat_replies_unavailable)
    ThemedMaterial(
        variant = MaterialVariant.SURFACE,
        allowLiquidGlass = true,
        shape = RoundedCornerShape(30.dp),
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clearAndSetSemantics {
                text = AnnotatedString(caption)
                disabled()
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 59.dp).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = theme.textMuted, modifier = Modifier.size(18.dp))
            Text(
                caption,
                color = theme.textSecondary,
                fontSize = scaledSp(14f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalHazeApi::class)
@Composable
private fun ChatInputBar(
    editorValue: TextFieldValue,
    onInputTextChange: (TextFieldValue) -> Unit,
    onCommitSpace: () -> Boolean,
    quickMessageBarEnabled: Boolean,
    onTranslate: (() -> Unit)?,
    onTranslationSettings: () -> Unit,
    translateCoachTarget: Modifier,
    quickMessages: List<QuickMessage>,
    onOpenQuickMessages: () -> Unit,
    onInsertQuickMessage: (QuickMessage) -> Unit,
    translationUndo: Boolean,
    onUndoQuickMessage: (() -> Unit)?,
    activeSim: Int,
    typingLinkPreview: com.flowmessage.data.model.LinkPreviewData?,
    pendingAttachments: List<PendingAttachment>,
    totalMmsBytes: Long,
    mmsLimitBytes: Int,
    isStagingMedia: Boolean,
    isSendingMms: Boolean,
    isMmsSupported: Boolean,
    mmsUnsupportedReason: String?,
    subjectText: String,
    isSubjectExpanded: Boolean,
    showSubjectToggle: Boolean,
    onSubjectChange: (String) -> Unit,
    onToggleSubject: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onUseContactText: (String) -> Unit,
    onAttachClick: () -> Unit,
    onEditorFocused: () -> Unit,
    onSimClick: () -> Unit,
    onSendClick: () -> String?,
    onSendLongPress: () -> Unit,
    sendMotion: MessageSendMotion?,
    sendCoachTarget: Modifier = Modifier,
    quickMessageCoachTarget: Modifier = Modifier
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val hazeState = LocalHazeState.current
    val inputText = editorValue.text
    val isMmsActive = pendingAttachments.isNotEmpty() || subjectText.isNotBlank()
    val canSend = (inputText.isNotBlank() || isMmsActive) && !isSendingMms && !isStagingMedia
    val sendLayout = if (sendMotion != null && motion.allowsMovement) remember { ComposerSendLayout() } else null

    val blurEnabled = theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO && hazeState != null && hazeState.blurEnabled
    val frostedCapsule = theme.style.hasBlurredSurfaces()
    val capsuleBlurRadius = resolveGlassBlurRadius(theme.style, theme.isWallpaperActive) +
        if (frostedCapsule) 8.dp else 0.dp
    val capsuleNoise = when (theme.style) {
        SurfaceStyle.FROSTED_BLUR -> 0.055f
        SurfaceStyle.MONOCHROME -> 0.03f
        else -> 0.015f
    }
    val capsuleTintAlpha = when (theme.style) {
        SurfaceStyle.FROSTED_BLUR -> 0.56f
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> 0.44f
        SurfaceStyle.MONOCHROME -> 0.62f
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1.0f
    }
    val capsuleBg = when (theme.style) {
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> theme.searchBg
        SurfaceStyle.MONOCHROME -> if (theme.isDark) Color(0x9918181B) else Color(0xA6FFFFFF)
        SurfaceStyle.FROSTED_BLUR, SurfaceStyle.MICA, SurfaceStyle.BLUR ->
            theme.surfaceSolid.copy(alpha = capsuleTintAlpha)
    }
    val capsuleFallbackBg = if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.searchBg
    } else {
        theme.surfaceSolid.copy(alpha = resolveGlassFallbackAlpha(theme.style))
    }
    val capsuleBacking = when {
        !frostedCapsule -> Color.Transparent
        theme.wallpaperRenderMode.usesSystemWallpaper ->
            theme.surfaceSolid.copy(alpha = if (theme.style == SurfaceStyle.FROSTED_BLUR) 0.92f else 0.90f)
        else -> theme.surfaceSolid
    }
    val textColor = theme.collectionColors?.inputText?.takeIf { !theme.isWallpaperActive } ?: theme.textPrimary
    val placeholderColor = theme.collectionColors?.placeholder?.takeIf { !theme.isWallpaperActive }
        ?: theme.textSecondary.copy(alpha = 0.78f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (sendLayout != null) Modifier.onGloballyPositioned { sendLayout.controls = it } else Modifier)
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        if (typingLinkPreview != null) {
            LinkPreviewCard(
                preview = typingLinkPreview,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        if (!isMmsSupported && !mmsUnsupportedReason.isNullOrBlank() && pendingAttachments.isNotEmpty()) {
            Text(
                text = mmsUnsupportedReason,
                color = theme.dangerColor,
                fontSize = scaledSp(11.5f),
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 4.dp, start = 4.dp)
            )
        }

        PendingAttachmentsStrip(
            attachments = pendingAttachments,
            totalBytes = totalMmsBytes,
            limitBytes = mmsLimitBytes,
            isStaging = isStagingMedia,
            showSubjectToggle = showSubjectToggle,
            isSubjectExpanded = isSubjectExpanded,
            onToggleSubject = onToggleSubject,
            onRemoveAttachment = onRemoveAttachment
        )
        pendingAttachments.firstOrNull { it.contactText != null }?.let { contact ->
            TextButton(onClick = { onUseContactText(contact.id) }) { Text(stringResource(R.string.use_contact_text)) }
        }

        val capsuleShape = RoundedCornerShape(30.dp)
        val clearInputSurface = catalogGlassSurface()
        val hasActiveBlur = blurEnabled && capsuleBlurRadius > 0.dp
        val sendSurface = when {
            clearInputSurface != null -> SendSurface(capsuleFallbackBg, CircleShape)
            hasActiveBlur -> SendSurface(capsuleBg.compositeOver(capsuleBacking), capsuleShape, theme.border, 0.75.dp)
            else -> SendSurface(capsuleFallbackBg, capsuleShape)
        }

        if (isSubjectExpanded) {
            SubjectComposerField(
                subjectText = subjectText,
                onSubjectChange = onSubjectChange,
                onClose = onToggleSubject,
                containerBg = if (hasActiveBlur) capsuleBg else capsuleFallbackBg,
                textColor = textColor,
                placeholderColor = placeholderColor
            )
        }

        if (onUndoQuickMessage != null) {
            TextButton(onClick = onUndoQuickMessage, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(if (translationUndo) R.string.tr_undo else R.string.undo_shortcut))
            }
        }
        if (quickMessageBarEnabled || onTranslate != null) {
            QuickMessageBar(quickMessages, onInsertQuickMessage, onOpenQuickMessages, quickMessageCoachTarget,
                quickMessageBarEnabled, onTranslate, onTranslationSettings, translateCoachTarget)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 59.dp)
                .then(
                    clearInputSurface ?: if (hasActiveBlur) {
                        Modifier
                            .clip(capsuleShape)
                            .hazeEffect(
                                state = hazeState!!,
                                style = HazeStyle(
                                    backgroundColor = capsuleBacking,
                                    tint = HazeTint(capsuleBg),
                                    blurRadius = capsuleBlurRadius,
                                    noiseFactor = capsuleNoise
                                )
                            ) {
                                if (frostedCapsule) {
                                    canDrawArea = { it.key == WALLPAPER_BACKDROP || it.key == CHAT_TIMELINE_BACKDROP }
                                }
                            }
                            .border(0.75.dp, theme.border, capsuleShape)
                    } else {
                        Modifier.background(capsuleFallbackBg, capsuleShape)
                    }
                )
                .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Plain borderless + button on the text input pill
            Box(
                modifier = Modifier
                    .then(if (sendLayout != null) Modifier.align(Alignment.Bottom).padding(bottom = 5.5.dp) else Modifier)
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAttachClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.attach_media),
                    tint = theme.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (sendLayout != null) {
                        Modifier.onGloballyPositioned { sendLayout.field = it }
                            .layout { measurable, constraints ->
                                val resetHeight = if (inputText.isEmpty()) {
                                    sendMotion?.active?.composerHeight?.value?.roundToInt() ?: 0
                                } else 0
                                val placeable = measurable.measure(
                                    constraints.copy(minHeight = resetHeight.coerceIn(constraints.minHeight, constraints.maxHeight))
                                )
                                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
                            }
                    } else Modifier)
                    .heightIn(min = 44.dp, max = 132.dp)
                    .padding(end = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val inputStyle = TextStyle(color = textColor, fontSize = scaledSp(15f))
                if (inputText.isEmpty()) {
                    Text(
                        text = stringResource(if (isMmsActive) R.string.compose_mms_hint else R.string.compose_sms_hint),
                        color = placeholderColor,
                        style = inputStyle,
                        modifier = if (sendLayout == null) Modifier else Modifier.graphicsLayer {
                            alpha = sendMotion?.active?.placeholderAlpha ?: 1f
                        }
                    )
                }
                QuickMessageTextField(
                    value = editorValue,
                    onValueChange = onInputTextChange,
                    onCommitSpace = onCommitSpace,
                    textStyle = inputStyle,
                    cursorBrush = SolidColor(theme.accentForeground),
                    modifier = Modifier.fillMaxWidth()
                        .then(if (sendLayout != null) Modifier.onGloballyPositioned { sendLayout.textField = it } else Modifier)
                        .onFocusChanged { if (it.isFocused) onEditorFocused() },
                    onTextLayout = { if (sendLayout != null) sendLayout.text = it }
                )
            }

            Row(
                modifier = if (sendLayout != null) Modifier.align(Alignment.Bottom).padding(bottom = 4.5.dp) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ComposerSimButton(slot = activeSim, onClick = onSimClick)

                val sendInteraction = remember { MutableInteractionSource() }
                val sendPressed by sendInteraction.collectIsPressedAsState()
                val sendBg by animateColorAsState(
                    targetValue = when {
                        canSend -> theme.accent
                        theme.isDark -> Color.White.copy(alpha = 0.18f)
                        else -> Color.Black.copy(alpha = 0.08f)
                    },
                    animationSpec = motion.fastEffects(),
                    label = "sendBg"
                )
                val sendIconTint by animateColorAsState(
                    targetValue = when {
                        canSend -> theme.accentText
                        theme.isDark -> Color(0xFFCBD5E1)
                        else -> Color(0xFF475569)
                    },
                    animationSpec = motion.fastEffects(),
                    label = "sendTint"
                )
                val sendScale by animateFloatAsState(
                    targetValue = when {
                        sendPressed -> motion.pressScale(MotionScales.BUTTON_PRESS)
                        canSend -> 1.0f
                        else -> motion.pressScale(0.94f)
                    },
                    animationSpec = motion.spatial(MotionSprings.interactive()),
                    label = "sendScale"
                )

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = sendScale
                            scaleY = sendScale
                        }
                        .clip(CircleShape)
                        .then(sendCoachTarget)
                        .background(sendBg)
                        .combinedClickable(
                            interactionSource = sendInteraction,
                            indication = null,
                            onClick = {
                                if (canSend) {
                                    val fieldHeight = sendLayout?.field?.takeIf { it.isAttached }?.size?.height ?: 0
                                    val source = if (isMmsActive || typingLinkPreview != null) null else
                                        sendLayout?.capture(sendMotion?.root, inputText, sendSurface)
                                    onSendClick()?.let { id -> sendMotion?.start(id, source, fieldHeight) }
                                }
                            },
                            onLongClick = onSendLongPress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowUpward,
                        contentDescription = stringResource(R.string.send_hold_schedule),
                        tint = sendIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun FailedOptionsMenu(
    visible: Boolean, bounds: Rect?, dismiss: () -> Unit, resend: () -> Unit, delete: () -> Unit
) {
    // The caller clears bounds on dismiss. Keep the menu anchored during its exit.
    var displayedBounds by remember { mutableStateOf(bounds) }
    if (visible) displayedBounds = bounds

    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    val transition = rememberTransition(state)
    if (state.isIdle && !visible) return

    val theme = LocalFlowTheme.current
    val pane = LocalAdaptivePaneBounds.current
    val density = LocalDensity.current
    val anchor = pane.localAnchor(displayedBounds)?.takeIf { it.width > 0f && it.height > 0f }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val deleteColor = if (theme.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    BackHandler(enabled = visible) { dismiss() }
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(85f)) {
        val viewportHeight = with(density) { maxHeight.toPx() }
        val viewportWidth = with(density) { maxWidth.toPx() }
        val width = minOf(178.dp, (maxWidth - 32.dp).coerceAtLeast(1.dp))
        val visibleBottom = if (imeBottom > 0 && windowHeight > 0) {
            minOf(viewportHeight, (windowHeight - imeBottom - (pane?.top ?: 0)).toFloat())
        } else {
            viewportHeight
        }
        val margin = with(density) { 16.dp.toPx() }
        val top = with(density) { 48.dp.toPx() }
        val bottomMargin = with(density) { (if (imeBottom > 0) 8.dp else 32.dp).toPx() }
        val bottom = (visibleBottom - bottomMargin).coerceAtLeast(top + 1f)
        val widthPx = with(density) { width.toPx() }
        val maxX = (viewportWidth - widthPx - margin).coerceAtLeast(margin)
        val x = (anchor?.right?.minus(widthPx) ?: maxX).coerceIn(margin, maxX).roundToInt()

        transition.OverlayMenu(onDismiss = dismiss) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = contextMenuPlacement(
                    anchor = anchor,
                    x = x,
                    top = top,
                    bottom = bottom,
                    overlap = with(density) { 14.dp.toPx() },
                    fallbackTop = visibleBottom * 0.30f
                )
                    .width(width)
                    .heightIn(max = with(density) { (bottom - top).toDp() })
            ) {
                Column(
                    Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ChatMenuItemRow(Icons.Outlined.Refresh, theme.textPrimary, stringResource(R.string.resend), theme.textPrimary) {
                        if (visible) {
                            dismiss()
                            resend()
                        }
                    }
                    ChatMenuItemRow(Icons.Outlined.DeleteOutline, deleteColor, stringResource(R.string.delete), deleteColor) {
                        if (visible) {
                            dismiss()
                            delete()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSelectionOverflowMenuPopup(
    visible: Boolean,
    anchorRect: Rect?,
    onDismiss: () -> Unit,
    onAddToKeep: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val pane = LocalAdaptivePaneBounds.current
    val anchor = pane.localAnchor(anchorRect)
    val screenWidthPx = pane?.width?.toFloat() ?: with(density) { config.screenWidthDp.dp.toPx() }
    val menuWidthPx = with(density) { 210.dp.toPx() }
    val topPx = if (anchor != null && anchor.top > 0f) {
        (anchor.top + with(density) { 8.dp.toPx() }).roundToInt().coerceAtLeast(
            with(density) { 40.dp.toPx() }.roundToInt()
        )
    } else {
        with(density) { 64.dp.toPx() }.roundToInt()
    }
    val xPx = if (anchor != null && anchor.width > 0f) {
        (anchor.right - menuWidthPx).roundToInt().coerceIn(16, (screenWidthPx - menuWidthPx - 16).roundToInt().coerceAtLeast(16))
    } else {
        (screenWidthPx - menuWidthPx - with(density) { 16.dp.toPx() }).roundToInt()
    }

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        overlayTransition.OverlayMenu(
            onDismiss = onDismiss,
            modifier = Modifier.offset { IntOffset(xPx, topPx) }
        ) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.width(210.dp)
            ) {
                Column(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(8.dp)
                ) {
                    ChatMenuItemRow(
                        icon = Icons.Outlined.Lightbulb,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_bulb,
                        label = stringResource(R.string.chat_add_to_keep),
                        labelColor = theme.textPrimary,
                        onClick = onAddToKeep
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatOverflowMenuPopup(
    onTranslate: (() -> Unit)?,
    visible: Boolean,
    anchorRect: Rect?,
    isDialable: Boolean,
    isWhatsAppEligible: Boolean,
    isBlocked: Boolean,
    isReadOutLoudEnabled: Boolean,
    replyComposer: ReplyComposerState,
    onReplyOverride: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onScheduled: () -> Unit,
    onSelectMessages: () -> Unit,
    onToggleReadOutLoud: () -> Unit,
    onToggleBlock: () -> Unit,
    onClearMessages: () -> Unit,
    onDeleteConversation: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val pane = LocalAdaptivePaneBounds.current
    val anchor = pane.localAnchor(anchorRect)
    val screenWidthPx = pane?.width?.toFloat() ?: with(density) { config.screenWidthDp.dp.toPx() }
    val menuWidthPx = with(density) { 222.dp.toPx() }
    val topPx = if (anchor != null && anchor.top > 0f) {
        (anchor.top + with(density) { 8.dp.toPx() }).roundToInt().coerceAtLeast(
            with(density) { 40.dp.toPx() }.roundToInt()
        )
    } else {
        with(density) { 64.dp.toPx() }.roundToInt()
    }
    val xPx = if (anchor != null && anchor.width > 0f) {
        (anchor.right - menuWidthPx).roundToInt().coerceIn(16, (screenWidthPx - menuWidthPx - 16).roundToInt().coerceAtLeast(16))
    } else {
        (screenWidthPx - menuWidthPx - with(density) { 16.dp.toPx() }).roundToInt()
    }

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
    ) {
        overlayTransition.OverlayMenu(
            onDismiss = onDismiss,
            modifier = Modifier.offset { IntOffset(xPx, topPx) }
        ) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.width(222.dp)
            ) {
                Column(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    if (isDialable) {
                        ChatMenuItemRow(
                            icon = Icons.Outlined.Call,
                            iconColor = theme.accent,
                            hugeIcon = R.drawable.hi_call02,
                            label = stringResource(R.string.call_contact),
                            labelColor = theme.textPrimary,
                            onClick = onCall
                        )
                    }
                    onTranslate?.let {
                        ChatMenuItemRow(Icons.Outlined.Translate, theme.accent, stringResource(R.string.tr_title),
                            theme.textPrimary, hugeIcon = R.drawable.hi_language_circle, onClick = it)
                    }
                    if (isWhatsAppEligible) {
                        ChatMenuItemRow(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            iconColor = theme.accent,
                            hugeIcon = R.drawable.hi_whatsapp,
                            label = stringResource(R.string.chat_open_whatsapp),
                            labelColor = theme.textPrimary,
                            onClick = onWhatsApp
                        )
                    }
                    ChatMenuItemRow(
                        icon = Icons.Outlined.Schedule,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_calendar_clock,
                        label = stringResource(R.string.menu_scheduled),
                        labelColor = theme.textPrimary,
                        onClick = onScheduled
                    )
                    if (replyComposer.disabled || replyComposer.manuallyEnabled) {
                        ChatMenuItemRow(
                            icon = Icons.Outlined.Lock,
                            iconColor = theme.accent,
                            hugeIcon = if (replyComposer.manuallyEnabled) R.drawable.hi_magic_wand01 else R.drawable.hi_square_unlock01,
                            label = if (replyComposer.manuallyEnabled) stringResource(R.string.chat_replies_use_automatic) else stringResource(R.string.chat_replies_enable_anyway),
                            labelColor = theme.textPrimary,
                            onClick = { onReplyOverride(!replyComposer.manuallyEnabled) }
                        )
                    }
                    ChatMenuItemRow(
                        icon = Icons.Outlined.CheckBox,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_checkmark_square02,
                        label = stringResource(R.string.select_messages),
                        labelColor = theme.textPrimary,
                        onClick = onSelectMessages
                    )
                    ChatMenuItemRow(
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        iconColor = theme.accent,
                        hugeIcon = if (isReadOutLoudEnabled) R.drawable.hi_volume_high else R.drawable.hi_volume_mute01,
                        label = if (isReadOutLoudEnabled) stringResource(R.string.chat_read_aloud_on) else stringResource(R.string.chat_read_aloud_off),
                        labelColor = theme.textPrimary,
                        onClick = onToggleReadOutLoud
                    )
                    ChatMenuItemRow(
                        icon = if (isBlocked) Icons.Outlined.VerifiedUser else Icons.Outlined.Block,
                        iconColor = if (isBlocked) theme.accent else theme.dangerColor,
                        hugeIcon = if (isBlocked) R.drawable.hi_shield_check else R.drawable.hi_unavailable,
                        label = stringResource(R.string.blocking_edit_title),
                        labelColor = if (isBlocked) theme.textPrimary else theme.dangerColor,
                        onClick = onToggleBlock
                    )
                    ChatMenuItemRow(
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = theme.dangerColor,
                        hugeIcon = R.drawable.hi_clean,
                        label = stringResource(R.string.chat_clear_messages),
                        labelColor = theme.dangerColor,
                        onClick = onClearMessages
                    )
                    ChatMenuItemRow(
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = theme.dangerColor,
                        hugeIcon = R.drawable.hi_delete02,
                        label = stringResource(R.string.chat_delete_conversation),
                        labelColor = theme.dangerColor,
                        onClick = onDeleteConversation
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageContextPopup(
    visible: Boolean,
    message: Message?,
    isSuspectedSpam: Boolean,
    onAlwaysAllow: (() -> Unit)?,
    onSpamFeedback: (Boolean) -> Unit,
    anchorRect: Rect?,
    onDismiss: () -> Unit,
    hasReminder: Boolean,
    guideAction: GuideStep?,
    guideTarget: Modifier,
    onClosed: () -> Unit,
    onReminder: () -> Unit,
    onSendNow: () -> Unit,
    onReschedule: () -> Unit,
    onCancelSchedule: () -> Unit,
    onAddToKeep: () -> Unit,
    onReadAloud: () -> Unit,
    onAddToNote: () -> Unit,
    onTranslate: (() -> Unit)?,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onViewDetails: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    var cachedMessage by remember { mutableStateOf(message) }
    var cachedHasReminder by remember { mutableStateOf(hasReminder) }
    if (message != null) {
        cachedMessage = message
        cachedHasReminder = hasReminder
    }
    val activeMessage = message ?: cachedMessage ?: return

    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible && message != null
    val overlayTransition = rememberTransition(transitionState)
    val onFullyClosed by rememberUpdatedState(onClosed)
    val closed = transitionState.isIdle && !transitionState.targetState
    LaunchedEffect(closed) { if (closed) onFullyClosed() }
    if (closed) return

    val theme = LocalFlowTheme.current
    val density = LocalDensity.current

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    val pane = LocalAdaptivePaneBounds.current
    val deleteColor = if (theme.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
    ) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }
        val overlapPx = with(density) { 14.dp.toPx() }
        val visibleBottomPx = if (imeBottomPx > 0 && windowHeightPx > 0) {
            minOf(viewportHeightPx, (windowHeightPx - imeBottomPx - (pane?.top ?: 0)).toFloat())
        } else {
            viewportHeightPx
        }
        val minYPx = with(density) { 48.dp.toPx() }
        val bottomMarginPx = with(density) { (if (imeBottomPx > 0) 8.dp else 32.dp).toPx() }
        val maxYPx = (visibleBottomPx - bottomMarginPx).coerceAtLeast(minYPx + 1f)
        val maxMenuHeight = minOf(420.dp, with(density) { (maxYPx - minYPx).toDp() })
        val menuWidth = minOf(228.dp, (maxWidth - 32.dp).coerceAtLeast(1.dp))
        val menuWidthPx = with(density) { menuWidth.toPx() }
        val anchor = pane.localAnchor(anchorRect)?.takeIf { it.width > 0f && it.height > 0f }
        val isLeftAligned = activeMessage.sender != MessageSender.ME
        val maxXPx = (viewportWidthPx - menuWidthPx - marginPx).coerceAtLeast(marginPx)
        val preferredX = when {
            anchor == null && isLeftAligned -> marginPx
            anchor == null -> maxXPx
            isLeftAligned -> anchor.left
            else -> anchor.right - menuWidthPx
        }
        val xOffset = preferredX.coerceIn(marginPx, maxXPx).roundToInt()
        val menuScroll = rememberScrollState()
        overlayTransition.OverlayMenu(onDismiss) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = contextMenuPlacement(
                    anchor = anchor,
                    x = xOffset,
                    top = minYPx,
                    bottom = maxYPx,
                    overlap = overlapPx,
                    fallbackTop = visibleBottomPx * 0.30f
                )
                    .width(menuWidth)
                    .heightIn(max = maxMenuHeight)
            ) {
                Column(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .drawWithContent {
                            drawContent()
                            val range = menuScroll.maxValue
                            if (range > 0 && range != Int.MAX_VALUE) {
                                val inset = 16.dp.toPx()
                                val track = size.height - 2 * inset
                                if (track > 0f) {
                                    val thumb = track * size.height / (size.height + range)
                                    val top = inset + (track - thumb) * menuScroll.value / range
                                    val edge = 4.dp.toPx()
                                    val x = if (layoutDirection == LayoutDirection.Rtl) edge else size.width - edge
                                    drawLine(theme.textSecondary.copy(alpha = 0.45f), Offset(x, top),
                                        Offset(x, top + thumb), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                }
                            }
                        }
                        .verticalScroll(menuScroll)
                        .padding(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.message_options),
                        color = theme.textPrimary,
                        fontSize = scaledSp(14f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )

                    if (activeMessage.isScheduled) {
                        ChatMenuItemRow(
                            icon = Icons.AutoMirrored.Outlined.Send,
                            iconColor = theme.accent,
                            hugeIcon = R.drawable.hi_sent,
                            label = stringResource(R.string.send_now),
                            labelColor = theme.textPrimary,
                            onClick = onSendNow
                        )
                        ChatMenuItemRow(
                            icon = Icons.Outlined.CalendarToday,
                            iconColor = theme.accent,
                            hugeIcon = R.drawable.hi_calendar_clock,
                            label = stringResource(R.string.reschedule),
                            labelColor = theme.textPrimary,
                            onClick = onReschedule
                        )
                        ChatMenuItemRow(
                            icon = Icons.Outlined.Close,
                            iconColor = deleteColor,
                            hugeIcon = R.drawable.hi_calendar_remove01,
                            label = stringResource(R.string.cancel_schedule),
                            labelColor = deleteColor,
                            onClick = onCancelSchedule
                        )
                    }

                    onTranslate?.let {
                        ChatMenuItemRow(Icons.Outlined.Translate, theme.accent, stringResource(R.string.tr_title),
                            theme.textPrimary, hugeIcon = R.drawable.hi_language_circle, onClick = it)
                    }
                    ChatMenuItemRow(
                        icon = Icons.Outlined.ContentCopy,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_copy01,
                        label = stringResource(R.string.copy),
                        labelColor = theme.textPrimary,
                        onClick = onCopy
                    )
                    ChatMenuItemRow(
                        icon = Icons.AutoMirrored.Outlined.Forward,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_arrow_turn_forward,
                        label = stringResource(R.string.forward),
                        labelColor = theme.textPrimary,
                        onClick = onForward
                    )
                    ChatMenuItemRow(
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_volume_high,
                        label = stringResource(R.string.read_aloud),
                        labelColor = theme.textPrimary,
                        onClick = onReadAloud
                    )
                    ChatMenuItemRow(
                        icon = Icons.Outlined.Lightbulb,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_bulb,
                        label = stringResource(R.string.chat_add_to_keep),
                        labelColor = theme.textPrimary,
                        onClick = onAddToKeep
                    )
                    ChatMenuItemRow(
                        icon = Icons.Outlined.Description,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_note_add,
                        label = stringResource(R.string.add_to_note),
                        labelColor = theme.textPrimary,
                        coachTarget = guideTarget.takeIf { guideAction == GuideStep.NOTE },
                        onClick = onAddToNote
                    )
                    if (activeMessage.supportsChatReminder()) {
                        ChatMenuItemRow(
                            icon = Icons.Outlined.Notifications,
                            iconColor = theme.accent,
                            hugeIcon = R.drawable.hi_notification01,
                            label = if (cachedHasReminder) stringResource(R.string.chat_manage_reminder) else stringResource(R.string.chat_add_reminder),
                            labelColor = theme.textPrimary,
                            coachTarget = guideTarget.takeIf { guideAction == GuideStep.REMINDER },
                            onClick = onReminder
                        )
                    }
                    ChatMenuItemRow(
                        icon = Icons.Outlined.Info,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_information_circle,
                        label = stringResource(R.string.view_details),
                        labelColor = theme.textPrimary,
                        onClick = onViewDetails
                    )
                    ChatMenuItemRow(
                        icon = Icons.Outlined.CheckBox,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_checkmark_square02,
                        label = stringResource(R.string.select),
                        labelColor = theme.textPrimary,
                        onClick = onSelect
                    )
                    HorizontalDivider(color = theme.border, thickness = 0.5.dp)
                    if (activeMessage.sender != MessageSender.ME && activeMessage.dateTimestamp > 0) {
                        if (isSuspectedSpam) {
                            ChatMenuItemRow(
                                icon = Icons.Outlined.CheckBox,
                                iconColor = theme.accent,
                                hugeIcon = R.drawable.hi_shield_check,
                                label = stringResource(R.string.spam_not_spam),
                                labelColor = theme.textPrimary,
                                onClick = { onSpamFeedback(false) }
                            )
                            if (onAlwaysAllow != null) {
                                ChatMenuItemRow(
                                    icon = Icons.Outlined.Info,
                                    iconColor = theme.accent,
                                    hugeIcon = R.drawable.hi_shield_check,
                                    label = stringResource(R.string.spam_always_allow),
                                    labelColor = theme.textPrimary,
                                    onClick = onAlwaysAllow
                                )
                            }
                        }
                        ChatMenuItemRow(
                            icon = Icons.Outlined.Info,
                            iconColor = theme.warningColor,
                            hugeIcon = R.drawable.hi_information_circle,
                            label = stringResource(R.string.spam_report),
                            labelColor = theme.textPrimary,
                            onClick = { onSpamFeedback(true) }
                        )
                    }
                    ChatMenuItemRow(
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = deleteColor,
                        hugeIcon = R.drawable.hi_delete02,
                        label = stringResource(R.string.delete),
                        labelColor = deleteColor,
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

private fun Message.supportsChatReminder(): Boolean = !isScheduled && dateTimestamp > 0 &&
    (id.startsWith("msg_") || id.startsWith("mms_")) &&
    status != MessageStatus.SENDING && status != MessageStatus.FAILED

@Composable
private fun ChatMenuItemRow(
    icon: ImageVector,
    iconColor: Color,
    label: String,
    labelColor: Color,
    hugeIcon: Int = 0,
    coachTarget: Modifier? = null,
    onClick: () -> Unit
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(coachTarget != null, placed) {
        if (coachTarget != null && placed) bringIntoView.bringIntoView()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (coachTarget != null) coachTarget.bringIntoViewRequester(bringIntoView).onPlaced { placed = true } else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(17.dp),
            hugeIcon = hugeIcon
        )
        Text(
            text = label,
            color = labelColor,
            fontSize = scaledSp(13f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MessageDetailsDialog(
    visible: Boolean,
    message: Message?,
    contactTitle: String,
    contactSubtitle: String?,
    defaultSim: Int,
    inboxSettings: com.flowmessage.data.model.AppSettings,
    correct: (Message, String?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var cachedMessage by remember { mutableStateOf(message) }
    if (message != null) cachedMessage = message
    val activeMessage = message ?: cachedMessage ?: return

    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible && message != null
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val labelColor = if (theme.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val statusText = when {
        activeMessage.isScheduled -> stringResource(R.string.chat_message_scheduled)
        activeMessage.status == MessageStatus.DELIVERED || activeMessage.status == MessageStatus.READ -> stringResource(R.string.chat_message_delivered)
        activeMessage.status == MessageStatus.FAILED -> activeMessage.lastError ?: stringResource(R.string.chat_message_failed)
        activeMessage.status == MessageStatus.SENDING -> stringResource(R.string.chat_message_sending)
        else -> stringResource(R.string.chat_message_sent)
    }

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(80f),
        contentAlignment = Alignment.BottomCenter
    ) {
        overlayTransition.OverlayScrim(Color.Black.copy(alpha = 0.45f), onDismiss)
        overlayTransition.OverlaySurface(
            enter = ModalMotion.sheetEnter(),
            exit = ModalMotion.sheetExit()
        ) {
            ThemedMaterial(
                variant = MaterialVariant.SURFACE,
                allowLiquidGlass = true,
                glassSheet = true,
                glassModal = true,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 12.dp, bottom = 24.dp)
                ) {
                    // Drag handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(theme.textMuted.copy(alpha = 0.40f))
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(
                            text = stringResource(R.string.message_details),
                            color = theme.textPrimary,
                            fontSize = scaledSp(20f),
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if (!activeMessage.isScheduled) {
                            CategoryCorrection(activeMessage, inboxSettings, correct)
                        }
                        DetailRow(
                            label = stringResource(R.string.chat_message_from),
                            value = if (activeMessage.sender == MessageSender.ME) {
                                stringResource(R.string.chat_outgoing_me)
                            } else if (!contactSubtitle.isNullOrBlank() && contactSubtitle != contactTitle) {
                                "$contactTitle ($contactSubtitle)"
                            } else {
                                contactTitle
                            },
                            labelColor = labelColor,
                            valueColor = theme.textPrimary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            label = if (activeMessage.sender == MessageSender.ME) stringResource(R.string.chat_sent_time) else stringResource(R.string.chat_received_time),
                            value = activeMessage.dateLabel ?: activeMessage.timestamp,
                            labelColor = labelColor,
                            valueColor = theme.textPrimary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            label = stringResource(R.string.message_delivery_channel),
                            value = "${if (activeMessage.isMms) "MMS" else "SMS"} • SIM ${activeMessage.simSlot ?: defaultSim}",
                            labelColor = labelColor,
                            valueColor = theme.textPrimary
                        )
                        if (activeMessage.isMms) {
                            if (!activeMessage.subject.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                DetailRow(
                                    label = stringResource(R.string.message_subject),
                                    value = activeMessage.subject,
                                    labelColor = labelColor,
                                    valueColor = theme.textPrimary
                                )
                            }
                            if (activeMessage.attachments.isNotEmpty() || (activeMessage.mmsSize ?: 0L) > 0L) {
                                Spacer(modifier = Modifier.height(12.dp))
                                val sizeLabel = activeMessage.mmsSize?.takeIf { it > 0L }?.let { formatAttachmentSize(it) }
                                val attachmentCount = stringResource(R.string.chat_attachment_count, activeMessage.attachments.size)
                                val attLabel = buildString {
                                    if (activeMessage.attachments.isNotEmpty()) {
                                        append(attachmentCount)
                                    }
                                    if (sizeLabel != null) {
                                        if (isNotEmpty()) append(" • ")
                                        append(sizeLabel)
                                    }
                                }
                                DetailRow(
                                    label = stringResource(R.string.message_media_size),
                                    value = attLabel.ifEmpty { "MMS" },
                                    labelColor = labelColor,
                                    valueColor = theme.textPrimary
                                )
                            }
                            if (activeMessage.groupRecipients.size > 1) {
                                Spacer(modifier = Modifier.height(12.dp))
                                DetailRow(
                                    label = stringResource(R.string.chat_group_recipients, activeMessage.groupRecipients.size),
                                    value = activeMessage.groupRecipients.joinToString(", "),
                                    labelColor = labelColor,
                                    valueColor = theme.textPrimary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            label = stringResource(R.string.message_status),
                            value = statusText,
                            labelColor = labelColor,
                            valueColor = if (theme.isMonochrome) theme.textPrimary else theme.accent
                        )

                        Spacer(modifier = Modifier.height(20.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                .border(
                                    1.dp,
                                    if (theme.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f),
                                    CircleShape
                                )
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.close),
                                color = theme.textPrimary,
                                fontSize = scaledSp(14f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
            color = labelColor,
            fontSize = scaledSp(11.5f),
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = scaledSp(15f),
            fontWeight = FontWeight.Medium
        )
    }
}
