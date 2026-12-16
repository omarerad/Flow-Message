package com.flowmessage.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.data.model.WallpaperInfo

internal class WallpaperSample(val photo: AsyncImagePainter) {
    var bounds by mutableStateOf(Rect.Zero)

    fun drawInto(scope: DrawScope, origin: Offset, alpha: Float): Boolean = with(scope) {
        val viewport = bounds
        val photoSize = photo.intrinsicSize
        if (viewport.isEmpty || photoSize.isUnspecified || photoSize.isEmpty()) return false
        val scale = ContentScale.Crop.computeScaleFactor(photoSize, viewport.size)
        val size = Size(photoSize.width * scale.scaleX, photoSize.height * scale.scaleY)
        val offset = viewport.topLeft - origin +
            Offset((viewport.width - size.width) / 2f, (viewport.height - size.height) / 2f)
        translate(offset.x, offset.y) {
            with(photo) { draw(size, alpha = alpha) }
        }
        true
    }
}

private val LocalFrostedWallpaper = compositionLocalOf<WallpaperSample?> { null }
internal val LocalFrostedBackdropWindow = compositionLocalOf<Any?> { null }

internal const val FrostedBackdropSaturation = 0.8f

@Composable
internal fun ProvideFrostedWallpaper(
    wallpaperInfo: WallpaperInfo?,
    content: @Composable (Modifier) -> Unit
) {
    val wallpaperActive = LocalFlowTheme.current.isWallpaperActive
    val uri = wallpaperInfo?.frostedModalUri?.takeIf { wallpaperActive && it.isNotBlank() }
    val source = rememberWallpaperSample(uri)
    CompositionLocalProvider(
        LocalFrostedWallpaper provides source,
        LocalFrostedBackdropWindow provides LocalView.current.windowId
    ) {
        content(if (source == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
            val position = coordinates.positionOnScreen()
            if (position.isSpecified) {
                val bounds = Rect(position, Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat()))
                source.bounds = bounds
            }
        })
    }
}

@Composable
private fun rememberWallpaperSample(uri: String?): WallpaperSample? {
    if (uri.isNullOrBlank()) return null
    val context = LocalContext.current
    val request = remember(context, uri) {
        ImageRequest.Builder(context).data(uri).crossfade(false).build()
    }
    val painter = rememberAsyncImagePainter(request)
    return remember(painter) { WallpaperSample(painter) }
}

@Composable
internal fun Modifier.sampleFrostedWallpaper(alpha: Float): Modifier? {
    val wallpaper = LocalFrostedWallpaper.current ?: return null
    val state by wallpaper.photo.state.collectAsState()
    if (state !is AsyncImagePainter.State.Success) return null
    var position by remember { mutableStateOf(Offset.Unspecified) }
    return onGloballyPositioned { position = it.positionOnScreen() }
        .drawWithCache {
            val colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(FrostedBackdropSaturation) })
            onDrawBehind {
                val viewport = wallpaper.bounds
                val photoSize = wallpaper.photo.intrinsicSize
                if (position.isSpecified && !viewport.isEmpty && photoSize.isSpecified && !photoSize.isEmpty()) {
                    val scale = ContentScale.Crop.computeScaleFactor(photoSize, viewport.size)
                    val width = photoSize.width * scale.scaleX
                    val height = photoSize.height * scale.scaleY
                    val x = viewport.left - position.x + (viewport.width - width) / 2f
                    val y = viewport.top - position.y + (viewport.height - height) / 2f
                    translate(x, y) {
                        with(wallpaper.photo) { draw(Size(width, height), alpha = alpha, colorFilter = colorFilter) }
                    }
                }
            }
        }
}
