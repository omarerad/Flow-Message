package com.flowmessage.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.ThemedMaterial

@Preview(name = "Solid · light · colorful", widthDp = 360, heightDp = 200)
@Composable
private fun LightGlassPreview() = GlassPreview(ThemeMode.LIGHT, colorful = true)

@Preview(name = "Solid · dark · colorful", widthDp = 360, heightDp = 200)
@Composable
private fun DarkGlassPreview() = GlassPreview(ThemeMode.DARK, colorful = true)

@Preview(name = "Clear Glass · dark · colorful", widthDp = 360, heightDp = 200)
@Composable
private fun ClearGlassPreview() = GlassPreview(ThemeMode.DARK, colorful = true, glassStyle = LiquidGlassStyle.CLEAR)

@Preview(name = "Frosted Glass · dark · colorful", widthDp = 360, heightDp = 200)
@Composable
private fun FrostedGlassPreview() = GlassPreview(ThemeMode.DARK, colorful = true, glassStyle = LiquidGlassStyle.FROSTED)

@Preview(name = "Solid · light · plain", widthDp = 360, heightDp = 200)
@Composable
private fun PlainGlassPreview() = GlassPreview(ThemeMode.LIGHT, colorful = false)

@Composable
private fun GlassPreview(
    mode: ThemeMode,
    colorful: Boolean,
    glassStyle: LiquidGlassStyle = LiquidGlassStyle.ACCENTED
) {
    FlowMessagesTheme(
        AppSettings(
            themeMode = mode,
            style = SurfaceStyle.SOLID,
            liquidGlassEnabled = true,
            liquidGlassStyle = glassStyle
        )
    ) {
        val theme = LocalFlowTheme.current
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val backdrop = Modifier.fillMaxSize().hazeSourceContent()
            Box(
                if (colorful) {
                    backdrop.background(
                        Brush.sweepGradient(
                            listOf(Color(0xFFCA5773), Color(0xFF4979CA), Color(0xFF329682), Color(0xFFCA5773))
                        )
                    )
                } else {
                    backdrop.background(theme.bg)
                }
            )
            ThemedMaterial(variant = MaterialVariant.MODAL, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(horizontal = 30.dp, vertical = 22.dp)) {
                    Text("Liquid Glass", color = theme.textPrimary)
                    Text("Background and text contrast", color = theme.textSecondary)
                }
            }
        }
    }
}
