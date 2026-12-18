package com.flowmessage.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.clearLiquidGlassFaceTint
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.scaledSp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.components.liquidButtonBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class ItemSelection {
    private val selected = MutableStateFlow<Set<String>>(emptySet())
    val ids = selected.asStateFlow()

    fun toggle(id: String) {
        selected.update { if (id in it) it - id else it + id }
    }

    fun selectAll(ids: Collection<String>) {
        selected.value = ids.toSet()
    }

    fun clear() {
        selected.value = emptySet()
    }

    suspend fun delete(ids: List<String>, deleteOne: suspend (String) -> Boolean): String {
        val deleted = ids.filter { id ->
            try {
                deleteOne(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        selected.update { it - deleted.toSet() }
        return when {
            deleted.isEmpty() -> "No items were deleted. Try again."
            deleted.size < ids.size -> "${deleted.size} of ${ids.size} items deleted. You can retry the remaining selection."
            deleted.size == 1 -> "1 item deleted"
            else -> "${deleted.size} items deleted"
        }
    }
}

@Composable
internal fun rememberItemSelectionBackdrop(): Pair<Modifier, Backdrop?> {
    val wallpaper = LocalButtonWallpaper.current ?: return Modifier to null
    val timeline = rememberLayerBackdrop()
    return Modifier.layerBackdrop(timeline) to rememberCombinedBackdrop(wallpaper, timeline)
}

@Composable
internal fun ItemSelectionHeader(
    count: Int,
    allSelected: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 10.dp,
    countLabel: String = "$count selected",
    clearLabel: String = "Clear selection",
    selectAllLabel: String = "All",
    deselectAllLabel: String = "None",
    compactSelectAll: Boolean = false,
    trailingContent: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalFlowTheme.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClear) {
            AppIcon(Icons.Outlined.Close, clearLabel, tint = theme.textPrimary)
        }
        Text(
            countLabel,
            color = theme.textPrimary,
            fontSize = scaledSp(19f),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (compactSelectAll) {
            IconButton(onClick = if (allSelected) onClear else onSelectAll) {
                AppIcon(
                    if (allSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    if (allSelected) deselectAllLabel else selectAllLabel,
                    tint = theme.accent
                )
            }
        } else TextButton(
            onClick = if (allSelected) onClear else onSelectAll,
            modifier = Modifier.semantics {
                contentDescription = if (allSelected) deselectAllLabel else selectAllLabel
            }
        ) {
            Text(
                if (allSelected) deselectAllLabel else selectAllLabel,
                color = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                fontWeight = FontWeight.SemiBold
            )
        }
        trailingContent()
    }
}

@Composable
internal fun ItemSelectionBar(
    backdrop: Backdrop?,
    enabled: Boolean,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    deleteLabel: String = "Delete forever",
    restoreEnabled: Boolean = false,
    onRestore: (() -> Unit)? = null
) {
    BottomActionBar(backdrop, modifier) { foreground ->
        if (onRestore != null) {
            BottomBarAction("Restore", Icons.Outlined.Unarchive, foreground, restoreEnabled, onRestore, Modifier.weight(1f))
        }
        BottomBarAction(deleteLabel, Icons.Outlined.DeleteOutline, foreground, enabled, onDelete, Modifier.weight(1f))
    }
}

@Composable
internal fun BottomActionBar(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.(Color) -> Unit
) {
    val theme = LocalFlowTheme.current
    val liquidGlass = LocalGlassTier.current != GlassTier.OFF
    val glassStyle = LocalLiquidGlassStyle.current
    val clearGlass = liquidGlass && glassStyle == LiquidGlassStyle.CLEAR
    val foreground = if (!liquidGlass || glassStyle == LiquidGlassStyle.ACCENTED) theme.accentText else theme.textPrimary
    val barModifier = modifier.widthIn(max = 380.dp).fillMaxWidth()
    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions(foreground)
        }
    }
    if (backdrop != null) {
        Box(
            barModifier.liquidButtonBackground(
                backdrop = backdrop,
                surfaceColor = theme.clearLiquidGlassFaceTint
            )
        ) { row() }
    } else {
        ThemedMaterial(
            modifier = if (clearGlass) barModifier else barModifier.clip(CircleShape),
            variant = MaterialVariant.ACCENT,
            shape = CircleShape,
            allowLiquidGlass = true
        ) {
            row()
        }
    }
}

@Composable
internal fun BottomBarAction(
    label: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 58.dp),
        shape = CircleShape,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            AppIcon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, fontSize = scaledSp(12f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun BoxScope.BatchDeleteActions(
    ids: Set<String>,
    title: String,
    description: (Int) -> String,
    backdrop: Backdrop?,
    onDelete: (List<String>) -> Unit
) {
    var confirmedIds by remember { mutableStateOf<List<String>?>(null) }
    AnimatedVisibility(
        visible = ids.isNotEmpty(),
        enter = ModalMotion.sheetEnter(fullTravel = false),
        exit = ModalMotion.sheetExit(fullTravel = false),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        ItemSelectionBar(
            backdrop = backdrop,
            enabled = ids.isNotEmpty(),
            deleteLabel = "Delete",
            onDelete = { confirmedIds = ids.toList() }
        )
    }
    ActionConfirmDialog(
        visible = confirmedIds != null,
        title = title,
        description = confirmedIds?.let { description(it.size) }.orEmpty(),
        confirmLabel = "Delete",
        onConfirm = {
            confirmedIds?.let(onDelete)
            confirmedIds = null
        },
        onDismiss = { confirmedIds = null }
    )
}
