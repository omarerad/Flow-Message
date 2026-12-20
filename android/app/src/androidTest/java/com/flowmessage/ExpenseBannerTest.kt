package com.flowmessage

import android.graphics.Bitmap
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.*
import com.flowmessage.data.model.HomeMessageFilter.Companion as Tabs
import java.time.temporal.WeekFields
import java.time.temporal.TemporalAdjusters
import com.flowmessage.data.repository.impl.DatedMovement
import com.flowmessage.data.repository.impl.InboxPage
import com.flowmessage.ui.screens.home.ExpenseState
import com.flowmessage.ui.screens.home.ExpenseSummary
import com.flowmessage.ui.theme.FlowMessagesTheme
import com.flowmessage.ui.theme.LocalFlowTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpenseBannerTest {
    @Test fun calculatedAmountsAreRemovedFromAccessibilityWhenMasked() {
        val inst = InstrumentationRegistry.getInstrumentation()
        var root: RootForTest? = null
        val context = inst.targetContext
        // Isolated deterministic test inputs. No writes to the SMS provider or the app's stores.
        val today = LocalDate.now()
        val start = if (today.dayOfMonth >= 8) today.withDayOfMonth(1) else today.minusMonths(1).withDayOfMonth(1)
        val state = ExpenseState().apply {
            if (start.month != today.month) period = HomeMessageFilter.MONTH
        }
        val messages = listOf(540, 1940, 2100, 4820, 2700, 5230, 3520, 4000).map { "Payment BDT $it successful" } +
            listOf("Salary credited BDT 42500 to account", "Account debited BDT 2450")
        val records = messages.mapIndexed { index, sms ->
            check(SmartInbox.classify(normalized(sms), false, false, false) == Tabs.TRANSACTIONS) { sms }
            DatedMovement(start.plusDays(index.coerceAtMost(7).toLong()),
                requireNotNull(FinancialParser.parse(normalized(sms))), "test", "msg_$index", index.toLong())
        }
        val page = InboxPage(HomeMessageFilter.TRANSACTIONS, movements = records)
        val masked = mutableStateOf(false)
        fun text(node: SemanticsNode): String = buildString {
            append(node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text })
            append(node.config.getOrNull(SemanticsProperties.ContentDescription))
            node.children.forEach { append(text(it)) }
        }
        fun awaitAmounts(hidden: Boolean) {
            val deadline = SystemClock.uptimeMillis() + 6000
            while (SystemClock.uptimeMillis() < deadline) {
                var labels = ""
                inst.runOnMainSync {
                    labels = root?.semanticsOwner?.unmergedRootSemanticsNode?.let(::text).orEmpty()
                }
                val digits = labels.filter(Char::isDigit)
                val amounts = listOf("24850", "42500", "27300")
                if (labels.contains(context.getString(R.string.inbox_total)) &&
                    if (hidden) "••••••" in labels && amounts.none { it in digits }
                    else amounts.all { it in digits }) return
                SystemClock.sleep(70)
            }
            throw AssertionError("Expense labels did not reach masked=$hidden")
        }
        fun clickContaining(label: String) {
            fun click(node: SemanticsNode): Boolean {
                if (node.children.any { click(it) }) return true
                val action = node.config.getOrNull(SemanticsActions.OnClick)?.action ?: return false
                return label in text(node) && action()
            }
            inst.runOnMainSync {
                check(click(requireNotNull(root).semanticsOwner.unmergedRootSemanticsNode)) { "Missing action for $label" }
            }
        }
        fun awaitLabels(vararg expected: String) {
            val deadline = SystemClock.uptimeMillis() + 6000
            var labels = emptyList<String>()
            fun collect(node: SemanticsNode): List<String> =
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    node.children.flatMap { collect(it) }
            while (SystemClock.uptimeMillis() < deadline) {
                inst.runOnMainSync { labels = collect(requireNotNull(root).semanticsOwner.unmergedRootSemanticsNode) }
                val values = labels.map { it.filter(Char::isDigit) }
                if (expected.all { it in labels || it in values }) return
                SystemClock.sleep(70)
            }
            throw AssertionError("Missing ${expected.toList()} in $labels")
        }
        val activity = inst.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        try {
            inst.runOnMainSync {
                activity.setContent {
                    root = LocalView.current as RootForTest
                    FlowMessagesTheme(AppSettings(themeMode = ThemeMode.DARK)) {
                        Box(Modifier.fillMaxSize().background(LocalFlowTheme.current.bg), contentAlignment = Alignment.Center) {
                            ExpenseSummary(page, state, masked.value, { masked.value = it })
                            ExpenseSummary(page, state, masked.value, { masked.value = it }, details = true)
                        }
                    }
                }
            }
            awaitAmounts(false)
            // Wait for the 360 ms draw reveal and the following frame before copying.
            SystemClock.sleep(450)
            val view = activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val copied = CountDownLatch(1)
            PixelCopy.request(activity.window, image, { result ->
                if (result == PixelCopy.SUCCESS) copied.countDown()
            }, Handler(Looper.getMainLooper()))
            assertTrue(copied.await(3, TimeUnit.SECONDS))
            File(context.cacheDir, "expense-banner-test.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            image.recycle()
            clickContaining(context.getString(R.string.inbox_total))
            awaitAmounts(true)
            clickContaining(context.getString(R.string.inbox_total))
            awaitAmounts(false)
            clickContaining(context.getString(R.string.inbox_income))
            awaitLabels(context.getString(R.string.inbox_estimate), context.getString(R.string.inbox_net),
                context.getString(R.string.inbox_fees), context.getString(R.string.inbox_refunds),
                context.getString(R.string.tab_transactions) + " · 10", "15200", "5230")
            inst.runOnMainSync { state.expanded = false }
            val locale = context.resources.configuration.locales[0]
            val week = today.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
            val periods = mapOf(
                Tabs.TODAY to today, Tabs.THIS_WEEK to week, Tabs.THIS_MONTH to today.withDayOfMonth(1),
                Tabs.MONTH to today.withDayOfMonth(1).minusMonths(1), Tabs.THIS_YEAR to today.withDayOfYear(1),
                Tabs.RANGE to start.plusDays(1)
            )
            for ((period, from) in periods) {
                val to = when (period) {
                    Tabs.MONTH -> today.withDayOfMonth(1).minusDays(1)
                    Tabs.RANGE -> start.plusDays(2)
                    else -> today
                }
                val selected = records.filter { it.day in from..to }
                inst.runOnMainSync {
                    if (period == Tabs.RANGE) state.custom = MessageDateRange(from, to)
                    state.period = period
                }
                awaitLabels(context.getString(period.labelRes),
                    selected.sumOf { it.movement.expense }.intValueExact().toString(),
                    selected.sumOf { it.movement.income }.intValueExact().toString(),
                    selected.sumOf { it.movement.out }.intValueExact().toString())
            }
        } finally {
            inst.runOnMainSync { activity.finish() }
        }
    }
}
