package com.flowmessage.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun SelectionRow(
    selected: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    cornerRadius: Dp = 18.dp,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.() -> Unit
) {
    Box(modifier.then(if (selected) Modifier.semantics { this.selected = true } else Modifier)) {
        ItemSelectionSurface(selected, cornerRadius)
        Row(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            verticalAlignment = verticalAlignment,
            content = content
        )
    }
}

@Composable
internal fun BoxScope.ItemSelectionSurface(selected: Boolean, cornerRadius: Dp = 18.dp) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val fill = theme.collectionColors?.selected ?: theme.retroPalette?.selectedBackground
        ?: theme.accent.copy(alpha = if (theme.isDark) 0.24f else 0.17f)
    AnimatedVisibility(
        visible = selected,
        modifier = Modifier.matchParentSize().padding(horizontal = 7.dp, vertical = 2.dp),
        enter = fadeIn(motion.effects(200)),
        exit = fadeOut(motion.effects(200))
    ) {
        Box(Modifier.fillMaxSize().background(fill, RoundedCornerShape(cornerRadius)))
    }
}
