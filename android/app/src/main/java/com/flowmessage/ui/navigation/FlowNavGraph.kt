package com.flowmessage.ui.navigation

import com.flowmessage.ui.screens.settings.SpamScreen
import com.flowmessage.ui.screens.settings.SpamProtectionScreen

import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.findConversationForRoute
import com.flowmessage.ui.components.LocalInteractionFeedback

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.flowmessage.ui.guide.LocalFeatureGuide
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.flowmessage.ui.screens.notes.NotesViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.LocalOwnersProvider
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.ReminderFlow
import com.flowmessage.ui.components.ReminderPage
import com.flowmessage.R
import com.flowmessage.FlowMessageApp
import androidx.compose.ui.platform.LocalContext
import com.flowmessage.ui.components.ChatPrivacyGate
import com.flowmessage.ui.components.LocalPrivacyController
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.components.PrivacyPinModal
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.system.PrivacyState
import com.flowmessage.ui.screens.archived.ArchivedScreen
import com.flowmessage.ui.screens.chat.ChatScreen
import com.flowmessage.ui.screens.compose.ComposeScreen
import com.flowmessage.ui.screens.home.HomeScreen
import com.flowmessage.ui.screens.notes.NoteEditorScreen
import com.flowmessage.ui.screens.notes.NotesListScreen
import com.flowmessage.ui.screens.scheduled.ScheduledScreen
import com.flowmessage.ui.screens.settings.AdditionalScreen
import com.flowmessage.ui.screens.settings.AdvancedScreen
import com.flowmessage.ui.screens.settings.AboutScreen
import com.flowmessage.ui.screens.settings.UpgradeNotice
import com.flowmessage.update.UpdateManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.ui.screens.settings.AppearanceScreen
import com.flowmessage.ui.screens.settings.ChatBubbleSettingsScreen
import com.flowmessage.ui.screens.settings.CustomThemeScreen
import com.flowmessage.ui.screens.settings.PrivacyScreen
import com.flowmessage.ui.screens.settings.LockedChatsScreen
import com.flowmessage.ui.screens.settings.PrivacyViewModel
import com.flowmessage.ui.screens.settings.BlocklistScreen
import com.flowmessage.ui.screens.settings.AllowedSendersScreen
import com.flowmessage.ui.screens.settings.DisplayScreen
import com.flowmessage.ui.screens.settings.GeneralScreen
import com.flowmessage.ui.screens.settings.QuickMessagesScreen
import com.flowmessage.ui.screens.settings.GesturesScreen
import com.flowmessage.ui.screens.settings.MmsSettingsScreen
import com.flowmessage.ui.screens.settings.SettingsHomeScreen
import com.flowmessage.ui.screens.settings.SoundScreen
import com.flowmessage.ui.screens.settings.StorageScreen
import com.flowmessage.ui.screens.trash.TrashScreen
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.navigationEnter
import com.flowmessage.ui.theme.navigationExit
import kotlinx.coroutines.ensureActive

private data class ChatOpenRequest(
    val route: Route.Chat,
    val origin: NavBackStackEntry,
    val fromComposer: Boolean = false,
    val singleTop: Boolean = false,
    val replaceChat: Boolean = false
)

private data class ChatChallenge(val request: ChatOpenRequest, val contactName: String?)

@Composable
fun FlowNavGraph(
    navController: NavHostController,
    onShowToast: (String, ToastType) -> Unit,
    updates: UpdateManager,
    modifier: Modifier = Modifier,
    startDestination: Route = Route.Home,
    pendingRoute: Route? = null,
    onConsumePendingRoute: () -> Unit = {},
    notificationRoute: Route? = null,
    onConsumeNotificationRoute: () -> Unit = {}
) {
    // Navigation can retain these callbacks across recompositions and back stack changes.
    val currentMotion = rememberUpdatedState(LocalMotionConfig.current)
    val appShortcuts = (LocalContext.current.applicationContext as FlowMessageApp).appShortcuts
    val feedback = LocalInteractionFeedback.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val privacy = LocalPrivacyState.current
    val currentPrivacy = rememberUpdatedState(privacy)
    val privacyController = LocalPrivacyController.current
    val privacyViewModel = hiltViewModel<PrivacyViewModel>()
    val currentEntry by navController.currentBackStackEntryAsState()
    val featureGuide by rememberUpdatedState(LocalFeatureGuide.current)
    var appearanceRestored by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startDestination, currentEntry != null) {
        if (startDestination == Route.SettingsAppearance && currentEntry != null && !appearanceRestored) {
            appearanceRestored = true
            if (navController.currentDestination?.hasRoute<Route.Home>() == true) {
                navController.navigate(Route.SettingsHome)
                navController.navigate(Route.SettingsAppearance)
            }
        }
    }
    var draftForCompose by remember { mutableStateOf<String?>(null) }
    var chatRequest by remember { mutableStateOf<ChatOpenRequest?>(null) }
    var chatChallenge by remember { mutableStateOf<ChatChallenge?>(null) }
    var chatGrant by remember { mutableStateOf<Pair<NavBackStackEntry, Long>?>(null) }
    var notesGrant by remember { mutableLongStateOf(-1L) }
    var remindersGrant by remember { mutableLongStateOf(-1L) }

    fun navigateToChat(request: ChatOpenRequest, grant: Long? = null) {
        if (navController.currentBackStackEntry != request.origin) return
        val fromChat = request.origin.destination.hasRoute<Route.Chat>()
        if (request.singleTop && fromChat && request.origin.toRoute<Route.Chat>() == request.route && grant == null) return
        navController.navigate(request.route) {
            launchSingleTop = request.singleTop && !fromChat
            if (request.fromComposer) popUpTo<Route.Compose> { inclusive = true }
            if (fromChat && (request.replaceChat || request.singleTop)) {
                popUpTo(request.origin.destination.id) { inclusive = true }
            }
        }
        chatGrant = grant?.let { epoch -> navController.currentBackStackEntry?.let { it to epoch } }
    }

    fun openChat(route: Route.Chat, fromComposer: Boolean = false, singleTop: Boolean = false, replaceChat: Boolean = false) {
        val origin = navController.currentBackStackEntry ?: return
        if (replaceChat && origin.destination.hasRoute<Route.Chat>()) {
            val activeChat = origin.toRoute<Route.Chat>()
            if (activeChat == route || (activeChat.threadId == route.threadId && route.focusMessageId == null &&
                    route.reminderMessageId == null)) return
        }
        val request = ChatOpenRequest(route, origin, fromComposer, singleTop, replaceChat)
        chatChallenge = null
        if (currentPrivacy.value.hasLockedChats) chatRequest = request else navigateToChat(request)
    }

    LaunchedEffect(chatRequest, privacy.epoch) {
        val request = chatRequest ?: return@LaunchedEffect
        val threadId = request.route.threadId
        val cached = privacyViewModel.sms.getCachedConversation(threadId)
        val conversation = cached ?: runCatching { privacyViewModel.sms.loadConversations() }
            .getOrDefault(emptyList())
            .findConversationForRoute(threadId)
        ensureActive()
        if (navController.currentBackStackEntry == request.origin) {
            if (currentPrivacy.value.requiresChatPasscode(threadId, conversation)) {
                chatChallenge = ChatChallenge(request, conversation?.title)
            } else {
                navigateToChat(request)
            }
        }
        chatRequest = null
    }
    LaunchedEffect(currentEntry) {
        if (chatChallenge?.request?.origin != currentEntry) chatChallenge = null
        if (chatGrant?.first != currentEntry) chatGrant = null
        val destination = currentEntry?.destination
        if (destination?.hasRoute<Route.NotesList>() != true &&
            destination?.hasRoute<Route.Reminders>() != true &&
            destination?.hasRoute<Route.NoteEditor>() != true
        ) {
            notesGrant = -1L
        }
    }

    LaunchedEffect(pendingRoute, currentEntry != null) {
        val route = pendingRoute ?: return@LaunchedEffect
        if (navController.currentBackStackEntry == null) return@LaunchedEffect
        fun returnToInbox() {
            if (navController.currentDestination?.hasRoute<Route.Home>() == true) return
            if (!navController.popBackStack<Route.Home>(inclusive = false)) {
                navController.navigate(Route.Home) { popUpTo(navController.graph.id) }
            }
        }
        if (route == Route.Home) {
            returnToInbox()
        } else if (route is Route.Compose && route.fromLauncherShortcut) {
            if (navController.currentDestination?.hasRoute<Route.Compose>() != true) {
                returnToInbox()
                navController.navigate(Route.Compose()) { launchSingleTop = true }
            }
        } else if (route is Route.Chat && route.fromLauncherShortcut) {
            val allowed = appShortcuts.canOpen(route.threadId) &&
                !currentPrivacy.value.notificationTargetsLockedChat(route.threadId)
            val alreadyHere = navController.currentBackStackEntry
                ?.takeIf { it.destination.hasRoute<Route.Chat>() }
                ?.toRoute<Route.Chat>()?.threadId == route.threadId
            if (!allowed) {
                returnToInbox()
            } else if (!alreadyHere) {
                returnToInbox()
                openChat(Route.Chat(route.threadId), singleTop = true)
            }
        } else if (route is Route.Chat) {
            openChat(route, singleTop = route.reminderMessageId == null)
        } else if (route == Route.WidgetSearch) {
            if (!navController.popBackStack<Route.Home>(inclusive = false) &&
                navController.currentDestination?.hasRoute<Route.Home>() != true) {
                navController.navigate(Route.Home)
            }
            navController.currentBackStackEntry?.savedStateHandle?.set("widgetSearch", true)
        } else {
            navController.navigate(route) { launchSingleTop = true }
        }
        onConsumePendingRoute()
    }
    LaunchedEffect(notificationRoute, currentEntry != null) {
        val route = notificationRoute ?: return@LaunchedEffect
        if (navController.currentBackStackEntry == null) return@LaunchedEffect
        if (route is Route.Chat) openChat(route, singleTop = true)
        else navController.navigate(route) { launchSingleTop = true }
        onConsumeNotificationRoute()
    }

    fun forwardDraft(text: String, isProtected: Boolean) {
        draftForCompose = text
        navController.navigate(Route.Compose(protectedDraft = isProtected))
    }
    val window = rememberAdaptiveWindow()
    val destination = currentEntry?.destination
    val settingsCategory = currentEntry?.settingsCategory(navController.previousBackStackEntry)
    val paneUse = when {
        destination == null || destination.hasRoute<Route.Home>() || destination.hasRoute<Route.Chat>() -> PaneUse.Messaging
        destination.hasRoute<Route.SettingsHome>() || settingsCategory != null -> PaneUse.Settings
        destination.hasRoute<Route.NotesList>() || destination.hasRoute<Route.NoteEditor>() ||
            destination.hasRoute<Route.ReminderDetail>() ||
            (destination.hasRoute<Route.Reminders>() && currentEntry?.toRoute<Route.Reminders>()?.detailsId == null) -> PaneUse.Notes
        else -> PaneUse.Single
    }
    LaunchedEffect(paneUse) {
        if (paneUse != PaneUse.Notes) remindersGrant = -1L
    }
    val standaloneSchedule = destination?.hasRoute<Route.Scheduled>() == true && settingsCategory == null
    val masterEntry = if (currentEntry == null) null else when (paneUse) {
        PaneUse.Messaging -> navController.entryOrNull<Route.Home>()
        PaneUse.Settings -> navController.entryOrNull<Route.SettingsHome>()
        PaneUse.Notes -> when {
            destination?.hasRoute<Route.Reminders>() == true -> currentEntry
            destination?.hasRoute<Route.ReminderDetail>() == true &&
                currentEntry?.toRoute<Route.ReminderDetail>()?.fromReminders == true -> navController.entryOrNull<Route.Reminders>()
            destination?.hasRoute<Route.NoteEditor>() == true &&
                navController.previousBackStackEntry?.destination?.hasRoute<Route.Reminders>() == true -> navController.entryOrNull<Route.Reminders>()
            else -> navController.entryOrNull<Route.NotesList>()
        }
        PaneUse.Onboarding, PaneUse.Single -> null
    }
    val geometry = window.placement(if (masterEntry != null) paneUse else PaneUse.Single)
    val limit = if (paneUse == PaneUse.Messaging && geometry.master != null) 1160.dp else 720.dp
    val maxWidth = with(LocalDensity.current) { limit.roundToPx() }
    val detail = geometry.detail
    val placement = if (((paneUse == PaneUse.Settings || paneUse == PaneUse.Messaging) && geometry.master != null ||
            (paneUse == PaneUse.Single && !standaloneSchedule)) &&
        detail.width > maxWidth
    ) {
        val left = detail.left + (detail.width - maxWidth) / 2
        geometry.copy(detail = detail.copy(left = left, right = left + maxWidth))
    } else geometry
    val paneMaster by rememberUpdatedState(masterEntry.takeIf { placement.master != null })
    val dual = paneMaster != null
    val currentDual by rememberUpdatedState(dual)
    val navigationTravel = rememberUpdatedState(
        with(LocalDensity.current) { (if (dual) 16.dp else 32.dp).roundToPx() } * direction
    )
    val scope = rememberCoroutineScope()
    var switchingNote by remember { mutableStateOf(false) }
    var editorToSave by remember { mutableStateOf<NotesViewModel?>(null) }
    val selectedChat by rememberUpdatedState(currentEntry?.takeIf { it.destination.hasRoute<Route.Chat>() }?.toRoute<Route.Chat>())
    val selectedCategory by rememberUpdatedState(settingsCategory)
    val toast by rememberUpdatedState(onShowToast)
    val masterStates = rememberSaveableStateHolder()
    val hostLifecycle = LocalLifecycleOwner.current

    fun returnToGuideInbox() {
        if (navController.currentDestination?.hasRoute<Route.Home>() == true) return
        if (!navController.popBackStack<Route.Home>(inclusive = false)) {
            navController.navigate(Route.Home) { popUpTo(navController.graph.id) }
        }
    }

    // The same master composition moves between the NavHost and the left slot. Its owner remains
    // the original back-stack entry, keeping scroll, search and ViewModels across a live resize.
    val homeContent = remember {
        movableContentOf<NavBackStackEntry> { entry ->
            AdaptiveMasterOwner(entry, masterStates, if (paneMaster == entry) hostLifecycle else entry) {
                fun mayNavigate() = navController.currentBackStackEntry == entry ||
                    (paneMaster == entry && navController.currentDestination?.hasRoute<Route.Chat>() == true)
                fun open(route: Route) {
                    if (mayNavigate()) {
                        navController.navigate(route)
                    }
                }

                val widgetSearch by entry.savedStateHandle.getStateFlow("widgetSearch", false).collectAsState()
                val lifecycle by entry.lifecycle.currentStateAsState()
                val updateState by updates.state.collectAsStateWithLifecycle()
                val inboxUpdate = updateState.inboxRelease?.metadata
                HomeScreen(
                    requestSearch = widgetSearch,
                    guideActive = currentEntry == entry && lifecycle == Lifecycle.State.RESUMED,
                    onSearchRequested = { entry.savedStateHandle["widgetSearch"] = false },
                    activeThreadId = if (paneMaster == entry) selectedChat?.threadId else null,
                    keepSearchOpenOnResult = paneMaster == entry,
                    onOpenSearchMessage = { id, message ->
                        if (mayNavigate()) openChat(Route.Chat(
                            threadId = id, focusMessageId = message.id,
                            focusMessageTime = message.timestamp
                        ), replaceChat = paneMaster == entry)
                    },
                    onOpenChat = { threadId ->
                        if (mayNavigate()) openChat(Route.Chat(threadId = threadId), replaceChat = paneMaster == entry)
                    },
                    onOpenOtpMessage = { message ->
                        if (mayNavigate()) openChat(
                            Route.Chat(
                                threadId = message.threadId,
                                focusMessageId = message.id,
                                focusMessageTime = message.timestamp
                            ), replaceChat = paneMaster == entry
                        )
                    },
                    onOpenCompose = {
                        feedback?.feedback(HapticAction.OPEN_COMPOSER)
                        open(Route.Compose())
                    },
                    onOpenNotes = {
                        open(Route.NotesList)
                    },
                    onOpenScheduled = {
                        open(Route.Scheduled)
                    },
                    onOpenArchived = {
                        open(Route.Archived)
                    },
                    onOpenTrash = {
                        open(Route.Trash)
                    },
                    onOpenSettings = {
                        feedback?.feedback(HapticAction.OPEN_SETTINGS)
                        open(Route.SettingsHome)
                    },
                    availableUpdateVersion = inboxUpdate?.versionName,
                    onOpenUpdate = { open(Route.AppUpdate) },
                    onDismissUpdate = { inboxUpdate?.let { updates.dismissInboxUpdate(it.versionCode) } },
                    onOpenPrivacy = { id -> navController.navigate(Route.SettingsPrivacy(threadIdToLock = id)) },
                    onShowToast = toast
                )
            }
        }
    }

    val settingsContent = remember {
        movableContentOf<NavBackStackEntry> { entry ->
            AdaptiveMasterOwner(entry, masterStates, if (paneMaster == entry) hostLifecycle else entry) {
                fun open(route: Route) {
                    if (paneMaster == entry && route == selectedCategory) return
                    val chosenInPane = paneMaster == entry
                    navController.navigate(route) {
                        if (chosenInPane) popUpTo<Route.SettingsHome>()
                    }
                }
                SettingsHomeScreen(
                    onBack = {
                        if (paneMaster == entry) navController.popBackStack<Route.SettingsHome>(inclusive = false)
                        if (!navController.popBackStack()) {
                            navController.navigate(Route.Home) { popUpTo<Route.SettingsHome> { inclusive = true } }
                        }
                    },
                    onOpenGeneral = { open(Route.SettingsGeneral) },
                    onOpenQuickMessages = { open(Route.SettingsQuickMessages) },
                    onOpenAppearance = { open(Route.SettingsAppearance) },
                    onOpenWidgets = { open(Route.SettingsWidgets) },
                    onOpenPrivacy = { open(Route.SettingsPrivacy()) },
                    onOpenScheduled = { open(Route.Scheduled) },
                    onOpenSound = { open(Route.SettingsSound) },
                    onOpenGestures = { open(Route.SettingsGestures) },
                    onOpenDisplay = { open(Route.SettingsDisplay) },
                    onOpenAdditional = { open(Route.SettingsAdditional) },
                    onOpenMms = { open(Route.SettingsMms) },
                    onOpenBlocklist = { open(Route.SettingsBlocklist) },
                    onOpenSpamProtection = { open(Route.SettingsSpamProtection) },
                    onOpenTranslate = { open(Route.SettingsTranslate()) },
                    onOpenStorage = { open(Route.SettingsStorage) },
                    onOpenAdvanced = { open(Route.SettingsAdvanced) },
                    onOpenAbout = { open(Route.SettingsAbout) },
                    aboutUpdateAvailable = updates.state.collectAsStateWithLifecycle().value.release != null,
                    onShowToast = toast,
                    selectedCategory = if (paneMaster == entry) selectedCategory else null
                )
            }
        }
    }

    val notesContent = remember {
        movableContentOf<NavBackStackEntry> { entry ->
            AdaptiveMasterOwner(entry, masterStates, if (paneMaster == entry) hostLifecycle else entry) {
                val hasLocks = LocalPrivacyState.current.hasLockedChats
                val fromReminders = entry.destination.hasRoute<Route.Reminders>()
                fun closeList() {
                    if (paneMaster == entry) {
                        if (fromReminders) navController.popBackStack<Route.Reminders>(inclusive = false)
                        else navController.popBackStack<Route.NotesList>(inclusive = false)
                    }
                    navController.popBackStack()
                }
                NotesListScreen(
                    onBack = ::closeList,
                    showReminders = fromReminders,
                    remindersGrant = remindersGrant,
                    onRemindersVerified = { remindersGrant = it },
                    onOpenReminder = if (paneMaster == entry) { id ->
                        val active = navController.currentBackStackEntry
                        if (active?.destination?.hasRoute<Route.ReminderDetail>() != true ||
                            active.toRoute<Route.ReminderDetail>().reminderId != id
                        ) {
                            navController.navigate(Route.ReminderDetail(id, fromReminders)) {
                                if (fromReminders) popUpTo<Route.Reminders>()
                                else popUpTo<Route.NotesList>()
                            }
                        }
                    } else null,
                    onOpenNote = { noteId ->
                        val origin = navController.currentBackStackEntry
                        val fromEditor = origin?.destination?.hasRoute<Route.NoteEditor>() == true
                        val replace = paneMaster == entry
                        val openEditor = {
                            navController.navigate(Route.NoteEditor(noteId = noteId)) {
                                if (replace) {
                                    if (fromReminders) popUpTo<Route.Reminders>() else popUpTo<Route.NotesList>()
                                }
                            }
                        }
                        val editor = editorToSave
                        if (editor == null || !replace || !fromEditor) {
                            openEditor()
                        } else if (!switchingNote && origin?.toRoute<Route.NoteEditor>()?.noteId != noteId) {
                            switchingNote = true
                            scope.launch {
                                try {
                                    if (editor.editorState.value.isLoaded) editor.flushEditorSave()
                                    if (origin == navController.currentBackStackEntry) openEditor()
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    toast("Could not save note", ToastType.ERROR)
                                } finally {
                                    switchingNote = false
                                }
                            }
                        }
                    },
                    onSendAsMessage = { prefillText -> forwardDraft(prefillText, hasLocks) },
                    onOpenChat = { openChat(it) },
                    active = paneMaster == entry || currentEntry == entry,
                    notesGrant = notesGrant,
                    onNotesVerified = { notesGrant = it }
                )
            }
        }
    }

    AdaptivePanes(window, placement, modifier, master = {
        if (masterEntry != null) key(masterEntry) {
            when (paneUse) {
                PaneUse.Messaging -> homeContent(masterEntry)
                PaneUse.Settings -> settingsContent(masterEntry)
                PaneUse.Notes -> notesContent(masterEntry)
                PaneUse.Onboarding, PaneUse.Single -> Unit
            }
        }
    }) {
        NavHost(
            navController = navController,
            startDestination = if (startDestination == Route.SettingsAppearance) Route.Home else startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                if (chatGrant?.first == targetState) EnterTransition.None
                else currentMotion.value.navigationEnter(navigationTravel.value, inboxChat = isInboxChat())
            },
            exitTransition = {
                if (chatGrant?.first == targetState) ExitTransition.None
                else currentMotion.value.navigationExit(navigationTravel.value, inboxChat = isInboxChat())
            },
            popEnterTransition = {
                currentMotion.value.navigationEnter(navigationTravel.value, forward = false, inboxChat = isInboxChat())
            },
            popExitTransition = {
                currentMotion.value.navigationExit(navigationTravel.value, forward = false, inboxChat = isInboxChat())
            }
        ) {
            composable<Route.Home> { entry ->
                if (paneMaster == entry) EmptyDetail(stringResource(R.string.adaptive_select_conversation)) else homeContent(entry)
            }

            composable<Route.Chat> { entry ->
                val threadId = entry.toRoute<Route.Chat>().threadId
                val privateChat = LocalPrivacyState.current.hasLockedChats
                val lifecycle by entry.lifecycle.currentStateAsState()
                // Keep cached previews visible, but defer new artwork until navigation settles.
                val allowPreviewUpdates = lifecycle == Lifecycle.State.RESUMED &&
                    transition.targetState == EnterExitState.Visible
                ProtectedDestination(navController, entry, threadId = threadId,
                    initialGrant = chatGrant?.takeIf { it.first == entry }?.second ?: -1L) {
                    ChatScreen(
                        allowPreviewUpdates = allowPreviewUpdates,
                        guideActive = currentEntry == entry && lifecycle == Lifecycle.State.RESUMED,
                        onGuideInbox = ::returnToGuideInbox,
                        onBack = {
                            if (navController.currentBackStackEntry == entry) {
                                feedback?.feedback(HapticAction.RETURN_CONVERSATIONS)
                                if (navController.previousBackStackEntry != null) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(Route.Home) {
                                        popUpTo(entry.destination.id) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        },
                        onBackToHome = {
                            if (!currentDual || !navController.popBackStack<Route.Home>(inclusive = false)) {
                                navController.navigate(Route.Home) {
                                    popUpTo<Route.Home> { inclusive = true }
                                }
                            }
                        },
                        onOpenScheduled = { navController.navigate(Route.Scheduled) },
                        onOpenTranslate = { packs -> navController.navigate(Route.SettingsTranslate(packs)) { launchSingleTop = true } },
                        onOpenQuickMessages = {
                            navController.navigate(Route.SettingsQuickMessages) { launchSingleTop = true }
                        },
                        onForwardMessage = { text -> forwardDraft(text, privateChat) },
                        onOpenReminderChat = { openChat(it) },
                        onShowToast = onShowToast
                    )
                }
            }

            composable<Route.Compose> { entry ->
                val route = entry.toRoute<Route.Compose>()
                val showComposer: @Composable () -> Unit = {
                    ComposeScreen(
                        onOpenQuickMessages = { navController.navigate(Route.SettingsQuickMessages) { launchSingleTop = true } },
                        onOpenTranslate = { packs -> navController.navigate(Route.SettingsTranslate(packs)) { launchSingleTop = true } },
                        forwardedDraft = draftForCompose,
                        onConsumeForwardedDraft = { draftForCompose = null },
                        onBack = { navController.popBackStack() },
                        onNavigateToChat = { threadId, sentMessageId ->
                            openChat(
                                Route.Chat(threadId = threadId, fromCompose = true, sentMessageId = sentMessageId),
                                fromComposer = true
                            )
                        },
                        onShowToast = onShowToast
                    )
                }
                if (route.protectedDraft || route.prefillText != null) {
                    ProtectedDestination(navController, entry, title = stringResource(R.string.privacy_protected_draft), content = showComposer)
                } else {
                    showComposer()
                }
            }

            composable<Route.Scheduled> { entry ->
                ProtectedDestination(navController, entry, title = stringResource(R.string.privacy_protected_scheduled)) {
                    ScheduledScreen(onBack = { navController.popBackStack() }, enableInlineEdit = !currentDual)
                }
            }

            composable<Route.Archived> { entry ->
                PrivatePageDestination(navController, entry, title = stringResource(R.string.privacy_protected_archive)) {
                    ArchivedScreen(
                        onBack = { navController.popBackStack() },
                        onOpenChat = { threadId -> openChat(Route.Chat(threadId = threadId)) },
                        onShowToast = onShowToast
                    )
                }
            }

            composable<Route.Trash> { entry ->
                PrivatePageDestination(navController, entry, title = stringResource(R.string.privacy_protected_trash)) {
                    val protection = LocalPrivacyState.current
                    val trash: @Composable () -> Unit = {
                        TrashScreen(onBack = { navController.popBackStack() }, onShowToast = onShowToast)
                    }
                    // Trash has full previews. The page gate also verifies Chat Lock when they share a PIN.
                    if (protection.hasLockedChats && !(protection.options.privatePagesLocked && protection.sharedPin)) {
                        ProtectedDestination(navController, entry, title = stringResource(R.string.privacy_protected_trash), content = trash)
                    } else {
                        trash()
                    }
                }
            }

            composable<Route.NotesList> { entry ->
                if (paneMaster == entry) EmptyDetail(stringResource(R.string.adaptive_select_note)) else notesContent(entry)
            }

            composable<Route.Reminders> { entry ->
                if (paneMaster == entry) {
                    EmptyDetail(stringResource(R.string.adaptive_select_reminder))
                    return@composable
                }
                if (entry.toRoute<Route.Reminders>().detailsId == null) {
                    notesContent(entry)
                    return@composable
                }
                val hasLocks = LocalPrivacyState.current.hasLockedChats
                NotesListScreen(
                    onBack = { navController.popBackStack() },
                    onOpenNote = { navController.navigate(Route.NoteEditor(noteId = it)) },
                    onSendAsMessage = { forwardDraft(it, hasLocks) },
                    onOpenChat = { openChat(it) },
                    showReminders = true,
                    detailsId = entry.toRoute<Route.Reminders>().detailsId,
                    active = currentEntry == entry,
                    notesGrant = notesGrant,
                    onNotesVerified = { notesGrant = it }
                )
            }

            composable<Route.ReminderDetail> { entry ->
                val route = entry.toRoute<Route.ReminderDetail>()
                ProtectedDestination(navController, entry, title = stringResource(R.string.notes_protected_reminders),
                    initialGrant = remindersGrant, onVerified = { remindersGrant = it }) {
                    val notes = hiltViewModel<NotesViewModel>()
                    var reminderPage by remember(route.reminderId) {
                        mutableStateOf<ReminderPage?>(ReminderPage.Details(route.reminderId))
                    }
                    ReminderFlow(reminderPage, notes.reminders, { next ->
                        reminderPage = next
                    }, onOpenChat = { openChat(it) }, onFlowHidden = {
                        if (navController.currentBackStackEntry == entry) navController.popBackStack()
                    }, onToast = toast)
                }
            }

            composable<Route.NoteEditor> { backStackEntry ->
                val route = backStackEntry.toRoute<Route.NoteEditor>()
                val hasLocks = LocalPrivacyState.current.hasLockedChats
                PrivatePageDestination(navController, backStackEntry, title = stringResource(R.string.privacy_protected_note),
                    initialGrant = notesGrant, onVerified = { notesGrant = it }) {
                    val editor = hiltViewModel<NotesViewModel>()
                    DisposableEffect(editor) {
                        editorToSave = editor
                        onDispose { if (editorToSave === editor) editorToSave = null }
                    }
                    NoteEditorScreen(
                        noteId = route.noteId,
                        onBack = { navController.popBackStack() },
                        onSendAsMessage = { prefillText -> forwardDraft(prefillText, hasLocks) },
                        viewModel = editor
                    )
                }
            }

            composable<Route.SettingsHome> { entry ->
                if (paneMaster == entry) EmptyDetail(stringResource(R.string.adaptive_select_setting)) else settingsContent(entry)
            }

            composable<Route.SettingsGeneral> {
                GeneralScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsQuickMessages> {
                QuickMessagesScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsAppearance> {
                AppearanceScreen(
                    onOpenChatBubbles = { navController.navigate(Route.SettingsChatBubbles) },
                    onOpenThemeMaker = { id -> navController.navigate(Route.SettingsThemeMaker(id)) },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Route.SettingsHome) {
                                popUpTo<Route.SettingsAppearance> { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable<Route.SettingsWidgets> {
                com.flowmessage.widget.WidgetGalleryScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsChatBubbles> {
                ChatBubbleSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsThemeMaker> { entry ->
                CustomThemeScreen(
                    themeId = entry.toRoute<Route.SettingsThemeMaker>().themeId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<Route.SettingsPrivacy> { entry ->
                PrivacyScreen(
                    threadIdToLock = entry.toRoute<Route.SettingsPrivacy>().threadIdToLock,
                    onBack = { navController.popBackStack() },
                    onManageChats = { navController.navigate(Route.LockedChats) }
                )
            }

            composable<Route.LockedChats> { entry ->
                ProtectedDestination(navController, entry, title = stringResource(R.string.locked_conversations), management = true) {
                    LockedChatsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenChat = { openChat(Route.Chat(threadId = it)) }
                    )
                }
            }

            composable<Route.SettingsSound> {
                SoundScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsGestures> {
                GesturesScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsDisplay> {
                DisplayScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsAdditional> {
                AdditionalScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsMms> {
                MmsSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsBlocklist> {
                BlocklistScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExceptions = { navController.navigate(Route.SettingsAllowedSenders) { launchSingleTop = true } }
                )
            }

            composable<Route.SettingsSpamProtection> {
                SpamProtectionScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReports = { navController.navigate(Route.Spam) { launchSingleTop = true } }
                )
            }

            composable<Route.Spam> {
                SpamScreen(
                    onBack = { navController.popBackStack() },
                    onOpenMessage = { entry ->
                        openChat(Route.Chat(entry.threadId, focusMessageId = entry.messageId, focusMessageTime = entry.messageTime))
                    }
                )
            }

            composable<Route.SettingsAllowedSenders> {
                AllowedSendersScreen(onBack = { navController.popBackStack() })
            }

            composable<Route.SettingsTranslate> { entry ->
                com.flowmessage.ui.screens.settings.TranslateScreen(
                    openPacks = entry.toRoute<Route.SettingsTranslate>().openPacks
                ) { navController.popBackStack() }
            }

            composable<Route.SettingsStorage> { entry ->
                PrivatePageDestination(navController, entry, title = stringResource(R.string.privacy_protected_storage)) {
                    StorageScreen(onBack = { navController.popBackStack() })
                }
            }

            composable<Route.SettingsAdvanced> {
                AdvancedScreen(
                    onBack = { navController.popBackStack() },
                    onReplayGuide = {
                        featureGuide?.replay()
                        returnToGuideInbox()
                    }
                )
            }

            composable<Route.SettingsAbout> {
                AboutScreen(onBack = { navController.popBackStack() }, updates = updates)
            }

            composable<Route.AppUpdate> {
                AboutScreen(onBack = { navController.popBackStack() }, updates = updates, openUpdates = true)
            }
        }
    }
    val challenge = chatChallenge
    if (currentEntry?.destination?.hasRoute<Route.Home>() == true && challenge == null &&
        notificationRoute == null && pendingRoute == null && updates.state.collectAsStateWithLifecycle().value.upgraded) {
        UpgradeNotice(updates)
    }
    if (challenge != null && challenge.request.origin == currentEntry && privacyController != null) {
        key(challenge, privacy.epoch) {
            PrivacyPinModal(
                controller = privacyController,
                credential = PrivacyCredential.CHAT,
                title = stringResource(R.string.privacy_locked_chat),
                contactName = challenge.contactName?.takeUnless { privacy.options.hideChatPreviews },
                allowBiometrics = true,
                onCancel = { chatChallenge = null },
                onVerified = { epoch ->
                    chatChallenge = null
                    if (currentPrivacy.value.epoch == epoch) navigateToChat(challenge.request, epoch)
                }
            )
        }
    }
}

private inline fun <reified T : Route> NavHostController.entryOrNull(): NavBackStackEntry? =
    try { getBackStackEntry<T>() } catch (_: IllegalArgumentException) { null }

private fun NavBackStackEntry.settingsCategory(previous: NavBackStackEntry?): Route? = when {
    destination.hasRoute<Route.SettingsGeneral>() -> Route.SettingsGeneral
    destination.hasRoute<Route.SettingsQuickMessages>() -> Route.SettingsQuickMessages
    destination.hasRoute<Route.SettingsAppearance>() || destination.hasRoute<Route.SettingsChatBubbles>() ||
        destination.hasRoute<Route.SettingsThemeMaker>() -> Route.SettingsAppearance
    destination.hasRoute<Route.SettingsWidgets>() -> Route.SettingsWidgets
    destination.hasRoute<Route.SettingsPrivacy>() || destination.hasRoute<Route.LockedChats>() -> Route.SettingsPrivacy()
    destination.hasRoute<Route.SettingsSound>() -> Route.SettingsSound
    destination.hasRoute<Route.SettingsGestures>() -> Route.SettingsGestures
    destination.hasRoute<Route.SettingsDisplay>() -> Route.SettingsDisplay
    destination.hasRoute<Route.SettingsAdditional>() -> Route.SettingsAdditional
    destination.hasRoute<Route.SettingsMms>() -> Route.SettingsMms
    destination.hasRoute<Route.SettingsBlocklist>() || destination.hasRoute<Route.SettingsAllowedSenders>() -> Route.SettingsBlocklist
    destination.hasRoute<Route.SettingsSpamProtection>() || destination.hasRoute<Route.Spam>() -> Route.SettingsSpamProtection
    destination.hasRoute<Route.SettingsTranslate>() -> Route.SettingsTranslate()
    destination.hasRoute<Route.SettingsStorage>() -> Route.SettingsStorage
    destination.hasRoute<Route.SettingsAdvanced>() -> Route.SettingsAdvanced
    destination.hasRoute<Route.SettingsAbout>() -> Route.SettingsAbout
    destination.hasRoute<Route.Scheduled>() && previous?.destination?.hasRoute<Route.SettingsHome>() == true -> Route.Scheduled
    else -> null
}

@Composable
private fun PrivatePageDestination(
    navController: NavHostController,
    entry: NavBackStackEntry,
    title: String,
    initialGrant: Long = -1L,
    onVerified: (Long) -> Unit = {},
    content: @Composable () -> Unit
) {
    ChatPrivacyGate(
        credential = PrivacyCredential.APP,
        required = LocalPrivacyState.current.options.privatePagesLocked,
        active = navController.currentBackStackEntryAsState().value == entry,
        title = title,
        initialGrant = initialGrant,
        onVerified = onVerified,
        onCancel = {
            if (!navController.popBackStack()) navController.navigate(Route.Home) { launchSingleTop = true }
        },
        content = content
    )
}

@Composable
private fun ProtectedDestination(
    navController: NavHostController,
    entry: NavBackStackEntry,
    threadId: String? = null,
    title: String = stringResource(R.string.privacy_locked_chat),
    management: Boolean = false,
    initialGrant: Long = -1L,
    onVerified: (Long) -> Unit = {},
    content: @Composable () -> Unit
) {
    val privacy = LocalPrivacyState.current
    val active = navController.currentBackStackEntryAsState().value == entry
    val granted = initialGrant == privacy.epoch
    val resolvedConversation = if (!granted && threadId != null && privacy.hasLockedChats) {
        val viewModel = hiltViewModel<PrivacyViewModel>(entry)
        val conversation by produceState(viewModel.sms.getCachedConversation(threadId), threadId) {
            if (value == null) {
                value = runCatching { viewModel.sms.loadConversations() }.getOrDefault(emptyList())
                    .findConversationForRoute(threadId)
            }
        }
        conversation
    } else null
    val required = when {
        threadId != null -> privacy.requiresChatPasscode(threadId, resolvedConversation)
        management -> privacy.chatEnabled
        else -> privacy.hasLockedChats
    }
    ChatPrivacyGate(
        credential = PrivacyCredential.CHAT,
        required = required,
        active = active,
        title = title,
        contactName = resolvedConversation?.title?.takeUnless { privacy.options.hideChatPreviews },
        initialGrant = initialGrant,
        onVerified = onVerified,
        onCancel = {
            if (!navController.popBackStack()) {
                navController.navigate(Route.Home) { launchSingleTop = true }
            }
        },
        content = content
    )
}

private fun PrivacyState.requiresChatPasscode(
    threadId: String,
    conversation: Conversation?
): Boolean = hasLockedChats && (conversation?.let {
    it.id != threadId || isChatLocked(it.id, it.phoneNumber)
} ?: true)

@Composable
private fun AdaptiveMasterOwner(
    entry: NavBackStackEntry,
    states: androidx.compose.runtime.saveable.SaveableStateHolder,
    lifecycle: androidx.lifecycle.LifecycleOwner,
    content: @Composable () -> Unit
) {
    entry.LocalOwnersProvider(states) {
        CompositionLocalProvider(LocalLifecycleOwner provides lifecycle, content = content)
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isInboxChat(): Boolean {
    val from = initialState.destination
    val to = targetState.destination
    return (from.hasRoute<Route.Home>() && to.hasRoute<Route.Chat>()) ||
        (from.hasRoute<Route.Chat>() && to.hasRoute<Route.Home>())
}
