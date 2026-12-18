package com.flowmessage.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.flowmessage.R

internal val LocalRetroIcons = compositionLocalOf { false }

@Composable
internal fun AppIcon(
    imageVector: ImageVector? = null,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    @DrawableRes hugeIcon: Int = 0
) {
    val retro = LocalRetroIcons.current
    val mirror = imageVector?.autoMirror == true && LocalLayoutDirection.current == LayoutDirection.Rtl
    if (!retro) {
        val asset = if (hugeIcon != 0) hugeIcon else imageVector?.let(::hugeIconResource) ?: 0
        if (asset != 0) {
            Icon(
                painter = painterResource(asset),
                contentDescription = contentDescription,
                modifier = if (mirror) modifier.graphicsLayer { scaleX = -1f } else modifier,
                tint = tint
            )
            return
        }
    }

    val retroAsset = if (retro) imageVector?.let(::retroIconResource) ?: retroDrawable(hugeIcon) else null
    if (retroAsset == null) {
        if (imageVector != null) Icon(imageVector, contentDescription, modifier, tint)
        else if (hugeIcon != 0) Icon(painterResource(hugeIcon), contentDescription, modifier, tint)
        return
    }

    val bitmap = ImageBitmap.imageResource(retroAsset)
    val painter = remember(bitmap) { BitmapPainter(bitmap, filterQuality = FilterQuality.None) }
    val iconModifier = modifier.size(imageVector?.defaultWidth ?: 24.dp, imageVector?.defaultHeight ?: 24.dp)
    Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = if (mirror) iconModifier.graphicsLayer { scaleX = -1f } else iconModifier,
        colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint)
    )
}
