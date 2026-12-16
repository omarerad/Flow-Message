package com.flowmessage.ui.components

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.system.WallpaperBlur
import com.flowmessage.system.WallpaperRenderMode
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.WALLPAPER_BACKDROP
import com.flowmessage.ui.theme.resolveWallpaperOverlayColor
import dev.chrisbanes.haze.hazeSource
import kotlin.random.Random

internal val LocalButtonWallpaper = androidx.compose.runtime.staticCompositionLocalOf<com.kyant.backdrop.backdrops.LayerBackdrop?> { null }

private val acrylicGrain by lazy {
    val tileSize = 64
    val random = Random(0)
    val pixels = IntArray(tileSize * tileSize) {
        val tone = random.nextInt(-10, 11)
        val rgb = if (tone < 0) 0 else 0xFFFFFF
        (kotlin.math.abs(tone) shl 24) or rgb
    }
    val tile = Bitmap.createBitmap(pixels, tileSize, tileSize, Bitmap.Config.ARGB_8888).asImageBitmap()
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

@Composable
fun WallpaperBackground(
    wallpaperInfo: WallpaperInfo?,
    modifier: Modifier = Modifier,
    animateTint: Boolean = true,
    onReady: (() -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val hazeState = LocalHazeState.current
    val context = LocalContext.current

    val sourceModifier = if (hazeState != null) {
        modifier.fillMaxSize().hazeSource(state = hazeState, zIndex = 0f, key = WALLPAPER_BACKDROP)
    } else {
        modifier.fillMaxSize()
    }

    if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        Box(modifier = sourceModifier.background(theme.bg))
        if (onReady != null) SideEffect(onReady)
        return
    }

    val isFrosted = theme.style == SurfaceStyle.FROSTED_BLUR
    val isMonochrome = theme.isMonochrome
    val wallpaperBlur = WallpaperBlur.forStyle(theme.style)

    val renderMode = theme.wallpaperRenderMode
    val wallpaperPaletteColor = if (renderMode == WallpaperRenderMode.FROSTED_TINT_FALLBACK) {
        wallpaperInfo?.dominantColorArgb?.let { Color(it) }
    } else null
    val isDarkWallpaperTreatment = theme.mode.isDark

    val targetOverlayColor = remember(
        theme.style,
        isDarkWallpaperTreatment,
        theme.isWallpaperActive,
        wallpaperInfo?.luminance,
        wallpaperInfo?.isDarkWallpaper,
        theme.surfaceSolid,
        renderMode
    ) {
        resolveWallpaperOverlayColor(
            style = theme.style,
            isDark = isDarkWallpaperTreatment,
            isWallpaperActive = theme.isWallpaperActive,
            wallpaperLuminance = wallpaperInfo?.luminance,
            isDarkWallpaper = wallpaperInfo?.isDarkWallpaper,
            renderMode = renderMode,
            surfaceSolid = theme.surfaceSolid
        )
    }

    val animatedOverlayColor by animateColorAsState(
        targetValue = targetOverlayColor,
        animationSpec = if (animateTint) LocalMotionConfig.current.fastEffects() else snap(),
        label = "wallpaperOverlay"
    )
    val overlayColor = if (animateTint) animatedOverlayColor else targetOverlayColor

    val preBlurredUri = when (wallpaperBlur) {
        WallpaperBlur.FROSTED -> wallpaperInfo?.frostedBlurredUri
        WallpaperBlur.BLUR -> wallpaperInfo?.blurredUri
        null -> null
    }?.takeIf { it.isNotBlank() }
    val ambientBlurredUri = preBlurredUri
        ?: wallpaperInfo?.monochromeUri?.takeIf { isMonochrome && it.isNotBlank() }
        ?: wallpaperInfo?.uri

    var imageFailed by remember(ambientBlurredUri) { mutableStateOf(false) }
    val renderHardwareBitmap = !imageFailed &&
        renderMode == WallpaperRenderMode.HARDWARE_BITMAP_BLUR &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !ambientBlurredUri.isNullOrBlank()
    val renderSoftwareBlurredBitmap = !imageFailed &&
        renderMode == WallpaperRenderMode.SOFTWARE_BITMAP_BLUR &&
            preBlurredUri != null
    val renderAmbientBackdrop =
        !renderHardwareBitmap &&
            !renderSoftwareBlurredBitmap &&
            !renderMode.usesSystemWallpaper
    val colorGradeBitmap = (renderHardwareBitmap || renderSoftwareBlurredBitmap) && !isMonochrome
    val shadowGrade = if (wallpaperBlur == null && colorGradeBitmap && !theme.isDark && Build.VERSION.SDK_INT >= 33) {
        remember { wallpaperShadowGrade().asComposeRenderEffect() }
    } else null
    val bitmapFilter = when {
        isMonochrome -> remember {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        }
        wallpaperBlur != null && colorGradeBitmap -> remember(wallpaperBlur) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(wallpaperBlur.saturation) })
        }
        renderSoftwareBlurredBitmap -> remember(isFrosted, theme.isDark) {
            // Compress the cached wallpaper's tone range under the fixed text colors.
            // This also lifts very dark blues that a simple exposure gain cannot fix.
            val grade = ColorMatrix().apply { setToSaturation(if (isFrosted) 0.64f else 0.82f) }
            val floor = if (theme.isDark) 0f else if (isFrosted) 0.70f else 0.68f
            val ceiling = if (theme.isDark) (if (isFrosted) 0.36f else 0.40f) else 1f
            val range = ceiling - floor
            val bias = floor * 255f
            grade *= ColorMatrix(
                floatArrayOf(
                    range, 0f, 0f, 0f, bias,
                    0f, range, 0f, 0f, bias,
                    0f, 0f, range, 0f, bias,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorFilter.colorMatrix(grade)
        }
        colorGradeBitmap -> remember(overlayColor.alpha, theme.isDark, shadowGrade) {
            // Adjust exposure on the wallpaper pixels. An additive white layer lifts the
            // black point and replaces the darker colors that the glass needs to sample.
            val gain = when {
                theme.isDark -> 1f - overlayColor.alpha * 0.6f
                shadowGrade != null -> 1f
                else -> 1f + overlayColor.alpha * 0.55f
            }
            val grade = ColorMatrix().apply { setToSaturation(1.14f) }
            grade *= ColorMatrix().apply { setToScale(gain, gain, gain, 1f) }
            ColorFilter.colorMatrix(grade)
        }
        else -> null
    }

    val effectiveHardwareBlurDp = when {
        wallpaperBlur != null && preBlurredUri != null -> wallpaperBlur.hardwareRadiusDp(Build.VERSION.SDK_INT).dp
        wallpaperBlur != null -> wallpaperBlur.radiusDp.dp
        isMonochrome -> 18.dp
        else -> 26.dp
    }

    val imageRequest = remember(context, ambientBlurredUri, preBlurredUri) {
        ambientBlurredUri?.let { uri ->
            ImageRequest.Builder(context)
                .data(uri)
                .apply { preBlurredUri?.let { memoryCacheKey(it) } }
                .crossfade(false)
                .build()
        }
    }
    if (onReady != null && !renderHardwareBitmap && !renderSoftwareBlurredBitmap &&
        (wallpaperInfo != null || !theme.isWallpaperActive)
    ) SideEffect(onReady)

    Box(modifier = sourceModifier) {
        if (renderHardwareBitmap && imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = bitmapFilter,
                onSuccess = { onReady?.invoke() },
                onError = { imageFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (shadowGrade != null) Modifier.graphicsLayer { renderEffect = shadowGrade } else Modifier)
                    .blur(effectiveHardwareBlurDp, BlurredEdgeTreatment.Rectangle)
            )
        } else if (renderSoftwareBlurredBitmap && imageRequest != null) {
            // Disk- and memory-cached downscaled software-blurred bitmap for Android 11 (API < 31); zero runtime blur cost.
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = bitmapFilter,
                onSuccess = { onReady?.invoke() },
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else if (renderAmbientBackdrop) {
            // A soft gradient also covers the screen when wallpaper pixels cannot be blurred.
            val ambientStop0 = if (isMonochrome) {
                when {
                    !theme.isDark -> Color(0xFFF6F6F6)
                    theme.mode == ThemeMode.PITCH_BLACK -> Color.Black
                    else -> Color(0xFF0B0B0C)
                }
            } else {
                theme.surfaceSolid
            }
            val ambientStop50 = if (isMonochrome) {
                when {
                    !theme.isDark -> Color(0xFFECECEE)
                    theme.mode == ThemeMode.PITCH_BLACK -> Color(0xFF0A0A0C)
                    else -> Color(0xFF141418)
                }
            } else {
                theme.surfaceSolid
            }
            val ambientStop100 = if (isMonochrome) {
                when {
                    !theme.isDark -> Color(0xFFE4E4E7)
                    theme.mode == ThemeMode.PITCH_BLACK -> Color.Black
                    else -> Color(0xFF08080A)
                }
            } else {
                theme.hoverBg
            }

            val orbPrimary = when {
                wallpaperPaletteColor != null -> wallpaperPaletteColor.copy(alpha = 0.38f)
                isMonochrome -> if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                isFrosted -> theme.accent.copy(alpha = if (theme.isDark) 0.24f else 0.18f)
                else -> theme.accent.copy(alpha = if (theme.isDark) 0.18f else 0.14f)
            }
            val orbSecondary = when {
                wallpaperPaletteColor != null -> wallpaperPaletteColor.copy(alpha = 0.22f)
                isMonochrome -> if (theme.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f)
                isFrosted -> theme.sim2Color.copy(alpha = if (theme.isDark) 0.20f else 0.14f)
                else -> theme.sim2Color.copy(alpha = if (theme.isDark) 0.14f else 0.10f)
            }

            val ambientBrush = remember(ambientStop0, ambientStop50, ambientStop100) {
                Brush.linearGradient(
                    0.0f to ambientStop0,
                    0.5f to ambientStop50,
                    1.0f to ambientStop100
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ambientBrush)
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbPrimary, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.12f),
                        radius = size.maxDimension * 0.55f
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.85f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbSecondary, Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.78f),
                        radius = size.maxDimension * 0.50f
                    ),
                    radius = size.maxDimension * 0.50f,
                    center = Offset(size.width * 0.15f, size.height * 0.78f)
                )
            }
        }
        val showsAcrylic = isFrosted && theme.isWallpaperActive && !renderAmbientBackdrop

        if (showsAcrylic || !colorGradeBitmap) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(overlayColor)
            )
        }
        if (showsAcrylic) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(brush = acrylicGrain)
            }
        }
    }
}

@RequiresApi(33)
private fun wallpaperShadowGrade(): RenderEffect {
    val shader = RuntimeShader(
        """
        uniform shader wallpaper;

        half4 main(float2 position) {
            half4 color = wallpaper.eval(position);
            if (color.a <= 0.0) return color;
            float3 rgb = toLinearSrgb(color.rgb / color.a);
            float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            float shadow = 1.0 - luma;
            float target = luma + 0.22 * shadow * shadow * shadow;
            // Lift colored shadows with exposure first. Compress toward the gamut boundary
            // only when the strongest channel runs out of room.
            float peak = max(max(rgb.r, rgb.g), rgb.b);
            float gain = min(target / max(luma, 0.0001), 1.0 / max(peak, 0.0001));
            rgb *= gain;
            luma *= gain;
            rgb = mix(rgb, float3(1.0), max(target - luma, 0.0) / max(1.0 - luma, 0.0001));
            return half4(fromLinearSrgb(rgb) * color.a, color.a);
        }
        """.trimIndent()
    )
    return RenderEffect.createRuntimeShaderEffect(shader, "wallpaper")
}
