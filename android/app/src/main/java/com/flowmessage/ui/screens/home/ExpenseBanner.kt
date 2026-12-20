package com.flowmessage.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.flowmessage.R
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.rememberFlowFontFamily
import com.flowmessage.ui.theme.scaledSp
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpenseBanner(
    state: ExpenseState, masked: Boolean, onToggle: () -> Unit,
    spending: String, income: String, outgoing: String, daily: List<BigDecimal>
) {
    val theme = LocalFlowTheme.current
    val font = rememberFlowFontFamily("Lexend")
    val shape = RoundedCornerShape(SettingsDimensions.SectionCardRadius)
    val blur = with(LocalDensity.current) {
        when (theme.style) {
            SurfaceStyle.BLUR -> 10f.toDp()
            SurfaceStyle.FROSTED_BLUR -> 28f.toDp()
            else -> null
        }
    }
    ThemedMaterial(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .border(0.75.dp, theme.border, shape).clip(shape),
        shape = shape, allowLiquidGlass = true, glassBackdropWallpaperOnly = true,
        wallpaperBlur = blur, drawShadow = false, borderWidth = 0.dp
    ) {
        Column(
            Modifier.fillMaxWidth().clickable { state.expanded = true }
                .heightIn(min = 154.dp).padding(horizontal = 17.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.clickable(role = Role.Button, onClick = onToggle).heightIn(min = 28.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.inbox_total), color = theme.textSecondary,
                        fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = scaledSp(15f))
                    Spacer(Modifier.width(8.dp))
                    AppIcon(if (masked) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        stringResource(if (masked) R.string.inbox_reveal else R.string.common_hide),
                        modifier = Modifier.size(20.dp), tint = theme.textSecondary)
                }
                Row(Modifier.clickable(role = Role.Button) { state.choosingPeriod = true }.heightIn(min = 32.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(state.period.labelRes), color = theme.textPrimary,
                        fontFamily = font, fontSize = scaledSp(14f), fontWeight = FontWeight.Medium)
                    AppIcon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), tint = theme.textPrimary)
                }
            }
            val measurer = rememberTextMeasurer()
            val style = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = scaledSp(37f))
            val width = with(LocalDensity.current) {
                measurer.measure(spending, style, softWrap = false).size.width.toDp()
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                val graph = !masked && daily.size > 1
                val stacked = graph && width + 88.dp > maxWidth
                val size = if (width > maxWidth) scaledSp((37f * (maxWidth / width)).coerceAtLeast(22f)) else style.fontSize
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(spending, color = theme.textPrimary, style = style.copy(fontSize = size))
                        if (graph && !stacked) SpendingCurve(daily, state, Modifier.weight(1f).padding(start = 16.dp).height(40.dp))
                    }
                    if (stacked) {
                        // The graph gets its own space when the formatted amount needs the full width.
                        SpendingCurve(daily, state, Modifier.fillMaxWidth().height(36.dp))
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                CashFlowValue(true, stringResource(R.string.inbox_income), income)
                CashFlowValue(false, stringResource(R.string.inbox_out), outgoing)
            }
        }
    }
}

@Composable
private fun CashFlowValue(incoming: Boolean, label: String, amount: String) {
    val theme = LocalFlowTheme.current
    val tint = if (incoming) {
        if (theme.isDark) Color(0xFF71EBC3) else Color(0xFF087F60)
    } else if (theme.isDark) Color(0xFFFF8878) else Color(0xFFBF483A)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = 1.75.dp.toPx()
            val tip = Offset(size.width * .77f, size.height * if (incoming) .23f else .77f)
            drawLine(tint, Offset(size.width - tip.x, size.height - tip.y), tip, stroke, StrokeCap.Round)
            drawLine(tint, tip, Offset(size.width * .33f, tip.y), stroke, StrokeCap.Round)
            drawLine(tint, tip, Offset(tip.x, size.height - tip.y), stroke, StrokeCap.Round)
        }
        Spacer(Modifier.width(4.dp))
        val valueSize = scaledSp(14f)
        Text(buildAnnotatedString {
            append(label)
            append(" ")
            withStyle(SpanStyle(color = theme.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = valueSize)) {
                append(amount)
            }
        }, color = theme.textSecondary, fontFamily = rememberFlowFontFamily("Lexend"), fontSize = scaledSp(12.5f))
    }
}

@Composable
private fun SpendingCurve(daily: List<BigDecimal>, state: ExpenseState, modifier: Modifier) {
    val accent = LocalFlowTheme.current.accent
    val motion = LocalMotionConfig.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reveal = remember(state.period, state.custom) { Animatable(if (motion.allowsMovement) 0f else 1f) }
    LaunchedEffect(reveal, motion) { reveal.animateTo(1f, motion.spatial(motion.effects(360))) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val radius = with(LocalDensity.current) { 2.6.dp.toPx() }
    val paths = remember(bounds, daily, radius) {
        val low = daily.min().toDouble()
        val span = daily.max().toDouble() - low
        val points = daily.mapIndexed { index, value ->
            val ratio = if (span == 0.0) .5 else (value.toDouble() - low) / span
            Offset(radius + (bounds.width - 2 * radius) * index / daily.lastIndex,
                bounds.height * (.82 - .67 * ratio).toFloat())
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1..points.lastIndex) {
                val a = points[i - 1]
                val b = points[i]
                val dx = (b.x - a.x) / 3
                // Bound the tangents to the adjacent samples so the curve cannot invent a peak.
                fun tangent(at: Int): Float {
                    if (at == 0 || at == points.lastIndex) return (b.y - a.y) / 3
                    val left = points[at].y - points[at - 1].y
                    val right = points[at + 1].y - points[at].y
                    return if (left * right <= 0f) 0f else 2f * left * right / (3f * (left + right))
                }
                cubicTo(a.x + dx, a.y + tangent(i - 1), b.x - dx, b.y - tangent(i), b.x, b.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(points.last().x, bounds.height.toFloat())
            lineTo(points.first().x, bounds.height.toFloat())
            close()
        }
        Triple(line, fill, points.last())
    }
    val gradient = remember(accent) { Brush.verticalGradient(listOf(accent.copy(alpha = .19f), accent.copy(alpha = 0f))) }
    Canvas(modifier.onSizeChanged { bounds = it }) {
        if (bounds == IntSize.Zero) return@Canvas
        scale(if (rtl) -1f else 1f, 1f) {
            clipRect(right = size.width * reveal.value) {
                drawPath(paths.second, gradient)
                drawPath(paths.first, accent, style = Stroke(1.65.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(accent, radius, paths.third)
            }
        }
    }
}
