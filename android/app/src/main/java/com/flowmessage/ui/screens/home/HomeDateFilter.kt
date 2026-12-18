package com.flowmessage.ui.screens.home

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.MaterialVariant
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.flowmessage.data.model.MessageDateRange
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SegmentedTabRow
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

@Stable
internal class HomeDateFilterEditor {
    var visible by mutableStateOf(false)
    var start by mutableStateOf(LocalDate.now())
    var end by mutableStateOf<LocalDate?>(null)
    var editingEnd by mutableStateOf(false)
    var resetCount by mutableStateOf(0)
        private set

    fun load(range: MessageDateRange?) {
        start = range?.start ?: LocalDate.now()
        end = range?.end
        editingEnd = false
        resetCount++
    }

    companion object {
        val Saver = listSaver<HomeDateFilterEditor, Any>(
            save = { listOf(it.visible, it.start.toEpochDay(), it.end?.toEpochDay() ?: Long.MIN_VALUE, it.editingEnd) },
            restore = { saved ->
                HomeDateFilterEditor().apply {
                    visible = saved[0] as Boolean
                    start = LocalDate.ofEpochDay(saved[1] as Long)
                    end = (saved[2] as Long).takeUnless { it == Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
                    editingEnd = saved[3] as Boolean
                }
            }
        )
    }
}

@Composable
internal fun rememberHomeDateFilterEditor(): HomeDateFilterEditor =
    rememberSaveable(saver = HomeDateFilterEditor.Saver) { HomeDateFilterEditor() }

@Composable
internal fun HomeDateFilterCard(
    editor: HomeDateFilterEditor,
    oldestYear: Int?,
    onTick: () -> Unit,
    onApply: (MessageDateRange) -> Unit,
    onReset: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val locale = dateFilterLocale()
    val monthLabels = remember(locale) {
        List(12) { Month.of(it + 1).getDisplayName(TextStyle.SHORT, locale) }
    }
    val interactionFeedback = LocalInteractionFeedback.current
    val feedback: () -> Unit = { interactionFeedback?.dateFilterWheelTick() }
    val editingEnd = editor.editingEnd
    val date = if (editingEnd) editor.end ?: editor.start else editor.start
    val currentYear = LocalDate.now().year
    val years = minOf(oldestYear ?: 1970, currentYear, editor.start.year, editor.end?.year ?: currentYear)..
        maxOf(currentYear + 5, editor.start.year, editor.end?.year ?: currentYear)
    val updateDate: ((LocalDate) -> LocalDate) -> Unit = { transform ->
        if (editingEnd) editor.end = transform(editor.end ?: editor.start)
        else editor.start = transform(editor.start)
    }
    val invalidRange = editor.end?.isBefore(editor.start) == true

    ThemedMaterial(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        variant = MaterialVariant.MODAL,
        glassBackdropWallpaperOnly = true
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            var yearMoving by remember(editingEnd, editor.resetCount) { mutableStateOf(false) }
            var monthMoving by remember(editingEnd, editor.resetCount) { mutableStateOf(false) }
            var dayMoving by remember(editingEnd, editor.resetCount) { mutableStateOf(false) }
            val wheelsMoving = yearMoving || monthMoving || dayMoving
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Filter messages",
                    modifier = Modifier.weight(1f),
                    color = theme.textPrimary,
                    fontSize = scaledSp(15f),
                    fontWeight = FontWeight.SemiBold
                )
                SegmentedTabRow(Modifier.width(136.dp).selectableGroup()) {
                    listOf(false, true).forEach { isEnd ->
                        val isSelected = editingEnd == isEnd
                        SegmentedTabPill(
                            label = if (isEnd) "End" else "Start",
                            selected = isSelected,
                            enabled = !wheelsMoving,
                            onClick = {
                                if (!isSelected) {
                                    onTick()
                                    if (isEnd && editor.end == null) editor.end = editor.start
                                    editor.editingEnd = isEnd
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 40.dp).semantics {
                                selected = isSelected
                                role = Role.Tab
                            }
                        )
                    }
                }
            }

            key(editingEnd, editor.resetCount) {
                key(years.first, years.last) {
                    DateWheel("Year", years, date.year, false, { it.toString() }, feedback,
                        { yearMoving = it }, { year -> updateDate { it.withYear(year) } })
                }
                DateWheel("Month", 1..12, date.monthValue, true,
                    { monthLabels[it - 1] }, feedback,
                    { monthMoving = it }, { month -> updateDate { it.withMonth(month) } })
                val daysInMonth = date.lengthOfMonth()
                key(daysInMonth) {
                    DateWheel("Day", 1..daysInMonth, date.dayOfMonth, true,
                        { dateFilterDayLabels[it - 1] }, feedback,
                        { dayMoving = it }, { day ->
                            updateDate { it.withDayOfMonth(day.coerceAtMost(it.lengthOfMonth())) }
                        })
                }
                if (invalidRange) {
                    Text(
                        "End date must be on or after the start date.",
                        color = theme.dangerColor,
                        fontSize = scaledSp(12f),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    if (editor.editingEnd) {
                        TextButton(
                            enabled = !wheelsMoving,
                            onClick = { editor.end = null; editor.editingEnd = false }
                        ) {
                            Text(stringResource(R.string.date_filter_start_only), color = theme.textSecondary, fontSize = scaledSp(12f))
                        }
                    }
                    TextButton(onClick = onReset) {
                        Text(stringResource(R.string.common_reset), color = theme.textSecondary, fontSize = scaledSp(13f))
                    }
                    TextButton(
                        enabled = !invalidRange && !wheelsMoving,
                        onClick = { onApply(MessageDateRange(editor.start, editor.end)) }
                    ) {
                        Text(
                            "Apply",
                            color = if (invalidRange || wheelsMoving) theme.textSecondary.copy(alpha = 0.55f) else theme.accent,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveHomeDateFilter(
    range: MessageDateRange,
    onEdit: () -> Unit,
    onClear: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val locale = dateFilterLocale()
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val start = range.start.format(dateFormat)
    val dates = range.end?.takeUnless { it == range.start }?.let { "$start – ${it.format(dateFormat)}" } ?: start
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Date filter: $dates",
            color = theme.accent,
            fontSize = scaledSp(13f),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onEdit
                )
                .wrapContentHeight(Alignment.CenterVertically)
        )
        Box(
            modifier = Modifier.size(48.dp).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClear
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.date_filter_clear),
                tint = theme.accent,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun dateFilterLocale(): Locale =
    ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

private val dateFilterDayLabels = (1..31).map { it.toString().padStart(2, '0') }

@Composable
private fun DateWheel(
    label: String,
    values: IntRange,
    selected: Int,
    cyclic: Boolean,
    format: (Int) -> String,
    feedback: () -> Unit,
    onMoving: (Boolean) -> Unit,
    onSettled: (Int) -> Unit
) {
    val theme = LocalFlowTheme.current
    val valueCount = values.last - values.first + 1
    // A large, lazy index space lets the cyclic wheels fling in either direction without recentering.
    val itemCount = if (cyclic) valueCount * 100_001 else valueCount
    val initialIndex = (if (cyclic) valueCount * 50_000 else 0) + selected - values.first
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val fling = rememberSnapFlingBehavior(state, SnapPosition.Center)
    val scope = rememberCoroutineScope()
    val motion = LocalMotionConfig.current
    val moving by rememberUpdatedState(onMoving)
    val settled by rememberUpdatedState(onSettled)
    val tick by rememberUpdatedState(feedback)
    val centered by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - center) }?.index
        }
    }
    fun valueAt(index: Int) = values.first + (index % valueCount)
    fun stepTo(index: Int) {
        scope.launch {
            if (motion.allowsMovement) state.animateScrollToItem(index)
            else state.scrollToItem(index)
        }
    }

    LaunchedEffect(state) {
        var previous: Int? = null
        try {
            snapshotFlow { centered to state.isScrollInProgress }.collect { (index, scrolling) ->
                moving(scrolling)
                if (index == null) return@collect
                if (previous != null && previous != index) tick()
                previous = index
                if (!scrolling) {
                    settled(valueAt(index))
                }
            }
        } finally {
            moving(false)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val itemWidth = minOf(72.dp, maxWidth / 3)
        val edgePadding = (maxWidth - itemWidth) / 2
        val index = centered ?: initialIndex
        LazyRow(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(horizontal = edgePadding),
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                stateDescription = format(valueAt(index))
                customActions = listOfNotNull(
                    if (index > 0) CustomAccessibilityAction("Previous $label") { stepTo(index - 1); true } else null,
                    if (index < itemCount - 1) CustomAccessibilityAction("Next $label") { stepTo(index + 1); true } else null
                )
            }
        ) {
            items(itemCount) { slot ->
                Box(
                    Modifier.width(itemWidth).heightIn(min = 48.dp).clickable { stepTo(slot) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = format(valueAt(slot)),
                        maxLines = 1,
                        color = theme.textPrimary,
                        fontSize = scaledSp(19f),
                        fontWeight = if (slot == index) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.graphicsLayer {
                            val info = state.layoutInfo
                            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                            val item = info.visibleItemsInfo.firstOrNull { it.index == slot }
                            val distance = if (item != null && item.size > 0) {
                                abs(item.offset + item.size / 2f - center) / item.size
                            } else if (slot == index) 0f else 3f
                            alpha = (1f - 0.36f * distance).coerceIn(0.20f, 1f)
                            scaleX = if (motion.allowsMovement) (1f - 0.10f * distance).coerceIn(0.78f, 1f) else 1f
                            scaleY = scaleX
                        }
                    )
                }
            }
        }
    }
}
