package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shuffle
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.R
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.data.model.UserProfile
import com.flowmessage.ui.avatar.PROFILE_AVATAR_SEED
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.theme.LocalFlowTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.net.URI

@Composable
internal fun SettingsProfileEditor(
    visible: Boolean,
    profile: UserProfile,
    contact: DeviceContactProfile?,
    onSave: suspend (UserProfile, Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val scope = rememberCoroutineScope()
    val feedback = LocalInteractionFeedback.current
    val focus = LocalFocusManager.current
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var phone by rememberSaveable { mutableStateOf(profile.phone) }
    var email by rememberSaveable { mutableStateOf(profile.email) }
    var address by rememberSaveable { mutableStateOf(profile.address) }
    var company by rememberSaveable { mutableStateOf(profile.company) }
    var jobTitle by rememberSaveable { mutableStateOf(profile.jobTitle) }
    var website by rememberSaveable { mutableStateOf(profile.website) }
    var socialLinks by rememberSaveable { mutableStateOf(profile.socialLinks) }
    var additionalInfo by rememberSaveable { mutableStateOf(profile.additionalInfo) }
    val invalidWebsite = website.isNotBlank() && !isProfileUrl(website)
    val invalidSocialLinks = socialLinks.lineSequence().filter(String::isNotBlank).any { !isProfileUrl(it) }
    var style by rememberSaveable { mutableStateOf(profile.avatarStyle) }
    var photoFile by rememberSaveable { mutableStateOf(profile.photoFileName) }
    var pendingPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    val avatarStyles = ContactAvatarStyle.ADDITIONAL_ILLUSTRATION_STYLES
    fun selectAvatar(option: ContactAvatarStyle) {
        feedback?.feedback(HapticAction.SELECT_AVATAR)
        style = option
        photoFile = null
        pendingPhoto = null
        saveFailed = false
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            feedback?.feedback(HapticAction.CHANGE_PROFILE_PHOTO)
            pendingPhoto = uri.toString()
            saveFailed = false
        }
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.profile_edit),
        subtitle = "",
        avoidKeyboard = true,
        onDismiss = { if (!saving) onDismiss() }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding)) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val avatar by rememberProfileImage(
                    profile.copy(avatarStyle = style, photoFileName = photoFile),
                    pendingPhoto?.let(Uri::parse)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileAvatarImage(avatar, 58.dp, placeholderColor = theme.textPrimary)
                    OutlinedButton(
                        onClick = {
                            pickPhoto.launch(arrayOf("image/*"))
                        },
                        enabled = !saving
                    ) {
                        Icon(contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(17.dp),
                            hugeIcon = R.drawable.hi_image_add01)
                        Text(stringResource(R.string.profile_choose_photo))
                    }
                    IconButton(
                        onClick = { selectAvatar(avatarStyles.filterNot { it == style }.random()) },
                        enabled = !saving
                    ) {
                        Icon(Icons.Outlined.Shuffle, contentDescription = stringResource(R.string.profile_random_avatar), tint = theme.textPrimary)
                    }
                }
                Text(stringResource(R.string.profile_generated_avatars), style = MaterialTheme.typography.labelLarge, color = theme.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    avatarStyles.forEach { option ->
                        val selected = option == style && photoFile == null && pendingPhoto == null
                        Column(
                            modifier = Modifier.width(92.dp).clip(RoundedCornerShape(12.dp))
                                .selectable(selected, enabled = !saving, role = Role.RadioButton) {
                                    selectAvatar(option)
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ContactAvatar(address = PROFILE_AVATAR_SEED, name = null, styleOverride = option)
                            Text(
                                text = stringResource(option.labelRes),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) theme.accent else theme.textSecondary
                            )
                        }
                    }
                }
                SettingsTextField(
                    value = name, onValueChange = { name = it }, label = stringResource(R.string.profile_name),
                    placeholder = contact?.name?.takeIf(String::isNotBlank),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving
                )
                SettingsTextField(
                    value = phone, onValueChange = { phone = it }, label = stringResource(R.string.profile_phone),
                    placeholder = contact?.phone?.takeIf(String::isNotBlank),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                SettingsTextField(
                    value = email, onValueChange = { email = it }, label = stringResource(R.string.profile_email),
                    placeholder = contact?.email?.takeIf(String::isNotBlank),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                SettingsTextField(
                    value = address, onValueChange = { address = it }, label = stringResource(R.string.profile_address),
                    placeholder = contact?.address?.takeIf(String::isNotBlank),
                    modifier = Modifier.fillMaxWidth(), maxLines = 4, enabled = !saving
                )
                Text(stringResource(R.string.profile_additional), style = MaterialTheme.typography.labelLarge, color = theme.textPrimary)
                SettingsTextField(
                    value = company, onValueChange = { company = it }, label = stringResource(R.string.profile_company),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving
                )
                SettingsTextField(
                    value = jobTitle, onValueChange = { jobTitle = it }, label = stringResource(R.string.profile_job_title),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving
                )
                SettingsTextField(
                    value = website, onValueChange = { website = it }, label = stringResource(R.string.profile_website),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = invalidWebsite,
                    supportingText = if (invalidWebsite) ({ Text(stringResource(R.string.profile_invalid_website)) }) else null
                )
                SettingsTextField(
                    value = socialLinks, onValueChange = { socialLinks = it }, label = stringResource(R.string.profile_social_links),
                    modifier = Modifier.fillMaxWidth(), maxLines = 4, enabled = !saving,
                    isError = invalidSocialLinks,
                    supportingText = {
                        Text(if (invalidSocialLinks) "Enter a valid link on each line." else "One link per line")
                    }
                )
                SettingsTextField(
                    value = additionalInfo, onValueChange = { additionalInfo = it }, label = stringResource(R.string.profile_additional),
                    modifier = Modifier.fillMaxWidth(), maxLines = 4, enabled = !saving
                )
            }
            if (saveFailed) {
                Text(
                    "Couldn't save the profile. Try again or choose a different photo.",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss, enabled = !saving) {
                    Icon(contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(17.dp),
                        hugeIcon = R.drawable.hi_cancel01)
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = !saving && !invalidWebsite && !invalidSocialLinks,
                    onClick = {
                        focus.clearFocus()
                        saving = true
                        saveFailed = false
                        scope.launch {
                            try {
                                val draft = UserProfile(
                                    name = name.trim(),
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    address = address.trim(),
                                    avatarStyle = style,
                                    photoFileName = photoFile,
                                    company = company.trim(),
                                    jobTitle = jobTitle.trim(),
                                    website = website.trim(),
                                    socialLinks = socialLinks.lineSequence().map(String::trim)
                                        .filter(String::isNotEmpty).joinToString("\n"),
                                    additionalInfo = additionalInfo.trim()
                                )
                                onSave(draft, pendingPhoto?.let(Uri::parse))
                                feedback?.feedback(HapticAction.PROFILE_SAVED)
                                onDismiss()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                feedback?.error()
                                saveFailed = true
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) {
                    Text(if (saving) "Saving…" else "Save")
                }
            }
        }
    }
}

private val explicitUrlScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

private fun isProfileUrl(raw: String): Boolean {
    val value = raw.trim()
    val uri = runCatching {
        URI(if (explicitUrlScheme.containsMatchIn(value)) value else "https://$value")
    }.getOrNull() ?: return false
    val host = uri.host ?: return false
    return (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
        uri.userInfo == null && uri.port in -1..65535 && ('.' in host || ':' in host)
}
