package com.flowmessage.ui.components

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import androidx.core.net.toUri
import coil3.BitmapImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.rememberConstraintsSizeResolver
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlin.math.roundToInt

@Composable
internal fun MessageLinkPreview(
    preview: LinkPreviewData,
    bubbleColor: Color,
    allowArtworkUpdates: Boolean,
    selectionTint: Color,
    interactionSource: MutableInteractionSource,
    onOpenUrl: ((String) -> Unit)?,
    onLongPress: (() -> Unit)?,
    onSelect: (() -> Unit)?
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val surface = bubbleColor.compositeOver(theme.surface.copy(alpha = 1f))
    val gradientEnd = lerp(Color(0xFF111319), surface, 0.20f)
    val gradientStart = lerp(gradientEnd, surface, 0.62f)
    val detailColor = Color.White.copy(alpha = 0.83f)
    val domain = preview.domain.ifBlank { preview.siteName.orEmpty().ifBlank { preview.url } }
    val metadataOverlap = 40.dp

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradientEnd)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onSelect ?: { openLinkPreview(context, preview.url, onOpenUrl) },
                onLongClick = onLongPress,
                hapticFeedbackEnabled = false
            ),
        content = {
            LinkPreviewArtwork(
                imageUrl = preview.image,
                allowUpdates = allowArtworkUpdates,
                gradientStart = gradientStart,
                gradientEnd = gradientEnd,
                metadataOverlap = metadataOverlap,
                selectionTint = selectionTint
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp)
            ) {
                Text(
                    text = preview.title.ifBlank { domain },
                    color = Color.White,
                    fontSize = scaledSp(15f),
                    lineHeight = scaledSp(20f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (preview.description.isNotBlank()) {
                    Text(
                        text = preview.description,
                        color = detailColor,
                        fontSize = scaledSp(12f),
                        lineHeight = scaledSp(17f),
                        fontWeight = FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = domain,
                        color = detailColor,
                        fontSize = scaledSp(11f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = detailColor,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val metadata = measurables[1].measure(Constraints.fixedWidth(width))
        val fullArtworkHeight = (width * 9f / 16f).roundToInt()
        val targetHeight = ((fullArtworkHeight + metadata.height) * 0.75f).roundToInt()
        val artworkHeight = (targetHeight - metadata.height).coerceAtLeast(24.dp.roundToPx())
        val artwork = measurables[0].measure(
            Constraints.fixed(width, artworkHeight + metadataOverlap.roundToPx())
        )
        layout(width, artworkHeight + metadata.height) {
            artwork.placeRelative(0, 0)
            metadata.placeRelative(0, artworkHeight)
        }
    }
}

@Composable
private fun LinkPreviewArtwork(
    imageUrl: String?,
    allowUpdates: Boolean,
    gradientStart: Color,
    gradientEnd: Color,
    metadataOverlap: Dp,
    selectionTint: Color
) {
    val context = LocalContext.current
    val sizeResolver = rememberConstraintsSizeResolver()
    val backdrop = remember(gradientStart, gradientEnd) {
        Brush.verticalGradient(
            0f to gradientStart,
            0.52f to lerp(gradientStart, gradientEnd, 0.32f),
            1f to gradientEnd
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(sizeResolver)
            .clipToBounds()
            .background(backdrop),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUrl.isNullOrBlank()) {
            val request = remember(context, imageUrl, sizeResolver) {
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(sizeResolver)
                    .precision(Precision.INEXACT)
                    .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    .crossfade(false)
                    .build()
            }
            val loader = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
            var displayed by remember(imageUrl) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
            // Keep the last drawn image through the page exit, even if the loader restarts.
            LaunchedEffect(loader, imageUrl, allowUpdates) {
                if (allowUpdates) loader.state.collect { state ->
                    if (state is AsyncImagePainter.State.Success) displayed = state
                }
            }
            val success = displayed
            val artwork = success?.result?.image
            if (artwork != null && artwork.width > 0 && artwork.height > 0) {
                val painter = success.painter
                val aspectRatio = artwork.width.toFloat() / artwork.height
                val isSmall = minOf(artwork.width, artwork.height) < 120
                if (isSmall || aspectRatio !in 1.2f..2.8f) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Image(
                            painter = painter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.62f,
                            modifier = Modifier.matchParentSize().blur(24.dp)
                        )
                    } else if (artwork is BitmapImage) {
                        // Upscale a tiny color wash on Android versions without render-effect blur.
                        val wash = remember(artwork) {
                            artwork.bitmap.scale(4, 4).asImageBitmap()
                        }
                        Image(
                            bitmap = wash,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.62f,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Box(modifier = Modifier.fillMaxSize(0.68f), contentAlignment = Alignment.Center) {
                        Image(
                            painter = painter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = if (isSmall) {
                                Modifier.size(artwork.width.dp, artwork.height.dp)
                            } else {
                                Modifier.fillMaxSize()
                            }
                        )
                    }
                } else {
                    Image(
                        painter = painter,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
        if (selectionTint.alpha > 0f) {
            val highlight = remember(selectionTint) {
                Brush.verticalGradient(listOf(selectionTint, selectionTint.copy(alpha = 0f)))
            }
            Box(Modifier.matchParentSize().background(highlight))
        }
        Box(
            Modifier.matchParentSize().drawWithCache {
                val textStart = (size.height - metadataOverlap.roundToPx()) / size.height
                val fade = Brush.verticalGradient(
                    0f to gradientEnd.copy(alpha = 0f),
                    textStart * 0.62f to gradientEnd.copy(alpha = 0f),
                    textStart * 0.86f to gradientEnd.copy(alpha = 0.10f),
                    textStart to gradientEnd.copy(alpha = 0.72f),
                    1f to gradientEnd
                )
                onDrawBehind { drawRect(fade) }
            }
        )
    }
}

internal fun openLinkPreview(context: Context, url: String, onOpenUrl: ((String) -> Unit)?) {
    if (onOpenUrl != null) {
        onOpenUrl(url)
    } else {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
