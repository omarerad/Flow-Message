package com.flowmessage.data.model

import androidx.annotation.StringRes
import com.flowmessage.R
import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class HomeMessageFilter(
    val id: String,
    @get:StringRes val labelRes: Int,
    @get:StringRes val emptyMessageRes: Int? = null
) {
    @SerialName("all")
    ALL("all", R.string.home_all),
    @SerialName("unread")
    UNREAD("unread", R.string.home_unread),
    @SerialName("otp")
    OTP("otp", R.string.home_otp_verification),
    @SerialName("today")
    TODAY("today", R.string.home_today, R.string.home_empty_today),
    @SerialName("yesterday")
    YESTERDAY("yesterday", R.string.home_yesterday, R.string.home_empty_yesterday),
    @SerialName("this_week")
    THIS_WEEK("this_week", R.string.home_this_week, R.string.home_empty_this_week),
    @SerialName("last_15_days")
    LAST_15_DAYS("last_15_days", R.string.home_last_15_days, R.string.home_empty_last_15_days),
    @SerialName("this_month")
    THIS_MONTH("this_month", R.string.home_this_month, R.string.home_empty_this_month),
    @SerialName("last_3_months")
    LAST_3_MONTHS("last_3_months", R.string.home_last_3_months, R.string.home_empty_last_3_months),
    @SerialName("last_6_months")
    LAST_6_MONTHS("last_6_months", R.string.home_last_6_months, R.string.home_empty_last_6_months),
    @SerialName("this_year")
    THIS_YEAR("this_year", R.string.home_this_year, R.string.home_empty_this_year);

    fun bounds(today: LocalDate, zone: ZoneId, locale: Locale): MessageDateBounds? {
        when (this) {
            ALL, UNREAD, OTP -> return null
            TODAY -> return MessageDateRange(today).bounds(zone)
            YESTERDAY -> return MessageDateRange(today.minusDays(1)).bounds(zone)
            LAST_15_DAYS -> return MessageDateRange(today.minusDays(14), today).bounds(zone)
            else -> Unit
        }
        // Use local calendar fields for date arithmetic, then resolve both midnights in the device zone.
        val calendar = Calendar.getInstance(TimeZone.GMT_ZONE, ULocale.forLocale(locale))
        calendar.timeInMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val period = when (this) {
            THIS_WEEK -> {
                val daysSinceWeekStart = Math.floorMod(calendar.get(Calendar.DAY_OF_WEEK) - calendar.firstDayOfWeek, 7)
                calendar.add(Calendar.DATE, -daysSinceWeekStart)
                Calendar.WEEK_OF_YEAR
            }
            THIS_MONTH -> {
                calendar.add(Calendar.DATE, 1 - calendar.get(Calendar.DAY_OF_MONTH))
                Calendar.MONTH
            }
            THIS_YEAR -> {
                calendar.add(Calendar.DATE, 1 - calendar.get(Calendar.DAY_OF_YEAR))
                Calendar.YEAR
            }
            LAST_3_MONTHS, LAST_6_MONTHS -> {
                calendar.add(Calendar.MONTH, if (this == LAST_3_MONTHS) -3 else -6)
                null
            }
        }
        val start = Instant.ofEpochMilli(calendar.timeInMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val end = if (period == null) {
            today
        } else {
            calendar.add(period, 1)
            Instant.ofEpochMilli(calendar.timeInMillis).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1)
        }
        return MessageDateRange(start, end).bounds(zone)
    }

    companion object {
        val dateTabs = entries.filter { it.emptyMessageRes != null }

        val optionalTabs = listOf(OTP) + dateTabs
    }
}

internal val AppSettings.homeTabs: List<HomeMessageFilter>
    get() = listOf(HomeMessageFilter.ALL, HomeMessageFilter.UNREAD) +
        HomeMessageFilter.optionalTabs.filter { tab ->
            if (tab == HomeMessageFilter.OTP) otpTabEnabled else tab.id in enabledHomeDateTabs
        }

internal val AppSettings.resolvedDefaultHomeTab: HomeMessageFilter
    get() = defaultHomeTab.takeIf { it in homeTabs } ?: HomeMessageFilter.ALL

internal fun AppSettings.withOptionalHomeTabs(tabs: Set<HomeMessageFilter>): AppSettings {
    val updated = copy(
        enabledHomeDateTabs = HomeMessageFilter.dateTabs.filter { it in tabs }.mapTo(linkedSetOf()) { it.id },
        otpTabEnabled = HomeMessageFilter.OTP in tabs
    )
    return updated.copy(defaultHomeTab = updated.resolvedDefaultHomeTab)
}
