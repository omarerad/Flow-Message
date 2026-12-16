package com.flowmessage.ui.components

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalContext
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.ui.avatar.OfflineAvatarCache
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.parseColorHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AvatarColorKey(
    val name: String?,
    val address: String?,
    val photoUri: String?,
    val avatarBackground: String?,
    val style: ContactAvatarStyle,
    val assignGenerated: Boolean,
    val monochrome: Boolean,
    val dark: Boolean
)

private val avatarColors = LruCache<AvatarColorKey, Color>(128)

@Composable
internal fun rememberBubbleAvatarColor(
    enabled: Boolean,
    name: String?,
    address: String?,
    photoUri: String?,
    avatarBackground: String?,
    style: ContactAvatarStyle,
    assignGenerated: Boolean
): Color? {
    if (!enabled) return null
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val key = remember(name, address, photoUri, avatarBackground, style, assignGenerated, theme.isMonochrome, theme.isDark) {
        AvatarColorKey(name, address, photoUri, avatarBackground, style, assignGenerated, theme.isMonochrome, theme.isDark)
    }
    val fallback = remember(key) {
        val generated = getAvatarColor(name ?: address, theme.isMonochrome, theme.isDark)
        when {
            theme.isMonochrome -> generated
            avatarBackground != null -> parseColorHex(avatarBackground, generated)
            style == ContactAvatarStyle.ABSTRACT ->
                abstractAvatarColor((name ?: address).orEmpty())
            else -> generated
        }
    }
    var photoRevision by remember(key) { mutableIntStateOf(0) }
    DisposableEffect(key, context) {
        val uri = key.photoUri?.let(Uri::parse)?.takeIf { it.scheme == "content" && !key.monochrome }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                avatarColors.remove(key)
                photoRevision++
            }
        }
        val registered = uri != null && runCatching {
            context.contentResolver.registerContentObserver(uri, false, observer)
        }.isSuccess
        onDispose {
            if (registered) context.contentResolver.unregisterContentObserver(observer)
        }
    }
    val cached = remember(key, photoRevision) { avatarColors.get(key) }
    val extracted by produceState<Pair<AvatarColorKey, Color>?>(null, key, photoRevision) {
        value = null
        if (cached != null || key.monochrome) return@produceState
        val color = withContext(Dispatchers.IO) {
            val fromPhoto = key.photoUri?.let { photoColor(context, Uri.parse(it)) }
            fromPhoto ?: if (assignGenerated && key.style.isGeneratedIllustrationStyle && avatarBackground == null) {
                OfflineAvatarCache.getOrGenerate(context, address, name, key.style, false)
                    ?.let { image ->
                        val pixels = image.toPixelMap()
                        averageAvatarColor(image.width, image.height, pixels::get)
                    }
            } else {
                null
            }
        }
        value = key to (color ?: fallback).also {
            if (photoUri != null || assignGenerated) avatarColors.put(key, it)
        }
    }
    return cached ?: extracted?.takeIf { it.first == key }?.second ?: fallback
}

private fun photoColor(context: Context, uri: Uri): Color? = runCatching {
    val resolver = context.contentResolver
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    val longest = maxOf(options.outWidth, options.outHeight)
    if (longest <= 0) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = (Integer.highestOneBit(longest / 48)).coerceAtLeast(1)
    options.inPreferredConfig = Bitmap.Config.ARGB_8888
    val image = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    try {
        averageAvatarColor(image.width, image.height) { x, y -> Color(image.getPixel(x, y)) }
    } finally {
        image.recycle()
    }
}.getOrNull()

private inline fun averageAvatarColor(width: Int, height: Int, pixel: (Int, Int) -> Color): Color? {
    var red = 0f
    var green = 0f
    var blue = 0f
    var weightSum = 0f
    for (y in 0 until height step (height / 16).coerceAtLeast(1)) {
        for (x in 0 until width step (width / 16).coerceAtLeast(1)) {
            val color = pixel(x, y)
            val saturation = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
            val weight = color.alpha * (0.2f + saturation * 2f)
            red += color.red * weight
            green += color.green * weight
            blue += color.blue * weight
            weightSum += weight
        }
    }
    return if (weightSum > 0f) Color(red / weightSum, green / weightSum, blue / weightSum) else null
}
