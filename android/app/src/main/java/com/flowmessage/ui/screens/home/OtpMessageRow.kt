package com.flowmessage.ui.screens.home

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.ConversationRowHorizontalInset
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter

@Composable
internal fun OtpMessageRow(
    item: HomeOtpItem,
    settings: AppSettings,
    onOpen: () -> Unit,
    onHide: () -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = item.message
    val conversation = item.conversation
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val feedback = LocalInteractionFeedback.current
    val sender = if (conversation.isGroup) message.address ?: conversation.title else conversation.title
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpen,
                onLongClickLabel = "Hide from OTP",
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHide()
                }
            )
            .padding(horizontal = ConversationRowHorizontalInset, vertical = 12.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (settings.showProfilePhotos) {
            ContactAvatar(
                name = sender,
                address = message.address ?: conversation.phoneNumber,
                photoUri = conversation.photoUri,
                avatarBg = conversation.avatarBg
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                sender,
                color = theme.textPrimary,
                fontSize = scaledSp(15f),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                message.text,
                color = theme.textSecondary,
                fontSize = scaledSp(13f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                DateFormatter.formatDateTime(message.timestamp, settings.dateFormat, settings.use24HourTime),
                color = theme.textMuted,
                fontSize = scaledSp(11f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        message.code?.let { code ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(code, color = theme.accent, fontSize = scaledSp(13f), fontWeight = FontWeight.SemiBold)
                IconButton(onClick = {
                    val clip = ClipData.newPlainText("Verification code", code)
                    clip.description.extras = PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                    feedback?.feedback(HapticAction.BUTTON_TAP)
                    onCopied()
                }) {
                    AppIcon(
                        Icons.Outlined.ContentCopy,
                        "Copy code",
                        tint = theme.accent,
                        hugeIcon = R.drawable.hi_copy01,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
