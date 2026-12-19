package com.flowmessage.ui.screens.chat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.icu.text.DateTimePatternGenerator
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.TimeZone
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.flowmessage.R
import com.flowmessage.data.model.Message
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter
import java.util.Date
import java.util.Locale

internal fun messageMillis(message: Message): Long =
    if (message.dateTimestamp > 0) message.dateTimestamp else DateFormatter.parseMessageDate(message).time

// Screen-local formatters, confined to the Compose UI thread.
internal class ChatCalendar(
    private val locale: Locale,
    private val use24Hour: Boolean,
    private val zone: TimeZone = TimeZone.getDefault(),
    now: Long = System.currentTimeMillis()
) {
    private val calendar = Calendar.getInstance(zone, locale)
    private fun year(ms: Long): Int {
        calendar.timeInMillis = ms
        return calendar.get(Calendar.EXTENDED_YEAR)
    }
    private val currentYear = year(now)
    val today = day(now)
    fun isCurrent(): Boolean =
        zone == TimeZone.getDefault() && today == day(System.currentTimeMillis())
    // Convert each instant with its own offset, including days with DST transitions.
    fun day(ms: Long) = Math.floorDiv(ms + zone.getOffset(ms), 86_400_000L)

    private val patterns by lazy { DateTimePatternGenerator.getInstance(locale) }
    private fun formatter(skeleton: String) =
        SimpleDateFormat(patterns.getBestPattern(skeleton), locale).apply { timeZone = zone }
    private val shortDate by lazy { formatter("MMMMd") }
    private val fullDate by lazy { formatter("yMMMMd") }
    private val clock by lazy { formatter(if (use24Hour) "Hm" else "hm") }

    fun time(ms: Long): String = clock.format(Date(ms))
    fun date(ms: Long): String =
        (if (year(ms) == currentYear) shortDate else fullDate).format(Date(ms))
}

@Composable
internal fun rememberChatCalendar(use24Hour: Boolean): ChatCalendar {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var revision by remember { mutableIntStateOf(0) }
    val calendar = remember(locale, use24Hour, revision) { ChatCalendar(locale, use24Hour) }
    // Navigation resumes the entry at the end of its animation. Keep the
    // formatters and visible timestamps when the local day hasn't changed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!calendar.isCurrent()) revision++
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { revision++ }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return calendar
}

@Composable
internal fun ChatDateSeparator(calendar: ChatCalendar, day: Long, millis: Long) {
    val label = when (day) {
        calendar.today -> stringResource(R.string.home_today)
        calendar.today - 1 -> stringResource(R.string.home_yesterday)
        else -> remember(calendar, day) { calendar.date(millis) }
    }
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
        color = LocalFlowTheme.current.textSecondary,
        fontSize = scaledSp(12f),
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
}
