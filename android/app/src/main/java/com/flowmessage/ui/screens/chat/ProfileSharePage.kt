package com.flowmessage.ui.screens.chat

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.UserProfile
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SettingsSelectionCard
import com.flowmessage.ui.theme.LocalFlowTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun ProfileMessageFormat.labelRes(): Int = when (this) {
    ProfileMessageFormat.FORMATTED -> R.string.profile_format_formatted
    ProfileMessageFormat.PLAIN_TEXT -> R.string.profile_format_plain
}

private fun ProfileField.labelRes(): Int = when (this) {
    ProfileField.NAME -> R.string.profile_name
    ProfileField.PHONE -> R.string.profile_phone
    ProfileField.EMAIL -> R.string.profile_email
    ProfileField.ADDRESS -> R.string.profile_address
    ProfileField.COMPANY -> R.string.profile_company
    ProfileField.JOB_TITLE -> R.string.profile_job_title
    ProfileField.WEBSITE -> R.string.profile_website
    ProfileField.SOCIAL_LINKS -> R.string.profile_social_links
    ProfileField.ADDITIONAL_INFO -> R.string.profile_additional
}

@Composable
internal fun ProfileSharePage(
    pageHeight: Dp,
    choosingFields: Boolean,
    profile: UserProfile,
    format: ProfileMessageFormat,
    onBack: () -> Unit,
    onChooseFields: () -> Unit,
    onSaveFormat: suspend (ProfileMessageFormat) -> Unit,
    onInsert: suspend (Set<ProfileField>, Boolean) -> String?,
    onInserted: () -> Unit,
    onToast: (String, ToastType) -> Unit
) {
    val theme = LocalFlowTheme.current
    val formatFailure = stringResource(R.string.profile_save_format_failed)
    val scope = rememberCoroutineScope()
    var selection by remember(choosingFields) { mutableStateOf(emptySet<ProfileField>()) }
    var busy by remember { mutableStateOf(false) }
    fun perform(errorMessage: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onToast(errorMessage, ToastType.ERROR)
            } finally {
                busy = false
            }
        }
    }
    fun insert(fields: Set<ProfileField>, basicOnly: Boolean) {
        perform("Could not load your profile details.") {
            val message = onInsert(fields, basicOnly)
            if (message == null) onInserted() else onToast(message, ToastType.INFO)
        }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = pageHeight)) {
        PanelHeader(
            if (choosingFields) stringResource(R.string.profile_share_selectable) else "Share Personal Info",
            onBack = { if (!busy) onBack() },
            backLabel = if (choosingFields) "Back to Share Personal Info" else "Back to attachments"
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (choosingFields) {
                Text(stringResource(R.string.profile_message_format_value, stringResource(format.labelRes())), style = MaterialTheme.typography.bodyMedium, color = theme.textSecondary)
                val groups = listOf(
                    "Basic Information" to ProfileField.basic,
                    "Additional Information" to ProfileField.entries.filterNot { it in ProfileField.basic }
                )
                groups.forEach { (label, fields) ->
                    Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = theme.textPrimary)
                    fields.forEach { field ->
                        val value = field.value(profile).trim()
                        val available = value.isNotEmpty()
                        val checked = available && field in selection
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().clip(shape)
                                .background(theme.accent.copy(alpha = if (checked) 0.14f else 0.05f))
                                .toggleable(checked, enabled = available && !busy, role = Role.Checkbox) {
                                    selection = if (it) selection + field else selection - field
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked, onCheckedChange = null, enabled = available && !busy)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(
                                    stringResource(field.labelRes()),
                                    color = if (available) theme.textPrimary else theme.textMuted,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    value.ifEmpty { stringResource(R.string.profile_field_missing) },
                                    color = if (available) theme.textSecondary else theme.textMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.profile_message_format), style = MaterialTheme.typography.titleSmall, color = theme.textPrimary)
                Text(
                    stringResource(R.string.profile_format_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary
                )
                Row(
                    Modifier.fillMaxWidth().selectableGroup().clip(CircleShape)
                        .background(theme.textPrimary.copy(alpha = 0.06f)).padding(4.dp)
                ) {
                    ProfileMessageFormat.entries.forEach { option ->
                        SegmentedTabPill(
                            label = stringResource(option.labelRes()),
                            selected = format == option,
                            onClick = {
                                if (option != format) {
                                    perform(formatFailure) { onSaveFormat(option) }
                                }
                            },
                            modifier = Modifier.weight(1f).semantics { selected = format == option }
                        )
                    }
                }
                SettingsSelectionCard(
                    title = stringResource(R.string.profile_share_basic),
                    description = stringResource(R.string.profile_share_basic_description),
                    isSelected = false,
                    onClick = { insert(ProfileField.basic, basicOnly = true) },
                    leadingContent = { ProfileShareIcon(Icons.Outlined.Contacts, R.drawable.hi_contact01) }
                )
                SettingsSelectionCard(
                    title = stringResource(R.string.profile_share_selectable),
                    description = stringResource(R.string.profile_share_select_description),
                    isSelected = false,
                    onClick = { if (!busy) onChooseFields() },
                    leadingContent = { ProfileShareIcon(Icons.Outlined.Person, R.drawable.hi_user_square) }
                )
            }
        }
        if (choosingFields) {
            val selectedCount = selection.count { it.value(profile).isNotBlank() }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Text(
                    if (selectedCount == 0) "No details selected" else "$selectedCount selected",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary
                )
                Button(
                    onClick = { insert(selection, basicOnly = false) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.profile_share_selected)) }
            }
        }
    }
}

@Composable
private fun ProfileShareIcon(icon: ImageVector, hugeIcon: Int) {
    val theme = LocalFlowTheme.current
    val formatFailure = stringResource(R.string.profile_save_format_failed)
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(theme.accent.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(icon, null, Modifier.size(21.dp), tint = theme.accent, hugeIcon = hugeIcon)
    }
}
