package com.flowmessage.ui.screens.home

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.zIndex
import com.flowmessage.ui.components.ActionConfirmDialog
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import com.flowmessage.ui.screens.settings.SettingsModalActionCard
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.SwapHoriz
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Edit

import com.flowmessage.data.model.*
import java.time.LocalDate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import com.flowmessage.data.model.SimCardInfo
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.screens.settings.SettingsSelectionModal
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
    settings: AppSettings,
    loadContacts: suspend () -> List<DeviceContact>,
    onSave: suspend (InboxSelection) -> Unit,
    onDismiss: () -> Unit,
    swipeBetweenTabs: Boolean,
    onSwipeBetweenTabsChange: (Boolean) -> Unit,
    loadSims: suspend () -> List<SimCardInfo>,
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
    val density = LocalDensity.current
    val compact = LocalWindowInfo.current.containerSize.height < 770 * density.density * density.fontScale
    var editing by remember { mutableStateOf<InboxRule?>(null) }
    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    val editor = editing
    SettingsSelectionModal(
        visible = visible,
        title = when {
            editor == null -> stringResource(R.string.manage_home_tabs)
            editor.name.isBlank() -> stringResource(R.string.tab_create)
            else -> stringResource(R.string.info_edit) + " · " + editor.name
        },
        onNavigateBack = if (editor != null) ({ editing = null }) else null,
        maxSheetHeight = 800.dp,
        respectStatusBar = true,
        isolateBackdrop = true,
        subtitle = "",
        onDismiss = {
            if (!saving) {
                pendingDelete = null
                editing = null
                draft = null
                saveFailed = false
                onDismiss()
            }
        },
        avoidKeyboard = true,
        dismissOnHandleDrag = !saving,
        onHidden = onHidden
    ) {
        var customRules by remember { mutableStateOf(settings.inboxRules.filterNot { it.id.startsWith("sim_") }) }
        var expenses by remember { mutableStateOf(settings.expenseSummary) }
        val pager = rememberPagerState { TabSection.entries.size }
        var range by remember { mutableStateOf(settings.inboxStart?.let {
            MessageDateRange(LocalDate.ofEpochDay(it), settings.inboxEnd?.let(LocalDate::ofEpochDay))
        }) }
        val dates = rememberHomeDateFilterEditor()
        val sims by produceState(emptyList<SimCardInfo>()) { value = loadSims().distinctBy { it.subId } }
        val savedSims = settings.inboxRules.filter { it.id.startsWith("sim_") && it.id in settings.enabledHomeDateTabs }
        val slots = (listOf(0, 1) + sims.map { it.slotIndex }).distinct().filter { it >= 0 }
        val simRules = slots.map { slot ->
            val label = stringResource(R.string.chat_sim_number, slot + 1)
            val active = sims.firstOrNull { it.slotIndex == slot }
            // Keep previously selected subscription-based tabs addressable.
            val previous = savedSims.find { active != null && it.id == "sim_${active.subId}" }
            previous?.copy(name = label) ?: InboxRule("sim_slot_$slot", label)
        }
        val chatRules = simRules + savedSims.filter { old -> simRules.none { it.id == old.id } }
        val currentRules = customRules + chatRules.filter { rule -> selectedTabs.any { it.id == rule.id } }
        if (editor != null) {
            RuleEditor(
                editor, customRules, sims, chatRules.map { it.name }, loadContacts,
                onClose = { editing = null },
                onDelete = {
                    pendingDelete = {
                        customRules = customRules.filterNot { it.id == editor.id }
                        draft = selectedTabs.filterNot { it.id == editor.id }.toSet()
                        editing = null
                    }
                }
            ) { updated, position ->
                customRules = customRules.filterNot { it.id == editor.id }.toMutableList().apply {
                    add(position.coerceIn(0, size), updated)
                }
                draft = selectedTabs.filterNot { it.id == editor.id }.toSet() + updated.tab
                editing = null
            }
            return@SettingsSelectionModal
        }
        if (dates.visible) {
            HomeDateFilterCard(dates, null, {}, {
                range = it
                draft = selectedTabs + HomeMessageFilter.RANGE
                dates.visible = false
            }, { dates.visible = false })
            return@SettingsSelectionModal
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 12.dp)
        ) {
            SectionSelector(pager, !saving)
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f, fill = false).height(if (compact) 218.dp else 242.dp),
                verticalAlignment = Alignment.Top,
                userScrollEnabled = !saving
            ) { page ->
                val section = TabSection.entries[page]
                FlowRow(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(top = if (compact) 12.dp else 16.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                    maxItemsInEachRow = if (section == TabSection.SMART) 3 else Int.MAX_VALUE
                ) {
                    val options = when (section) {
                        TabSection.CHATS -> section.tabs + chatRules.map { it.tab }
                        TabSection.CUSTOM -> customRules.map { it.tab }
                        else -> section.tabs
                    }
                    options.forEach { tab ->
                        val label = tab.title ?: stringResource(tab.labelRes)
                        val selected = selectedTabs.any { it.id == tab.id }
                        val background by animateColorAsState(
                            if (selected) theme.accent else modalOptionBackground(readableGlass = true),
                            motion.fastEffects(),
                            label = "Home tab pill background"
                        )
                        Row(
                            modifier = Modifier
                                .heightIn(min = if (compact) 38.dp else 40.dp)
                                .clip(CircleShape)
                                .background(background)
                                .toggleable(selected, enabled = !saving, role = Role.Checkbox) { checked ->
                                    feedback?.feedback(HapticAction.RADIO_SELECTION)
                                    if (checked && tab == HomeMessageFilter.RANGE) {
                                        dates.load(range)
                                        dates.visible = true
                                    } else draft = if (checked) selectedTabs + tab
                                        else selectedTabs.filterNot { it.id == tab.id }.toSet()
                                }
                                .padding(horizontal = 15.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                label,
                                color = if (selected) theme.accentText else theme.textPrimary,
                                fontSize = scaledSp(14f),
                                fontWeight = FontWeight.SemiBold
                            )
                            if (section == TabSection.CUSTOM || tab == HomeMessageFilter.RANGE) {
                                AppIcon(Icons.Outlined.Edit, stringResource(R.string.info_edit),
                                    modifier = Modifier.clickable {
                                        if (tab == HomeMessageFilter.RANGE) {
                                            dates.load(range)
                                            dates.visible = true
                                        } else editing = customRules.first { it.id == tab.id }
                                    }.padding(3.dp).size(17.dp),
                                    tint = if (selected) theme.accentText else theme.textPrimary)
                            }
                            if (selected) {
                                AppIcon(
                                    Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = theme.accentText
                                )
                            }
                        }
                    }
                    if (section == TabSection.CUSTOM) {
                        SettingsModalActionCard(stringResource(R.string.tab_create)) {
                            editing = InboxRule(java.util.UUID.randomUUID().toString(), "")
                        }
                    }
                }
            }
            val togglePadding = PaddingValues(horizontal = 8.dp, vertical = if (compact) 2.dp else 6.dp)
            SettingsRow(
                title = stringResource(R.string.inbox_summary),
                subtitle = if (compact) null else stringResource(R.string.inbox_estimate),
                icon = Icons.Outlined.DataUsage,
                hugeIcon = R.drawable.hi_pie_chart02,
                type = SettingsRowType.TOGGLE,
                isEnabled = expenses,
                onToggle = { expenses = it },
                enabled = !saving,
                showDivider = false,
                contentPadding = togglePadding
            )
            SettingsRow(
                title = stringResource(R.string.swipe_between_tabs),
                subtitle = if (compact) null else stringResource(R.string.swipe_between_tabs_summary),
                icon = Icons.Outlined.SwapHoriz,
                hugeIcon = R.drawable.hi_arrow_left_right,
                type = SettingsRowType.TOGGLE,
                isEnabled = swipeBetweenTabs,
                onToggle = onSwipeBetweenTabsChange,
                enabled = !saving,
                showDivider = false,
                contentPadding = togglePadding
            )
            if (saveFailed) Text(stringResource(R.string.home_tabs_save_failed), color = theme.dangerColor)
            Button(
                onClick = {
                    saving = true
                    saveFailed = false
                    feedback?.feedback(HapticAction.BUTTON_TAP)
                    scope.launch {
                        try {
                            onSave(InboxSelection(selectedTabs, currentRules, expenses, range))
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent,
                    contentColor = theme.accentText
                )
            ) {
                Text(stringResource(R.string.done), fontWeight = FontWeight.Bold)
            }
        }
    }
    // The confirmation needs the full window, outside the sheet's bounded content column.
    Box(Modifier.zIndex(93f)) {
        ActionConfirmDialog(
            visible = pendingDelete != null, title = stringResource(R.string.delete),
            description = editor?.name.orEmpty(), confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                pendingDelete?.invoke()
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

private enum class TabSection(val title: Int, val tabs: List<HomeMessageFilter>) {
    SMART(R.string.tab_smart, HomeMessageFilter.smart),
    CHATS(R.string.launcher_name_chats, HomeMessageFilter.chats),
    DATE(R.string.tab_date, HomeMessageFilter.dateTabs),
    CUSTOM(R.string.haptic_label_custom, emptyList())
}

@Composable
private fun SectionSelector(pager: PagerState, enabled: Boolean) {
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup().drawBehind {
            val divider = 1.dp.toPx()
            drawRect(theme.textMuted.copy(alpha = 0.25f), Offset(0f, size.height - divider), Size(size.width, divider))
            val width = size.width / pager.pageCount
            val position = pager.currentPage + pager.currentPageOffsetFraction
            val index = if (layoutDirection == LayoutDirection.Rtl) pager.pageCount - 1 - position else position
            val indicatorWidth = width * 0.52f
            val indicatorHeight = 3.dp.toPx()
            drawRoundRect(
                theme.accent,
                Offset(width * index + (width - indicatorWidth) / 2, size.height - indicatorHeight),
                Size(indicatorWidth, indicatorHeight),
                CornerRadius(indicatorHeight / 2)
            )
        }
    ) {
        TabSection.entries.forEachIndexed { index, section ->
            val selected = pager.currentPage == index
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .selectable(selected, enabled, role = Role.Tab) {
                        scope.launch {
                            pager.animateScrollToPage(index, animationSpec = motion.spatial(motion.fastEffects()))
                        }
                    }.padding(horizontal = 2.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(section.title),
                    color = if (selected) theme.accent else theme.textSecondary,
                    fontSize = scaledSp(13.5f),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
