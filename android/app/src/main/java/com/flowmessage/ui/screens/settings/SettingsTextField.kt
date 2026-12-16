package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

@Composable
internal fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
) {
    val theme = LocalFlowTheme.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = if (singleLine) RoundedCornerShape(50) else RoundedCornerShape(22.dp)
    val labelStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = scaledSp(13f),
        lineHeight = scaledSp(18f)
    )
    val labelInset = 18.dp
    val labelOffset = with(LocalDensity.current) { labelStyle.lineHeight.toDp() / 2 }
    var labelSize by remember { mutableStateOf(IntSize.Zero) }
    val outlineColor = when {
        !enabled -> theme.textMuted.copy(alpha = 0.4f)
        isError -> theme.dangerColor
        focused -> theme.accent
        else -> theme.textSecondary.copy(alpha = 0.55f)
    }
    val labelColor = when {
        !enabled -> theme.textMuted
        isError -> theme.dangerColor
        else -> theme.textPrimary
    }
    val inputColor = theme.collectionColors?.inputText ?: theme.textPrimary

    Column(modifier) {
        Box(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = labelOffset)
                    .semantics { contentDescription = label }
                    .drawWithCache {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val stroke = Stroke((if (focused || isError) 1.5.dp else 1.dp).toPx())
                        val gapPadding = 6.dp.toPx()
                        val gapStart = labelInset.toPx() - gapPadding
                        val gapEnd = labelInset.toPx() + labelSize.width + gapPadding
                        val left = if (layoutDirection == LayoutDirection.Ltr) gapStart else size.width - gapEnd
                        val right = if (layoutDirection == LayoutDirection.Ltr) gapEnd else size.width - gapStart
                        // The curved shoulder can run below the top stroke where it passes the label.
                        val labelTop = -labelOffset.toPx()
                        val verticalClearance = 2.dp.toPx()
                        onDrawWithContent {
                            drawContent()
                            clipRect(
                                left,
                                labelTop - verticalClearance,
                                right,
                                labelTop + labelSize.height + verticalClearance,
                                ClipOp.Difference
                            ) {
                                drawOutline(outline, outlineColor, style = stroke)
                            }
                        }
                    },
                enabled = enabled,
                textStyle = textStyle,
                placeholder = placeholder?.let { hint -> { Text(hint) } },
                keyboardOptions = keyboardOptions,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                isError = isError,
                interactionSource = interactions,
                shape = shape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = theme.textPrimary.copy(alpha = 0.08f),
                    errorContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                    errorBorderColor = Color.Transparent,
                    focusedTextColor = inputColor,
                    unfocusedTextColor = inputColor,
                    disabledTextColor = theme.textMuted,
                    errorTextColor = inputColor,
                    focusedPlaceholderColor = theme.textMuted,
                    unfocusedPlaceholderColor = theme.textMuted,
                    cursorColor = theme.accent,
                    errorCursorColor = theme.dangerColor
                )
            )
            Text(
                text = label,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = labelInset, end = labelInset)
                    .onSizeChanged { labelSize = it }
                    .clearAndSetSemantics {},
                color = labelColor,
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (supportingText != null) {
            Box(Modifier.padding(start = labelInset, end = labelInset, top = 4.dp)) {
                CompositionLocalProvider(LocalContentColor provides if (isError) theme.dangerColor else theme.textSecondary) {
                    ProvideTextStyle(MaterialTheme.typography.bodySmall, supportingText)
                }
            }
        }
    }
}
