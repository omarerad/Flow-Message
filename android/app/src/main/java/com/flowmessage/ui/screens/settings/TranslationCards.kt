package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.R
import com.flowmessage.translation.*
import com.flowmessage.ui.components.*
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.launch

@Composable
internal fun TranslationCard(top: Boolean = true, bottom: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val start = if (top) SettingsDimensions.ModalOptionCardRadius else 0.dp
    val end = if (bottom) SettingsDimensions.ModalOptionCardRadius else 0.dp
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(start, start, end, end))
        .background(modalOptionBackground(readableGlass = true)), content = content)
}

@Composable
internal fun PackProgress(modifier: Modifier = Modifier) {
    val accent = LocalFlowTheme.current.accent
    LinearProgressIndicator(modifier.fillMaxWidth(), color = accent, trackColor = accent.copy(alpha = 0.16f))
}

@Composable
internal fun PackConfirmation(request: PackRequest, wifi: Boolean, dismiss: () -> Unit, finish: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mobile = remember(request) { !request.remove && wifi && !context.network(true) }
    val busy by Packs.busy.collectAsStateWithLifecycle()
    val names = request.codes.joinToString { languageName(it) }
    var waiting by remember(request) { mutableStateOf(false) }
    val running = waiting || request.codes.any { it in busy }
    val theme = LocalFlowTheme.current
    fun start() {
        if (running) return
        if (!request.remove && !context.network(false)) {
            finish(false)
            return
        }
        waiting = true
        val operation = Packs.change(request.codes, request.remove, wifi && !mobile)
        // Dismissing the sheet cancels the UI continuation without waiting for ML Kit.
        scope.launch { finish(operation.await()) }
    }
    if (request.remove && !running) {
        ActionConfirmDialog(true, str(R.string.remove), names, confirmLabel = str(R.string.remove),
            onConfirm = ::start, onDismiss = dismiss)
        return
    }
    TranslationSheet(if (running) R.string.tr_packs else R.string.tr_get, dismiss) {
        TranslationCard {
            Row(Modifier.padding(SettingsDimensions.ScreenHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenCardsSpacing)) {
                AppIcon(if (request.remove) Icons.Outlined.Delete else Icons.Outlined.CloudDownload,
                    null, Modifier.size(24.dp), theme.accent,
                    if (request.remove) R.drawable.hi_delete02 else R.drawable.hi_cloud_download)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)) {
                    Text(names, color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
                    if (running) {
                        PackProgress()
                        if (!request.remove) Text(str(R.string.tr_downloading), color = theme.textSecondary,
                            fontSize = scaledSp(13f))
                    } else if (mobile) Text(str(R.string.tr_mobile), color = theme.textSecondary)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(
            SettingsDimensions.ModalListItemSpacing, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = dismiss) {
                Text(str(if (running) R.string.close else R.string.cancel), color = theme.textPrimary)
            }
            if (!running) ReminderPrimaryButton(str(R.string.tr_download), onClick = ::start)
        }
    }
}

@Composable
internal fun PackRow(code: String, label: String, first: Boolean, last: Boolean, installed: Boolean,
                     pending: Boolean, failed: Boolean, allowDownload: Boolean, choose: (String) -> Unit) {
    val theme = LocalFlowTheme.current
    val builtIn = code == "en"
    val actionable = !builtIn && !pending && (allowDownload || installed)
    TranslationCard(first, last) {
        SettingsRow(languageName(code), if (pending || (!allowDownload && !installed && !builtIn)) null else label,
            onClick = if (actionable) ({ choose(code) }) else null,
            showDivider = !last, trailingContent = {
                when {
                    pending -> PackProgress(Modifier.width(SettingsDimensions.ModalOptionMinHeight))
                    builtIn -> AppIcon(Icons.Outlined.CheckCircle, null, tint = theme.accent,
                        hugeIcon = R.drawable.hi_checkmark_circle02)
                    installed -> AppIcon(Icons.Outlined.DeleteOutline, null, tint = theme.dangerColor,
                        hugeIcon = R.drawable.hi_delete02)
                    else -> AppIcon(if (failed) Icons.Outlined.Refresh else Icons.Outlined.Download,
                        null, tint = if (actionable) theme.accent else theme.textMuted,
                        hugeIcon = if (failed) R.drawable.hi_refresh else R.drawable.hi_download04)
                }
            })
    }
}
