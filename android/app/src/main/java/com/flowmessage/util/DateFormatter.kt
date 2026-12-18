package com.flowmessage.util

import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.Message
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object DateFormatter {
    private class RegionalDateFormats(val locale: Locale, val zoneId: String) {
        val byPattern = mutableMapOf<String, android.icu.text.SimpleDateFormat>()
        // Keep an explicit calendar preference and set clear defaults for the two locales.
        val displayLocale = if (locale.getUnicodeLocaleType("ca") == null) {
            val calendar = if (locale.language == "fa") "persian" else "gregory"
            Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("ca", calendar).build()
        } else {
            locale
        }
    }

    private val regionalDateFormats = ThreadLocal<RegionalDateFormats>()

    private val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val TIME_REGEX = Regex("""(\d{1,2}):(\d{2})(?:\s*(AM|PM))?""", RegexOption.IGNORE_CASE)
    private val FULL_TIME_REGEX = Regex("""^(\d{1,2}):(\d{2})(?:\s*(AM|PM))?$""", RegexOption.IGNORE_CASE)
    private val DAY_PREFIX_TIME_REGEX = Regex("""^([a-zA-Z]{3,})\s+(\d{1,2}:\d{2}(?:\s*[AP]M)?)$""", RegexOption.IGNORE_CASE)
    private val MONTH_DAY_REGEX = Regex("""(\d{1,2})(?:st|nd|rd|th)?\s+([a-zA-Z]+)""", RegexOption.IGNORE_CASE)

    fun formatDate(
        timestampMs: Long,
        format: DateFormatOption,
        locale: Locale = Locale.getDefault()
    ): String = formatDate(Date(timestampMs), format, locale)

    fun formatDate(
        date: Date,
        format: DateFormatOption,
        locale: Locale = Locale.getDefault()
    ): String {
        if (locale.language == "fa" || locale.language == "ar") {
            val pattern = when (format) {
                DateFormatOption.DD_DOT_MM_DOT_YYYY -> "dd.MM.yyyy"
                DateFormatOption.DD_SLASH_MM_SLASH_YYYY -> "dd/MM/yyyy"
                DateFormatOption.MM_SLASH_DD_SLASH_YYYY -> "MM/dd/yyyy"
                DateFormatOption.DD_DASH_MM_DASH_YYYY -> "dd-MM-yyyy"
                DateFormatOption.MM_DASH_DD_DASH_YYYY -> "MM-dd-yyyy"
                DateFormatOption.YYYY_DASH_MM_DASH_DD -> "yyyy-MM-dd"
                DateFormatOption.DD_MONTH_YYYY -> "dd MMMM yyyy"
                DateFormatOption.MONTH_DD_YYYY -> "MMMM dd، yyyy"
            }
            val zoneId = TimeZone.getDefault().id
            val formats = regionalDateFormats.get()?.takeIf { it.locale == locale && it.zoneId == zoneId }
                ?: RegionalDateFormats(locale, zoneId).also(regionalDateFormats::set)
            val formatter = formats.byPattern.getOrPut(pattern) {
                android.icu.text.SimpleDateFormat(pattern, formats.displayLocale).apply {
                    timeZone = android.icu.util.TimeZone.getTimeZone(zoneId)
                }
            }
            return formatter.format(date)
        }
        val cal = Calendar.getInstance().apply { time = date }
        val day = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        val monthIdx = cal.get(Calendar.MONTH)
        val monthNum = (monthIdx + 1).toString().padStart(2, '0')
        val year = cal.get(Calendar.YEAR).toString()

        val monthName = runCatching {
            val symbols = DateFormatSymbols.getInstance(locale)
            symbols.months.getOrNull(monthIdx)?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: MONTH_NAMES.getOrElse(monthIdx) { "October" }

        return when (format) {
            DateFormatOption.DD_DOT_MM_DOT_YYYY -> "$day.$monthNum.$year"
            DateFormatOption.DD_SLASH_MM_SLASH_YYYY -> "$day/$monthNum/$year"
            DateFormatOption.MM_SLASH_DD_SLASH_YYYY -> "$monthNum/$day/$year"
            DateFormatOption.DD_DASH_MM_DASH_YYYY -> "$day-$monthNum-$year"
            DateFormatOption.MM_DASH_DD_DASH_YYYY -> "$monthNum-$day-$year"
            DateFormatOption.YYYY_DASH_MM_DASH_DD -> "$year-$monthNum-$day"
            DateFormatOption.DD_MONTH_YYYY -> "$day $monthName $year"
            DateFormatOption.MONTH_DD_YYYY -> "$monthName $day, $year"
        }
    }

    fun formatTime(
        timestampMs: Long,
        use24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String = formatTime(Date(timestampMs), use24Hour, locale)

    fun formatTime(
        date: Date,
        use24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String {
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, locale).format(date)
    }

    fun formatDateTime(
        timestampMs: Long,
        format: DateFormatOption,
        use24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String = formatDateTime(Date(timestampMs), format, use24Hour, locale)

    fun formatDateTime(
        date: Date,
        format: DateFormatOption,
        use24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String {
        return "${formatDate(date, format, locale)}, ${formatTime(date, use24Hour, locale)}"
    }

    fun reformatTimeString(timeStr: String, use24Hour: Boolean): String {
        if (timeStr.isBlank()) return ""
        val trimmed = timeStr.trim()

        val match = FULL_TIME_REGEX.matchEntire(trimmed)
        if (match != null) {
            var hours = match.groupValues[1].toIntOrNull() ?: return trimmed
            val minutes = match.groupValues[2]
            val ampm = match.groupValues[3].uppercase(Locale.US)

            if (ampm.isNotEmpty()) {
                if (ampm == "PM" && hours < 12) hours += 12
                if (ampm == "AM" && hours == 12) hours = 0
            }

            return if (use24Hour) {
                "${hours.toString().padStart(2, '0')}:$minutes"
            } else {
                val h12 = if (hours % 12 == 0) 12 else hours % 12
                val period = if (hours >= 12) "PM" else "AM"
                "$h12:$minutes $period"
            }
        }

        val dayPrefixMatch = DAY_PREFIX_TIME_REGEX.matchEntire(trimmed)
        if (dayPrefixMatch != null) {
            val prefix = dayPrefixMatch.groupValues[1]
            val formatted = reformatTimeString(dayPrefixMatch.groupValues[2], use24Hour)
            return "$prefix $formatted"
        }

        return timeStr
    }

    fun parseMessageDate(msg: Message): Date {
        if (msg.dateTimestamp > 0L) {
            return Date(msg.dateTimestamp)
        }

        val cal = Calendar.getInstance()
        val label = msg.dateLabel.orEmpty()
        val timeStr = msg.timestamp

        val timeMatch = TIME_REGEX.find("$label $timeStr")
        if (timeMatch != null) {
            var hours = timeMatch.groupValues[1].toIntOrNull() ?: cal.get(Calendar.HOUR_OF_DAY)
            val minutes = timeMatch.groupValues[2].toIntOrNull() ?: cal.get(Calendar.MINUTE)
            val ampm = timeMatch.groupValues[3].uppercase(Locale.US)
            if (ampm == "PM" && hours < 12) hours += 12
            if (ampm == "AM" && hours == 12) hours = 0
            cal.set(Calendar.HOUR_OF_DAY, hours)
            cal.set(Calendar.MINUTE, minutes)
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        if (label.contains("today", ignoreCase = true)) {
            return cal.time
        }
        if (label.contains("yesterday", ignoreCase = true)) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
            return cal.time
        }

        val monthMatch = MONTH_DAY_REGEX.find(label)
        if (monthMatch != null) {
            val day = monthMatch.groupValues[1].toIntOrNull()
            val monthName = monthMatch.groupValues[2].lowercase(Locale.US)
            val prefix = monthName.take(3)
            val monthIdx = MONTH_NAMES.indexOfFirst {
                it.lowercase(Locale.US).startsWith(prefix)
            }
            if (day != null && monthIdx != -1) {
                cal.set(Calendar.MONTH, monthIdx)
                cal.set(Calendar.DAY_OF_MONTH, day)
                return cal.time
            }
        }

        return cal.time
    }

    fun formatMessageDateHeader(
        msg: Message,
        format: DateFormatOption,
        use24Hour: Boolean,
        locale: Locale = Locale.getDefault()
    ): String {
        val dateObj = parseMessageDate(msg)
        return formatDateTime(dateObj, format, use24Hour, locale)
    }

    fun getTimezoneOffsetString(timeZone: TimeZone = TimeZone.getDefault()): String {
        val offsetMillis = timeZone.getOffset(System.currentTimeMillis())
        val sign = if (offsetMillis >= 0) "+" else "-"
        val totalMinutes = abs(offsetMillis) / 60_000
        val hours = (totalMinutes / 60).toString().padStart(2, '0')
        val mins = (totalMinutes % 60).toString().padStart(2, '0')
        return "(GMT$sign$hours:$mins)"
    }
}
