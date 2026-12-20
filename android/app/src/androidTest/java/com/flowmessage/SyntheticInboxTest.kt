package com.flowmessage

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.model.*
import com.flowmessage.data.model.HomeMessageFilter.Companion as Tabs
import com.flowmessage.data.repository.impl.InboxReader
import com.flowmessage.data.repository.impl.MmsProviderRepository
import com.flowmessage.system.OtpExtractor
import com.flowmessage.system.PrivacyState
import com.flowmessage.ui.screens.chat.ChatDrafts
import com.flowmessage.ui.screens.home.HomeCalendar
import com.flowmessage.ui.screens.home.HomeTabResults
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Entirely local. No writes to Telephony, app preferences, contacts or the production index. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29) // ContentResolver.wrap
class SyntheticInboxTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2025, 3, 19)
    private val days = listOf(
        "2025-03-19", "2025-03-18", "2025-03-16", "2025-03-13", "2025-03-05",
        "2025-03-01", "2025-02-28", "2025-01-01", "2024-12-19", "2024-09-19",
        "2024-01-01", "2025-03-19", "2023-12-31"
    ).map(LocalDate::parse)

    internal data class Sample(val cohort: HomeMessageFilter, val thread: Conversation, val type: Int, val sub: Int?)

    internal fun samples(): List<Sample> {
        val templates = linkedMapOf(
            Tabs.PERSONAL to listOf("Hey, can you call me at #?", "Are you free for lunch at #?", "Hi, can you pick up # boxes?", "Bro, can you meet me at #?"),
            Tabs.TRANSACTIONS to listOf("Payment Tk # to ABC Store successful", "You received Tk #. TrxID ABC#", "Your account was debited BDT # successfully", "Payment of Tk # received successfully"),
            Tabs.OTP to listOf("Your OTP is @", "Your verification code is @", "Use @ as your login OTP", "Your OTP for payment of Tk # is @"),
            Tabs.PROMOTIONS to listOf("Get #% cashback on purchases today", "Limited time offer: save Tk #", "Enjoy a #% discount", "Sale ends Friday. Save #% today"),
            Tabs.ORDERS to listOf("Order # shipped", "Your parcel # is out for delivery", "Package # delivered", "Shipment # shipped today"),
            Tabs.BILLS to listOf("Electricity bill of Tk # due tomorrow", "Invoice # is overdue", "Amount due: Tk #", "Pay before Friday to avoid a Tk # fee"),
            Tabs.TRAVEL to listOf("Flight BG# is confirmed", "Train ticket # confirmed", "Hotel booking # confirmed", "Boarding gate # is open"),
            Tabs.TELECOM to listOf("Recharge successful. Your balance is Tk #", "Your #GB package expires tomorrow", "Mobile data remaining: # MB", "Airtime balance: Tk #"),
            Tabs.SECURITY to listOf("New login detected on device #", "Suspicious sign-in from browser #", "New device # added", "Password change detected for profile #"),
            Tabs.APPOINTMENTS to listOf("Clinic appointment # confirmed", "Doctor visit # scheduled", "Consultation # confirmed", "Appointment scheduled for room #"),
            Tabs.UPDATES to listOf("Service # unavailable", "System # maintenance tonight", "Subscription # activated", "Server # updated"),
            Tabs.DRAFTS to listOf("Unsent note #"),
            Tabs.FAILED to listOf("Pending dispatch #")
        )
        return templates.entries.flatMapIndexed { group, (category, variants) ->
            List(40) { i ->
                val id = group * 40 + i + 1
                val body = variants[i % variants.size].replace("#", (i + 1).toString()).replace("@", (731200 + i).toString())
                val thread = Conversation(
                    id = id.toString(), title = "Fixture $id",
                    phoneNumber = if (category == Tabs.PERSONAL) "+120255501${i.toString().padStart(2, '0')}" else "TEST$id",
                    lastMessage = body, lastMessageTimestamp = days[group].atStartOfDay(zone).toInstant().toEpochMilli() + i * 1000L,
                    hasSavedContact = category == Tabs.PERSONAL, isGroup = category == Tabs.TRAVEL,
                    isPinned = category == Tabs.ORDERS, isFavorite = category == Tabs.APPOINTMENTS,
                    unreadCount = if (category == Tabs.BILLS) 1 else 0
                )
                Sample(category, thread, when (category) { Tabs.DRAFTS -> 3; Tabs.FAILED -> 5; else -> 1 },
                    when (category) { Tabs.TELECOM -> 41; Tabs.SECURITY -> 87; else -> null })
            }
        }
    }

    private class Messages(private val samples: List<Sample>) : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri = error("Read only")
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = error("Read only")
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = error("Read only")
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                           selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
            val cursor = MatrixCursor(requireNotNull(projection))
            if (uri.authority == "mms") return cursor
            check(uri.authority == "sms")
            if (selection != null) throw IllegalArgumentException("Exercise the provider fallback")
            samples.sortedByDescending { it.thread.lastMessageTimestamp }.forEach { sample ->
                val t = sample.thread
                cursor.addRow(arrayOf<Any?>(t.id, t.id, t.lastMessageTimestamp, sample.sub,
                    if (t.unreadCount > 0) 0 else 1, sample.type, t.lastMessage, t.phoneNumber))
            }
            return cursor
        }
    }

    @Test fun mixedInbox() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val samples = samples()
        val provider = Messages(samples).apply { attachInfo(app, ProviderInfo().apply { authority = "sms;mms" }) }
        val resolver = ContentResolver.wrap(provider)
        val context = object : ContextWrapper(app) {
            override fun getContentResolver() = resolver
        }
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        try {
            val reader = InboxReader(context, db, MmsProviderRepository(context), ChatDrafts())
            val threads = samples.map { it.thread }
            val fixed = HomeTabResults(threads, HomeCalendar(today, zone, Locale.US))
            val rules = listOf(
                InboxRule("sim_a", "SIM 1", subscription = 41),
                InboxRule("sim_b", "SIM 2", subscription = 87),
                InboxRule("keywords", "Custom keywords", include = "service, system, subscription, server", exclude = "login"),
                InboxRule("sender", "Custom sender", senders = samples.filter { it.cohort == Tabs.BILLS }.joinToString { it.thread.phoneNumber!! }),
                InboxRule("both", "Custom match all", include = "recharge, gb, mobile data, airtime", subscription = 41, all = true)
            )
            val settings = AppSettings(inboxRules = rules, expenseSummary = true,
                inboxStart = days[6].toEpochDay(), inboxEnd = days[5].toEpochDay())
            val errors = mutableListOf<String>()
            val report = StringBuilder("\n")
            fun verify(label: String, rows: List<Conversation>, expected: List<Sample>) {
                val wanted = expected.map { it.thread.id }.toSet()
                val actual = rows.map { it.id }.toSet()
                val missing = wanted - actual
                val extra = actual - wanted
                val duplicates = rows.size - actual.size
                report.appendLine("$label expected=${wanted.size} actual=${rows.size} missing=${missing.size} extra=${extra.size} duplicates=$duplicates")
                if (wanted.size < 40 || missing.isNotEmpty() || extra.isNotEmpty() || duplicates != 0) {
                    errors += "$label missing=${missing.take(6)} extra=${extra.take(6)} duplicates=$duplicates"
                }
            }
            suspend fun read(tab: HomeMessageFilter) = reader.read(tab, threads, settings, PrivacyState(ready = true),
                today, zone, Locale.US, null).last()
            fun group(category: HomeMessageFilter) = samples.filter { it.cohort == category }
            verify("all", fixed.forTab(Tabs.ALL), samples)
            verify("unread", fixed.forTab(Tabs.UNREAD), group(Tabs.BILLS))
            for (tab in Tabs.smart) {
                val page = read(tab)
                verify(tab.id, page.rows, group(tab))
                if (tab == Tabs.TRANSACTIONS) {
                    val amounts = totals(page.movements, "BDT", days[1], days[1])
                    report.appendLine("BDT records=${amounts.records.size} expenses=${amounts.spending} income=${amounts.income} out=${amounts.out} incoming=${amounts.incoming}")
                    // Every fourth amount is a purchase (1,5,...,37) or debit (3,7,...,39).
                    // The two receipt groups are incoming, but neither represents salary.
                    if (amounts.records.size != 40 || page.unrecognized.isNotEmpty() ||
                        amounts.spending.intValueExact() != 190 || amounts.income.signum() != 0 ||
                        amounts.out.intValueExact() != 400 || amounts.incoming.intValueExact() != 420
                    ) errors += "Unexpected transaction totals"
                }
            }
            // A user can assign a message without a currency token to Transactions.
            val manual = group(Tabs.UPDATES).first()
            val key = "msg_${manual.thread.id}:${manual.thread.lastMessageTimestamp}"
            val overridden = reader.read(Tabs.TRANSACTIONS, threads,
                settings.copy(inboxOverrides = mapOf(key to Tabs.TRANSACTIONS.id)), PrivacyState(ready = true),
                today, zone, Locale.US, null).last()
            check(overridden.rows.any { it.id == manual.thread.id } && overridden.movements.size == 40)
            val otp = samples.filter { sample ->
                val body = sample.thread.lastMessage
                sample.type == 1 && OtpExtractor.categoryHints.any { body.contains(it, true) } &&
                    (OtpExtractor.classifyForCategory(body).isOtp || SmartInbox.paymentOtp(body) != null)
            }
            verify("otp-inbox", otp.map { it.thread }, group(Tabs.OTP))
            val chats = mapOf(
                Tabs.FAVOURITES to group(Tabs.APPOINTMENTS), Tabs.CONTACTS to group(Tabs.PERSONAL),
                Tabs.UNKNOWN to samples.filter { it.cohort != Tabs.PERSONAL }, Tabs.GROUPS to group(Tabs.TRAVEL),
                Tabs.DRAFTS to group(Tabs.DRAFTS), Tabs.UNANSWERED to group(Tabs.PERSONAL),
                Tabs.FAILED to group(Tabs.FAILED), Tabs.PINNED to group(Tabs.ORDERS)
            )
            for ((tab, expected) in chats) verify(tab.id, read(tab).rows, expected)
            // Independent expected cohorts for a Wednesday, US week starting Sunday.
            val dates = mapOf(
                Tabs.TODAY to 0..0, Tabs.YESTERDAY to 1..1, Tabs.THIS_WEEK to 0..2, Tabs.WEEK to 0..3,
                Tabs.LAST_15_DAYS to 0..4, Tabs.THIS_MONTH to 0..5, Tabs.MONTH to 6..6,
                Tabs.LAST_3_MONTHS to 0..8, Tabs.LAST_6_MONTHS to 0..9, Tabs.THIS_YEAR to 0..7,
                Tabs.YEAR to 8..10, Tabs.RANGE to 5..6
            )
            for ((tab, groups) in dates) verify(tab.id, read(tab).rows, samples.filterIndexed { i, _ -> i / 40 in groups })
            val expectedRules = listOf(Tabs.TELECOM, Tabs.SECURITY, Tabs.UPDATES, Tabs.BILLS, Tabs.TELECOM)
            for ((rule, expected) in rules.zip(expectedRules)) verify(rule.name, read(rule.tab).rows, group(expected))
            instrumentation.sendStatus(2, Bundle().apply { putString("stream", report.toString()) })
            assertTrue(errors.joinToString("\n"), errors.isEmpty())
        } finally {
            db.close()
        }
    }
}
