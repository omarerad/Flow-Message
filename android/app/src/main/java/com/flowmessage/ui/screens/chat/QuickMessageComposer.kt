package com.flowmessage.ui.screens.chat

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import android.os.Build
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.TextAttribute
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.QuickMessage
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.horizontalFadingEdges
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun QuickMessageTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onCommitSpace: () -> Boolean,
    textStyle: TextStyle,
    cursorBrush: Brush,
    modifier: Modifier = Modifier,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    val expand = rememberUpdatedState(onCommitSpace)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, nextHandler ->
            nextHandler.startInputMethod { attributes ->
                val connection = request.createInputConnection(attributes)
                val commit = { expand.value() }
                if (Build.VERSION.SDK_INT >= 33) {
                    AttributedQuickMessageInputConnection(connection, commit)
                } else {
                    QuickMessageInputConnection(connection, commit)
                }
            }
        }
    }
    InterceptPlatformTextInput(interceptor) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = textStyle.copy(textDirection = TextDirection.Content),
            onTextLayout = onTextLayout,
            cursorBrush = cursorBrush,
            maxLines = 5,
            modifier = modifier.onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.Spacebar &&
                    !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed && onCommitSpace()
            }
        )
    }
}

private open class QuickMessageInputConnection(
    connection: InputConnection,
    protected val onCommitSpace: () -> Boolean
) : InputConnectionWrapper(connection, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        (text?.toString() == " " && newCursorPosition == 1 && onCommitSpace()) ||
            super.commitText(text, newCursorPosition)
}

@RequiresApi(33)
private class AttributedQuickMessageInputConnection(
    connection: InputConnection,
    onCommitSpace: () -> Boolean
) : QuickMessageInputConnection(connection, onCommitSpace) {
    override fun commitText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?): Boolean =
        (text.toString() == " " && newCursorPosition == 1 && onCommitSpace()) ||
            super.commitText(text, newCursorPosition, textAttribute)
}

@Composable
internal fun QuickMessageBar(
    messages: List<QuickMessage>,
    onInsert: (QuickMessage) -> Unit,
    onOpenSettings: () -> Unit,
    optionsCoachTarget: Modifier,
    showMessages: Boolean,
    onTranslate: (() -> Unit)?,
    onTranslationSettings: () -> Unit,
    translateCoachTarget: Modifier
) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val scroll = rememberScrollState()
    val pillHeight = 44.dp
    val pillSpacing = 8.dp
    val pillShape = RoundedCornerShape(percent = 50)
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(pillSpacing, Alignment.End),
        verticalAlignment = Alignment.CenterVertically) {
        if (showMessages) Row(
            modifier = Modifier
                .weight(1f)
                .horizontalFadingEdges(scroll)
                .horizontalScroll(scroll)
                .padding(end = pillSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pillSpacing)
        ) {
            for (message in messages) {
                ThemedMaterial(
                    modifier = Modifier.widthIn(max = 220.dp),
                    shape = pillShape,
                    allowLiquidGlass = true,
                    glassBackdropWallpaperOnly = true
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = pillHeight)
                            .clickable(role = Role.Button) {
                                feedback?.feedback(HapticAction.BUTTON_TAP)
                                onInsert(message)
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = message.displayLabel,
                            color = theme.textPrimary,
                            fontSize = scaledSp(13f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (onTranslate != null) ThemedMaterial(
            modifier = Modifier.background(theme.surfaceSolid.copy(alpha = 1f), pillShape),
            shape = pillShape,
            allowLiquidGlass = true,
            glassBackdropWallpaperOnly = true
        ) {
            Box(
                Modifier.size(pillHeight).then(translateCoachTarget).combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.tr_section),
                    onLongClick = {
                        feedback?.feedback(HapticAction.OPEN_SETTINGS)
                        onTranslationSettings()
                    },
                    onClick = {
                        feedback?.feedback(HapticAction.BUTTON_TAP)
                        onTranslate()
                    }
                ),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(Icons.Outlined.Translate, stringResource(R.string.tr_title),
                    Modifier.size(22.dp), theme.accent, R.drawable.hi_language_circle)
            }
        }
        if (showMessages) ThemedMaterial(
            modifier = Modifier.background(theme.surfaceSolid.copy(alpha = 1f), pillShape),
            shape = pillShape,
            allowLiquidGlass = true,
            glassBackdropWallpaperOnly = true
        ) {
            Box(
                modifier = Modifier.size(pillHeight).then(optionsCoachTarget).clickable(role = Role.Button) {
                    feedback?.feedback(HapticAction.OPEN_SETTINGS)
                    onOpenSettings()
                },
                contentAlignment = Alignment.Center
            ) {
                AppIcon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = stringResource(R.string.quick_message_settings),
                    tint = theme.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
