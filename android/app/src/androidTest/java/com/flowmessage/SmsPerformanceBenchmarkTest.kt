package com.flowmessage

import android.content.ContentProviderOperation
import android.content.ContentValues
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

@RunWith(AndroidJUnit4::class)
class SmsPerformanceBenchmarkTest {

    @Test
    fun benchmarkLoadConversationsAcrossScaleTiers(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val repo = (context as FlowMessageApp).smsRepository

        val resolver = context.contentResolver
        ensureSampleContacts(resolver, count = 150)

        val tiers = listOf(500, 2_000, 5_000, 10_000, 20_000)
        val results = StringBuilder()
        results.appendLine("=== BENCHMARK START ===")

        for (targetCount in tiers) {
            val currentCount = countSms(resolver)
            if (currentCount < targetCount) {
                seedSmsMessages(resolver, startIndex = currentCount, countToAdd = targetCount - currentCount)
            }
            val actualCount = countSms(resolver)

            System.gc()
            val runtime = Runtime.getRuntime()
            val memBeforeKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L

            var convCount = 0
            val elapsedMs = measureTimeMillis {
                val list = repo.loadConversations(forceRefresh = true)
                convCount = list.size
            }

            val memAfterKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024L
            val line = "TIER=$targetCount actualSms=$actualCount convs=$convCount loadMs=$elapsedMs heapDeltaKb=${memAfterKb - memBeforeKb} heapUsedKb=$memAfterKb"
            Log.i("SmsPerfBench", line)
            results.appendLine(line)
        }
        results.appendLine("=== BENCHMARK END ===")
        Log.i("SmsPerfBench", results.toString())
        Unit
    }

    @Test
    fun benchmarkConversationLoadSearchAndCache(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val repo = (context as FlowMessageApp).smsRepository
        val resolver = context.contentResolver
        val testAddr = "+15559990001"

        // Ensure conversations are loaded first
        val allConvs = repo.loadConversations(forceRefresh = true)

        // 1. Conversation load at 500, 1000, 5000 messages in a single thread
        val threadTiers = listOf(500, 1_000, 5_000)
        for (target in threadTiers) {
            val current = countSmsForAddress(resolver, testAddr)
            if (current < target) {
                seedSmsForAddress(resolver, testAddr, startIndex = current, countToAdd = target - current)
            }
            val tid = findThreadIdForAddress(resolver, testAddr) ?: testAddr
            var msgCount = 0
            val elapsedMs = measureTimeMillis {
                val msgs = repo.getMessagesForThread(tid, forceRefresh = true)
                msgCount = msgs.size
            }
            Log.i("SmsRuntimeBench", "CONV_LOAD target=$target actual=$msgCount loadMs=$elapsedMs threadId=$tid")
        }

        // 2. Search across loaded conversations & inside 5,000-message thread
        val convsForSearch = repo.loadConversations(forceRefresh = true)
        val convSearchMs = measureTimeMillis {
            val q = "Benchmark"
            val matched = convsForSearch.filter {
                it.title.contains(q, ignoreCase = true) ||
                    (it.phoneNumber?.contains(q, ignoreCase = true) == true) ||
                    it.lastMessage.contains(q, ignoreCase = true)
            }
            Log.i("SmsRuntimeBench", "SEARCH_CONVS query=$q matched=${matched.size}/${convsForSearch.size}")
        }
        val tid5k = findThreadIdForAddress(resolver, testAddr) ?: testAddr
        val msgs5k = repo.getMessagesForThread(tid5k, forceRefresh = false)
        val msgSearchMs = measureTimeMillis {
            val q = "#4999"
            val matched = msgs5k.filter { it.text.contains(q, ignoreCase = true) }
            Log.i("SmsRuntimeBench", "SEARCH_5K_THREAD query=$q matched=${matched.size}/${msgs5k.size}")
        }
        Log.i("SmsRuntimeBench", "SEARCH_TIMINGS convSearchMs=$convSearchMs msg5kSearchMs=$msgSearchMs")

        // 3. Cache correctness: incoming SMS, unread count, markConversationRead
        val markerBody = "CacheVerify_${System.currentTimeMillis()}"
        val insertedUri = resolver.insert(
            Uri.parse("content://sms"),
            ContentValues().apply {
                put("address", testAddr)
                put("body", markerBody)
                put("date", System.currentTimeMillis() + 10_000L)
                put("read", 0)
                put("type", 1)
                put("seen", 1)
            }
        )
        val refreshedConvs = repo.loadConversations(forceRefresh = true)
        val updatedConv = refreshedConvs.firstOrNull { it.id == tid5k || it.phoneNumber == testAddr }
        val previewOk = updatedConv?.lastMessage == markerBody
        val unreadBefore = updatedConv?.unreadCount ?: -1
        if (updatedConv != null) {
            repo.markConversationRead(updatedConv.id)
        }
        val afterReadConv = repo.getCachedConversation(updatedConv?.id ?: tid5k)
        val unreadAfter = afterReadConv?.unreadCount ?: -1
        Log.i(
            "SmsRuntimeBench",
            "CACHE_CORRECTNESS inserted=${insertedUri != null} previewOk=$previewOk unreadBefore=$unreadBefore unreadAfter=$unreadAfter"
        )
        Unit
    }

    private fun countSmsForAddress(resolver: android.content.ContentResolver, addr: String): Int {
        resolver.query(Uri.parse("content://sms"), arrayOf("_id"), "address = ?", arrayOf(addr), null)?.use {
            return it.count
        }
        return 0
    }

    private fun findThreadIdForAddress(resolver: android.content.ContentResolver, addr: String): String? {
        resolver.query(Uri.parse("content://sms"), arrayOf("thread_id"), "address = ?", arrayOf(addr), "date DESC")?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun seedSmsForAddress(
        resolver: android.content.ContentResolver,
        addr: String,
        startIndex: Int,
        countToAdd: Int
    ) {
        val smsUri = Uri.parse("content://sms")
        val batchSize = 500
        val now = System.currentTimeMillis()
        var inserted = 0
        while (inserted < countToAdd) {
            val chunk = minOf(batchSize, countToAdd - inserted)
            val values = Array(chunk) { offset ->
                val idx = startIndex + inserted + offset
                ContentValues().apply {
                    put("address", addr)
                    put("body", "Thread stress message #$idx for runtime pagination and search benchmark.")
                    put("date", now - ((10_000L - idx) * 1_000L))
                    put("read", 1)
                    put("type", if (idx % 2 == 0) 1 else 2)
                    put("seen", 1)
                }
            }
            resolver.bulkInsert(smsUri, values)
            inserted += chunk
        }
    }

    private fun countSms(resolver: android.content.ContentResolver): Int {
        resolver.query(Uri.parse("content://sms"), arrayOf("_id"), null, null, null)?.use {
            return it.count
        }
        return 0
    }

    private fun ensureSampleContacts(resolver: android.content.ContentResolver, count: Int) {
        val existing = resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            null,
            null,
            null
        )?.use { it.count } ?: 0
        if (existing >= count) return

        for (i in existing until count) {
            val number = String.format("+1555010%04d", i)
            val ops = arrayListOf(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, "Benchmark Contact $i")
                    .build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                    .build()
            )
            runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops) }
        }
    }

    private fun seedSmsMessages(resolver: android.content.ContentResolver, startIndex: Int, countToAdd: Int) {
        val smsUri = Uri.parse("content://sms")
        val batchSize = 500
        val now = System.currentTimeMillis()
        var inserted = 0
        val threadPoolSize = 200

        while (inserted < countToAdd) {
            val chunk = minOf(batchSize, countToAdd - inserted)
            val values = Array(chunk) { offset ->
                val idx = startIndex + inserted + offset
                val threadNum = idx % threadPoolSize
                val addr = String.format("+1555010%04d", threadNum)
                ContentValues().apply {
                    put("address", addr)
                    put("body", "Benchmark SMS message #$idx for thread $threadNum with sample preview text.")
                    put("date", now - (idx.toLong() * 60_000L))
                    put("read", if (idx % 17 == 0) 0 else 1)
                    put("type", if (idx % 3 == 0) 2 else 1)
                    put("seen", 1)
                }
            }
            resolver.bulkInsert(smsUri, values)
            inserted += chunk
        }
    }
}
