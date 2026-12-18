package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun MmsMessageContent(
    message: Message,
    isMe: Boolean,
    onOpenImageViewer: (attachments: List<MmsAttachment>, initialIndex: Int) -> Unit,
    onRetryMmsDownload: (mmsId: String) -> Unit,
    onOpenExternalFailed: (String) -> Unit = {},
    bubbleTextOverride: Color? = null
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val textColor = bubbleTextOverride ?: if (isMe) theme.accentText else theme.textPrimary
    val mutedColor = bubbleTextOverride ?: if (isMe) theme.accentText.copy(alpha = 0.78f) else theme.textSecondary

    // Pending / Downloading / Failed retrieval card when incoming MMS has not been fetched yet
    if (message.attachments.isEmpty() &&
        (message.mmsRetrievalStatus == MmsRetrievalStatus.PENDING ||
            message.mmsRetrievalStatus == MmsRetrievalStatus.DOWNLOADING ||
            message.mmsRetrievalStatus == MmsRetrievalStatus.FAILED)
    ) {
        val mmsId = message.mmsId ?: message.id.removePrefix("mms_")
        MmsRetrievalCard(
            status = message.mmsRetrievalStatus,
            sizeBytes = message.mmsSize,
            errorReason = message.mmsErrorReason ?: message.lastError,
            subject = message.subject,
            isMe = isMe,
            onDownloadOrRetry = { onRetryMmsDownload(mmsId) }
        )
        return
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!message.subject.isNullOrBlank()) {
            Text(
                text = message.subject,
                color = textColor,
                fontSize = scaledSp(14f),
                fontWeight = FontWeight.Bold,
                lineHeight = scaledSp(19f)
            )
        }

        val imageAttachments = remember(message.attachments) {
            message.attachments.filter { it.mimeType.startsWith("image/") }
        }
        val videoAttachments = remember(message.attachments) {
            message.attachments.filter { it.mimeType.startsWith("video/") }
        }
        val audioAttachments = remember(message.attachments) {
            message.attachments.filter { it.mimeType.startsWith("audio/") }
        }
        val docAttachments = remember(message.attachments) {
            message.attachments.filter {
                !it.mimeType.startsWith("image/") &&
                    !it.mimeType.startsWith("video/") &&
                    !it.mimeType.startsWith("audio/")
            }
        }

        if (imageAttachments.isNotEmpty()) {
            MmsImageGrid(
                images = imageAttachments,
                onImageClick = { idx -> onOpenImageViewer(imageAttachments, idx) }
            )
        }

        videoAttachments.forEach { video ->
            MmsVideoCard(
                attachment = video,
                isMe = isMe,
                onClick = {
                    openAttachmentExternally(context, video, onOpenExternalFailed)
                }
            )
        }

        audioAttachments.forEach { audio ->
            MmsAudioPlayerCard(
                attachment = audio,
                isMe = isMe,
                textColor = textColor,
                mutedColor = mutedColor
            )
        }

        docAttachments.forEach { doc ->
            MmsDocumentCard(
                attachment = doc,
                isMe = isMe,
                textColor = textColor,
                mutedColor = mutedColor,
                onClick = {
                    openAttachmentExternally(context, doc, onOpenExternalFailed)
                }
            )
        }

        if (message.groupRecipients.size > 1) {
            Text(
                text = stringResource(R.string.media_group_mms, message.groupRecipients.size),
                color = mutedColor,
                fontSize = scaledSp(10.5f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MmsRetrievalCard(
    status: MmsRetrievalStatus,
    sizeBytes: Long?,
    errorReason: String?,
    subject: String?,
    isMe: Boolean,
    onDownloadOrRetry: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val textColor = if (isMe) theme.accentText else theme.textPrimary
    val mutedColor = if (isMe) theme.accentText.copy(alpha = 0.75f) else theme.textSecondary
    val cardBg = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val cardBorder = if (theme.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!subject.isNullOrBlank()) {
            Text(
                text = subject,
                color = textColor,
                fontSize = scaledSp(14f),
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                .clickable(enabled = status != MmsRetrievalStatus.DOWNLOADING, onClick = onDownloadOrRetry)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (status == MmsRetrievalStatus.FAILED) {
                            theme.dangerColor.copy(alpha = 0.14f)
                        } else {
                            theme.accent.copy(alpha = 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when (status) {
                    MmsRetrievalStatus.DOWNLOADING -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = theme.accent
                    )
                    MmsRetrievalStatus.FAILED -> Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.media_retry_download),
                        tint = theme.dangerColor,
                        modifier = Modifier.size(18.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = stringResource(R.string.media_download_mms),
                        tint = theme.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                val title = when (status) {
                    MmsRetrievalStatus.DOWNLOADING -> "Downloading MMS..."
                    MmsRetrievalStatus.FAILED -> "MMS download failed"
                    else -> "MMS message"
                }
                val subtitle = when (status) {
                    MmsRetrievalStatus.DOWNLOADING -> "Retrieving media from carrier"
                    MmsRetrievalStatus.FAILED ->
                        (errorReason?.takeIf { it.isNotBlank() } ?: "Could not download") + " • Tap to retry"
                    else -> {
                        val sizePart = sizeBytes?.takeIf { it > 0L }?.let { "${formatAttachmentSize(it)} • " } ?: ""
                        "${sizePart}Tap to download"
                    }
                }
                Text(
                    text = title,
                    color = textColor,
                    fontSize = scaledSp(13.5f),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = if (status == MmsRetrievalStatus.FAILED) theme.dangerColor else mutedColor,
                    fontSize = scaledSp(11.5f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MmsImageGrid(
    images: List<MmsAttachment>,
    onImageClick: (Int) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val placeholderColor = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

    when (images.size) {
        1 -> {
            val img = images[0]
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(img.uri)
                    .crossfade(true)
                    .build(),
                contentDescription = img.fileName ?: "MMS photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(min = 160.dp, max = 240.dp)
                    .heightIn(min = 120.dp, max = 300.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(placeholderColor)
                    .clickable { onImageClick(0) }
            )
        }
        2 -> {
            Row(
                modifier = Modifier.width(240.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                images.forEachIndexed { idx, img ->
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(img.uri).crossfade(true).build(),
                        contentDescription = img.fileName ?: "MMS photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(placeholderColor)
                            .clickable { onImageClick(idx) }
                    )
                }
            }
        }
        else -> {
            val shown = images.take(4)
            val extraCount = (images.size - 4).coerceAtLeast(0)
            Column(
                modifier = Modifier.width(240.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                shown.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowItems.forEachIndexed { colIdx, img ->
                            val globalIdx = rowIdx * 2 + colIdx
                            val isLastOverlay = extraCount > 0 && globalIdx == 3
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(114.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(placeholderColor)
                                    .clickable { onImageClick(globalIdx) }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(img.uri).crossfade(true).build(),
                                    contentDescription = img.fileName ?: "MMS photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isLastOverlay) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.52f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "+$extraCount",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MmsVideoCard(
    attachment: MmsAttachment,
    isMe: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val thumbnail by produceState<Bitmap?>(initialValue = null, attachment.uri) {
        value = withContext(Dispatchers.IO) {
            attachment.uri?.let { loadVideoThumbnail(context, Uri.parse(it)) }
        }
    }

    Box(
        modifier = Modifier
            .width(232.dp)
            .height(148.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (theme.isDark) Color(0xFF1E293B) else Color(0xFF0F172A))
            .clickable(onClick = onClick)
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail!!.asImageBitmap(),
                contentDescription = attachment.fileName ?: "Video",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Videocam,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.Center)
            )
        }

        // Play badge
        Box(
            modifier = Modifier
                .size(44.dp)
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.60f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.media_play_video),
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        // Bottom info pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Videocam,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
            val durationLabel = attachment.durationMs?.takeIf { it > 0L }?.let { formatDurationMs(it) }
                ?: formatAttachmentSize(attachment.sizeBytes)
            Text(
                text = durationLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MmsAudioPlayerCard(
    attachment: MmsAttachment,
    isMe: Boolean,
    textColor: Color,
    mutedColor: Color
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    var isPlaying by remember(attachment.id) { mutableStateOf(false) }
    var progress by remember(attachment.id) { mutableFloatStateOf(0f) }
    var durationMs by remember(attachment.id) { mutableIntStateOf((attachment.durationMs ?: 0L).toInt()) }
    var positionMs by remember(attachment.id) { mutableIntStateOf(0) }
    var hasError by remember(attachment.id) { mutableStateOf(false) }
    var player by remember(attachment.id) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(attachment.id, attachment.uri) {
        onDispose {
            runCatching {
                player?.stop()
                player?.release()
            }
            player = null
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying) {
            val mp = player
            if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                val dur = runCatching { mp.duration }.getOrDefault(0).coerceAtLeast(1)
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                durationMs = dur
                positionMs = pos
                progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            } else {
                isPlaying = false
            }
            delay(150L)
        }
    }

    val cardBg = if (isMe) Color.Black.copy(alpha = 0.16f) else theme.hoverBg
    val btnBg = if (isMe) Color.White.copy(alpha = 0.22f) else theme.accent.copy(alpha = 0.16f)
    val btnTint = if (isMe) theme.accentText else theme.accent

    Row(
        modifier = Modifier
            .width(232.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(btnBg)
                .clickable {
                    val uriStr = attachment.uri ?: return@clickable
                    val current = player
                    if (current != null && isPlaying) {
                        runCatching { current.pause() }
                        isPlaying = false
                    } else if (current != null) {
                        runCatching { current.start() }
                        isPlaying = true
                    } else {
                        runCatching {
                            val mp = MediaPlayer().apply {
                                setDataSource(context, Uri.parse(uriStr))
                                prepare()
                                setOnCompletionListener {
                                    isPlaying = false
                                    progress = 0f
                                    positionMs = 0
                                }
                                start()
                            }
                            player = mp
                            durationMs = mp.duration.coerceAtLeast(0)
                            isPlaying = true
                            hasError = false
                        }.onFailure {
                            hasError = true
                            isPlaying = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    hasError -> Icons.Outlined.ErrorOutline
                    isPlaying -> Icons.Filled.Pause
                    else -> Icons.Filled.PlayArrow
                },
                contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                tint = btnTint,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = mutedColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = attachment.fileName ?: "Audio clip",
                        color = textColor,
                        fontSize = scaledSp(12f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val timeText = when {
                    isPlaying && durationMs > 0 -> formatDurationMs(positionMs.toLong())
                    durationMs > 0 -> formatDurationMs(durationMs.toLong())
                    else -> formatAttachmentSize(attachment.sizeBytes)
                }
                Text(
                    text = timeText,
                    color = mutedColor,
                    fontSize = scaledSp(10.5f),
                    fontWeight = FontWeight.Medium
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = btnTint,
                trackColor = textColor.copy(alpha = 0.16f)
            )
        }
    }
}

@Composable
private fun MmsDocumentCard(
    attachment: MmsAttachment,
    isMe: Boolean,
    textColor: Color,
    mutedColor: Color,
    onClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val cardBg = if (isMe) Color.Black.copy(alpha = 0.16f) else theme.hoverBg
    val icon = if (attachment.mimeType.contains("pdf") || attachment.mimeType.startsWith("text/")) {
        Icons.Outlined.Description
    } else {
        Icons.Outlined.InsertDriveFile
    }

    Row(
        modifier = Modifier
            .widthIn(min = 180.dp, max = 240.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isMe) Color.White.copy(alpha = 0.20f) else theme.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isMe) theme.accentText else theme.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.fileName ?: "Attachment",
                color = textColor,
                fontSize = scaledSp(12.5f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(formatAttachmentSize(attachment.sizeBytes))
                    append(" • ")
                    append(attachment.mimeType.substringAfter('/').uppercase(Locale.US))
                },
                color = mutedColor,
                fontSize = scaledSp(10.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatAttachmentSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1)} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSecs = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

private fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        if (uri.scheme == "file") {
            retriever.setDataSource(uri.path)
        } else {
            retriever.setDataSource(context, uri)
        }
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

fun resolveShareableUri(context: Context, rawUri: String?): Uri? {
    if (rawUri.isNullOrBlank()) return null
    val parsed = Uri.parse(rawUri)
    return if (parsed.scheme == "file") {
        val file = File(parsed.path.orEmpty())
        if (file.exists()) {
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrDefault(parsed)
        } else {
            parsed
        }
    } else {
        parsed
    }
}

private fun openAttachmentExternally(
    context: Context,
    attachment: MmsAttachment,
    onError: (String) -> Unit
) {
    val contentUri = resolveShareableUri(context, attachment.uri)
    if (contentUri == null) {
        onError("Attachment is no longer available")
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, attachment.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, attachment.fileName ?: "Open attachment").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure {
        onError("No app found to open ${attachment.mimeType}")
    }
}
