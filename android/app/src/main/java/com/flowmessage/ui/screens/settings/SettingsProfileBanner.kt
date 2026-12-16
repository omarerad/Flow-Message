package com.flowmessage.ui.screens.settings

import com.flowmessage.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.flowmessage.data.model.UserProfile
import com.flowmessage.ui.avatar.loadProfileAvatar
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.min
import kotlin.math.pow

private val BannerInk = Color(0xFFF9F5FC)
private val BannerBase = Color(0xFF1C1C2B)

@Composable
internal fun SettingsProfileBanner(
    profile: UserProfile,
    staticDesign: Boolean,
    onEdit: () -> Unit,
    shareActions: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val fontFamily = MaterialTheme.typography.bodyLarge.fontFamily
    val motion = LocalMotionConfig.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val animate = !staticDesign && motion.allowsMovement && lifecycleState == Lifecycle.State.RESUMED
    val avatar by rememberProfileImage(profile)
    val photoPalette by produceState<ProfilePalette?>(null, avatar) {
        value = avatar?.let { image ->
            withContext(Dispatchers.Default) { sampleProfilePalette(image.asAndroidBitmap()) }
        }
    }
    val palette = photoPalette ?: ProfilePalette(theme.accent, Color(0xFF508C8A), Color(0xFFA87965))
    val colorSpec = if (animate) motion.defaultEffects<Color>() else snap()
    val accent = animateColorAsState(palette.first, colorSpec, label = "profileAccent")
    val second = animateColorAsState(palette.second, colorSpec, label = "profileSecondary")
    val third = animateColorAsState(palette.third, colorSpec, label = "profileTertiary")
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
            .clip(shape)
            .profileGradient { if (animate) ProfilePalette(accent.value, second.value, third.value) else palette }
            .clickable(role = Role.Button, onClickLabel = "Edit profile", onClick = onEdit)
            .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    color = BannerInk,
                    fontFamily = fontFamily,
                    fontSize = scaledSp(20f),
                    lineHeight = scaledSp(24f),
                    fontWeight = FontWeight.SemiBold
                )
                Icon(greetingIcon, null, tint = BannerInk.copy(alpha = 0.66f), modifier = Modifier.size(18.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = BannerInk.copy(alpha = 0.76f),
                modifier = Modifier.size(18.dp)
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            ProfileAvatarImage(avatar, 62.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = profile.name.ifBlank { "User" },
                    color = BannerInk,
                    fontFamily = fontFamily,
                    fontSize = scaledSp(29f),
                    lineHeight = scaledSp(32f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ProfileContactDetail(
                    icon = Icons.Outlined.Call,
                    text = profile.phone.ifBlank { "No contact yet" },
                )
                if (profile.email.isNotBlank()) {
                    ProfileContactDetail(Icons.Outlined.Email, profile.email)
                }
                if (profile.address.isNotBlank()) {
                    ProfileContactDetail(Icons.Outlined.LocationOn, profile.address, maxLines = 3)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            shareActions()
        }
    }
}

@Composable
private fun ProfileContactDetail(icon: ImageVector, text: String, maxLines: Int = 1) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = BannerInk.copy(alpha = 0.66f),
            modifier = Modifier.padding(top = 1.dp).size(16.dp)
        )
        Text(
            text = text,
            color = BannerInk.copy(alpha = 0.86f),
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            fontSize = scaledSp(14f),
            lineHeight = scaledSp(18f),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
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

private data class ProfilePalette(val first: Color, val second: Color, val third: Color)

private fun bannerTint(color: Color, strength: Float): Color {
    val tint = lerp(BannerBase, color, strength)
    val luminance = tint.luminance()
    val factor = (0.10f / luminance.coerceAtLeast(0.10f)).pow(0.46f)
    return Color(tint.red * factor, tint.green * factor, tint.blue * factor)
}

private fun Modifier.profileGradient(colors: () -> ProfilePalette) = drawWithCache {
    val palette = colors()
    val radius = size.maxDimension
    fun glow(color: Color, scale: Float) = Brush.radialGradient(
        colors = listOf(bannerTint(color, 0.61f), Color.Transparent),
        center = Offset.Zero,
        radius = radius * scale
    )
    val first = glow(palette.first, 0.88f)
    val second = glow(palette.second, 0.76f)
    val third = glow(palette.third, 0.68f)
    val base = bannerTint(palette.first, 0.24f)
    onDrawBehind {
        drawRect(base)
        val x1 = size.width * 0.10f
        val y1 = size.height * 0.08f
        translate(x1, y1) { drawRect(first, topLeft = Offset(-x1, -y1), size = size) }
        val x2 = size.width * 0.56f
        val y2 = size.height * 0.89f
        translate(x2, y2) { drawRect(second, topLeft = Offset(-x2, -y2), size = size) }
        val x3 = size.width * 0.96f
        val y3 = size.height * 0.14f
        translate(x3, y3) { drawRect(third, topLeft = Offset(-x3, -y3), size = size) }
    }
}

private class PaletteSample {
    var count = 0
    var red = 0
    var green = 0
    var blue = 0

    fun add(pixel: Int) {
        count++
        red += android.graphics.Color.red(pixel)
        green += android.graphics.Color.green(pixel)
        blue += android.graphics.Color.blue(pixel)
    }

    fun color() = Color(red / count, green / count, blue / count)
}

private fun sampleProfilePalette(bitmap: Bitmap): ProfilePalette {
    val samples = Array(15) { PaletteSample() }
    val hsv = FloatArray(3)
    val side = min(bitmap.width, bitmap.height)
    val startX = (bitmap.width - side) / 2
    val startY = (bitmap.height - side) / 2
    for (row in 0 until 16) {
        for (column in 0 until 16) {
            val x = (column + 0.5f) / 16f
            val y = (row + 0.5f) / 16f
            if ((x - 0.5f) * (x - 0.5f) + (y - 0.5f) * (y - 0.5f) > 0.25f) continue
            val pixel = bitmap.getPixel(startX + (x * side).toInt(), startY + (y * side).toInt())
            if (android.graphics.Color.alpha(pixel) < 128) continue
            android.graphics.Color.colorToHSV(pixel, hsv)
            val bucket = if (hsv[1] < 0.16f) {
                12 + (hsv[2] * 3).toInt().coerceAtMost(2)
            } else {
                (hsv[0] / 30).toInt().coerceAtMost(11)
            }
            samples[bucket].add(pixel)
        }
    }
    val colors = samples.filter { it.count > 0 }.sortedByDescending { it.count }.take(3).map { it.color() }
    val primary = colors.firstOrNull() ?: BannerBase
    return ProfilePalette(primary, colors.getOrElse(1) { primary }, colors.getOrElse(2) { primary })
}
