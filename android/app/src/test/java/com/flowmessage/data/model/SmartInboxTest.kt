package com.flowmessage.data.model

import com.flowmessage.data.repository.impl.DatedMovement
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SmartInboxTest {
    private fun detect(text: String) = SmartInbox.classify(normalized(text), false, false, true)?.id

    @Test fun currencyScreenRetainsUnicodeAndAsciiCandidates() {
        for (unit in listOf("Tk", "BDT", "uSd", "৳", "$", "€", "টাকা", "ＢＤＴ", "B\u200bDT")) {
            val body = "Payment $unit 500 successful"
            assertEquals(body, "transactions", detect(body))
            assertTrue(body, SmartInbox.couldContainCurrency(body))
        }
        assertFalse(SmartInbox.couldContainCurrency("Your parcel 150 is out for delivery"))
    }

    @Test fun categories() {
        val cases = mapOf(
            "Your OTP for payment of Tk 500 is 482910" to "otp",
            "Get 20% cashback on purchases above Tk 500" to "promotions",
            "You received Tk 500. TrxID ABC123" to "transactions",
            "Your electricity bill of Tk 500 is due tomorrow" to "bills",
            "Payment of Tk 500 received successfully" to "transactions",
            "Your flight BG305 is confirmed. Fare Tk 5000" to "travel",
            "Your order of Tk 500 has been shipped" to "orders",
            "Recharge successful. Your balance is Tk 500" to "telecom",
            "Your 10GB package expires tomorrow" to "telecom",
            "New login detected from a Windows device" to "security",
            "Your appointment with Dr. Ahmed is confirmed" to "appointments",
            "Bro can you send me 500 tomorrow?" to "personal",
            "Your payment of Tk 500 failed" to "transactions",
            "Service unavailable due to maintenance" to "updates"
        )
        val errors = cases.filter { detect(it.key) != it.value }
        assertTrue(errors.toString(), errors.isEmpty())
        assertNull(detect("500 04/04/26"))
    }

    private fun event(text: String) = FinancialParser.parse(normalized(text))
    @Test fun exactMoney() {
        val receipt = event("You have received Tk 1,500.00 from 017XXXXXXXX. Fee Tk 0.00. Balance Tk 8,450.00. TrxID AB123XYZ.")!!
        assertEquals("1500.00", receipt.amount.toPlainString())
        assertEquals(0, receipt.income.signum())
        assertEquals(0, receipt.expense.signum())
        assertEquals("500.00", event("Payment Tk 500.00 to ABC Store successful. Your current balance is Tk 12,450.00.")!!.expense.toPlainString())
        assertEquals("1250.00", event("Your credit card ending in 4582 has been charged BDT 1,250.00 at ABC Restaurant. Available credit BDT 48,750.00.")!!.expense.toPlainString())
        assertEquals("18.50", event("Cash Out Tk 1,000 successful. Fee Tk 18.50. Balance Tk 3,200.")!!.expense.toPlainString())
        for (raw in listOf("1,250.00","1.250,00","1 250,00","১,২৫০.০০")) {
            assertEquals("1250.00", event("Paid BDT $raw")!!.expense.toPlainString())
        }
        for (raw in listOf("Payment unsuccessful", "Payment declined", "OTP for payment", "Bill due", "Payment pending")) {
            assertNull(event("$raw Tk 999"))
        }
    }

    @Test fun referencesAndCurrency() {
        val day = LocalDate.of(2024, 2, 29)
        val records = listOf("Paid BDT 500 Ref ABC123","Paid BDT 500 Ref ABC123",
            "Refunded BDT 200 Ref ABC123","Paid USD 20","Paid BDT 500","Paid BDT 500")
            .mapIndexed { i, text -> DatedMovement(day, event(text)!!, "thread", i.toString(), i.toLong()) }
        val summary = totals(records, "BDT", day, day)
        assertEquals(1300, summary.spending.intValueExact())
        assertEquals(4, summary.records.size)
        assertEquals(20, totals(records, "USD", day, day).spending.intValueExact())
    }

    @Test fun literalRules() {
        val r = InboxRule("id", "銀行", "ABC, +123456789", ".* , paid", "offer", true, 4)
        val match = RuleMatcher(r)
        assertTrue(match.matches("abc","paid",4))
        assertFalse(match.matches("abc","unrelated",4))
        assertFalse(match.matches("abc","paid offer",4))
        assertFalse(match.matches("abc","paid",3))
        assertTrue(RuleMatcher(r.copy(all = false)).matches("other","paid",4))
        assertEquals("12 34", normalized("１２  ৩৪"))
    }

    @Test fun settingsRoundTrip() {
        val rule = InboxRule("id", "Bank", include = "paid")
        val settings = AppSettings(inboxRules = listOf(rule), enabledHomeDateTabs = setOf("id"), defaultHomeTab = rule.tab)
        val copy = Json.decodeFromString(AppSettings.serializer(), Json.encodeToString(AppSettings.serializer(), settings))
        assertEquals(rule.tab, copy.resolvedDefaultHomeTab)
        assertEquals(HomeMessageFilter.TODAY, Json.decodeFromString(HomeFilterSerializer, "\"today\""))
        val range = HomeMessageFilter.WEEK.bounds(LocalDate.of(2024,3,11), ZoneId.of("America/New_York"), Locale.US)!!
        assertEquals(167L, (range.endExclusiveMillis - range.startMillis) / 3600000)
    }

    @Test fun regionalMoney() {
        assertEquals("1250.00", event("Paid AED ١٬٢٥٠٫٠٠")!!.amount.toPlainString())
        assertEquals("125000.00", event("Paid INR 1,25,000.00")!!.amount.toPlainString())
        assertNull(event("Paid $500"))
        assertEquals("transactions", detect("আপনি ৳৫০০ পেয়েছেন।"))
        assertEquals("transactions", detect("আপনার অ্যাকাউন্ট থেকে ১,২৫০ টাকা কেটে নেওয়া হয়েছে।"))
        assertEquals("transactions", detect("Your payment of Tk 500 সফল হয়েছে।"))
        assertEquals("transactions", detect("Apni Tk 500 peyechhen."))
        assertEquals("promotions", detect("Get a cashback of Tk 200 when you spend Tk 1,000."))
    }

    @Test fun correctionAndExclusion() {
        val day = LocalDate.of(2024, 3, 1)
        val original = DatedMovement(day, event("Paid USD 500 Ref ABC123")!!, "thread", "msg_1", 1)
        val edit = ExpenseEdit("125.25", "EUR", "expense")
        val settings = AppSettings(expenseEdits = mapOf(original.editKey to edit))
        val restored = Json.decodeFromString(AppSettings.serializer(), Json.encodeToString(AppSettings.serializer(), settings))
        val amended = original.copy(movement = restored.expenseEdits.getValue(original.editKey).applyTo(original.movement))
        assertEquals("125.25", totals(listOf(amended), "EUR", day, day).spending.toPlainString())
        assertEquals(0, totals(listOf(amended.copy(excluded = true)), "EUR", day, day).spending.signum())
        assertEquals(0, edit.copy(kind = "internal").applyTo(original.movement).expense.signum())
        assertEquals(0, totals(listOf(amended), "EUR", day.minusDays(1), day.minusDays(1)).spending.signum())
        val repeated = original.copy(movement = edit.copy(separate = true).applyTo(original.movement))
        assertEquals("250.50", totals(listOf(amended, repeated), "EUR", day, day).spending.toPlainString())
    }

    @Test fun benchmark() {
        val start = System.nanoTime()
        repeat(10000) { detect("Your order $it has been shipped") }
        println("Smart Inbox 10000 messages: " + (System.nanoTime() - start) / 1000000 + " ms")
    }
}
