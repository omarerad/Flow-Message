package com.flowmessage.ui.screens.settings

import com.flowmessage.R
import androidx.compose.ui.res.stringResource
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.PowerManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WbSunny
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.UserProfile
import com.flowmessage.ui.avatar.loadProfileAvatar
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.FlowThemeTokens
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val BannerInk = Color(0xFFF9F5FC)
private val FullTurn = (2 * PI).toFloat()

@Composable
internal fun SettingsProfileBanner(
    profile: UserProfile,
    contact: DeviceContactProfile?,
    staticDesign: Boolean,
    onEdit: () -> Unit,
    shareActions: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val fontFamily = MaterialTheme.typography.bodyLarge.fontFamily
    val motion = LocalMotionConfig.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val allowsGlow = !staticDesign && motion.allowsMovement
    val animate = allowsGlow && rememberProfileGlowSupported()
    var visible by remember { mutableStateOf(false) }
    val name = profile.name.ifBlank { contact?.name.orEmpty() }
    val phone = profile.phone.ifBlank { contact?.phone.orEmpty() }
    val email = profile.email.ifBlank { contact?.email.orEmpty() }
    val address = profile.address.ifBlank { contact?.address.orEmpty() }
    val contactPhoto = contact?.photoUri.takeIf { profile.photoFileName.isNullOrBlank() }
    val avatar by rememberProfileImage(profile, contactPhoto)
    val accented = LocalGlassTier.current != GlassTier.OFF &&
        LocalLiquidGlassStyle.current == LiquidGlassStyle.ACCENTED
    val palette = remember(theme, accented) { profilePalette(theme, accented) }
    val edge = remember(palette, theme.isDark) {
        Brush.verticalGradient(
            listOf(
                palette.highlight.copy(alpha = if (theme.isDark) 0.32f else 0.65f),
                palette.ink.copy(alpha = 0.06f)
            )
        )
    }
    val ink = palette.ink
    val glowTime = produceState(0L, animate, visible, lifecycle) {
        if (!animate) {
            value = 0L
        } else if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var lastFrame = withFrameNanos { it }
                while (true) {
                    // Slow illumination needs fewer display updates than interactive motion.
                    delay(28L)
                    val frame = withFrameNanos { it }
                    value += frame - lastFrame
                    lastFrame = frame
                }
            }
        }
    }
    val hour by produceState(LocalTime.now().hour, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalTime.now().hour
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    val greeting = when (hour) {
        in 5..11 -> stringResource(R.string.greeting_morning)
        in 12..16 -> stringResource(R.string.greeting_afternoon)
        else -> stringResource(R.string.greeting_evening)
    }
    val shape = RoundedCornerShape(SettingsDimensions.SectionCardRadius)
    val greetingIcon = if (hour in 5..16) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onVisibilityChanged(minFractionVisible = 0.01f) { visible = it }
            .profileGlowUnderlay(palette, glowTime)
            .clip(shape)
            .profileGradient(palette, glowTime)
            .border(1.dp, edge, shape)
            .clickable(role = Role.Button, onClickLabel = "Edit profile", onClick = onEdit)
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = greeting,
                    modifier = Modifier.weight(1f, fill = false),
                    color = lerp(ink, palette.secondary, 0.30f),
                    fontFamily = fontFamily,
                    fontSize = scaledSp(18f),
                    lineHeight = scaledSp(22f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(greetingIcon, null, tint = palette.secondary, modifier = Modifier.size(18.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.secondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            ProfileAvatarImage(avatar, 62.dp, placeholderColor = ink)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = name.ifBlank { "User" },
                    color = ink,
                    fontFamily = fontFamily,
                    fontSize = scaledSp(26f),
                    lineHeight = scaledSp(29f),
                    fontWeight = FontWeight.SemiBold
                )
                ProfileContactDetail(Icons.Outlined.Call, phone, palette.secondary)
                ProfileContactDetail(Icons.Outlined.Email, email, palette.secondary)
                ProfileContactDetail(Icons.Outlined.LocationOn, address, palette.secondary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            shareActions(ink)
        }
    }
}

@Composable
private fun rememberProfileGlowSupported(): Boolean {
    val view = LocalView.current
    val context = view.context.applicationContext
    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    if (!view.isHardwareAccelerated || lowRam) return false

    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var batterySaver by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                batterySaver = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        batterySaver = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    return !batterySaver
}

@Composable
private fun ProfileContactDetail(icon: ImageVector, text: String, ink: Color) {
    if (text.isBlank()) return

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, modifier = Modifier.padding(top = 1.dp).size(16.dp), tint = ink)
        Text(
            text = text,
            modifier = Modifier.weight(1f, fill = false),
            color = ink,
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            fontSize = scaledSp(14f),
            lineHeight = scaledSp(18f)
        )
    }
}

@Composable
internal fun rememberProfileImage(profile: UserProfile, pendingPhoto: Uri? = null): State<ImageBitmap?> {
    val context = LocalContext.current.applicationContext
    return produceState<ImageBitmap?>(null, context, profile.photoFileName, profile.avatarStyle, pendingPhoto) {
        value = loadProfileAvatar(context, profile, pendingPhoto)
    }
}

@Composable
internal fun ProfileAvatarImage(image: ImageBitmap?, size: Dp, placeholderColor: Color = BannerInk) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(placeholderColor.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = placeholderColor)
        }
    }
}

private data class ProfilePalette(
    val stops: List<Color>,
    val highlight: Color,
    val reflectedLight: Color,
    val spill: Color,
    val ink: Color,
    val secondary: Color
)

private fun profilePalette(theme: FlowThemeTokens, accented: Boolean): ProfilePalette {
    val wallpaper = theme.isWallpaperActive
    val dark = theme.isDark
    val solid = theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO
    val frosted = theme.style == SurfaceStyle.FROSTED_BLUR
    val background = (theme.collectionColors?.background ?: theme.retroPalette?.background ?: theme.bg)
        .copy(alpha = 1f)
    val preferredInk = if (dark) Color.White else Color.Black
    val seed = theme.wallpaperDominantColor?.takeIf { wallpaper } ?: background
    val (seedHue, seedSaturation, seedLightness) = FloatArray(3).also {
        ColorUtils.colorToHSL(seed.toArgb(), it)
    }
    val (accentHue, accentSaturation) = FloatArray(3).also {
        ColorUtils.colorToHSL(theme.accent.toArgb(), it)
    }
    val neutral = seedSaturation < 0.08f
    val hueDistance = (accentHue - seedHue + 540f) % 360f - 180f
    val accentInfluence = when {
        theme.isMonochrome -> 0f
        accented -> 0.38f
        neutral || abs(hueDistance) <= 55f -> 0.13f
        else -> 0f
    }
    val hue = if (neutral && accentInfluence > 0f) accentHue
        else (seedHue + hueDistance * accentInfluence + 360f) % 360f
    val saturation = (seedSaturation + (accentSaturation - seedSaturation) * accentInfluence)
        .coerceAtMost(if (frosted) 0.50f else 0.62f)
    val lightness = if (dark) seedLightness.coerceIn(0.10f, 0.18f) else seedLightness.coerceIn(0.87f, 0.96f)
    fun tone(saturationScale: Float, lightnessOffset: Float) =
        Color.hsl(hue, (saturation * saturationScale).coerceAtMost(0.68f), lightness + lightnessOffset)

    val stops = if (dark) {
        listOf(tone(1.05f, 0.028f), tone(1.32f, 0.055f), tone(1.55f, -0.008f))
    } else {
        listOf(tone(0.95f, 0.01f), tone(1.20f, -0.035f), tone(1.44f, -0.07f))
    }
    val highlight = tone(1.18f, if (dark) 0.095f else 0.035f)
    val reflectedLight = Color.hsl(
        (hue + hueDistance * accentInfluence * 0.45f + 360f) % 360f,
        (saturation * 1.46f).coerceAtMost(0.68f),
        lightness + if (dark) 0.065f else -0.15f
    )
    val tones = stops + highlight + reflectedLight
    val opacity = when {
        solid && !wallpaper && !accented -> 1f
        !wallpaper && !accented -> if (dark) 0.78f else 0.64f
        !wallpaper -> 0.72f
        else -> {
            // Keep text readable against the brightest or darkest possible patch of wallpaper.
            var low = if (frosted) 0.42f else 0.32f
            var high = 1f
            repeat(8) {
                val alpha = (low + high) / 2f
                val readable = tones.all { tone ->
                    RetroThemes.contrastRatio(preferredInk, tone.copy(alpha = alpha).compositeOver(preferredInk)) >= 5.5f
                }
                if (readable) high = alpha else low = alpha
            }
            high
        }
    }

    val backdrop = if (wallpaper) preferredInk else background
    val limitingTone = tones.map { it.copy(alpha = opacity).compositeOver(backdrop) }
        .minBy { RetroThemes.contrastRatio(preferredInk, it) }
    val ink = RetroThemes.ensureReadableText(theme.textPrimary, limitingTone, dark, 5.5f)
    val detail = RetroThemes.ensureReadableText(theme.textSecondary, limitingTone, dark)
    return ProfilePalette(
        stops.map { it.copy(alpha = opacity) },
        highlight.copy(alpha = if (frosted) 0.46f else 0.54f),
        reflectedLight.copy(alpha = if (dark) 0.52f else 0.47f),
        Color.hsl(hue, saturation, if (dark) 0.48f else 0.56f, if (dark) 0.18f else 0.13f),
        ink,
        detail
    )
}

private fun Modifier.profileGradient(palette: ProfilePalette, glowTime: State<Long>) = drawWithCache {
    val rtl = layoutDirection == LayoutDirection.Rtl
    val gradient = Brush.linearGradient(
        0f to palette.stops[0],
        0.52f to palette.stops[1],
        1f to palette.stops[2],
        start = Offset(if (rtl) size.width else 0f, 0f),
        end = Offset(if (rtl) 0f else size.width, size.height)
    )
    val broadRadius = (size.width * 0.84f).coerceAtLeast(1f)
    val reflectedRadius = (size.width * 0.91f).coerceAtLeast(1f)
    val broad = diffuseGlow(palette.highlight, broadRadius)
    val reflected = diffuseGlow(palette.reflectedLight, reflectedRadius)
    val direction = if (rtl) -1f else 1f
    val avatarX = if (rtl) size.width - 47.dp.toPx() else 47.dp.toPx()
    val avatarY = 71.dp.toPx()
    val reflectedX = size.width * if (rtl) 0.17f else 0.83f
    onDrawBehind {
        drawRect(gradient)
        // Only the cached shaders' draw transforms and alpha change.
        val time = glowTime.value
        val a = glowAngle(time, 19_000_000_000L)
        val b = glowAngle(time, 23_000_000_000L)
        val c = glowAngle(time, 17_000_000_000L)
        drawGlow(
            broad, broadRadius,
            avatarX + direction * size.width * 0.19f * sin(a),
            avatarY + size.height * 0.15f * sin(b + 0.6f),
            1f + 0.10f * sin(c), 0.74f + 0.18f * cos(b)
        )
        drawGlow(
            reflected, reflectedRadius,
            reflectedX + direction * size.width * 0.18f * sin(b + 1.7f),
            size.height * (0.70f + 0.18f * cos(c + 0.5f)),
            1f + 0.13f * cos(a + 0.8f), 0.70f + 0.23f * sin(c + 1.3f)
        )
    }
}

private fun Modifier.profileGlowUnderlay(palette: ProfilePalette, glowTime: State<Long>) = drawWithCache {
    val bleed = 13.dp.toPx()
    val radiusX = size.width * 0.60f
    val radiusY = size.height * 0.5f + bleed
    val spill = diffuseGlow(palette.spill, 1f)
    onDrawBehind {
        val angle = glowAngle(glowTime.value, 21_000_000_000L)
        // A shallow pool of light reaches just past the lower edge of the card.
        withTransform({
            translate(size.width * (0.50f + 0.035f * sin(angle)), center.y + bleed * 0.65f)
            scale(radiusX, radiusY, pivot = Offset.Zero)
        }) {
            drawCircle(spill, radius = 1f, center = Offset.Zero, alpha = 0.84f + 0.10f * cos(angle))
        }
    }
}

private fun diffuseGlow(color: Color, radius: Float) = Brush.radialGradient(
    0f to color,
    0.42f to color.copy(alpha = color.alpha * 0.64f),
    0.74f to color.copy(alpha = color.alpha * 0.19f),
    1f to color.copy(alpha = 0f),
    center = Offset.Zero,
    radius = radius
)

private fun glowAngle(nanos: Long, period: Long): Float = (nanos % period).toFloat() / period * FullTurn

private fun DrawScope.drawGlow(
    brush: Brush, radius: Float, x: Float, y: Float, scale: Float, opacity: Float
) {
    withTransform({
        translate(x, y)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        drawCircle(brush, radius = radius, center = Offset.Zero, alpha = opacity)
    }
}
