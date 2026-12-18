package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flowmessage.R
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.UserProfile
import com.flowmessage.data.model.sharingMessage
import com.flowmessage.system.PROFILE_QR_FILENAME
import com.flowmessage.system.asVCard
import com.flowmessage.system.createProfileQr
import com.flowmessage.system.saveProfileQr
import com.flowmessage.system.shareProfileQr
import com.flowmessage.system.shareProfileVCard
import com.flowmessage.ui.components.PopupMenuItem
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.glassModalForeground
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.liquidGlass
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.frostedBackdropGlass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val NO_CONTACT_INFO = "No information added yet. Add your details in your Profile first."

@Composable
internal fun ProfileCardActions(
    loadProfile: suspend () -> UserProfile,
    onShowQr: (Bitmap) -> Unit,
    onToast: (String, ToastType) -> Unit,
    ink: Color
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val theme = LocalFlowTheme.current
    val colors = ButtonDefaults.textButtonColors(contentColor = ink, disabledContentColor = ink.copy(alpha = 0.5f))
    var menuOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun withContact(errorMessage: String, action: suspend (UserProfile, String) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val profile = loadProfile()
                val message = profile.sharingMessage(ProfileMessageFormat.FORMATTED)
                if (message.isEmpty()) onToast(NO_CONTACT_INFO, ToastType.INFO)
                else action(profile, message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onToast(errorMessage, ToastType.ERROR)
            } finally {
                busy = false
            }
        }
    }
    Row {
        TextButton(
            enabled = !busy,
            colors = colors,
            onClick = {
                withContact("Could not copy profile details.") { _, message ->
                    val clip = ClipData.newPlainText("Profile details", message).apply {
                        description.extras = PersistableBundle().apply {
                            putBoolean("android.content.extra.IS_SENSITIVE", true)
                        }
                    }
                    checkNotNull(context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(clip)
                    onToast(resources.getString(R.string.profile_details_copied), ToastType.COPY)
                }
            }
        ) {
            AppIcon(Icons.Outlined.ContentCopy, null, Modifier.padding(end = 6.dp).size(16.dp),
                hugeIcon = R.drawable.hi_copy01)
            Text(stringResource(R.string.copy))
        }
        Box {
            TextButton(enabled = !busy, colors = colors, onClick = { menuOpen = true }) {
                AppIcon(Icons.Outlined.Share, null, Modifier.padding(end = 6.dp).size(16.dp),
                    hugeIcon = R.drawable.hi_share01)
                Text(stringResource(R.string.share))
            }
            val shape = RoundedCornerShape(24.dp)
            val hostWindowId = LocalView.current.windowId
            val useLiquidGlass = LocalGlassTier.current != GlassTier.OFF
            // The platform popup has its own window. Sample the screen that owns the anchor.
            val glass = if (useLiquidGlass) {
                Modifier.liquidGlass(
                    tint = theme.surfaceSolid,
                    shape = shape,
                    modal = true,
                    backdropWindowId = hostWindowId
                )
            } else if (theme.style == SurfaceStyle.FROSTED_BLUR) {
                frostedBackdropGlass(shape, backdropWindowId = hostWindowId)
            } else {
                null
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.widthIn(max = 280.dp).then(glass ?: Modifier),
                shape = shape,
                containerColor = if (glass != null) Color.Transparent else theme.surfaceSolid,
                shadowElevation = if (glass != null) 0.dp else 3.dp
            ) {
                PopupMenuItem(
                    Icons.Outlined.Contacts, glassModalForeground(theme.accent), "Share as vCard", glassModalForeground(theme.textPrimary),
                    hugeIcon = R.drawable.hi_contact01,
                    subtitle = stringResource(R.string.profile_share_contact_file)
                ) {
                    menuOpen = false
                    withContact("Could not share your contact file.") { profile, _ ->
                        shareProfileVCard(context, profile.asVCard())
                    }
                }
                PopupMenuItem(
                    Icons.Outlined.QrCode, glassModalForeground(theme.accent), "Share as QR Code", glassModalForeground(theme.textPrimary),
                    hugeIcon = R.drawable.hi_code,
                    subtitle = stringResource(R.string.profile_create_contact_qr)
                ) {
                    menuOpen = false
                    withContact("Could not generate a QR code for these contact details.") { profile, _ ->
                        onShowQr(createProfileQr(profile.asVCard()))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileQrScreen(bitmap: Bitmap, onBack: () -> Unit, onToast: (String, ToastType) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val theme = LocalFlowTheme.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun export(errorMessage: String, action: suspend () -> Unit) {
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
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            export("Could not save QR image.") {
                saveProfileQr(context, uri, bitmap)
                onToast(resources.getString(R.string.profile_qr_saved), ToastType.SUCCESS)
            }
        } else {
            busy = false
        }
    }
    BackHandler { if (!busy) onBack() }
    Surface(modifier = Modifier.fillMaxSize().zIndex(95f), color = theme.bg) {
        SettingsPageLayout(title = stringResource(R.string.profile_contact_qr), onBack = { if (!busy) onBack() }) { headerPadding ->
            Column(
                modifier = Modifier.fillMaxWidth().safeDrawingPadding()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding).padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
            ) {
                Surface(shape = RoundedCornerShape(24.dp), color = Color.White) {
                    Image(
                        painter = remember(bitmap) { BitmapPainter(bitmap.asImageBitmap(), filterQuality = FilterQuality.None) },
                        contentDescription = stringResource(R.string.profile_contact_qr),
                        modifier = Modifier.sizeIn(maxWidth = 360.dp).fillMaxWidth().aspectRatio(1f).padding(12.dp)
                    )
                }
                Text(stringResource(R.string.profile_contact_qr_scan), color = theme.textSecondary)
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        runCatching { save.launch(PROFILE_QR_FILENAME) }.onFailure {
                            busy = false
                            onToast(resources.getString(R.string.profile_image_destination_failed), ToastType.ERROR)
                        }
                    }
                ) {
                    AppIcon(Icons.Outlined.Download, null, Modifier.padding(end = 8.dp).size(18.dp),
                        hugeIcon = R.drawable.hi_download01)
                    Text(stringResource(R.string.profile_save_qr))
                }
                OutlinedButton(
                    enabled = !busy,
                    onClick = { export("Could not share QR image.") { shareProfileQr(context, bitmap) } }
                ) {
                    AppIcon(Icons.Outlined.Share, null, Modifier.padding(end = 8.dp).size(18.dp),
                        hugeIcon = R.drawable.hi_share01)
                    Text(stringResource(R.string.profile_share_qr))
                }
            }
        }
    }
}
