package com.flowmessage.ui.screens.compose


import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.graphicsLayer
import com.flowmessage.ui.components.HeaderFadeExtension
import com.flowmessage.ui.components.ProgressiveHeaderBackdrop
import com.flowmessage.ui.components.hasBlurredSurfaces
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.flowmessage.ui.theme.catalogGlassSurface
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ComposerSimButton
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.LinkPreviewCard
import com.flowmessage.ui.components.PendingAttachmentsStrip
import com.flowmessage.ui.components.ScheduleSheet
import com.flowmessage.ui.components.SimSelectDialog
import com.flowmessage.ui.components.SubjectComposerField
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.motionItem
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.ui.screens.chat.ChatAttachmentPanel
import com.flowmessage.ui.screens.chat.QuickMessageBar
import com.flowmessage.ui.screens.chat.insertQuickMessage
import com.flowmessage.ui.screens.chat.rememberChatTranslation
import com.flowmessage.ui.screens.chat.DraftPreview
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import com.flowmessage.util.GoogleKeepHelper
import com.flowmessage.util.KeepNotePayload
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ComposeScreen(
    onBack: () -> Unit,
    onNavigateToChat: (threadId: String, sentMessageId: String?) -> Unit,
    onShowToast: (String, ToastType) -> Unit,
    onOpenQuickMessages: () -> Unit,
    onOpenTranslate: (Boolean) -> Unit,
    forwardedDraft: String? = null,
    onConsumeForwardedDraft: () -> Unit = {},
    viewModel: ComposeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val mmsUnavailable = stringResource(R.string.mms_unavailable)
    val composeTitle = stringResource(R.string.new_conversation)
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(forwardedDraft) {
        forwardedDraft?.let {
            viewModel.onInputTextChange(it)
            onConsumeForwardedDraft()
        }
    }
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionFeedback = LocalInteractionFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val recipientFocusRequester = remember { FocusRequester() }

    var showSimDialog by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showAttachmentPicker by remember { mutableStateOf(false) }
    var openAttachmentsAfterIme by remember { mutableStateOf(false) }
    val prefs = uiState.settings.translation
    val translation = rememberChatTranslation("compose", null, prefs, emptyList())
    var editor by remember { mutableStateOf(TextFieldValue(uiState.inputText, TextRange(uiState.inputText.length))) }
    var undo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.inputText) {
        if (editor.text != uiState.inputText) {
            editor = TextFieldValue(uiState.inputText, TextRange(uiState.inputText.length))
            undo = null
        }
    }
    LaunchedEffect(prefs.enabled) { if (!prefs.enabled) undo = null }
    fun edit(next: TextFieldValue) {
        if (next.text.length > 1000) {
            onShowToast(resources.getString(R.string.compose_length_limit), ToastType.INFO)
            return
        }
        if (next.text != editor.text) {
            undo = null
            viewModel.onInputTextChange(next.text)
        }
        editor = next
    }
    fun hideInput() {
        focusManager.clearFocus()
        keyboardController?.hide()
        showAttachmentPicker = false
        openAttachmentsAfterIme = false
    }
    val translateDraft: () -> Unit = {
        hideInput()
        when {
            !prefs.enabled -> onOpenTranslate(false)
            editor.text.isBlank() -> onShowToast(resources.getString(R.string.tr_enter), ToastType.INFO)
            translation != null -> translation.draft = editor.text
        }
    }
    translation?.draft?.let { original ->
        translation.DraftPreview(original, replace = { before, after ->
            if (editor.text == before) {
                edit(TextFieldValue(after, TextRange(after.length)))
                if (editor.text == after) undo = before
            }
        }, openPacks = { onOpenTranslate(true) }, save = {})
    }
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(openAttachmentsAfterIme) {
        if (openAttachmentsAfterIme) {
            withTimeoutOrNull(700) { snapshotFlow { imeInsets.getBottom(density) }.first { it == 0 } }
            showAttachmentPicker = true
            openAttachmentsAfterIme = false
        }
    }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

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
            viewModel.addAttachments(uris, HapticAction.SELECT_DOCUMENT)
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            showAttachmentPicker = false
            viewModel.addAttachments(uris, HapticAction.SELECT_DOCUMENT)
        }
    }

    fun openMmsPicker(errorMessage: String, launch: () -> Unit) {
        if (!uiState.mmsCapabilities.isSupported) {
            onShowToast(uiState.mmsCapabilities.reasonIfUnsupported ?: mmsUnavailable, ToastType.WARNING)
            return
        }
        if (!uiState.isStagingMedia) {
            runCatching(launch).onFailure { onShowToast(errorMessage, ToastType.ERROR) }
        }
    }

    LaunchedEffect(Unit) {
        if (uiState.recipients.isEmpty()) {
            runCatching { recipientFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ComposeUiEvent.ShowToast -> {
                    val toastType = when (event.kind) {
                        ComposeToastKind.SEND -> ToastType.SEND
                        ComposeToastKind.CLOCK -> ToastType.CLOCK
                        ComposeToastKind.WARNING -> ToastType.WARNING
                        ComposeToastKind.ERROR -> ToastType.ERROR
                        ComposeToastKind.INFO -> ToastType.INFO
                    }
                    onShowToast(event.message, toastType)
                }
                is ComposeUiEvent.NavigateToChat -> onNavigateToChat(event.threadId, event.sentMessageId)
                ComposeUiEvent.NavigateBack -> onBack()
            }
        }
    }

    BackHandler {
        if (openAttachmentsAfterIme) openAttachmentsAfterIme = false else onBack()
    }

    val tintAlpha = com.flowmessage.ui.theme.resolveGlassTintAlpha(theme.style, theme.isDark, theme.isWallpaperActive)
    val boxBg = when (theme.style) {
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> theme.searchBg
        SurfaceStyle.MONOCHROME -> if (theme.isDark) Color(0xE618181B) else Color(0xEBFFFFFF)
        SurfaceStyle.FROSTED_BLUR, SurfaceStyle.MICA, SurfaceStyle.BLUR ->
            theme.surfaceSolid.copy(alpha = tintAlpha)
    }
    val boxBorder = com.flowmessage.ui.theme.resolveGlassBorderColor(theme.style, theme.isDark, theme.border)
    val textColor = theme.textPrimary
    val placeholderColor = theme.textMuted

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                    contentDescription = stringResource(R.string.back),
                    tint = theme.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = composeTitle,
                color = theme.textPrimary,
                fontSize = scaledSp(17f),
                fontWeight = FontWeight.Bold
            )
        }

        // Recipient Chip Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(boxBg)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.recipient_to),
                color = theme.textSecondary,
                fontSize = scaledSp(13.5f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 8.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(max = 96.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.recipients.forEach { recipient ->
                        val chipBg = when {
                            theme.isDark && theme.isMonochrome -> Color.White.copy(alpha = 0.12f)
                            theme.isDark -> theme.accent.copy(alpha = 0.14f)
                            else -> theme.accent.copy(alpha = 0.08f)
                        }
                        val chipBorder = when {
                            theme.isDark && theme.isMonochrome -> Color.White.copy(alpha = 0.22f)
                            theme.isDark -> theme.accent.copy(alpha = 0.40f)
                            else -> theme.accent.copy(alpha = 0.25f)
                        }
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .widthIn(max = 180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(14.dp))
                                .padding(start = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = recipient.name ?: recipient.phoneNumber,
                                color = if (theme.isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A),
                                fontSize = scaledSp(12.5f),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.removeRecipient(recipient.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.recipient_remove),
                                    tint = if (theme.isDark) Color(0xFFCBD5E1) else Color(0xFF64748B),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .widthIn(min = 120.dp)
                            .weight(1f, fill = false),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (uiState.recipientInput.isEmpty()) {
                            Text(
                                text = stringResource(if (uiState.recipients.isEmpty()) R.string.recipient_input_hint else R.string.recipient_add_more),
                                color = placeholderColor,
                                fontSize = scaledSp(13.5f),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.recipientInput,
                            onValueChange = viewModel::onRecipientTextChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                textDirection = TextDirection.ContentOrLtr,
                                color = textColor,
                                fontSize = scaledSp(13.5f),
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(theme.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { viewModel.commitRecipientInput() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(recipientFocusRequester)
                                .onFocusChanged { if (it.isFocused) showAttachmentPicker = false }
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        keyEvent.key == Key.Backspace &&
                                        uiState.recipientInput.isEmpty()
                                    ) {
                                        viewModel.removeLastRecipientIfInputEmpty()
                                        true
                                    } else {
                                        false
                                    }
                                }
                        )
                    }
                }
            }
        }

        // Suggestions or Empty Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .hazeSourceContent()
        ) {
            if (uiState.suggestions.isNotEmpty()) {
                val suggestionsState = rememberLazyListState()
                val fadeSuggestions = !theme.style.hasBlurredSurfaces()
                val topPadding = if (fadeSuggestions) HeaderFadeExtension else 0.dp
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = suggestionsState,
                    contentPadding = PaddingValues(top = topPadding)
                ) {
                    items(
                        items = uiState.suggestions,
                        key = { it.id }
                    ) { suggestion ->
                        Column(modifier = motionItem(motion)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.addRecipient(
                                            nameOrPhone = suggestion.title,
                                            explicitPhone = suggestion.subtitle,
                                            photoUri = suggestion.photoUri,
                                            avatarBg = suggestion.avatarBg
                                        )
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ContactAvatar(
                                    name = suggestion.title,
                                    address = suggestion.subtitle,
                                    photoUri = suggestion.photoUri,
                                    avatarBg = suggestion.avatarBg,
                                    size = 40.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggestion.title,
                                        color = theme.textPrimary,
                                        fontSize = scaledSp(14f),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (suggestion.subtitle.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = suggestion.subtitle,
                                            color = theme.textSecondary,
                                            fontSize = scaledSp(12f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = theme.border, thickness = 0.5.dp)
                        }
                    }
                }
                if (fadeSuggestions) {
                    ProgressiveHeaderBackdrop(
                        modifier = Modifier.fillMaxWidth()
                            .height(HeaderFadeExtension * 2)
                            .graphicsLayer {
                                alpha = if (suggestionsState.firstVisibleItemIndex > 0) {
                                    1f
                                } else {
                                    (suggestionsState.firstVisibleItemScrollOffset / topPadding.toPx())
                                        .coerceIn(0f, 1f)
                                }
                            }
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.start_sms_thread),
                        color = theme.textPrimary,
                        fontSize = scaledSp(15.5f),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (uiState.recipients.isNotEmpty()) {
                            stringResource(
                                R.string.composer_recipient_count_and_sim,
                                uiState.recipients.size,
                                uiState.activeSim
                            )
                        } else {
                            stringResource(R.string.composer_recipient_prompt_and_sim, uiState.activeSim)
                        },
                        color = theme.textSecondary,
                        fontSize = scaledSp(13f),
                        lineHeight = scaledSp(18f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Bottom Composer Area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 10.dp)
        ) {
            undo?.let { original ->
                TextButton(onClick = { edit(TextFieldValue(original, TextRange(original.length))) },
                    modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.tr_undo)) }
            }
            if (uiState.settings.quickMessageBarEnabled || prefs.showShortcut) {
                QuickMessageBar(
                    messages = remember(uiState.settings.quickMessages) {
                        uiState.settings.quickMessages.filter { it.showInBar }
                    },
                    onInsert = { if (it.message.isNotEmpty()) edit(insertQuickMessage(editor, it.message)) },
                    onOpenSettings = { hideInput(); onOpenQuickMessages() },
                    optionsCoachTarget = Modifier,
                    showMessages = uiState.settings.quickMessageBarEnabled,
                    onTranslate = if (prefs.showShortcut) translateDraft else null,
                    onTranslationSettings = { hideInput(); onOpenTranslate(false) },
                    translateCoachTarget = Modifier
                )
            }
            if (uiState.typingLinkPreview != null) {
                LinkPreviewCard(
                    preview = uiState.typingLinkPreview!!,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            PendingAttachmentsStrip(
                attachments = uiState.pendingAttachments,
                totalBytes = uiState.totalPendingMmsBytes,
                limitBytes = uiState.effectiveMmsSizeLimitBytes,
                isStaging = uiState.isStagingMedia,
                showSubjectToggle = !uiState.settings.mmsShowSubjectField || !uiState.isSubjectExpanded,
                isSubjectExpanded = uiState.isSubjectExpanded,
                onToggleSubject = viewModel::toggleSubjectExpanded,
                onRemoveAttachment = viewModel::removeAttachment
            )

            uiState.pendingAttachments.firstOrNull { it.contactText != null }?.let { contact ->
                TextButton(onClick = { viewModel.replaceContactWithText(contact.id) }) {
                    Text(stringResource(R.string.use_contact_text))
                }
            }

            if (uiState.isSubjectExpanded) {
                SubjectComposerField(
                    subjectText = uiState.subjectText,
                    onSubjectChange = viewModel::onSubjectTextChange,
                    onClose = viewModel::toggleSubjectExpanded,
                    containerBg = boxBg,
                    textColor = textColor,
                    placeholderColor = placeholderColor
                )
            }

            val clearInputSurface = catalogGlassSurface()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 59.dp)
                    .then(clearInputSurface ?: Modifier.background(boxBg, RoundedCornerShape(30.dp)))
                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Plain borderless + button on the text input pill
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable {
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
                        .heightIn(min = 44.dp, max = 132.dp)
                        .padding(end = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val inputStyle = TextStyle(color = textColor, fontSize = scaledSp(15f))
                    if (uiState.inputText.isEmpty()) {
                        Text(
                            text = stringResource(if (uiState.isMmsMode) R.string.compose_mms_hint else R.string.compose_sms_hint),
                            color = placeholderColor,
                            style = inputStyle
                        )
                    }
                    BasicTextField(
                        value = editor,
                        onValueChange = ::edit,
                        textStyle = inputStyle.copy(textDirection = TextDirection.Content),
                        cursorBrush = SolidColor(theme.accent),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) showAttachmentPicker = false }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ComposerSimButton(slot = uiState.activeSim, onClick = { showSimDialog = true })

                    val enabled = uiState.isSendEnabled
                    val sendBg = when {
                        enabled -> theme.accent
                        theme.isDark -> Color.White.copy(alpha = 0.18f)
                        else -> Color.Black.copy(alpha = 0.08f)
                    }
                    val sendBorder = when {
                        enabled -> theme.accent
                        theme.isDark -> Color.White.copy(alpha = 0.18f)
                        else -> Color.Black.copy(alpha = 0.12f)
                    }
                    val sendTint = when {
                        enabled -> theme.accentText
                        theme.isDark -> Color(0xFFCBD5E1)
                        else -> Color(0xFF475569)
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(sendBg)
                            .combinedClickable(
                                onClick = {
                                    if (enabled) {
                                        viewModel.sendMessages()
                                    } else if (uiState.totalRecipientsCount == 0) {
                                        onShowToast(resources.getString(R.string.compose_recipient_required), ToastType.INFO)
                                    } else if (uiState.inputText.isBlank()) {
                                        onShowToast(resources.getString(R.string.compose_message_required), ToastType.INFO)
                                    }
                                },
                                onLongClick = {
                                    if (uiState.totalRecipientsCount == 0) {
                                        onShowToast(resources.getString(R.string.compose_recipient_required), ToastType.INFO)
                                    } else if (uiState.inputText.isBlank()) {
                                        onShowToast(resources.getString(R.string.compose_message_required), ToastType.INFO)
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        coroutineScope.launch {
                                            delay(120L)
                                            showScheduleSheet = true
                                        }
                                    }
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.send_hold_schedule),
                            tint = sendTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        ChatAttachmentPanel(
            visible = showAttachmentPicker,
            onTranslate = if (translation != null) translateDraft else null,
            recipient = null,
            canAttachVCard = uiState.mmsCapabilities.isSupported,
            onDismiss = { showAttachmentPicker = false },
            onCamera = {
                openMmsPicker(resources.getString(R.string.chat_camera_launch_failed)) {
                    interactionFeedback?.feedback(HapticAction.OPEN_CAMERA)
                    openCamera()
                }
            },
            onFiles = {
                openMmsPicker("Unable to open files") { fileLauncher.launch(arrayOf("*/*")) }
            },
            onMedia = {
                openMmsPicker("Unable to open media") {
                    mediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
            },
            onAudio = {
                openMmsPicker("Unable to open audio") { audioLauncher.launch("audio/*") }
            },
            onKeep = {
                showAttachmentPicker = false
                val payload = KeepNotePayload(title = composeTitle, body = uiState.inputText)
                GoogleKeepHelper.openInGoogleKeepOrShare(context, payload) { onShowToast(it, ToastType.ERROR) }
            },
            onSubject = if (uiState.settings.mmsShowSubjectField && uiState.isSubjectExpanded) null else {
                {
                    showAttachmentPicker = false
                    viewModel.toggleSubjectExpanded()
                }
            },
            subjectExpanded = uiState.isSubjectExpanded,
            loadContacts = viewModel::loadShareContacts,
            profile = uiState.settings.userProfile,
            messageFormat = uiState.settings.profileMessageFormat,
            onSaveMessageFormat = viewModel::saveProfileMessageFormat,
            onInsertProfileInfo = viewModel::insertProfileInfo,
            onShowToast = onShowToast,
            onContact = { contact, asVCard ->
                val added = if (asVCard) {
                    viewModel.addContactVCard(contact)
                } else {
                    viewModel.appendSharedText(contact.asText()).also { success ->
                        if (!success) onShowToast(resources.getString(R.string.compose_shorten_for_contact), ToastType.INFO)
                    }
                }
                if (added) {
                    showAttachmentPicker = false
                    interactionFeedback?.feedback(HapticAction.BUTTON_TAP)
                }
            },
            onLocation = { location ->
                if (viewModel.appendSharedText(location.mapsUrl())) {
                    showAttachmentPicker = false
                    interactionFeedback?.feedback(HapticAction.SHARE_LOCATION)
                } else {
                    onShowToast(resources.getString(R.string.compose_shorten_for_location), ToastType.INFO)
                }
            },
            onSchedule = {
                when {
                    uiState.totalRecipientsCount == 0 ->
                        onShowToast(resources.getString(R.string.compose_recipient_required), ToastType.INFO)
                    uiState.isMmsMode ->
                        onShowToast(resources.getString(R.string.compose_schedule_sms_only), ToastType.INFO)
                    uiState.inputText.isBlank() ->
                        onShowToast(resources.getString(R.string.compose_message_required), ToastType.INFO)
                    else -> {
                        showAttachmentPicker = false
                        showScheduleSheet = true
                    }
                }
            }
        )
        }

    SimSelectDialog(
        visible = showSimDialog,
        activeSim = uiState.activeSim,
        simCards = uiState.simCards,
        onSelectSim = viewModel::selectSim,
        onDismiss = { showSimDialog = false }
    )

    ScheduleSheet(
        visible = showScheduleSheet,
        onDismiss = { showScheduleSheet = false },
        onSchedule = { scheduledTimeMs ->
            showScheduleSheet = false
            viewModel.scheduleMessages(scheduledTimeMs)
        },
        use24HourTime = uiState.settings.use24HourTime
    )

    }
}
