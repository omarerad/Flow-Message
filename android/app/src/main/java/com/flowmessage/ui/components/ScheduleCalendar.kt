package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.ArrowDropUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
internal fun ScheduleCalendar(
    selectedDate: LocalDate,
    earliestDate: LocalDate,
    choosingYear: Boolean,
    onToggleYear: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val monthFormat = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale)
    }
    val dayFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = false } }
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val firstMonth = remember(earliestDate) { YearMonth.of(earliestDate.year, 1) }
    val lastYear = maxOf(2100, selectedDate.year)
    val monthCount = (lastYear - firstMonth.year + 1) * 12
    val initialPage = ChronoUnit.MONTHS.between(firstMonth, YearMonth.from(selectedDate)).toInt().coerceIn(0, monthCount - 1)
    val pager = rememberPagerState(initialPage = initialPage) { monthCount }
    val visibleMonth = firstMonth.plusMonths(pager.currentPage.toLong())
    val scope = rememberCoroutineScope()

    Column(modifier.padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggleYear) {
                Text(visibleMonth.format(monthFormat), color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
                Icon(
                    if (choosingYear) Icons.Outlined.ArrowDropUp else Icons.Outlined.ArrowDropDown,
                    if (choosingYear) "Switch to selecting a day" else "Switch to selecting a year",
                    tint = theme.textPrimary
                )
            }
            Box(Modifier.weight(1f))
            if (!choosingYear) {
                IconButton(
                    enabled = pager.currentPage > 0,
                    onClick = { scope.launch { pager.scrollToPage((pager.currentPage - 1).coerceAtLeast(0)) } }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Change to previous month", tint = theme.textPrimary)
                }
                IconButton(
                    enabled = pager.currentPage < monthCount - 1,
                    onClick = { scope.launch { pager.scrollToPage((pager.currentPage + 1).coerceAtMost(monthCount - 1)) } }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Change to next month", tint = theme.textPrimary)
                }
            }
        }
        if (choosingYear) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = rememberLazyGridState(initialFirstVisibleItemIndex = (visibleMonth.year - firstMonth.year - 3).coerceAtLeast(0)),
                modifier = Modifier.fillMaxWidth().height(336.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(lastYear - firstMonth.year + 1) { index ->
                    val year = firstMonth.year + index
                    val label = numbers.format(year)
                    val yearAction = stringResource(R.string.schedule_navigate_to_year, label)
                    val selected = year == visibleMonth.year
                    Box(Modifier.height(46.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(width = 76.dp, height = 42.dp).clip(CircleShape)
                                .background(if (selected) theme.accent else Color.Transparent)
                                .selectable(selected, role = Role.Button, onClick = {
                                    pager.requestScrollToPage(index * 12 + visibleMonth.monthValue - 1)
                                    onToggleYear()
                                }).semantics { contentDescription = yearAction },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (selected) Color.White else theme.textPrimary)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = firstDayOfWeek.plus(index.toLong())
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .clearAndSetSemantics { contentDescription = day.getDisplayName(TextStyle.FULL, locale) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(day.getDisplayName(TextStyle.NARROW, locale), color = theme.textSecondary, fontSize = scaledSp(14f))
                    }
                }
            }
            HorizontalPager(pager) { page ->
                val month = firstMonth.plusMonths(page.toLong())
                val offset = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
                Column(Modifier.fillMaxWidth()) {
                    repeat(6) { week ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { column ->
                                val dayNumber = week * 7 + column - offset + 1
                                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                                    if (dayNumber in 1..month.lengthOfMonth()) {
                                        val date = month.atDay(dayNumber)
                                        val selected = date == selectedDate
                                        val enabled = date >= earliestDate
                                        Box(
                                            Modifier.fillMaxWidth().height(48.dp).clip(CircleShape)
                                                .background(if (selected) theme.accent else Color.Transparent)
                                                .selectable(selected = selected, enabled = enabled, role = Role.Button) {
                                                    onDateSelected(date)
                                                }
                                                .semantics { contentDescription = date.format(dayFormat) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                numbers.format(dayNumber),
                                                color = when {
                                                    selected -> Color.White
                                                    !enabled -> theme.textMuted.copy(alpha = 0.55f)
                                                    date == earliestDate -> theme.accent
                                                    else -> theme.textPrimary
                                                },
                                                fontSize = scaledSp(14f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
