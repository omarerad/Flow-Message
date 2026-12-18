package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsStepSlider(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    thumbMinWidth: Dp = 52.dp,
    enabled: Boolean = true
) {
    val theme = LocalFlowTheme.current
    val valueLabel = "$value$unit"
    val sliderColors = SliderDefaults.colors(
        thumbColor = theme.accent,
        activeTrackColor = theme.accent,
        inactiveTrackColor = theme.border
    )
    val stepButtonColors = IconButtonDefaults.iconButtonColors(
        contentColor = theme.textPrimary,
        disabledContentColor = theme.textMuted.copy(alpha = 0.55f)
    )

    fun step(next: Int) {
        onValueChange(next)
        onValueChangeFinished?.invoke()
    }

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { step(value - 1) },
            modifier = Modifier.size(width = 40.dp, height = 48.dp),
            enabled = enabled && value > range.first,
            colors = stepButtonColors
        ) {
            AppIcon(
                Icons.Outlined.Remove,
                contentDescription = stringResource(R.string.accessibility_decrease_value, label, "1$unit"),
                modifier = Modifier.size(18.dp)
            )
        }
        Slider(
            value = value.toFloat(),
            enabled = enabled,
            onValueChange = { onValueChange(it.roundToInt()) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            colors = sliderColors,
            thumb = {
                Box(
                    modifier = Modifier
                        .widthIn(min = thumbMinWidth)
                        .clip(CircleShape)
                        .background(if (enabled) theme.accent else theme.border)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = valueLabel,
                        color = if (enabled) theme.accentText else theme.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    colors = sliderColors,
                    modifier = Modifier.height(10.dp),
                    drawTick = { _, _ -> },
                    drawStopIndicator = null
                )
            },
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = valueLabel
            }
        )
        IconButton(
            onClick = { step(value + 1) },
            modifier = Modifier.size(width = 40.dp, height = 48.dp),
            enabled = enabled && value < range.last,
            colors = stepButtonColors
        ) {
            AppIcon(
                Icons.Outlined.Add,
                contentDescription = stringResource(R.string.accessibility_increase_value, label, "1$unit"),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
