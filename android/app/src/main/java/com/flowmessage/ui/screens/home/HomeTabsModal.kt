package com.flowmessage.ui.screens.home

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.screens.settings.SettingsSelectionModal
import com.flowmessage.ui.screens.settings.SwipeBetweenTabsRow
import com.flowmessage.ui.screens.settings.modalOptionBackground
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeTabsModal(
    visible: Boolean,
    enabledTabs: List<HomeMessageFilter>,
    onSave: suspend (Set<HomeMessageFilter>) -> Unit,
    onDismiss: () -> Unit,
    swipeBetweenTabs: Boolean = false,
    onSwipeBetweenTabsChange: ((Boolean) -> Unit)? = null,
    onHidden: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val feedback = LocalInteractionFeedback.current
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    var draft by remember { mutableStateOf<Set<HomeMessageFilter>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val selectedTabs = draft ?: enabledTabs.toSet()
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.add_home_tab),
        subtitle = stringResource(R.string.home_tabs_choose),
        onDismiss = {
            if (!saving) {
                draft = null
                saveFailed = false
                onDismiss()
            }
        },
        avoidKeyboard = true,
        dismissOnHandleDrag = !saving,
        onHidden = onHidden
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (tab in HomeMessageFilter.optionalTabs) {
                        val selected = tab in selectedTabs
                        val background by animateColorAsState(
                            if (selected) theme.accent else modalOptionBackground(readableGlass = true),
                            motion.fastEffects(),
                            label = "Home tab pill background"
                        )
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(background)
                                .toggleable(selected, enabled = !saving, role = Role.Checkbox) { checked ->
                                    feedback?.feedback(HapticAction.RADIO_SELECTION)
                                    draft = if (checked) selectedTabs + tab else selectedTabs - tab
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(tab.labelRes),
                                color = if (selected) Color.White else theme.textPrimary,
                                fontSize = scaledSp(14f),
                                fontWeight = FontWeight.Medium
                            )
                            AppIcon(
                                if (selected) Icons.Outlined.Check else Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) Color.White else theme.textSecondary
                            )
                        }
                    }
                }
                if (onSwipeBetweenTabsChange != null) {
                    SwipeBetweenTabsRow(
                        checked = swipeBetweenTabs,
                        onToggle = onSwipeBetweenTabsChange,
                        enabled = !saving,
                        showDivider = false
                    )
                }
            }
            if (saveFailed) Text(stringResource(R.string.home_tabs_save_failed), color = theme.dangerColor)
            Button(
                onClick = {
                    saving = true
                    saveFailed = false
                    feedback?.feedback(HapticAction.BUTTON_TAP)
                    scope.launch {
                        try {
                            onSave(selectedTabs)
                            draft = null
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            android.util.Log.w("HomeTabsModal", "Could not save home tabs", error)
                            saveFailed = true
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.done))
            }
        }
    }
}
