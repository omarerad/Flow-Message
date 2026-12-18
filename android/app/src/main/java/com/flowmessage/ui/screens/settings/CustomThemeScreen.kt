package com.flowmessage.ui.screens.settings

import com.flowmessage.ui.theme.localizedName
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.compositeOver
import com.flowmessage.ui.components.StyledSwitch
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.bubbleColors
import com.flowmessage.ui.components.rememberBubbleAvatarColor
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.FlowThemeTokens
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.RetroPalette
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.contentSwap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.CustomAppTheme
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.data.model.ThemeColor
import com.flowmessage.data.model.ThemeFiles
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.ThemePalette
import com.flowmessage.data.model.activeThemePalette
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ConversationRow
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.CollectionColors
import com.flowmessage.ui.theme.FlowMessagesTheme
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

private val paletteSaver = Saver<ThemePalette, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString(it) }
)

@Composable
internal fun CustomThemeScreen(themeId: String?, onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val colors = LocalFlowTheme.current
    val saved = settings.customThemes.firstOrNull { it.id == themeId }
    val activePalette = settings.activeThemePalette ?: colors.toSolidPalette()
    val activeName = settings.customThemes.firstOrNull { it.id == settings.activeCustomThemeId }?.name
        ?: CollectionTheme.entries.firstOrNull { it.id == settings.collectionThemeId }?.let { stringResource(it.titleRes) }
        ?: colors.retroPalette?.definition?.localizedName() ?: stringResource(settings.themeMode.titleRes)
    val startingPalette by rememberSaveable(themeId, stateSaver = paletteSaver) {
        mutableStateOf(saved?.palette ?: activePalette)
    }
    val startingName by rememberSaveable(themeId) { mutableStateOf(saved?.name ?: activeName) }
    val initialId by rememberSaveable(themeId) { mutableStateOf(themeId ?: UUID.randomUUID().toString()) }
    val initialName by rememberSaveable(themeId) { mutableStateOf(saved?.name.orEmpty()) }
    var id by rememberSaveable(themeId) { mutableStateOf(initialId) }
    var name by rememberSaveable(themeId) { mutableStateOf(initialName) }
    var palette by rememberSaveable(themeId, stateSaver = paletteSaver) { mutableStateOf(startingPalette) }
    var sourcePalette by rememberSaveable(themeId, stateSaver = paletteSaver) { mutableStateOf(startingPalette) }
    var sourceName by rememberSaveable(themeId) { mutableStateOf(startingName) }
    var pendingPalette by rememberSaveable(stateSaver = nullablePaletteSaver) { mutableStateOf<ThemePalette?>(null) }
    var pendingName by rememberSaveable { mutableStateOf("") }
    var selectedColor by rememberSaveable { mutableStateOf<ThemeColor?>(null) }
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
    var showPresets by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var previewVisible by rememberSaveable { mutableStateOf(true) }
    var previewFullscreen by rememberSaveable { mutableStateOf(false) }
    var previewTab by rememberSaveable { mutableIntStateOf(0) }
    var confirmation by rememberSaveable { mutableStateOf<ThemeEditorAction?>(null) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var committed by remember(themeId) { mutableStateOf<CustomAppTheme?>(null) }
    var past by rememberSaveable(stateSaver = paletteHistorySaver) { mutableStateOf(emptyList()) }
    var future by rememberSaveable(stateSaver = paletteHistorySaver) { mutableStateOf(emptyList()) }
    val resolved = remember(palette) { CollectionColors(palette) }
    val issues = remember(resolved) { resolved.contrastIssues() }
    val validName = ThemeFiles.validName(name.trim())
    val savedDraft = committed?.takeIf { it.id == id } ?: settings.customThemes.firstOrNull { it.id == id }
    val cleanDraft = savedDraft ?: CustomAppTheme(initialId, initialName, startingPalette)
    val canSave = validName && !busy
    fun build() = CustomAppTheme(id, name.trim(), palette)
    val dirty = build() != cleanDraft
    fun clearHistory() {
        past = emptyList()
        future = emptyList()
    }
    fun setColor(token: ThemeColor, color: String?) {
        val next = palette.copy(colors = if (color == null) palette.colors - token else palette.colors + (token to color))
        if (palette == next) return
        past = (past + palette).takeLast(12)
        future = emptyList()
        palette = next
    }
    fun choosePalette(label: String, candidate: ThemePalette) {
        if (candidate != palette && (palette != cleanDraft.palette || savedDraft != null)) {
            pendingPalette = candidate
            pendingName = label
            confirmation = ThemeEditorAction.REPLACE
        } else {
            palette = candidate
            sourcePalette = candidate
            sourceName = label
            clearHistory()
        }
    }
    fun requestBack() {
        when {
            previewFullscreen -> previewFullscreen = false
            busy -> Unit
            dirty -> confirmation = ThemeEditorAction.DISCARD
            else -> onBack()
        }
    }
    BackHandler(onBack = ::requestBack)

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val file = build()
            scope.launch {
                busy = true
                status = try {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("File unavailable.")
                        stream.bufferedWriter(Charsets.UTF_8).use { it.write(ThemeFiles.encode(file)) }
                    }
                    resources.getString(R.string.theme_exported, file.name)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    resources.getString(R.string.theme_export_failed)
                } finally {
                    busy = false
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val imported = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri) ?: error("File unavailable.")
                    stream.use { ThemeFiles.decode(it.readThemeFile()) }
                }
                id = UUID.randomUUID().toString()
                name = imported.name
                palette = imported.palette
                sourcePalette = imported.palette
                sourceName = imported.name
                clearHistory()
                status = resources.getString(R.string.theme_draft_imported)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SerializationException) {
                status = resources.getString(R.string.theme_file_unsupported)
            } catch (invalid: IllegalArgumentException) {
                status = invalid.message ?: resources.getString(R.string.theme_file_unsupported)
            } catch (_: Exception) {
                status = resources.getString(R.string.theme_file_read_failed)
            } finally {
                busy = false
            }
        }
    }
    fun save(apply: Boolean) {
        busy = true
        val snapshot = build()
        viewModel.saveCustomTheme(snapshot, apply = apply) { result ->
            status = result.fold(
                onSuccess = { savedName ->
                    committed = snapshot.copy(name = savedName)
                    name = savedName
                    if (apply) resources.getString(R.string.theme_applied_name, savedName) else resources.getString(R.string.theme_saved_name, savedName)
                },
                onFailure = { resources.getString(R.string.theme_save_failed) }
            )
            busy = false
        }
    }

    val scroll = rememberScrollState()
    if (previewFullscreen) {
        SettingsPageLayout(title = stringResource(R.string.appearance_live_preview), onBack = ::requestBack) { headerPadding ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding().imePadding()
            ) {
                CustomThemePreview(settings, palette, previewTab, { previewTab = it })
            }
        }
    } else {
        SettingsPageLayout(title = stringResource(R.string.theme_editor_title), onBack = ::requestBack) { headerPadding ->
            Column(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            ) {
                Column(
                    Modifier.weight(1f).verticalScroll(scroll).padding(top = headerPadding)
                        .padding(bottom = SettingsDimensions.BetweenSectionsSpacing),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
                ) {
                    SettingsSectionCard(title = stringResource(R.string.theme)) {
                        SettingsTextField(
                            value = name,
                            onValueChange = { if (!busy && it.length <= ThemeFiles.MAX_NAME_LENGTH) name = it },
                            label = stringResource(R.string.theme_editor_name),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            isError = name.isNotBlank() && !validName,
                        )
                        val sourceColors = remember(sourcePalette) { CollectionColors(sourcePalette) }
                        SettingsBannerCard(
                            title = sourceName, subtitle = stringResource(R.string.theme_starting_palette),
                            onClick = { if (!busy) showPresets = true },
                            modifier = Modifier.padding(top = SettingsDimensions.BetweenCardsSpacing),
                            bannerColor = sourceColors.background, bannerTextColor = sourceColors.text,
                            bannerSecondaryTextColor = sourceColors.secondary, trailingIconTint = sourceColors.secondary
                        ) {
                            CollectionThemeArtwork(sourceColors, Modifier.fillMaxWidth().height(SettingsDimensions.ThemeStyleBannerMinHeight))
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy, modifier = Modifier.weight(1f),
                                onClick = {
                                    if (dirty || savedDraft != null) confirmation = ThemeEditorAction.IMPORT
                                    else importLauncher.launch(themeFileMimeTypes)
                                }
                            ) {
                                AppIcon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                                Text(stringResource(R.string.theme_editor_import), Modifier.padding(start = 6.dp))
                            }
                            OutlinedButton(
                                enabled = validName && !busy, modifier = Modifier.weight(1f),
                                onClick = { exportLauncher.launch(name.trim() + ".json") }
                            ) {
                                AppIcon(Icons.Outlined.Upload, null, Modifier.size(16.dp))
                                Text(stringResource(R.string.theme_editor_export), Modifier.padding(start = 6.dp))
                            }
                        }
                        if (savedDraft != null) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = !busy, onClick = {
                                    id = UUID.randomUUID().toString()
                                    name = name.trim().take(ThemeFiles.MAX_NAME_LENGTH - 5).trimEnd() + " copy"
                                    status = resources.getString(R.string.theme_draft_duplicated)
                                }) { Text(stringResource(R.string.theme_editor_duplicate)) }
                                TextButton(enabled = !busy, onClick = { confirmation = ThemeEditorAction.DELETE }) {
                                    Text(stringResource(R.string.theme_editor_delete), color = colors.dangerColor)
                                }
                            }
                        }
                    }
                    Column {
                        PreviewSectionHeading(previewVisible, { previewVisible = !previewVisible }) {
                            if (previewVisible) TextButton(onClick = { previewFullscreen = true }) { Text(stringResource(R.string.theme_editor_fullscreen)) }
                        }
                        SettingsExpansion(previewVisible) {
                            CustomThemePreview(settings, palette, previewTab, { previewTab = it })
                        }
                    }
                    ThemeColorSection(stringResource(R.string.theme_colors_interface), interfaceColors, palette, resolved) {
                        selectedColor = it
                        pickerVisible = true
                    }
                    ThemeColorSection(stringResource(R.string.theme_colors_typography), typographyColors, palette, resolved) {
                        selectedColor = it
                        pickerVisible = true
                    }
                    ThemeColorSection(stringResource(R.string.theme_colors_conversation), conversationColors, palette, resolved) {
                        selectedColor = it
                        pickerVisible = true
                    }
                    SettingsSectionCard(title = stringResource(R.string.theme_editor_advanced), contentPadding = PaddingValues()) {
                        SettingsRow(
                            title = stringResource(R.string.theme_editor_overrides),
                            subtitle = stringResource(R.string.theme_editor_overrides_summary),
                            icon = Icons.Outlined.Palette,
                            type = SettingsRowType.VALUE,
                            showDivider = false,
                            onClick = { advanced = !advanced },
                            trailingContent = {
                                AppIcon(
                                    if (advanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    if (advanced) stringResource(R.string.theme_colors_collapse) else stringResource(R.string.theme_colors_expand),
                                    tint = colors.textSecondary
                                )
                            }
                        )
                        SettingsExpansion(advanced) {
                            Column {
                                ThemeColorRows(advancedColors, palette, resolved) {
                                    selectedColor = it
                                    pickerVisible = true
                                }
                            }
                        }
                    }
                    if (past.isNotEmpty() || future.isNotEmpty()) {
                        Row(Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)) {
                            TextButton(enabled = past.isNotEmpty() && !busy, onClick = {
                                future = future + palette
                                palette = past.last()
                                past = past.dropLast(1)
                            }) { Text(stringResource(R.string.theme_editor_undo)) }
                            TextButton(enabled = future.isNotEmpty() && !busy, onClick = {
                                past = past + palette
                                palette = future.last()
                                future = future.dropLast(1)
                            }) { Text(stringResource(R.string.theme_editor_redo)) }
                        }
                    }
                    if (issues.isNotEmpty()) {
                        SettingsSectionCard(title = stringResource(R.string.theme_editor_contrast)) {
                            issues.distinctBy { it.token }.forEach { issue ->
                                Text(
                                    stringResource(R.string.theme_contrast_warning, stringResource(issue.token.labelRes)),
                                    color = colors.warningColor, fontSize = scaledSp(13f)
                                )
                                TextButton(enabled = !busy, onClick = { setColor(issue.token, themeHex(issue.suggestedColor)) }) {
                                    Text(stringResource(R.string.theme_editor_use_suggested, stringResource(issue.token.labelRes)))
                                }
                            }
                        }
                    }
                }
                ThemedMaterial(Modifier.fillMaxWidth().imePadding().navigationBarsPadding(), allowLiquidGlass = true) {
                    Column(Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = 4.dp)) {
                        status?.let { Text(it, color = colors.textSecondary, fontSize = scaledSp(12f)) }
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(enabled = !busy, onClick = { confirmation = ThemeEditorAction.RESET }) {
                                AppIcon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                                Text(stringResource(R.string.theme_editor_reset_palette), Modifier.padding(start = 4.dp))
                            }
                            OutlinedButton(onClick = { save(false) }, enabled = canSave) { Text(stringResource(R.string.theme_editor_save)) }
                            Button(
                                onClick = { confirmation = ThemeEditorAction.APPLY }, enabled = canSave,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.accentText)
                            ) { Text(stringResource(R.string.theme_editor_apply)) }
                        }
                    }
                }
            }
        }
    }

    selectedColor?.let { token ->
        val hex = palette.colors[token]
        AccentColorPickerDialog(
            visible = pickerVisible,
            currentHex = hex ?: themeHex(resolved.get(token)),
            onSelectAccent = { _, color ->
                setColor(token, color)
                pickerVisible = false
            },
            onDismiss = { pickerVisible = false },
            colorTitle = stringResource(token.labelRes),
            colorDescription = stringResource(R.string.theme_choose_color),
            automaticLabel = stringResource(R.string.theme_use_automatic_color),
            isAutomatic = hex == null,
            onSelectAutomatic = {
                setColor(token, null)
                pickerVisible = false
            }
        )
    }
    ChooseThemeModal(
        visible = showPresets, currentMode = palette.base, accentHex = themeHex(resolved.accent),
        isRetroActive = colors.isRetro, currentRetroThemeId = settings.retroThemeId,
        currentCollectionThemeId = settings.collectionThemeId, currentCustomThemeId = settings.activeCustomThemeId,
        customThemes = settings.customThemes, startingPalette = activePalette,
        onSelectActivePalette = { choosePalette(activeName, activePalette) },
        onSelectMode = { choosePalette(resources.getString(it.titleRes), ThemePalette(it)) },
        onSelectRetroTheme = {
            val candidate = RetroThemes.paletteFor(it)
            val definition = candidate.definition
            val name = definition.titleRes?.let { resources.getString(it) } ?: definition.name
            choosePalette(name, candidate.toSolidPalette())
        },
        onSelectCollection = { choosePalette(resources.getString(it.titleRes), it.palette) },
        onSelectCustomPalette = { choosePalette(it.name, it.palette) },
        onDismiss = { showPresets = false }
    )
    confirmation?.let { action ->
        ActionConfirmDialog(
            visible = true, title = stringResource(action.title), description = stringResource(action.description), confirmLabel = stringResource(action.label),
            isDestructive = action == ThemeEditorAction.DELETE || action == ThemeEditorAction.DISCARD,
            icon = if (action == ThemeEditorAction.DELETE) ConfirmIconType.TRASH else ConfirmIconType.ALERT,
            onConfirm = {
                confirmation = null
                when (action) {
                    ThemeEditorAction.APPLY -> save(true)
                    ThemeEditorAction.DELETE -> {
                        viewModel.deleteCustomTheme(id)
                        onBack()
                    }
                    ThemeEditorAction.RESET -> {
                        palette = startingPalette
                        sourcePalette = startingPalette
                        sourceName = startingName
                        clearHistory()
                    }
                    ThemeEditorAction.IMPORT -> importLauncher.launch(themeFileMimeTypes)
                    ThemeEditorAction.REPLACE -> {
                        pendingPalette?.let {
                            palette = it
                            sourcePalette = it
                        }
                        sourceName = pendingName
                        pendingPalette = null
                        clearHistory()
                    }
                    ThemeEditorAction.DISCARD -> onBack()
                }
            },
            onDismiss = {
                confirmation = null
                pendingPalette = null
            }
        )
    }
}

private val themeFileMimeTypes = arrayOf("application/json", "text/plain", "application/octet-stream")

private val nullablePaletteSaver = Saver<ThemePalette?, String>(
    save = { it?.let { palette -> Json.encodeToString(palette) } },
    restore = { Json.decodeFromString<ThemePalette>(it) }
)

private val paletteHistorySaver = Saver<List<ThemePalette>, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString(it) }
)

private val interfaceColors = listOf(ThemeColor.BACKGROUND, ThemeColor.CARD, ThemeColor.ACCENT)
private val typographyColors = listOf(ThemeColor.TEXT, ThemeColor.SECONDARY_TEXT, ThemeColor.ON_ACCENT)
private val conversationColors = listOf(ThemeColor.SENT_BUBBLE, ThemeColor.RECEIVED_BUBBLE, ThemeColor.SENT_TEXT, ThemeColor.RECEIVED_TEXT)
private val advancedColors = ThemeColor.entries - (interfaceColors + typographyColors + conversationColors).toSet()

private enum class ThemeEditorAction(val title: Int, val description: Int, val label: Int) {
    APPLY(R.string.theme_apply_prompt, R.string.theme_apply_summary, R.string.appearance_apply),
    DELETE(R.string.theme_delete_prompt, R.string.theme_delete_summary, R.string.delete),
    RESET(R.string.theme_palette_reset_prompt, R.string.theme_palette_reset_summary, R.string.common_reset),
    IMPORT(R.string.theme_import_prompt, R.string.theme_import_summary, R.string.theme_editor_import),
    REPLACE(R.string.theme_replace_prompt, R.string.theme_replace_summary, R.string.theme_replace),
    DISCARD(R.string.theme_discard_prompt, R.string.theme_discard_summary, R.string.theme_discard)
}

@Composable
private fun ThemeColorSection(
    title: String,
    tokens: List<ThemeColor>,
    palette: ThemePalette,
    resolved: CollectionColors,
    onEdit: (ThemeColor) -> Unit
) {
    SettingsSectionCard(title = title, contentPadding = PaddingValues()) {
        ThemeColorRows(tokens, palette, resolved, onEdit)
    }
}

@Composable
private fun ThemeColorRows(
    tokens: List<ThemeColor>,
    palette: ThemePalette,
    resolved: CollectionColors,
    onEdit: (ThemeColor) -> Unit
) {
    tokens.forEachIndexed { index, token ->
        ColorSettingRow(
            title = stringResource(token.labelRes), value = palette.colors[token] ?: stringResource(R.string.backup_record_auto), color = resolved.get(token),
            showDivider = index < tokens.lastIndex, onClick = { onEdit(token) }
        )
    }
}

@Composable
private fun CustomThemePreview(settings: AppSettings, palette: ThemePalette, tab: Int, onTab: (Int) -> Unit) {
    val motion = LocalMotionConfig.current
    val previewSettings = remember(settings, palette) {
        val preview = CustomAppTheme("color-preview", "", palette)
        settings.copy(customThemes = listOf(preview), activeCustomThemeId = preview.id, collectionThemeId = null)
    }
    Column(Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)) {
        SegmentedTabRow(Modifier.fillMaxWidth().height(44.dp)) {
            listOf(stringResource(R.string.home), stringResource(R.string.chat), stringResource(R.string.theme_preview_controls)).forEachIndexed { index, title ->
                SegmentedTabPill(title, tab == index, { onTab(index) }, Modifier.weight(1f))
            }
        }
        FlowMessagesTheme(settings = previewSettings, isAppearanceScreen = true) {
            val theme = LocalFlowTheme.current
            AnimatedContent(
                targetState = tab, transitionSpec = { motion.contentSwap() }, label = "Theme preview",
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(SettingsDimensions.SectionCardRadius))
                    .background(theme.bg)
            ) { page ->
                when (page) {
                    0 -> HomeThemePreview(previewSettings)
                    1 -> {
                        val avatarColor = rememberBubbleAvatarColor(
                            settings.chatBubbleAppearance.useAvatarColors, "Amira Brooks", null, null, null,
                            settings.contactAvatarStyle, settings.assignContactPhotos
                        )
                        BubbleConversationPreview(previewSettings, avatarColor) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PreviewField(stringResource(R.string.quick_message_body), Modifier.weight(1f))
                                Box(
                                    Modifier.size(36.dp).background(theme.accent, RoundedCornerShape(18.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppIcon(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.theme_preview_send), Modifier.size(17.dp), tint = theme.accentText)
                                }
                            }
                        }
                    }
                    else -> ControlsThemePreview()
                }
            }
        }
    }
}

@Composable
private fun HomeThemePreview(settings: AppSettings) {
    val theme = LocalFlowTheme.current
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(theme.headerBg).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.app_name), color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = scaledSp(20f))
            PreviewField(stringResource(R.string.search_messages), Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        val coffee = stringResource(R.string.theme_editor_sample_coffee)
        val update = stringResource(R.string.theme_editor_sample_update)
        val conversations = remember(coffee, update) {
            listOf(
                Conversation("theme-preview-amira", title = "Amira Brooks", lastMessage = coffee, unreadCount = 2),
                Conversation("theme-preview-jordan", title = "Jordan Lee", lastMessage = update)
            )
        }
        conversations.forEachIndexed { index, conversation ->
            ConversationRow(
                conversation = conversation, showProfilePhotos = true, smartMessaging = false,
                use24HourTime = settings.use24HourTime, leftSwipeAction = SwipeAction.NONE, rightSwipeAction = SwipeAction.NONE,
                isSelected = index == 1, onClick = {}, onLongPress = {}, onExecuteSwipeAction = { _, _ -> },
                useUnreadDot = true, conversationSwipeEnabled = false
            )
        }
    }
}

@Composable
private fun ControlsThemePreview() {
    val theme = LocalFlowTheme.current
    Column(
        Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(SettingsDimensions.SectionCardRadius))
            .background(theme.collectionColors?.card ?: theme.cardBg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.notifications), color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.theme_editor_alerts_summary), color = theme.textSecondary, fontSize = scaledSp(13f))
        PreviewField(stringResource(R.string.theme_preview_display_name), Modifier.fillMaxWidth())
        HorizontalDivider(color = theme.border)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.theme_editor_message_alerts), Modifier.weight(1f), color = theme.textPrimary)
            StyledSwitch(checked = true, onCheckedChange = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioDotIndicator(selected = true)
            Text(stringResource(R.string.theme_editor_default_sound), color = theme.textPrimary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentText)
            ) { Text(stringResource(R.string.theme_editor_primary)) }
            OutlinedButton(onClick = {}) { Text(stringResource(R.string.theme_editor_secondary)) }
        }
    }
}

@Composable
private fun PreviewField(label: String, modifier: Modifier) {
    var value by rememberSaveable(label) { mutableStateOf("") }
    SettingsTextField(
        value = value,
        onValueChange = { value = it },
        label = label,
        singleLine = true,
        modifier = modifier
    )
}

private fun FlowThemeTokens.toSolidPalette(): ThemePalette {
    retroPalette?.let { return it.toSolidPalette() }
    val bubbles = com.flowmessage.data.model.ChatBubbleAppearance()
    val sent = bubbles.bubbleColors(this, sent = true, avatarColor = null)
    val received = bubbles.bubbleColors(this, sent = false, avatarColor = null)
    return ThemePalette(mode, mapOf(
        ThemeColor.BACKGROUND to bg, ThemeColor.CARD to cardBg, ThemeColor.ACCENT to accent,
        ThemeColor.TEXT to textPrimary, ThemeColor.SECONDARY_TEXT to textSecondary, ThemeColor.ON_ACCENT to accentText,
        ThemeColor.SENT_BUBBLE to sent.background, ThemeColor.RECEIVED_BUBBLE to received.background,
        ThemeColor.SENT_TEXT to sent.text, ThemeColor.RECEIVED_TEXT to received.text,
        ThemeColor.INPUT to searchBg, ThemeColor.HEADER to headerBg, ThemeColor.DIVIDER to border
    ).mapValues { themeHex(it.value.compositeOver(bg.copy(alpha = 1f))) })
}

private fun RetroPalette.toSolidPalette() = ThemePalette(
    if (isDark) ThemeMode.DARK else ThemeMode.LIGHT,
    mapOf(
        ThemeColor.BACKGROUND to background, ThemeColor.CARD to surface, ThemeColor.ACCENT to accent,
        ThemeColor.TEXT to mainText, ThemeColor.SECONDARY_TEXT to secondaryText,
        ThemeColor.SENT_BUBBLE to outgoingBubble, ThemeColor.RECEIVED_BUBBLE to incomingBubble,
        ThemeColor.SENT_TEXT to outgoingMessageText, ThemeColor.RECEIVED_TEXT to incomingMessageText,
        ThemeColor.INPUT to composerBackground, ThemeColor.INPUT_TEXT to composerText, ThemeColor.HEADER to toolbarBackground,
        ThemeColor.DIVIDER to divider, ThemeColor.UNREAD to unreadIndicator, ThemeColor.MODAL to dialogBackground
    ).mapValues { themeHex(it.value.compositeOver(background.copy(alpha = 1f))) }
)

internal fun themeHex(color: Color): String = String.format(Locale.ROOT, "#%06X", color.toArgb() and 0xFFFFFF)

private fun InputStream.readThemeFile(): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (true) {
        val count = read(buffer)
        if (count == -1) break
        require(out.size() + count <= ThemeFiles.MAX_BYTES) { "This theme file is too large." }
        out.write(buffer, 0, count)
    }
    return out.toString(Charsets.UTF_8.name())
}
