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

import kotlinx.serialization.Serializable

@Serializable(with = HomeFilterSerializer::class)
data class HomeMessageFilter(
    val id: String,
    @get:StringRes val labelRes: Int,
    @get:StringRes val emptyMessageRes: Int? = null,
    val title: String? = null
) {

    fun bounds(today: LocalDate, zone: ZoneId, locale: Locale): MessageDateBounds? {
        when (this) {
            WEEK -> return MessageDateRange(today.minusDays(6), today).bounds(zone)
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
            THIS_MONTH, MONTH -> {
                calendar.add(Calendar.DATE, 1 - calendar.get(Calendar.DAY_OF_MONTH))
                if (this == MONTH) calendar.add(Calendar.MONTH, -1)
                Calendar.MONTH
            }
            THIS_YEAR, YEAR -> {
                calendar.add(Calendar.DATE, 1 - calendar.get(Calendar.DAY_OF_YEAR))
                if (this == YEAR) calendar.add(Calendar.YEAR, -1)
                Calendar.YEAR
            }
            LAST_3_MONTHS, LAST_6_MONTHS -> {
                calendar.add(Calendar.MONTH, if (this == LAST_3_MONTHS) -3 else -6)
                null
            }
            else -> return null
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
        val ALL = HomeMessageFilter("all", R.string.home_all)
        val UNREAD = HomeMessageFilter("unread", R.string.home_unread)
        val PERSONAL = HomeMessageFilter("personal", R.string.tab_personal)
        val TRANSACTIONS = HomeMessageFilter("transactions", R.string.tab_transactions)
        val OTP = HomeMessageFilter("otp", R.string.home_otp_verification)
        val PROMOTIONS = HomeMessageFilter("promotions", R.string.tab_promotions)
        val ORDERS = HomeMessageFilter("orders", R.string.tab_orders)
        val BILLS = HomeMessageFilter("bills", R.string.tab_bills)
        val TRAVEL = HomeMessageFilter("travel", R.string.tab_travel)
        val TELECOM = HomeMessageFilter("telecom", R.string.tab_telecom)
        val SECURITY = HomeMessageFilter("security", R.string.tab_security)
        val APPOINTMENTS = HomeMessageFilter("appointments", R.string.tab_appointments)
        val UPDATES = HomeMessageFilter("updates", R.string.tab_updates)
        val FAVOURITES = HomeMessageFilter("favourites", R.string.tab_favourites)
        val CONTACTS = HomeMessageFilter("contacts", R.string.contacts)
        val UNKNOWN = HomeMessageFilter("unknown", R.string.tab_unknown)
        val GROUPS = HomeMessageFilter("groups", R.string.tab_groups)
        val DRAFTS = HomeMessageFilter("drafts", R.string.catalog_widget_drafts)
        val UNANSWERED = HomeMessageFilter("unanswered", R.string.tab_unanswered)
        val FAILED = HomeMessageFilter("failed", R.string.tab_failed)
        val PINNED = HomeMessageFilter("pinned", R.string.conversation_pinned)
        val TODAY = HomeMessageFilter("today", R.string.home_today, R.string.home_empty_today)
        val YESTERDAY = HomeMessageFilter("yesterday", R.string.home_yesterday, R.string.home_empty_yesterday)
        val THIS_WEEK = HomeMessageFilter("this_week", R.string.home_this_week, R.string.home_empty_this_week)
        val WEEK = HomeMessageFilter("week", R.string.tab_week)
        val LAST_15_DAYS = HomeMessageFilter("last_15_days", R.string.home_last_15_days, R.string.home_empty_last_15_days)
        val THIS_MONTH = HomeMessageFilter("this_month", R.string.home_this_month, R.string.home_empty_this_month)
        val MONTH = HomeMessageFilter("month", R.string.tab_month)
        val LAST_3_MONTHS = HomeMessageFilter("last_3_months", R.string.home_last_3_months, R.string.home_empty_last_3_months)
        val LAST_6_MONTHS = HomeMessageFilter("last_6_months", R.string.home_last_6_months, R.string.home_empty_last_6_months)
        val THIS_YEAR = HomeMessageFilter("this_year", R.string.home_this_year, R.string.home_empty_this_year)
        val YEAR = HomeMessageFilter("year", R.string.tab_year)
        val RANGE = HomeMessageFilter("range", R.string.tab_range)
        val smart = listOf(PERSONAL, TRANSACTIONS, OTP, PROMOTIONS, ORDERS, BILLS, TRAVEL, TELECOM, SECURITY, APPOINTMENTS, UPDATES)
        val chats = listOf(FAVOURITES, CONTACTS, UNKNOWN, GROUPS, DRAFTS, UNANSWERED, FAILED, PINNED)
        val dateTabs = listOf(TODAY, YESTERDAY, THIS_WEEK, WEEK, LAST_15_DAYS, THIS_MONTH, MONTH, LAST_3_MONTHS, LAST_6_MONTHS, THIS_YEAR, YEAR, RANGE)
        val optionalTabs = smart + chats + dateTabs
        val entries = listOf(ALL, UNREAD) + optionalTabs
    }
}

object HomeFilterSerializer : kotlinx.serialization.KSerializer<HomeMessageFilter> {
    override val descriptor = kotlinx.serialization.descriptors.PrimitiveSerialDescriptor(
        "HomeMessageFilter", kotlinx.serialization.descriptors.PrimitiveKind.STRING
    )
    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: HomeMessageFilter) =
        encoder.encodeString(value.id)
    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): HomeMessageFilter {
        val id = decoder.decodeString()
        return HomeMessageFilter.entries.firstOrNull { it.id == id } ?: HomeMessageFilter(id, R.string.tab_create)
    }
}

@Serializable
data class InboxRule(
    val id: String, val name: String, val senders: String = "", val include: String = "",
    val exclude: String = "", val all: Boolean = false, val subscription: Int? = null
) {
    val tab get() = HomeMessageFilter(id, R.string.tab_create, title = name)
}

data class InboxSelection(
    val tabs: Set<HomeMessageFilter>, val rules: List<InboxRule>, val expenses: Boolean,
    val range: MessageDateRange?
) {
    fun applyTo(settings: AppSettings) = settings.copy(
        inboxRules = rules, expenseSummary = expenses,
        inboxStart = range?.start?.toEpochDay(), inboxEnd = range?.end?.toEpochDay()
    ).withOptionalHomeTabs(tabs)
}

internal val AppSettings.homeTabs: List<HomeMessageFilter>
    get() = listOf(HomeMessageFilter.ALL, HomeMessageFilter.UNREAD) +
        (HomeMessageFilter.optionalTabs + inboxRules.map { it.tab }).filter { tab ->
            if (tab == HomeMessageFilter.OTP) otpTabEnabled else tab.id in enabledHomeDateTabs
        }

internal val AppSettings.resolvedDefaultHomeTab: HomeMessageFilter
    get() = homeTabs.firstOrNull { it.id == defaultHomeTab.id } ?: HomeMessageFilter.ALL

internal fun AppSettings.withOptionalHomeTabs(tabs: Set<HomeMessageFilter>): AppSettings {
    val updated = copy(
        enabledHomeDateTabs = tabs.filterNot { it in listOf(HomeMessageFilter.ALL, HomeMessageFilter.UNREAD, HomeMessageFilter.OTP) }.mapTo(linkedSetOf()) { it.id },
        otpTabEnabled = HomeMessageFilter.OTP in tabs
    )
    return updated.copy(defaultHomeTab = updated.resolvedDefaultHomeTab)
}
