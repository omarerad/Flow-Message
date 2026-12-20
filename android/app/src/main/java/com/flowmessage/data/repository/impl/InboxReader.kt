package com.flowmessage.data.repository.impl

import android.content.Context
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.flowmessage.data.local.*
import com.flowmessage.data.model.*
import com.flowmessage.data.model.HomeMessageFilter.Companion as Tabs
import com.flowmessage.system.PrivacyState
import com.flowmessage.ui.screens.chat.ChatDrafts
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import com.flowmessage.data.repository.SmsRepository

internal suspend fun SmsRepository.inboxSenders(privacy: PrivacyState): List<DeviceContact> {
    if (!privacy.ready || privacy.unavailable || privacy.appLocked) return emptyList()
    val threads = getCachedConversations().filterNot {
        it.isArchived || it.isBlocked || privacy.isChatLocked(it.id, it.phoneNumber)
    }.map { DeviceContact(it.id, it.title, it.phoneNumber ?: it.subtitle) }
    val contacts = try { getDeviceContacts(includeAllNumbers = true) } catch (_: SecurityException) { emptyList() }
    return (threads + contacts).distinctBy { it.phoneNumber }
}

data class InboxPage(
    val tab: HomeMessageFilter,
    val rows: List<Conversation> = emptyList(),
    val targets: Map<String, String> = emptyMap(),
    val movements: List<DatedMovement> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val unrecognized: Map<LocalDate, Int> = emptyMap()
)

data class DatedMovement(
    val day: LocalDate, val movement: Movement, val thread: String, val message: String, val time: Long,
    val signature: Int = 0, val excluded: Boolean = false, val edit: ExpenseEdit? = null
) {
    val key get() = "$message:$time"
    val editKey get() = "$key:$signature"
}

private data class SourceMessage(
    val id: String, val thread: Conversation, val time: Long, val body: String,
    val sender: String, val subscription: Int?, val type: Int, val unread: Boolean,
    val multimedia: Boolean
)

// Keep all non-ASCII messages for normalization, including full-width letters and
// currency symbols. LIKE is case-insensitive for ASCII on Android SQLite.
private val transactionPatterns = (listOf("*[^ -~]*", "%$%") +
    SmartInbox.currencies.map { "%$it%" }).toTypedArray()
private val transactionSelection = "body GLOB ? OR " +
    transactionPatterns.drop(1).joinToString(" OR ") { "body LIKE ?" }

class InboxReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val mms: MmsProviderRepository,
    private val drafts: ChatDrafts
) {
    internal fun exclusionChanges() = combine(
        db.spamMetadataDao().observeReports().distinctUntilChanged(),
        db.deletedTombstoneDao().observeAll().distinctUntilChanged()
    ) { _, _ -> Unit }

    fun read(
        tab: HomeMessageFilter, source: List<Conversation>, settings: AppSettings, privacy: PrivacyState,
        today: LocalDate, zone: ZoneId, locale: Locale, range: MessageDateRange?
    ): Flow<InboxPage> = flow {
        val started = android.os.SystemClock.elapsedRealtime()
        val threads = source.filter {
            privacy.ready && !privacy.appLocked && !privacy.unavailable && !it.isArchived && !it.isBlocked && !privacy.isChatLocked(it.id, it.phoneNumber)
        }
        val direct = when (tab) {
            Tabs.FAVOURITES -> threads.filter { it.isFavorite }
            Tabs.CONTACTS -> threads.filter { it.hasSavedContact }
            Tabs.UNKNOWN -> threads.filterNot { it.hasSavedContact }
            Tabs.GROUPS -> threads.filter { it.isGroup }
            Tabs.PINNED -> threads.filter { it.isPinned }
            else -> null
        }
        if (direct != null || threads.isEmpty()) {
            emit(InboxPage(tab, direct.orEmpty()))
            return@flow
        }
        val visible = threads.associateBy { it.id }
        val index = db.inboxIndexDao()
        val hidden = db.deletedTombstoneDao().getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toHashSet()
        val removed = db.deletedTombstoneDao().getTargetIdsByType(DeletedTombstoneEntity.TYPE_CONVERSATION).toHashSet()
        hidden.addAll(index.reported())
        val draftIds = if (tab == Tabs.DRAFTS) drafts.activeThreads() else emptySet()
        val rule = settings.inboxRules.find { it.id == tab.id }
        val slot = rule?.id?.takeIf { it.startsWith("sim_slot_") }?.removePrefix("sim_slot_")?.toIntOrNull()
        val matcher = if (slot != null) {
            // Subscription IDs are assigned by Android and can change when a SIM is replaced.
            val subscription = try {
                context.getSystemService(SubscriptionManager::class.java)
                    ?.getActiveSubscriptionInfoForSimSlotIndex(slot)?.subscriptionId
            } catch (_: SecurityException) {
                null
            }
            if (subscription == null || subscription < 0) {
                emit(InboxPage(tab))
                return@flow
            }
            RuleMatcher(rule.copy(subscription = subscription))
        } else rule?.let(::RuleMatcher)
        val selected = if (tab == Tabs.RANGE) settings.inboxStart?.let {
            MessageDateRange(LocalDate.ofEpochDay(it), settings.inboxEnd?.let(LocalDate::ofEpochDay)).bounds(zone)
        } else tab.bounds(today, zone, locale)
        val limits = listOfNotNull(selected, range?.bounds(zone))
        val rows = mutableMapOf<String, Conversation>()
        val targets = mutableMapOf<String, String>()
        val ledger = mutableListOf<DatedMovement>()
        val unrecognized = mutableMapOf<LocalDate, Int>()
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
        val timeFormat = android.text.format.DateFormat.getTimeFormat(context.applicationContext)
        val batch = ArrayList<SourceMessage>(192)
        val classify = tab in Tabs.smart || tab == Tabs.UNANSWERED
        val latest = mutableMapOf<String, Long>()
        fun page(loading: Boolean): InboxPage {
            val sorted = rows.values.filter {
                (tab != Tabs.UNANSWERED && tab != Tabs.FAILED) || latest[it.id] == it.lastMessageTimestamp
            }.sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.lastMessageTimestamp })
            return InboxPage(tab, sorted, targets.toMap(), if (loading) emptyList() else ledger, loading,
                unrecognized = if (loading) emptyMap() else unrecognized)
        }
        var processed = 0
        suspend fun flush() {
            if (batch.isEmpty()) return
            val existing = if (classify) index.cached(batch.map { it.id }).associateBy { it.id } else emptyMap()
            val changed = mutableListOf<InboxIndex>()
            val content = if (batch.first().multimedia) mms.inboxParts(batch.map { it.id.removePrefix("mms_") }) else emptyMap()
            for (msg in batch) {
                currentCoroutineContext().ensureActive()
                val (id, thread, time, subject, sender, sim, type, unread, multimedia) = msg
                val data = if (multimedia) content[id.removePrefix("mms_")] else null
                val parts = data?.second.orEmpty()
                val text = if (data == null) subject else (subject + " " + data.first).trim()
                val key = "$id:$time"
                val body = if (matcher != null || tab == Tabs.UNANSWERED) normalized(text) else text
                val replyable = sender.count(Char::isDigit) >= 7 && sender.none(Char::isLetter)
                val auto = if (classify) {
                    val signature = 31 * (31 * text.hashCode() + type) + (if (thread.hasSavedContact) 2 else 0) + (if (replyable) 1 else 0)
                    existing[id]?.takeIf {
                        it.time == time && it.signature == signature && it.version == SmartInbox.VERSION
                    }?.category ?: SmartInbox.classify(normalized(text), thread.hasSavedContact, type != 1, replyable)?.id.orEmpty().also {
                        changed.add(InboxIndex(id, time, signature, it, SmartInbox.VERSION))
                    }
                } else ""
                val category = settings.inboxOverrides[key] ?: auto
                val matches = when (tab) {
                    Tabs.DRAFTS -> type == 3
                    Tabs.FAILED -> type == 5
                    Tabs.UNANSWERED -> type == 1 && replyable && category == Tabs.PERSONAL.id &&
                        ('?' in body || "please" in body || "call me" in body)
                    else -> matcher?.matches(sender, body, sim) ?: (selected != null || category == tab.id)
                }
                if (!matches) continue
                val instant = Instant.ofEpochMilli(time).atZone(zone)
                if (tab == Tabs.TRANSACTIONS && settings.expenseSummary && type == 1 &&
                    auto == Tabs.TRANSACTIONS.id) {
                    val parsed = FinancialParser.parse(normalized(text))
                    if (parsed == null) {
                        val date = instant.toLocalDate()
                        unrecognized[date] = unrecognized.getOrDefault(date, 0) + 1
                    } else {
                        val record = DatedMovement(instant.toLocalDate(), parsed, thread.id, id, time, text.hashCode())
                        val edit = settings.expenseEdits[record.editKey]
                        ledger.add(record.copy(movement = edit?.applyTo(parsed) ?: parsed,
                            excluded = key in settings.expenseExclusions, edit = edit))
                    }
                }
                val prev = rows[thread.id]
                val count = (prev?.unreadCount ?: 0) + if (unread) 1 else 0
                if (prev == null || time > prev.lastMessageTimestamp) {
                    targets[thread.id] = id
                    rows[thread.id] = thread.copy(
                        lastMessage = text, lastMessageTimestamp = time, unreadCount = count,
                        lastMessageMediaType = parts.firstOrNull()?.mimeType,
                        timestamp = if (instant.toLocalDate() == today) timeFormat.format(java.util.Date(time))
                            else formatter.format(instant)
                    )
                } else if (unread) rows[thread.id] = prev.copy(unreadCount = count)
            }
            if (changed.isNotEmpty()) index.save(changed)
            processed += batch.size
            batch.clear()
            if (processed == 192 || processed % 3072 == 0) emit(page(true))
        }
        for (multimedia in listOf(false, true)) {
            val uri = if (multimedia) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
            val columns = arrayOf("_id", "thread_id", "date", "sub_id", "read",
                if (multimedia) "msg_box" else "type", if (multimedia) "sub" else "body",
                if (multimedia) "_id" else "address")
            val prefilter = tab == Tabs.TRANSACTIONS && !multimedia &&
                settings.inboxOverrides.none { it.value == tab.id }
            val resolver = context.contentResolver
            val order = "date DESC, _id DESC"
            val candidates = if (prefilter) try {
                resolver.query(uri, columns, transactionSelection, transactionPatterns, order)
            } catch (_: IllegalArgumentException) {
                null // Some vendor providers restrict selection expressions.
            } catch (_: android.database.sqlite.SQLiteException) {
                null
            } else null
            (candidates ?: resolver.query(uri, columns, null, null, order))?.use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val body = cursor.getString(6).orEmpty()
                    // Manual assignments bypass the currency requirement. MMS can also
                    // carry its text in separately loaded parts.
                    if (tab == Tabs.TRANSACTIONS && !multimedia && !SmartInbox.couldContainCurrency(body) &&
                        (settings.inboxOverrides.isEmpty() ||
                            settings.inboxOverrides["msg_${cursor.getString(0)}:${cursor.getLong(2)}"] != tab.id)
                    ) continue
                    val thread = visible[cursor.getString(1)] ?: continue
                    val raw = cursor.getString(0)
                    val id = if (multimedia) "mms_$raw" else "msg_$raw"
                    if (id in hidden || thread.id in removed) continue
                    val time = cursor.getLong(2).let { if (multimedia && it < 100000000000L) it * 1000 else it }
                    val type = cursor.getInt(5)
                    if (type == 3 && tab != Tabs.DRAFTS) continue
                    if (tab == Tabs.FAILED || tab == Tabs.UNANSWERED) {
                        if ((latest[thread.id] ?: 0) >= time) continue
                        latest[thread.id] = time
                    }
                    if (limits.any { time < it.startMillis || time >= it.endExclusiveMillis }) continue
                    val sender = if (multimedia) thread.phoneNumber else cursor.getString(7)
                    batch.add(SourceMessage(id, thread, time, body, sender.orEmpty(),
                        if (cursor.isNull(3)) null else cursor.getInt(3), type,
                        type == 1 && cursor.getInt(4) == 0, multimedia))
                    if (batch.size == 192) flush()
                }
            }
            flush()
        }
        for (id in draftIds) visible[id]?.let { rows.putIfAbsent(id, it) }
        if (tab == Tabs.TRANSACTIONS) com.flowmessage.util.StartupProfiler.logStage("transactions_ready", android.os.SystemClock.elapsedRealtime() - started)
        emit(page(false))
    }.flowOn(Dispatchers.IO)
}
