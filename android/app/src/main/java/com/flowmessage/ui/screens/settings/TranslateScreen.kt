package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.text.font.FontWeight
import com.flowmessage.ui.theme.scaledSp
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.R
import com.flowmessage.data.model.TranslationOptions
import com.flowmessage.translation.*
import com.flowmessage.ui.components.*
import com.flowmessage.ui.theme.LocalFlowTheme
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

internal data class PackRequest(val codes: Set<String>, val remove: Boolean = false)

@Composable
internal fun TranslationSheet(title: Int, dismiss: () -> Unit, back: (() -> Unit)? = null,
                              content: @Composable ColumnScope.() -> Unit) {
    SettingsSelectionModal(true, str(title), "", onDismiss = dismiss, onNavigateBack = back, readableSurface = true) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing), content = content)
    }
}

@Composable
internal fun OverrideSheet(value: Boolean?, dismiss: () -> Unit, back: (() -> Unit)? = null, save: (Boolean?) -> Unit) {
    TranslationSheet(R.string.tr_section, dismiss, back) {
        listOf(null to R.string.tr_default, true to R.string.tr_always, false to R.string.tr_never).forEach { (v, name) ->
            SettingsSelectionCard(str(name), "", v == value, { save(v) })
        }
    }
}

@Composable
internal fun LanguageSheet(title: Int, selected: Set<String>, dismiss: () -> Unit,
                           back: (() -> Unit)? = null, allowDownload: Boolean = true, choose: (String) -> Unit) {
    val installed by Packs.installed.collectAsStateWithLifecycle()
    val busy by Packs.busy.collectAsStateWithLifecycle()
    val failed by Packs.failed.collectAsStateWithLifecycle()
    val packs = title == R.string.tr_packs
    var search by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf("") }
    val languages = remember(search, Locale.getDefault()) {
        val collator = Collator.getInstance()
        Packs.languages.filter {
            val locale = Locale.forLanguageTag(it)
            languageName(it).contains(search.trim(), true) || locale.getDisplayLanguage(locale).contains(search.trim(), true)
        }.sortedWith { a,b -> collator.compare(languageName(a), languageName(b)) }
    }
    SettingsSelectionModal(true, str(title), if (title == R.string.tr_never) str(R.string.tr_skip) else "",
        onDismiss = dismiss, onNavigateBack = back, fixedHeight = true, readableSurface = true, avoidKeyboard = true,
        topContent = {
            FlowSearchBar(search, { search = it }, Modifier.fillMaxWidth(),
                placeholder = str(R.string.tr_search))
        }) {
        LazyColumn(contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding)) {
            if (title == R.string.tr_to || title == R.string.tr_from) item {
                SettingsSelectionCard(str(if (title == R.string.tr_to) R.string.tr_system else R.string.tr_detect),
                    if (title == R.string.tr_to && Packs.system() == null) str(R.string.tr_unsupported) else "",
                    "" in selected, { choose("") }, modifier = Modifier.padding(bottom = SettingsDimensions.BetweenCardsSpacing))
            }
            if (languages.isEmpty()) item {
                Text(str(R.string.blocking_no_matches), color = LocalFlowTheme.current.textSecondary,
                    modifier = Modifier.padding(SettingsDimensions.ScreenHorizontalPadding))
            }
            for (group in if (packs) listOf(true,false) else listOf(false)) {
                val rows = languages.filter { !packs || (it in installed || it == "en") == group }
                if (packs && rows.isNotEmpty()) item {
                    Text(str(if (group) R.string.tr_installed else R.string.tr_available),
                        color = LocalFlowTheme.current.textSecondary, fontSize = scaledSp(13f),
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(
                            top = if (group) 0.dp else SettingsDimensions.BetweenSectionsSpacing,
                            bottom = SettingsDimensions.SectionTitleBottomPadding))
                }
                itemsIndexed(rows, key = { _, code -> code }) { index, code ->
                    val label = when {
                        code in failed && packs -> str(R.string.tr_retry)
                        code == "en" -> str(R.string.tr_builtin)
                        code in installed -> str(if (packs) R.string.remove else R.string.tr_installed)
                        packs -> str(R.string.tr_download)
                        else -> ""
                    }
                    if (packs) PackRow(code, label, index == 0, index == rows.lastIndex, code in installed,
                        code in busy, code in failed, allowDownload, choose)
                    else TranslationCard(index == 0, index == rows.lastIndex) {
                        val name = languageName(code)
                        val native = Locale.forLanguageTag(code).let { it.getDisplayLanguage(it) }
                        val description = listOf(native.takeUnless { it.equals(name, true) }, label.takeIf { it.isNotBlank() })
                            .filterNotNull().joinToString(" · ")
                        if (title == R.string.tr_never) {
                            SettingsRow(name, description, type = SettingsRowType.TOGGLE, isEnabled = code in selected,
                                onToggle = { choose(code) }, showDivider = index != rows.lastIndex)
                        } else {
                            SettingsRow(name, description, radioSelected = code in selected, onClick = { choose(code) },
                                showDivider = index != rows.lastIndex, trailingContent = {
                                    SettingsSelectionIndicator(code in selected, LocalFlowTheme.current.textSecondary)
                                })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TranslateScreen(vm: SettingsViewModel = hiltViewModel(), openPacks: Boolean = false, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val p = settings.translation
    fun update(change: (TranslationOptions) -> TranslationOptions) =
        vm.updateSettings { it.copy(translation = change(it.translation)) }
    val installed by Packs.installed.collectAsStateWithLifecycle()
    val busy by Packs.busy.collectAsStateWithLifecycle()
    val toast = rememberToastState()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { runCatching { Packs.refresh() }.onFailure { toast.show(resources.getString(R.string.tr_error)) } }
        onPauseOrDispose { job.cancel() }
    }
    var page by androidx.compose.runtime.saveable.rememberSaveable {
        mutableIntStateOf(if (openPacks) R.string.tr_packs else 0)
    }
    var request by remember { mutableStateOf<PackRequest?>(null) }
    var edit by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val close = { page = 0 }
    val padding = PaddingValues(vertical = 4.dp)
    SenderPageBackground {
        SettingsPageLayout(str(R.string.tr_title), onBack = onBack) { header ->
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(top = header + SettingsDimensions.ModalListItemSpacing, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)) {
                SettingsBannerCard(str(R.string.tr_master), str(R.string.tr_info),
                    { update { it.copy(enabled = !it.enabled) } }, hugeIcon = R.drawable.hi_language_circle,
                    modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding), switchChecked = p.enabled, fadePreview = false) {}
                SettingsSectionCard(title = str(R.string.language), contentPadding = padding) {
                    SettingsRow(str(R.string.tr_to), p.target.takeIf { it.isNotEmpty() }?.let(::languageName)
                        ?: str(if (Packs.system() == null) R.string.tr_unsupported else R.string.tr_system),
                        icon = Icons.Outlined.Translate, hugeIcon = R.drawable.hi_language_circle,
                        enabled = p.enabled, onClick = { page = R.string.tr_to })
                    SettingsRow(str(R.string.tr_packs), str(R.string.tr_count) + " · " + installed.size,
                        icon = Icons.Outlined.CloudDownload, hugeIcon = R.drawable.hi_cloud_download,
                        onClick = { page = R.string.tr_packs })
                    SettingsRow(str(R.string.tr_never), str(R.string.tr_skip), icon = Icons.Outlined.Block,
                        hugeIcon = R.drawable.hi_unavailable, enabled = p.enabled,
                        showDivider = false, onClick = { page = R.string.tr_never })
                }
                SettingsSectionCard(title = str(R.string.tr_section), contentPadding = padding) {
                    SettingsRow(str(R.string.tr_auto), str(R.string.tr_incoming), icon = Icons.Outlined.AutoAwesome,
                        hugeIcon = R.drawable.hi_magic_wand01, enabled = p.enabled,
                        type = SettingsRowType.TOGGLE, isEnabled = p.automatic, onToggle = { v -> update { it.copy(automatic = v) } })
                    SettingsRow(str(R.string.tr_both), str(R.string.tr_along), icon = Icons.Outlined.Subject,
                        hugeIcon = R.drawable.hi_text_align_left, enabled = p.enabled,
                        type = SettingsRowType.TOGGLE, isEnabled = p.both, onToggle = { v -> update { it.copy(both = v) } })
                    SettingsRow(str(R.string.tr_shortcut), str(R.string.tr_shortcut_summary),
                        icon = Icons.Outlined.Translate, hugeIcon = R.drawable.hi_language_circle,
                        type = SettingsRowType.TOGGLE, isEnabled = p.showShortcut,
                        onToggle = { v -> update { it.copy(showShortcut = v) } })
                    SettingsRow(str(R.string.tr_prefs), str(R.string.tr_manage), icon = Icons.Outlined.Forum,
                        hugeIcon = R.drawable.hi_message02, enabled = p.enabled,
                        showDivider = false, onClick = { page = R.string.tr_prefs })
                }
                SettingsSectionCard(title = str(R.string.tr_storage), contentPadding = padding) {
                    SettingsRow(str(R.string.tr_wifi), str(R.string.tr_only), icon = Icons.Outlined.Wifi,
                        enabled = p.enabled,
                        type = SettingsRowType.TOGGLE, isEnabled = p.wifi, onToggle = { v -> update { it.copy(wifi = v) } })
                    SettingsRow(str(R.string.tr_clear), str(R.string.tr_remove), icon = Icons.Outlined.DeleteOutline,
                        hugeIcon = R.drawable.hi_delete02, isDestructive = true,
                        enabled = installed.isNotEmpty() && busy.isEmpty(), showDivider = false,
                        onClick = { request = PackRequest(installed, true) })
                }
                Text(str(R.string.tr_privacy), color = LocalFlowTheme.current.textSecondary,
                    fontSize = scaledSp(13f), lineHeight = scaledSp(19f),
                    modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                        .clickable { page = R.string.tr_privacy })
            }
        }
        ToastHost(toast)
    }
    val packState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (request == null) when (page) {
        R.string.tr_privacy -> TranslationSheet(page, close) { Text(str(R.string.google_disclaimer), color = LocalFlowTheme.current.textPrimary) }
        R.string.tr_prefs -> TranslationSheet(page, close) {
            if (p.overrides.isEmpty()) Text(str(R.string.tr_empty), color = LocalFlowTheme.current.textSecondary)
            else {
                val titles by vm.translationTitles.collectAsStateWithLifecycle(emptyMap())
                p.overrides.entries.forEachIndexed { index, (id,v) ->
                    val title = titles[id] ?: (str(R.string.chat) + " " + (index + 1))
                    SettingsRow(title, str(if (v) R.string.tr_always else R.string.tr_never),
                        onClick = { edit = id; page = R.string.tr_section })
                }
                SettingsRow(str(R.string.tr_reset), isDestructive = true, onClick = { page = R.string.tr_reset })
            }
        }
        R.string.tr_section -> edit?.let { id ->
            OverrideSheet(p.overrides[id], close, { page = R.string.tr_prefs }) { v ->
                update { it.copy(overrides = if (v == null) it.overrides - id else it.overrides + (id to v)) }
                page = R.string.tr_prefs
            }
        }
        R.string.tr_reset -> ActionConfirmDialog(true, str(page), str(R.string.tr_prefs),
            onConfirm = { update { it.copy(overrides = emptyMap()) }; close() }, onDismiss = close)
        R.string.tr_packs -> packState.SaveableStateProvider("packs") {
            LanguageSheet(page, emptySet(), {
                packState.removeState("packs")
                close()
            }, allowDownload = p.enabled) { code ->
                if (p.enabled || code in installed) request = PackRequest(setOf(code), code in installed)
            }
        }
        R.string.tr_to, R.string.tr_never ->
            LanguageSheet(page, if (page == R.string.tr_never) p.excluded else setOf(p.target), close) { code ->
                when (page) {
                    R.string.tr_never -> update { it.copy(excluded = if (code in it.excluded) it.excluded - code else it.excluded + code) }
                    else -> {
                        update { it.copy(target = code) }
                        close()
                        (if (code.isEmpty()) Packs.system() else code)?.let {
                            if (Packs.missing(setOf(it)).isNotEmpty()) request = PackRequest(setOf(it))
                        }
                    }
                }
            }
    }
    request?.let { req ->
        PackConfirmation(req, p.wifi, { request = null }) {
            request = null
            toast.show(resources.getString(if (it) R.string.tr_done else R.string.tr_error))
        }
    }
}
