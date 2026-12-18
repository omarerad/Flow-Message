package com.flowmessage.ui.screens.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as str
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.flowmessage.R
import com.flowmessage.data.model.*
import com.flowmessage.translation.*
import com.flowmessage.ui.screens.settings.*
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun TranslationBadge(modifier: Modifier = Modifier, lightText: Boolean = LocalFlowTheme.current.isDark) {
    Image(painterResource(if (lightText) R.drawable.google_translate_white
        else R.drawable.google_translate_color), str(R.string.google_translation_badge), modifier = modifier)
}

internal class ChatTranslation(val target: String?, val prefs: TranslationOptions, val identity: String?) {
    var draft by mutableStateOf<String?>(null)
    var overrideOpen by mutableStateOf(false)
    val session = TranslationSession(Packs.engine, Packs::missing)
    var key by mutableStateOf<Original?>(null)
    var page by mutableIntStateOf(0)
    var source by mutableStateOf<String?>(null)
    var destination by mutableStateOf<String?>(null)
    var request by mutableStateOf<PackRequest?>(null)

    fun open(original: Original, action: Int = R.string.tr_to) {
        key = original
        source = session[original]?.source
        destination = session[original]?.target
        page = if (action == R.string.tr_from) R.string.tr_original else action
    }
    fun close() {
        key = null
        page = 0
        request = null
        source = null
        destination = null
    }
}

@Composable
internal fun rememberChatTranslation(thread: String, conversation: Conversation?, p: TranslationOptions, messages: List<Message>): ChatTranslation? {
    if (!p.enabled) return null
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (lifecycle != Lifecycle.State.RESUMED) return null
    val revision by Packs.revision.collectAsState()
    val target = p.target.ifEmpty { Packs.system() }
    val identity = remember(thread, conversation?.phoneNumber, conversation?.participantAddresses) {
        conversation?.translationIdentity(thread)
    }
    var pressure by remember { mutableIntStateOf(0) }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    DisposableEffect(app) {
        val callbacks = object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(config: android.content.res.Configuration) = Unit
            override fun onLowMemory() { pressure++ }
            override fun onTrimMemory(level: Int) { if (level >= 10) pressure++ }
        }
        app.registerComponentCallbacks(callbacks)
        onDispose { app.unregisterComponentCallbacks(callbacks) }
    }
    val chat = remember(thread, identity, p, target, revision, pressure) { ChatTranslation(target, p, identity) }
    DisposableEffect(chat) {
        Packs.retain()
        onDispose {
            chat.session.clear()
            chat.close()
            Packs.release()
        }
    }
    LaunchedEffect(chat) { runCatching { Packs.refresh() } }
    LaunchedEffect(chat, messages) {
        chat.session.retain(messages)
        chat.key?.let { key -> if (messages.none { it.original() == key }) chat.close() }
    }
    return chat
}

@Composable
internal fun ChatTranslation.VisibleMessages(list: LazyListState, messages: List<Message>) {
    val to = target ?: return
    if (!(identity?.let { prefs.overrides[it] } ?: prefs.automatic)) return
    val installed by Packs.installed.collectAsState()
    LaunchedEffect(this, list, messages, installed) {
        snapshotFlow {
            if (list.isScrollInProgress) emptyList() else list.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                messages.getOrNull(item.index)?.takeIf { (it.localSendId ?: it.id) == item.key }
            }
        }.collectLatest { visible ->
            if (visible.isEmpty()) return@collectLatest
            delay(300)
            for (message in visible.sortedBy { it.dateTimestamp }) {
                if (message.automaticCandidate()) session.run(message.original(), to, auto = prefs)
            }
        }
    }
}

@Composable
internal fun ChatTranslation.Actions(copy: (String) -> Unit, openSettings: () -> Unit, notify: (Int) -> Unit) {
    val original = key ?: return
    val value = session[original]
    val dismiss = ::close
    when (page) {
        R.string.tr_to -> DestinationSheet(original, source, value?.target, dismiss, openSettings) { to, detected ->
            source = detected
            destination = to
            page = R.string.tr_title
        }
        R.string.tr_title -> LaunchedEffect(this, original, source, destination) {
            val to = destination ?: return@LaunchedEffect
            when (val result = session.run(original, to, source)) {
                Outcome.Unknown -> page = R.string.tr_original
                Outcome.Same -> {
                    notify(R.string.tr_same)
                    page = R.string.tr_to
                }
                is Outcome.Missing -> {
                    source = result.source
                    request = PackRequest(result.codes)
                    page = R.string.tr_get
                }
                is Outcome.Ready -> close()
                Outcome.Failed -> page = R.string.tr_retry
            }
        }
        R.string.tr_retry -> ActionRetry(dismiss) { page = R.string.tr_title }
        R.string.tr_get -> request?.let { req ->
            PackConfirmation(req, prefs.wifi, dismiss) { page = if (it) R.string.tr_title else R.string.tr_retry }
        }
        R.string.tr_original -> InstalledLanguages(page, null, dismiss, destination, openSettings) {
            source = it
            page = R.string.tr_title
        }
        R.string.tr_copy -> if (value != null) TranslationSheet(page, dismiss) {
            listOf(R.string.tr_first to original.text, R.string.tr_second to value.text,
                R.string.tr_all to (original.text + "\n\n" + value.text)).forEach { (label,text) ->
                SettingsSelectionCard(str(label), "", false, { copy(text); close() })
            }
        }
    }
}

@Composable
internal fun ChatTranslation.DestinationSheet(
    original: Original, knownSource: String?, selected: String?, dismiss: () -> Unit,
    openPacks: () -> Unit, back: (() -> Unit)? = null, choose: (String, String?) -> Unit
) {
    var detected by remember(original, knownSource) { mutableStateOf(knownSource) }
    var detecting by remember(original, knownSource) { mutableStateOf(knownSource == null) }
    LaunchedEffect(original, knownSource) {
        if (detecting) {
            detected = try {
                session.sourceFor(original)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) { null }
            detecting = false
        }
    }
    InstalledLanguages(R.string.tr_to, selected, dismiss, detected, openPacks, detecting, back) {
        choose(it, detected)
    }
}

@Composable
private fun InstalledLanguages(title: Int, selected: String?, dismiss: () -> Unit,
                               exclude: String?, openSettings: () -> Unit, detecting: Boolean = false,
                               back: (() -> Unit)? = null, choose: (String) -> Unit) {
    val installed by Packs.installed.collectAsState()
    val languages = availableTranslations(installed, exclude).sortedBy(::languageName)
    val padding = SettingsDimensions.ModalHorizontalPadding
    SettingsSelectionModal(true, str(title), "", onDismiss = dismiss, onNavigateBack = back, readableSurface = true,
        bottomContent = {
            TextButton(onClick = { dismiss(); openSettings() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = padding)) {
                Text(str(R.string.tr_add_languages), color = LocalFlowTheme.current.accent)
            }
        }) {
        LazyColumn(contentPadding = PaddingValues(horizontal = padding)) {
            if (detecting) item { PackProgress() }
            else items(languages, key = { it }) { code ->
                SettingsSelectionCard(languageName(code), if (code == "en") str(R.string.tr_builtin) else "",
                    selected == code, { choose(code) },
                    modifier = Modifier.padding(bottom = SettingsDimensions.ModalListItemSpacing))
            }
        }
    }
}

@Composable
internal fun ActionRetry(dismiss: () -> Unit, retry: () -> Unit) {
    com.flowmessage.ui.components.ActionConfirmDialog(true, str(R.string.tr_title), str(R.string.tr_error),
        confirmLabel = str(R.string.tr_retry), isDestructive = false,
        icon = com.flowmessage.ui.components.ConfirmIconType.ALERT, onConfirm = retry, onDismiss = dismiss)
}
