package com.flowmessage

import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Telephony
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.*
import com.flowmessage.data.model.HomeMessageFilter.Companion as Tabs
import com.flowmessage.ui.screens.home.HomeViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicitly opt in on an emulator. Inserts local records only. Never sends messages. */
@RunWith(AndroidJUnit4::class)
class EmulatorInboxDemo {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app get() = inst.targetContext.applicationContext as FlowMessageApp
    private fun requireDemo(action: String) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("flowDemo") == action)
        check(Build.MODEL.startsWith("sdk_gphone") && Build.SUPPORTED_ABIS.contains("x86_64"))
        check(app.smsRepository.isDefaultSmsAppSync())
    }

    private fun report(message: String) {
        inst.sendStatus(2, Bundle().apply { putString("stream", "\n$message\n") })
    }

    private fun financial(i: Int): String = when (i % 8) {
        0 -> "Salary credited BDT ${42500 + i * 100} to account"
        1 -> "Payment BDT ${540 + i * 21} successful at Green Market"
        2 -> "Account debited BDT ${2450 + i * 11}"
        3 -> "Payment BDT ${810 + i * 46} successful at Pharmacy"
        4 -> "Cash out Tk ${1000 + i * 100} successful. Fee Tk 18.50"
        5 -> "Payment BDT ${1320 + i * 12} successful at Bookshop"
        6 -> "You received Tk ${870 + i * 12}. TrxID FLOWIN$i"
        else -> "Payment BDT ${390 + i * 53} successful at Cafe"
    }

    @Test fun populate() = runBlocking {
        requireDemo("seed")
        val resolver = app.contentResolver
        val repo = app.smsRepository
        val sms = Telephony.Sms.CONTENT_URI
        val existing = mutableSetOf<String>()
        requireNotNull(resolver.query(sms, arrayOf("address", "body"), "address LIKE ?", arrayOf("+447700900%"), null)).use {
            while (it.moveToNext()) {
                check(it.getString(1).orEmpty().contains("[Flow Demo]")) { "Reserved demo address already in use" }
                existing += it.getString(0)
            }
        }
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val sims = repo.getSimCards().filter { it.subId >= 0 }
        val primary = sims.firstOrNull()?.subId ?: 1
        val secondary = sims.getOrNull(1)?.subId ?: primary
        val days = listOf(0L,1,2,4,6,9,14,17,25,37,64,115,170,245,370,410)
        val samples = SyntheticInboxTest().samples()
        var inserted = 0
        for ((n, item) in samples.withIndex()) {
            val number = "+447700900${100 + n}"
            if (number in existing) continue
            val i = n % 40
            val recipients = if (item.thread.isGroup) setOf(number, "+447700900${700 + i}") else setOf(number)
            val thread = Telephony.Threads.getOrCreateThreadId(app, recipients)
            val offset = if (item.cohort == Tabs.TRANSACTIONS) {
                listOf(0L,0,0,1,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,
                    17,18,19,23,25,28,31,34,37,45,60,90,115,155,190,265,320,370,390,410)[i]
            } else days[i % days.size]
            val time = if (offset == 0L) now - (n + 1) * 1000L
                else today.minusDays(offset).atTime(9 + i % 12, n % 60).atZone(zone).toInstant().toEpochMilli()
            val body = if (item.cohort == Tabs.TRANSACTIONS) financial(i) else item.thread.lastMessage
            fun insert(type: Int, text: String, timestamp: Long) {
                val values = ContentValues().apply {
                    put("thread_id", thread)
                    put("address", number)
                    put("date", timestamp)
                    put("type", type)
                    put("read", if (item.thread.unreadCount > 0) 0 else 1)
                    put("seen", 1)
                    put("sub_id", if (n % 2 == 0) primary else secondary)
                    put("body", "$text [Flow Demo]" + if (n % 2 == 1 && secondary == primary) " [Line B]" else "")
                }
                requireNotNull(resolver.insert(sms, values)) { "Provider rejected demo $n, type=$type" }
                inserted++
            }
            // Android excludes draft-only threads from its conversation summaries.
            if (item.type == 3) insert(1, "Earlier message", time - 60000)
            insert(item.type, body, time)
            if (item.thread.isPinned) repo.setPinned(thread.toString(), true)
            if (item.thread.isFavorite) repo.setFavorite(thread.toString(), true)
        }
        val rules = listOf(
            InboxRule("sim_slot_0", "SIM 1"), InboxRule("sim_slot_1", "SIM 2"),
            InboxRule("flow_demo", "Flow Demo", include = "[Flow Demo]"),
            InboxRule("flow_demo_bank", "Demo bank", include = "green market,pharmacy,bookshop,cafe")
        ) + if (sims.size < 2) listOf(InboxRule("flow_demo_sub", "Demo SIM 2", include = "[Line B]")) else emptyList()
        app.settingsRepository.updateSettings { current ->
            val merged = (current.inboxRules + rules).distinctBy { it.id }
            val range = current.inboxStart ?: today.minusDays(30).toEpochDay()
            current.copy(inboxRules = merged, expenseSummary = true,
                inboxStart = range, inboxEnd = if (current.inboxStart == null) today.toEpochDay() else current.inboxEnd)
                .withOptionalHomeTabs((current.homeTabs + Tabs.optionalTabs + rules.map { it.tab }).toSet())
        }
        val threads = repo.loadConversations(forceRefresh = true)
        report("Added $inserted rows. Threads=${threads.size} groups=${threads.count { it.isGroup }} contacts=${threads.count { it.hasSavedContact }} favourites=${threads.count { it.isFavorite }} pinned=${threads.count { it.isPinned }}")
    }

    @Test fun timeTab() = runBlocking {
        val verify = InstrumentationRegistry.getArguments().getString("flowDemo") == "verify"
        requireDemo(if (verify) "verify" else "measure")
        val activity = inst.startActivitySync(Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        try {
            lateinit var vm: HomeViewModel
            inst.runOnMainSync { vm = ViewModelProvider(activity)[HomeViewModel::class.java] }
            withTimeout(180000) {
                vm.uiState.first { it.isReady && it.totalConversationCount >= 500 && it.settings.expenseSummary }
                if (verify) {
                    val tabs = vm.uiState.value.tabs
                    for (tab in tabs.filterNot { it == Tabs.ALL || it == Tabs.UNREAD }) {
                        inst.runOnMainSync { vm.setFilter(tab) }
                        if (tab == Tabs.OTP) {
                            val state = vm.uiState.first { it.activeFilter == tab && it.otpReady }
                            report("otp: ${state.otpItems.size}")
                        } else {
                            val page = vm.uiState.first { it.inbox?.tab == tab && !it.inbox.loading }.inbox!!
                            report("${tab.id}: ${page.rows.size} failed=${page.failed}")
                            if (tab == Tabs.TRANSACTIONS) {
                                val today = LocalDate.now()
                                for (period in listOf(Tabs.TODAY, Tabs.THIS_WEEK, Tabs.THIS_MONTH, Tabs.MONTH, Tabs.THIS_YEAR)) {
                                    val zone = ZoneId.systemDefault()
                                    val bounds = period.bounds(today, zone, java.util.Locale.getDefault())!!
                                    fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
                                    val t = totals(page.movements, "BDT", day(bounds.startMillis), day(bounds.endExclusiveMillis - 1))
                                    report("${period.id} expenses=${t.spending} income=${t.income} out=${t.out}")
                                }
                            }
                        }
                    }
                    return@withTimeout
                }
                repeat(4) { trial ->
                    inst.runOnMainSync { vm.setFilter(Tabs.ALL) }
                    vm.uiState.first { it.activeFilter == Tabs.ALL && it.inbox == null }
                    val requested = SystemClock.elapsedRealtime()
                    var dispatched = 0L
                    inst.runOnMainSync {
                        dispatched = SystemClock.elapsedRealtime()
                        vm.setFilter(Tabs.TRANSACTIONS)
                    }
                    val page = vm.uiState.first { it.inbox?.tab == Tabs.TRANSACTIONS && !it.inbox.loading }.inbox!!
                    val elapsed = SystemClock.elapsedRealtime() - dispatched
                    report("Trial $trial ready in $elapsed ms after dispatch, main queue=${dispatched-requested} ms, rows=${page.rows.size} movements=${page.movements.size} unrecognized=${page.unrecognized}")
                    check(!page.failed && page.rows.size >= 40 && page.movements.size >= 40)
                }
            }
        } finally {
            inst.runOnMainSync { activity.finish() }
        }
    }
}
