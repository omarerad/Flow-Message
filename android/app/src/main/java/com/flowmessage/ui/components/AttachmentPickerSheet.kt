package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

@Composable
fun PendingAttachmentsStrip(
    attachments: List<PendingAttachment>,
    totalBytes: Long,
    limitBytes: Int,
    isStaging: Boolean,
    showSubjectToggle: Boolean,
    isSubjectExpanded: Boolean,
    onToggleSubject: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty() && !isStaging) return

    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val isOverLimit = totalBytes > limitBytes
    val pillBg = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val pillBorder = if (isOverLimit) {
        theme.dangerColor.copy(alpha = 0.65f)
    } else if (theme.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isOverLimit) theme.dangerColor.copy(alpha = 0.14f) else pillBg)
                    .border(1.dp, pillBorder, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isStaging) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = theme.accent
                    )
                }
                Text(
                    text = if (isStaging) {
                        "Preparing media..."
                    } else {
                        val usedStr = formatAttachmentSize(totalBytes)
                        val maxStr = formatAttachmentSize(limitBytes.toLong())
                        if (isOverLimit) "MMS $usedStr / $maxStr (Over limit)" else "MMS • $usedStr / $maxStr"
                    },
                    color = if (isOverLimit) theme.dangerColor else theme.textSecondary,
                    fontSize = scaledSp(11f),
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (showSubjectToggle) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSubjectExpanded) theme.accent.copy(alpha = 0.15f) else pillBg)
                        .border(
                            1.dp,
                            if (isSubjectExpanded) theme.accent.copy(alpha = 0.45f) else pillBorder,
                            CircleShape
                        )
                        .clickable(onClick = onToggleSubject)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Title,
                        contentDescription = null,
                        tint = if (isSubjectExpanded) theme.accent else theme.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isSubjectExpanded) "Hide subject" else "Subject",
                        color = if (isSubjectExpanded) theme.accent else theme.textSecondary,
                        fontSize = scaledSp(11f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (attachments.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(attachments, key = { it.id }) { item ->
                    val isImage = item.mimeType.startsWith("image/")
                    val isVideo = item.mimeType.startsWith("video/")
                    val isAudio = item.mimeType.startsWith("audio/")

                    Box(
                        modifier = Modifier
                            .then(
                                if (isImage || isVideo) {
                                    Modifier.size(72.dp)
                                } else {
                                    Modifier
                                        .height(54.dp)
                                        .widthIn(min = 128.dp, max = 180.dp)
                                }
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(pillBg)
                            .border(1.dp, pillBorder, RoundedCornerShape(14.dp))
                    ) {
                        if (isImage) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(item.stagedUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (isVideo) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0F172A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 10.dp, end = 26.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAudio) Icons.Outlined.AudioFile else Icons.Outlined.InsertDriveFile,
                                    contentDescription = null,
                                    tint = theme.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        color = theme.textPrimary,
                                        fontSize = scaledSp(11.5f),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatAttachmentSize(item.sizeBytes),
                                        color = theme.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable { onRemoveAttachment(item.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.attachment_remove),
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubjectComposerField(
    subjectText: String,
    onSubjectChange: (String) -> Unit,
    onClose: () -> Unit,
    containerBg: Color,
    textColor: Color,
    placeholderColor: Color,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerBg)
            .padding(start = 14.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.message_subject),
            color = theme.textSecondary,
            fontSize = scaledSp(12.5f),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 8.dp)
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (subjectText.isEmpty()) {
                Text(
                    text = stringResource(R.string.mms_subject),
                    color = placeholderColor,
                    fontSize = scaledSp(13.5f)
                )
            }
            BasicTextField(
                value = subjectText,
                onValueChange = { next -> if (next.length <= 120) onSubjectChange(next) },
                singleLine = true,
                textStyle = TextStyle(
                    color = textColor,
                    fontSize = scaledSp(13.5f),
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(theme.accent),
                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)
            )
        }
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.close),
            tint = theme.textSecondary,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClose)
                .padding(11.dp)
                .size(15.dp)
        )
    }
}
