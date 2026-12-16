package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.flowmessage.data.model.HapticStyle

@Composable
internal fun HapticStyleBannerArtwork(style: HapticStyle, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, color.copy(alpha = 0.24f))
            )
        )

        val artScale = minOf(size.width, size.height) / 100f
        val origin = Offset((size.width - 100f * artScale) / 2f, (size.height - 100f * artScale) / 2f)
        val stroke = Stroke(width = 2.3f, cap = StrokeCap.Round)
        val signal = color.copy(alpha = 0.92f)
        val echo = color.copy(alpha = 0.45f)
        withTransform({
            translate(origin.x, origin.y)
            scale(artScale, artScale, pivot = Offset.Zero)
        }) {
            when (style) {
                HapticStyle.NATIVE -> {
                    drawCircle(color.copy(alpha = 0.09f), radius = 34f, center = Offset(53f, 50f))
                    val phone = Offset(40f, 29f)
                    val phoneSize = Size(26f, 42f)
                    drawRoundRect(color.copy(alpha = 0.16f), phone, phoneSize, CornerRadius(6f))
                    drawRoundRect(signal, phone, phoneSize, CornerRadius(6f), style = stroke)
                    drawLine(signal, Offset(50f, 65f), Offset(56f, 65f), 2.3f, StrokeCap.Round)
                    for (inset in listOf(0f, 7f)) {
                        val arcSize = Size(48f + inset * 2, 34f + inset * 2)
                        val arcStart = Offset(29f - inset, 33f - inset)
                        drawArc(echo, -32f, 64f, false, arcStart, arcSize, style = stroke)
                        drawArc(echo, 148f, 64f, false, arcStart, arcSize, style = stroke)
                    }
                }
                HapticStyle.PIXEL -> {
                    for (shift in listOf(-11f, 0f, 11f)) {
                        val wave = Path().apply {
                            moveTo(17f, 54f + shift)
                            cubicTo(33f, 54f + shift, 34f, 35f + shift, 49f, 40f + shift)
                            cubicTo(62f, 44f + shift, 70f, 63f + shift, 89f, 47f + shift)
                        }
                        drawPath(wave, if (shift == 0f) signal else echo, style = stroke)
                    }
                }
                HapticStyle.NOTHING -> {
                    drawLine(echo, Offset(18f, 50f), Offset(91f, 50f), 1f)
                    val heights = listOf(10f, 24f, 40f, 58f, 34f, 20f, 11f)
                    heights.forEachIndexed { index, height ->
                        val x = 25f + index * 10f
                        drawLine(
                            if (index in 2..4) signal else echo,
                            Offset(x, 50f - height / 2f),
                            Offset(x, 50f + height / 2f),
                            strokeWidth = 4f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                HapticStyle.CUSTOM -> {
                    val positions = listOf(46f, 71f, 57f)
                    positions.forEachIndexed { index, x ->
                        val y = 32f + index * 18f
                        drawLine(echo, Offset(22f, y), Offset(88f, y), 2.3f, StrokeCap.Round)
                        drawLine(signal, Offset(22f, y), Offset(x, y), 2.3f, StrokeCap.Round)
                        drawCircle(signal, radius = 5f, center = Offset(x, y))
                    }
                }
            }
        }
    }
}
