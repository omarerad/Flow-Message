package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import com.flowmessage.system.AppLocales
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.ui.components.LocalPrivacyController
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.components.PrivacyPinModal

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.flowmessage.R
import com.flowmessage.data.model.BackupFrequency
import com.flowmessage.data.model.BackupPreviewData
import com.flowmessage.data.model.DuplicateHandlingOption
import com.flowmessage.data.model.ExportFormat
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.repository.impl.BackupStorage
import com.flowmessage.data.repository.impl.mimeType
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private enum class ExportAction { SHARE, SAVE }

@Composable
fun StorageScreen(
    onBack: () -> Unit,
    viewModel: StorageSettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.US
    val privacy = LocalPrivacyState.current
    val privacyController = LocalPrivacyController.current
    var gatedExport by remember { mutableStateOf<Triple<ExportFormat, ExportAction, List<PrivacyCredential>>?>(null) }
    fun export(format: ExportFormat, action: ExportAction) {
        viewModel.exportBackup(format, action == ExportAction.SHARE) { uri, actualFormat ->
            launchShareIntent(context, uri, actualFormat)
        }
    }
    val settings by viewModel.settings.collectAsState()
    val threadCount by viewModel.threadCount.collectAsState()
    val totalMessages by viewModel.totalMessageCount.collectAsState()
    val folder by viewModel.folder.collectAsState()
    val lastSavedTime by viewModel.lastSavedTime.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val previewData by viewModel.previewData.collectAsState()
    val duplicateHandling by viewModel.duplicateHandling.collectAsState()
    val periodicScheduled by viewModel.periodicScheduled.collectAsState()
    val history by viewModel.history.collectAsState()
    val feedback by viewModel.feedback.collectAsState()
    val toastState = rememberToastState()

    var exportAction by remember { mutableStateOf<ExportAction?>(null) }
    var showFrequency by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::selectFolder)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::previewBackupFile)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LaunchedEffect(feedback) {
        feedback?.let {
            toastState.show(it.message, type = it.type)
            viewModel.clearFeedback()
        }
    }

    val automatic = settings.autoBackup
    val savedTime = lastSavedTime
    val sharedTime = settings.lastBackupTimestamp?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    val noTimestamp = stringResource(R.string.backup_no_timestamp)
    val backupTime = listOfNotNull(savedTime, sharedTime).maxOrNull()?.let { backupDate(it, locale) }
        ?: settings.lastBackupTimestamp?.takeUnless { it == "Just now" } ?: noTimestamp
    val containerBg = if ((!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID) ||
        theme.style == SurfaceStyle.RETRO
    ) theme.bg else Color.Transparent

    Box(Modifier.fillMaxSize().background(containerBg)) {
        SettingsPageLayout(title = stringResource(R.string.storage_restore), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                Column {
                    SettingsSectionTitle(stringResource(R.string.storage))
                    val available = folder.availableBytes
                    val total = folder.totalBytes
                    StorageOverview(
                        threadCount = threadCount,
                        smsCount = totalMessages,
                        capacity = if (available != null && total != null) {
                            val localizedContext = AppLocales.localizedContext(context)
                            stringResource(
                                R.string.storage_available_capacity,
                                Formatter.formatShortFileSize(localizedContext, available),
                                Formatter.formatShortFileSize(localizedContext, total)
                            )
                        } else stringResource(R.string.storage_capacity_unavailable),
                        lastBackup = backupTime,
                        lastImport = displayTimestamp(settings.lastImportTimestamp, locale) ?: noTimestamp
                    )
                    Spacer(Modifier.height(SettingsDimensions.BetweenCardsSpacing))
                    SettingsGroupCard(contentPadding = backupRowPadding) {
                        SettingsRow(
                            title = stringResource(R.string.backup_folder),
                            subtitle = listOfNotNull(stringResource(R.string.backup_folder_description),
                                folder.path, folder.unavailableReason).joinToString("\n"),
                            icon = Icons.Outlined.Storage,
                            hugeIcon = R.drawable.hi_folder_open,
                            showDivider = false,
                            onClick = {
                                runCatching { folderPicker.launch(folder.treeUri ?: BackupStorage.initialPickerUri) }
                                    .onFailure { viewModel.showError("Unable to open the Android folder picker.") }
                            }
                        )
                    }
                }
                BackupSection(stringResource(R.string.export_sms_backup)) {
                    SettingsRow(
                        title = stringResource(R.string.export_share_backup),
                        subtitle = stringResource(R.string.export_share_backup_description),
                        hugeIcon = R.drawable.hi_share01,
                        iconColor = Color(0xFF10B981),
                        onClick = if (progress != null) null else {
                            { exportAction = ExportAction.SHARE }
                        }
                    )
                    SettingsRow(
                        title = stringResource(R.string.export_save_backup),
                        subtitle = stringResource(R.string.export_save_backup_description),
                        hugeIcon = R.drawable.hi_file_download,
                        iconColor = Color(0xFF3B82F6),
                        showDivider = false,
                        onClick = if (progress != null) null else {
                            { exportAction = ExportAction.SAVE }
                        }
                    )
                }
                BackupSection(stringResource(R.string.import_and_restore)) {
                    SettingsRow(
                        title = stringResource(R.string.import_backup_file),
                        subtitle = stringResource(R.string.import_backup_file_description),
                        hugeIcon = R.drawable.hi_file_import,
                        iconColor = Color(0xFF8B5CF6),
                        showDivider = false,
                        onClick = if (progress != null) null else {
                            {
                                runCatching {
                                    filePicker.launch(arrayOf("text/xml", "application/xml", "text/csv",
                                        "text/comma-separated-values", ExportFormat.XLSX.mimeType, ExportFormat.JSON.mimeType, "text/plain", "application/octet-stream",
                                        "application/vnd.ms-excel"))
                                }.onFailure { viewModel.showError("Unable to open the Android file picker.") }
                            }
                        }
                    )
                }
                BackupSection(stringResource(R.string.automatic_backup)) {
                    val status = when {
                        !automatic.enabled -> null
                        automatic.lastStatus?.startsWith("Failed") == true -> automatic.lastStatus
                        automatic.frequency != BackupFrequency.EVERY_APP_LAUNCH && periodicScheduled == false ->
                            stringResource(R.string.backup_schedule_pending)
                        else -> null
                    }
                    SettingsRow(
                        title = stringResource(R.string.automatic_backup),
                        subtitle = listOfNotNull(stringResource(R.string.automatic_backup_description), status).joinToString("\n"),
                        hugeIcon = R.drawable.hi_cloud_backup,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = automatic.enabled,
                        onToggle = { value -> viewModel.updateAutoBackup { it.copy(enabled = value) } }
                    )
                    SettingsRow(
                        title = stringResource(R.string.backup_frequency),
                        subtitle = listOf(
                            stringResource(R.string.backup_frequency_description),
                            automatic.frequency.label()
                        ).joinToString("\n"),
                        hugeIcon = R.drawable.hi_calendar_clock,
                        iconColor = Color(0xFF14B8A6),
                        onClick = { showFrequency = true }
                    )
                    SettingsRow(
                        title = stringResource(R.string.include_received_messages),
                        subtitle = stringResource(R.string.include_received_messages_description),
                        hugeIcon = R.drawable.hi_inbox_download,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = automatic.includeReceived,
                        onToggle = { value -> viewModel.updateAutoBackup { it.copy(includeReceived = value) } }
                    )
                    SettingsRow(
                        title = stringResource(R.string.include_sent_messages),
                        subtitle = stringResource(R.string.include_sent_messages_description),
                        hugeIcon = R.drawable.hi_sent,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = automatic.includeSent,
                        onToggle = { value -> viewModel.updateAutoBackup { it.copy(includeSent = value) } }
                    )
                    SettingsRow(
                        title = stringResource(R.string.include_drafts),
                        subtitle = stringResource(R.string.include_drafts_description),
                        hugeIcon = R.drawable.hi_message_edit01,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = automatic.includeDrafts,
                        showDivider = false,
                        onToggle = { value -> viewModel.updateAutoBackup { it.copy(includeDrafts = value) } }
                    )
                }
                BackupSection(stringResource(R.string.backup_management)) {
                    SettingsRow(
                        title = stringResource(R.string.backup_history),
                        subtitle = stringResource(R.string.backup_history_description),
                        hugeIcon = R.drawable.hi_archive_restore,
                        iconColor = Color(0xFF14B8A6),
                        showDivider = false,
                        onClick = { showHistory = true; viewModel.showHistory(true) }
                    )
                }
            }
        }

        SettingsSelectionModal(
            visible = exportAction != null,
            title = stringResource(R.string.backup_format),
            subtitle = stringResource(R.string.backup_format_description),
            onDismiss = { exportAction = null }
        ) {
            BackupOptionList(options = backupFormatOptions(), optionIcon = { BackupFormatIcon(it) }) { format ->
                val action = exportAction
                exportAction = null
                if (action != null) {
                    val checks = buildList {
                        if (privacy.appEnabled) add(PrivacyCredential.APP)
                        if (privacy.hasLockedChats && (!privacy.appEnabled || !privacy.sharedPin)) add(PrivacyCredential.CHAT)
                    }
                    if (checks.isEmpty() || privacyController == null) export(format, action)
                    else gatedExport = Triple(format, action, checks)
                }
            }
        }

        gatedExport?.let { (format, action, credentials) ->
            if (privacyController != null) {
                PrivacyPinModal(
                    privacyController, credentials.first(), "Authorize message export",
                    onCancel = { gatedExport = null }
                ) {
                    if (credentials.size == 1) {
                        gatedExport = null
                        export(format, action)
                    } else {
                        gatedExport = Triple(format, action, credentials.drop(1))
                    }
                }
            }
        }

        SettingsSelectionModal(
            visible = showFrequency,
            title = stringResource(R.string.backup_frequency),
            subtitle = stringResource(R.string.backup_frequency_description),
            onDismiss = { showFrequency = false }
        ) {
            val options = BackupFrequency.entries.map { BackupOption(it, it.label(), it.description()) }
            BackupOptionList(options = options, selected = automatic.frequency) { frequency ->
                viewModel.updateAutoBackup { it.copy(frequency = frequency) }
                showFrequency = false
            }
        }

        SettingsSelectionModal(
            visible = showHistory,
            title = stringResource(R.string.backup_history),
            subtitle = stringResource(R.string.backup_history_description),
            onDismiss = { showHistory = false; viewModel.showHistory(false) }
        ) {
            val automaticLabel = stringResource(R.string.backup_record_auto)
            val manualLabel = stringResource(R.string.backup_record_manual)
            val historyOptions = remember(history.items, locale, automaticLabel, manualLabel) {
                history.items.map { item ->
                    val record = item.record
                    BackupOption(
                        value = record,
                        key = record.uri,
                        title = record.fileName,
                        description = buildString {
                            append(backupDate(record.createdAt, locale))
                            append(" · ")
                            append(if (record.automatic) automaticLabel else manualLabel)
                            append(" · ${record.format.name}")
                            item.unavailableReason?.let { append("\n$it") }
                        }
                    )
                }
            }
            BackupOptionList(
                options = historyOptions,
                optionIcon = { record ->
                    if (record.automatic) {
                        BackupOptionIcon(Icons.Outlined.Schedule, R.drawable.hi_calendar_clock)
                    } else {
                        BackupOptionIcon(Icons.Outlined.SaveAlt, R.drawable.hi_file_download)
                    }
                },
                titleMaxLines = 4,
                descriptionMaxLines = 5,
                header = {
                    if (historyOptions.isEmpty() || progress != null) {
                        val text = progress ?: history.error ?: if (history.loading) {
                            stringResource(R.string.backup_checking)
                        } else stringResource(R.string.backup_history_empty)
                        Text(text, color = theme.textSecondary, fontSize = scaledSp(13f),
                            modifier = Modifier.padding(vertical = 8.dp))
                    }
                    if (historyOptions.isNotEmpty()) {
                        Text(stringResource(R.string.backup_merge_description), color = theme.textSecondary,
                            fontSize = scaledSp(12f), modifier = Modifier.padding(bottom = 3.dp))
                    }
                },
                onSelect = viewModel::restoreHistory
            )
        }

        var cachedPreview by remember { mutableStateOf<BackupPreviewData?>(null) }
        if (previewData != null) cachedPreview = previewData
        cachedPreview?.let { data ->
            BackupPreviewModal(
                visible = previewData != null,
                data = data,
                duplicateHandling = duplicateHandling,
                isImporting = progress != null,
                onSelectDuplicateHandling = viewModel::setDuplicateHandling,
                onConfirmImport = viewModel::confirmImport,
                onDismiss = viewModel::dismissPreview
            )
        }

        if (progress != null && !showHistory && previewData == null) {
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
                .clip(RoundedCornerShape(14.dp)).background(theme.surfaceSolid).padding(16.dp)) {
                Text(progress.orEmpty(), color = theme.textPrimary, fontSize = scaledSp(13f))
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(color = theme.accent)
            }
        }
        ToastHost(toastState, Modifier.navigationBarsPadding().zIndex(200f))
    }
}

private val backupRowPadding = PaddingValues(vertical = 4.dp)
private val backupOptionIconSlotSize = 36.dp

private data class BackupOption<T : Any>(
    val value: T,
    val title: String,
    val description: String,
    val key: String = title
)

@Composable
private fun backupFormatOptions() = listOf(
    BackupOption(ExportFormat.XML, "XML", stringResource(R.string.backup_format_xml)),
    BackupOption(ExportFormat.CSV, "CSV", stringResource(R.string.backup_format_csv)),
    BackupOption(ExportFormat.XLSX, "XLSX", stringResource(R.string.backup_format_xlsx)),
    BackupOption(ExportFormat.JSON, "JSON", stringResource(R.string.backup_format_json))
)

@Composable
private fun <T : Any> BackupOptionList(
    options: List<BackupOption<T>>,
    selected: T? = null,
    optionIcon: (@Composable (T) -> Unit)? = null,
    titleMaxLines: Int = 2,
    descriptionMaxLines: Int = Int.MAX_VALUE,
    header: (@Composable () -> Unit)? = null,
    onSelect: (T) -> Unit
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
    ) {
        val labels = remember(options) { options.map { it.title to it.description } }
        val height = rememberSelectionCardHeight(
            width = maxWidth,
            labels = labels,
            leadingIconSize = backupOptionIconSlotSize.takeIf { optionIcon != null },
            titleMaxLines = titleMaxLines,
            descriptionMaxLines = descriptionMaxLines
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)) {
            if (header != null) item { header() }
            items(options, key = { it.key }) { option ->
                val leading: (@Composable RowScope.() -> Unit)? =
                    if (optionIcon != null) { { optionIcon(option.value) } } else null
                SettingsSelectionCard(
                    title = option.title,
                    description = option.description,
                    isSelected = option.value == selected,
                    showSelectedBorder = selected != null,
                    leadingContent = leading,
                    titleMaxLines = titleMaxLines,
                    descriptionMaxLines = descriptionMaxLines,
                    minHeight = height,
                    onClick = { onSelect(option.value) }
                )
            }
        }
    }
}

@Composable
private fun BackupSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    SettingsSectionCard(title = title, contentPadding = backupRowPadding, content = content)
}

@Composable
private fun StorageOverview(
    threadCount: Int,
    smsCount: Int,
    capacity: String,
    lastBackup: String,
    lastImport: String
) {
    val theme = LocalFlowTheme.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
            .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
            .background(Brush.horizontalGradient(listOf(theme.surfaceSolid, theme.surfaceSolid,
                lerp(theme.surfaceSolid, theme.accent, 0.18f))))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            AppIcon(imageVector = Icons.Outlined.Storage, hugeIcon = R.drawable.hi_database,
                contentDescription = null, tint = theme.accent, modifier = Modifier.size(17.dp))
            Text(stringResource(R.string.storage_local_status), color = theme.textPrimary,
                fontSize = scaledSp(17f), fontWeight = FontWeight.Bold)
        }
        Text(capacity, Modifier.padding(top = 4.dp), color = theme.textSecondary, fontSize = scaledSp(12f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StorageCount(stringResource(R.string.conversations), threadCount, Modifier.weight(1f))
            VerticalDivider(Modifier.height(36.dp), color = theme.border)
            StorageCount("SMS", smsCount, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
                .background(theme.textPrimary.copy(alpha = 0.05f))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BackupMetric(stringResource(R.string.backup_last_backup), lastBackup, Modifier.weight(1f))
            VerticalDivider(Modifier.fillMaxHeight(), color = theme.border)
            BackupMetric(stringResource(R.string.backup_last_import), lastImport, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StorageCount(label: String, count: Int, modifier: Modifier) {
    val theme = LocalFlowTheme.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.US
    val formattedCount = remember(count, locale) { NumberFormat.getIntegerInstance(locale).format(count) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formattedCount, color = theme.textPrimary, fontSize = scaledSp(31f), fontWeight = FontWeight.Bold)
        Text(label, color = theme.textSecondary, fontSize = scaledSp(12f))
    }
}

@Composable
private fun BackupMetric(label: String, value: String, modifier: Modifier) {
    val theme = LocalFlowTheme.current
    Column(modifier) {
        Text(label, color = theme.textSecondary, fontSize = scaledSp(11f), fontWeight = FontWeight.Medium)
        Text(value, color = theme.textPrimary, fontSize = scaledSp(13f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BackupFormatIcon(format: ExportFormat) {
    when (format) {
        ExportFormat.XML -> BackupOptionIcon(Icons.Outlined.Description, R.drawable.hi_file01)
        ExportFormat.CSV -> BackupOptionIcon(Icons.Outlined.TableChart, R.drawable.hi_table, Color(0xFF14B8A6))
        ExportFormat.XLSX -> BackupOptionIcon(Icons.Outlined.TableChart, R.drawable.hi_table, Color(0xFF10B981))
        ExportFormat.JSON -> BackupOptionIcon(Icons.Outlined.Description, R.drawable.hi_file01, Color(0xFF8B5CF6))
    }
}

@Composable
private fun BackupOptionIcon(imageVector: ImageVector, hugeIcon: Int, tint: Color = LocalFlowTheme.current.accent) {
    Box(Modifier.size(backupOptionIconSlotSize), contentAlignment = Alignment.Center) {
        AppIcon(imageVector = imageVector, hugeIcon = hugeIcon, contentDescription = null,
            tint = tint, modifier = Modifier.size(20.dp))
    }
}

private fun backupDate(milliseconds: Long, locale: Locale): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(milliseconds))

private fun displayTimestamp(value: String?, locale: Locale): String? = value?.takeUnless { it == "Just now" }?.let {
    runCatching { backupDate(Instant.parse(it).toEpochMilli(), locale) }.getOrDefault(it)
}

@Composable
private fun BackupFrequency.label(): String = stringResource(
    when (this) {
        BackupFrequency.DAILY -> R.string.backup_daily
        BackupFrequency.WEEKLY -> R.string.backup_weekly
        BackupFrequency.MONTHLY -> R.string.backup_monthly
        BackupFrequency.EVERY_APP_LAUNCH -> R.string.backup_on_launch
    }
)

@Composable
private fun BackupFrequency.description(): String = stringResource(
    when (this) {
        BackupFrequency.DAILY -> R.string.backup_daily_description
        BackupFrequency.WEEKLY -> R.string.backup_weekly_description
        BackupFrequency.MONTHLY -> R.string.backup_monthly_description
        BackupFrequency.EVERY_APP_LAUNCH -> R.string.backup_on_launch_description
    }
)

private fun launchShareIntent(context: Context, uri: Uri, format: ExportFormat) {
    val title = AppLocales.localizedContext(context).getString(R.string.export_sms_backup)
    val share = Intent(Intent.ACTION_SEND).apply {
        type = format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(share, title))
}


@Composable
private fun BackupPreviewModal(
    visible: Boolean,
    data: BackupPreviewData,
    duplicateHandling: DuplicateHandlingOption,
    isImporting: Boolean,
    onSelectDuplicateHandling: (DuplicateHandlingOption) -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val horizontalPadding = SettingsDimensions.ModalHorizontalPadding
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.backup_preview),
        subtitle = "",
        onDismiss = { if (!isImporting) onDismiss() },
        dismissOnHandleDrag = !isImporting,
        bottomContent = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding).padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isImporting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.border)
                ) {
                    Text(stringResource(R.string.cancel), color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onConfirmImport,
                    enabled = !isImporting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.accent,
                        contentColor = theme.readableAccentText
                    )
                ) {
                    Text(
                        text = when {
                            isImporting -> stringResource(R.string.backup_restoring)
                            duplicateHandling == DuplicateHandlingOption.OVERWRITE -> stringResource(R.string.backup_replace_restore)
                            else -> stringResource(R.string.restore)
                        },
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = data.fileName,
                color = theme.textPrimary,
                fontSize = scaledSp(14f),
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewStatBox(stringResource(R.string.messages), data.totalMessages.toString(), Modifier.weight(1f))
                    PreviewStatBox(stringResource(R.string.conversations), data.conversationCount.toString(), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewStatBox("Received", data.receivedCount.toString(), Modifier.weight(1f))
                    PreviewStatBox("Sent", data.sentCount.toString(), Modifier.weight(1f))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.backup_timeframe, data.dateSpan), color = theme.textSecondary, fontSize = scaledSp(12f))
                Text(data.compatibilityStatus, color = theme.textSecondary, fontSize = scaledSp(11.5f))
            }

            Text(
                text = stringResource(R.string.backup_import_duplicates),
                color = theme.textPrimary,
                fontSize = scaledSp(13f),
                fontWeight = FontWeight.Bold
            )
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                listOf(
                    DuplicateHandlingOption.SKIP to stringResource(R.string.backup_skip_duplicates),
                    DuplicateHandlingOption.OVERWRITE to stringResource(R.string.backup_replace_duplicates),
                    DuplicateHandlingOption.IMPORT_ALL to stringResource(R.string.backup_import_all)
                ).forEach { (option, label) ->
                    val isSelected = duplicateHandling == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                enabled = !isImporting,
                                role = Role.RadioButton,
                                onClick = { onSelectDuplicateHandling(option) }
                            )
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(selected = isSelected, onClick = null, enabled = !isImporting)
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            color = theme.textPrimary,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Text(
                text = when (duplicateHandling) {
                    DuplicateHandlingOption.SKIP -> stringResource(R.string.backup_skip_duplicates_description)
                    DuplicateHandlingOption.OVERWRITE -> stringResource(R.string.backup_replace_duplicates_description)
                    DuplicateHandlingOption.IMPORT_ALL -> stringResource(R.string.backup_import_all_description)
                },
                color = if (duplicateHandling == DuplicateHandlingOption.OVERWRITE) theme.dangerColor else theme.textSecondary,
                fontSize = scaledSp(12f)
            )
        }
    }
}

@Composable
private fun PreviewStatBox(label: String, value: String, modifier: Modifier) {
    val theme = LocalFlowTheme.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = theme.textPrimary,
            fontSize = scaledSp(16f),
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = label,
            color = theme.textSecondary,
            fontSize = scaledSp(11f),
            textAlign = TextAlign.Center
        )
    }
}
