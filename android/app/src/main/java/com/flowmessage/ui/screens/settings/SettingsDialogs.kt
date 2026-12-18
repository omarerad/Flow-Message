package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.ui.theme.contentExit
import com.flowmessage.ui.theme.contentEnter
import com.flowmessage.ui.theme.LocalMotionConfig
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowmessage.data.model.DesignPresets
import com.flowmessage.ui.components.StyledSwitch
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.parseColorHex
import com.flowmessage.ui.theme.scaledSp
import kotlin.math.roundToInt

@Composable
internal fun AccentColorPickerDialog(
    currentHex: String,
    onSelectAccent: (name: String, hex: String) -> Unit,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    materialYouEnabled: Boolean = false,
    isSolidStyle: Boolean = true,
    materialYouAccentColor: Color = Color.Unspecified,
    onToggleMaterialYou: (Boolean) -> Unit = {},
    colorTitle: String? = null,
    colorDescription: String = "Choose a palette color or mix your own.",
    automaticLabel: String? = null,
    isAutomatic: Boolean = false,
    onSelectAutomatic: () -> Unit = {}
) {
    val theme = LocalFlowTheme.current
    val initialHsv = remember(currentHex, visible) { hexToHsv(currentHex) ?: floatArrayOf(150f, 0.82f, 0.92f) }
    var rainbowHue by remember(initialHsv) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(initialHsv) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialHsv) { mutableFloatStateOf(initialHsv[2]) }
    var alphaVal by remember(visible) { mutableFloatStateOf(1.0f) }
    var hexInput by remember(currentHex, visible) { mutableStateOf(currentHex.uppercase()) }
    var hexError by remember(visible) { mutableStateOf<String?>(null) }
    var inCustomWindow by remember(visible) { mutableStateOf(false) }
    fun updateHex(hex: String) {
        hexInput = hex
        hexError = null
        hexToHsv(hex)?.let { hsv ->
            if (hsv[1] > 0f) rainbowHue = hsv[0]
            sat = hsv[1]
            value = hsv[2]
        }
    }
    fun updateHsv(hue: Float, saturation: Float, brightness: Float) {
        rainbowHue = hue
        sat = saturation
        value = brightness
        val color = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
        hexInput = String.format("#%06X", color and 0xFFFFFF)
        hexError = null
    }
    var savedColors by remember {
        mutableStateOf(
            listOf("#EF4444", "#F59E0B", "#EAB308", "#22C55E", "#06B6D4", "#3B82F6", "#6366F1", "#EC4899")
        )
    }

    val isLockedByMaterialYou = materialYouEnabled && isSolidStyle
    val customPreviewColor = remember(hexInput, alphaVal) {
        parseColorHex(hexInput, theme.accent).copy(alpha = alphaVal)
    }
    val bannerColor = if (isLockedByMaterialYou && materialYouAccentColor != Color.Unspecified) {
        materialYouAccentColor
    } else {
        customPreviewColor
    }

    SettingsSelectionModal(
        visible = visible,
        title = if (inCustomWindow) stringResource(R.string.appearance_custom_color) else colorTitle ?: "Accent Color",
        subtitle = if (inCustomWindow) {
            if (colorTitle == null) "Pick any shade, saturation, opacity, or hex code."
            else "Pick a shade or enter a hex code."
        } else {
            if (colorTitle == null) "Customize buttons, highlights, and badges."
            else colorDescription
        },
        onDismiss = {
            if (inCustomWindow) {
                inCustomWindow = false
            } else {
                onDismiss()
            }
        }
    ) {
        val motion = LocalMotionConfig.current
        AnimatedContent(
            targetState = inCustomWindow,
            transitionSpec = { motion.contentSwap(animateSize = false) },
            label = "accentModalWindowTransition"
        ) { customMode ->
            if (!customMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top gradient preview banner (matching Style/Theme banner height, no border)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SettingsDimensions.CompactBannerHeight)
                            .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to theme.surfaceSolid,
                                    0.25f to bannerColor.copy(alpha = 0.25f),
                                    0.65f to bannerColor.copy(alpha = 0.70f),
                                    1.0f to bannerColor.copy(alpha = 0.90f)
                                )
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 18.dp, height = 3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.9f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = 12.dp, height = 3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.65f))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.92f))
                            )
                        }
                    }

                    val cardBg = if (theme.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f)

                    // Material You is specific to the app accent.
                    if (colorTitle == null) Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
                            .background(cardBg)
                            .clickable { onToggleMaterialYou(!materialYouEnabled) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_material_accent),
                                color = theme.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isSolidStyle) {
                                    "Fetch accent color from your device wallpaper"
                                } else {
                                    "Available when Solid style is active"
                                },
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        StyledSwitch(
                            checked = materialYouEnabled,
                            onCheckedChange = onToggleMaterialYou
                        )
                    }

                    if (automaticLabel != null) {
                        SettingsSelectionCard(
                            title = automaticLabel,
                            description = "",
                            isSelected = isAutomatic,
                            onClick = onSelectAutomatic
                        )
                    }

                    // 5x2 Circular swatch grid (locked when Material You is active)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isLockedByMaterialYou) 0.45f else 1f)
                            .clip(RoundedCornerShape(SettingsDimensions.SectionCardRadius))
                            .background(cardBg)
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DesignPresets.ACCENT_PALETTES.chunked(5).forEach { rowPalettes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                rowPalettes.forEach { pal ->
                                    val palColor = parseColorHex(pal.hex)
                                    val isSelected = !isLockedByMaterialYou && !isAutomatic &&
                                        hexInput.equals(pal.hex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palColor)
                                            .semantics { contentDescription = pal.name }
                                            .clickable(enabled = !isLockedByMaterialYou) {
                                                updateHex(pal.hex.uppercase())
                                                onSelectAccent(pal.name, pal.hex)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = stringResource(R.string.privacy_lock_selected),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Custom Color window launcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isLockedByMaterialYou) 0.45f else 1f)
                            .clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
                            .background(cardBg)
                            .clickable(enabled = !isLockedByMaterialYou) { inCustomWindow = true }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            tint = bannerColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.appearance_custom_color),
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            } else {
                // Separate Detailed Custom Color Window (2D SV Box + Hue + Alpha + HEX + Saved Colors)
                val hsvPreviewColor = remember(rainbowHue, sat, value) {
                    val intColor = AndroidColor.HSVToColor(floatArrayOf(rainbowHue, sat, value))
                    Color(intColor)
                }
                val cardBg = if (theme.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
                            .background(cardBg)
                            .clickable { inCustomWindow = false }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                            contentDescription = stringResource(R.string.back),
                            tint = theme.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (colorTitle == null) "Back to Accent Presets" else "Back to color presets",
                            color = theme.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // 2D Saturation-Value gradient box
                    ColorPicker2DBox(
                        hue = rainbowHue,
                        saturation = sat,
                        value = value,
                        onChange = { saturation, brightness -> updateHsv(rainbowHue, saturation, brightness) }
                    )

                    val saturationLabel = stringResource(R.string.appearance_saturation)
                    Text(saturationLabel, color = theme.textSecondary, fontSize = 13.sp)
                    Slider(
                        value = sat,
                        onValueChange = { updateHsv(rainbowHue, it, value) },
                        colors = SliderDefaults.colors(
                            thumbColor = theme.accent,
                            activeTrackColor = theme.accent,
                            inactiveTrackColor = theme.border
                        ),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = saturationLabel }
                    )

                    // Hue slider
                    RainbowHueBar(
                        hue = rainbowHue,
                        thumbColor = Color(AndroidColor.HSVToColor(floatArrayOf(rainbowHue, 1f, 1f))),
                        onHueChange = { updateHsv(it, sat, value) }
                    )

                    // Alpha slider
                    if (colorTitle == null) AlphaSliderBar(
                        alpha = alphaVal,
                        baseColor = hsvPreviewColor,
                        onAlphaChange = { alphaVal = it }
                    )

                    // HEX + Input + Apply Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .padding(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "HEX",
                                color = theme.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        SettingsTextField(
                            value = hexInput,
                            onValueChange = ::updateHex,
                            label = stringResource(R.string.appearance_color_code),
                            singleLine = true,
                            placeholder = "#2563EB",
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = theme.textPrimary
                            ),
                            isError = hexError != null,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val normalized = normalizeHexOrNull(hexInput)
                                if (normalized == null) {
                                    hexError = "Enter a 6-digit hex (e.g. #2563EB)"
                                } else {
                                    onSelectAccent("Custom Hex", normalized)
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = customPreviewColor,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_apply),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (hexError != null) {
                        Text(
                            text = hexError!!,
                            color = theme.dangerColor,
                            fontSize = 12.sp
                        )
                    }

                    // Saved colors row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_saved_colors),
                            color = theme.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val normalized = normalizeHexOrNull(hexInput)
                                    if (normalized != null && !savedColors.contains(normalized.uppercase())) {
                                        savedColors = (listOf(normalized.uppercase()) + savedColors).take(8)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.blocking_add_short),
                                color = theme.accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        savedColors.take(8).forEach { savedHex ->
                            val swatch = parseColorHex(savedHex)
                            val selected = hexInput.equals(savedHex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .then(
                                        if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier
                                    )
                                    .clickable {
                                        updateHex(savedHex)
                                        hexError = null
                                    }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ColorPicker2DBox(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (Float, Float) -> Unit
) {
    val changeColor by rememberUpdatedState(onChange)
    val hueColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val s = (offset.x / size.width).coerceIn(0f, 1f)
                    val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                    changeColor(s, v)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val s = (change.position.x / size.width).coerceIn(0f, 1f)
                    val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                    changeColor(s, v)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.White, hueColor))
            )
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
            )
            val cx = (saturation * size.width).coerceIn(10f, size.width - 10f)
            val cy = ((1f - value) * size.height).coerceIn(10f, size.height - 10f)
            drawCircle(
                color = Color.White,
                radius = 10.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))),
                radius = 7.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
private fun AlphaSliderBar(
    alpha: Float,
    baseColor: Color,
    onAlphaChange: (Float) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onAlphaChange((offset.x / size.width).coerceIn(0.1f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    onAlphaChange((change.position.x / size.width).coerceIn(0.1f, 1f))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barH = 12.dp.toPx()
            val barTop = (size.height - barH) / 2f
            drawRoundRect(
                color = Color.LightGray.copy(alpha = 0.25f),
                topLeft = Offset(0f, barTop),
                size = androidx.compose.ui.geometry.Size(size.width, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(baseColor.copy(alpha = 0.05f), baseColor.copy(alpha = 1f))
                ),
                topLeft = Offset(0f, barTop),
                size = androidx.compose.ui.geometry.Size(size.width, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
            val cx = (alpha * size.width).coerceIn(barH / 2f, size.width - barH / 2f)
            drawCircle(
                color = Color.White,
                radius = 11.dp.toPx(),
                center = Offset(cx, size.height / 2f)
            )
            drawCircle(
                color = baseColor.copy(alpha = alpha),
                radius = 7.5.dp.toPx(),
                center = Offset(cx, size.height / 2f)
            )
        }
    }
}

@Composable
private fun RainbowHueBar(
    hue: Float,
    thumbColor: Color,
    onHueChange: (Float) -> Unit
) {
    val rainbowColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onHueChange(fraction * 360f)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onHueChange(fraction * 360f)
                    }
                }
        ) {
            val barHeight = 14.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(rainbowColors),
                topLeft = Offset(0f, barTop),
                size = androidx.compose.ui.geometry.Size(size.width, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
            )
            val thumbRadius = 11.dp.toPx()
            val cx = ((hue.coerceIn(0f, 360f) / 360f) * size.width)
                .coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
            val cy = size.height / 2f
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = thumbColor,
                radius = thumbRadius - 2.5.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
internal fun RadioDotIndicator(selected: Boolean) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) theme.accent else Color.Transparent)
            .border(
                width = 2.dp,
                color = if (selected) theme.accent else theme.textSecondary,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = motion.contentEnter(scale = 0.94f),
            exit = motion.contentExit(scale = 0.94f)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(theme.accentText)
            )
        }
    }
}

private fun hexToHsv(hex: String): FloatArray? {
    val normalized = normalizeHexOrNull(hex) ?: return null
    return FloatArray(3).also { AndroidColor.colorToHSV(AndroidColor.parseColor(normalized), it) }
}

private fun normalizeHexOrNull(raw: String): String? {
    var trimmed = raw.trim()
    if (!trimmed.startsWith("#")) trimmed = "#$trimmed"
    return if (Regex("^#[0-9A-Fa-f]{6}$").matches(trimmed)) trimmed else null
}
