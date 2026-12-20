package com.flowmessage.data.repository.impl

import com.flowmessage.data.model.findConversationForRoute

import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.local.SmsReplyEvidenceDao
import com.flowmessage.data.local.ThreadMetadataDao
import com.flowmessage.data.local.ThreadMetadataEntity
import com.flowmessage.data.local.TrashedItemDao
import com.flowmessage.data.local.TrashedItemEntity
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.DeviceContact
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageDateBounds
import com.flowmessage.data.model.InboxMessageMatch
import com.flowmessage.data.model.InboxMessageSearch
import com.flowmessage.data.model.InboxMessageType
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.NotificationDiagnostics
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.model.RoleRequestResult
import com.flowmessage.data.model.RoleRequestStatus
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.model.TrashedItem
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.BlockAddress
import com.flowmessage.system.BlocklistEvaluator
import com.flowmessage.system.MmsCapabilities
import com.flowmessage.system.MmsCapabilityChecker
import com.flowmessage.system.MmsSender
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.OtpExtractor
import com.flowmessage.system.OtpDetectionResult
import com.flowmessage.data.model.OtpMessage
import com.flowmessage.data.model.withSmsSignature
import com.flowmessage.system.ScheduledSmsReceiver
import com.flowmessage.data.model.SmsFeedbackBatch
import com.flowmessage.system.SmsForegroundState
import com.flowmessage.system.SmsReceiver
import com.flowmessage.util.BlocklistUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class TelephonySmsRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val threadMetadataDao: ThreadMetadataDao,
    private val deletedTombstoneDao: DeletedTombstoneDao,
    private val trashedItemDao: TrashedItemDao,
    private val database: AppDatabase,
    private val smsReplyEvidenceDao: SmsReplyEvidenceDao,
    private val smsEventBus: SmsEventBus,
    private val mmsProviderRepository: MmsProviderRepository,
    private val mmsCapabilityChecker: MmsCapabilityChecker,
    private val mmsSender: MmsSender,
    private val json: Json,
    private val linkPreviewRepository: LinkPreviewRepository
) : SmsRepository {

    companion object {
        private const val TAG = "TelephonySmsRepo"
        private const val MESSAGE_CACHE_BUDGET_BYTES = 12 * 1024 * 1024
    }

    private data class ContactDetails(val name: String?, val photoUri: String?, val saved: Boolean = false)
    private data class MessageFormatKey(
        val use24HourTime: Boolean,
        val dateFormat: DateFormatOption,
        val smartMessaging: Boolean
    )
    private data class TrashRead(
        val settings: AppSettings,
        val deletedMessageIds: Set<String>,
        val subToSlotMap: Map<Int, Int>
    )

    private val trashMutex = Mutex()
    private val loadConversationsMutex = Mutex()
    private val conversationsCache = AtomicReference<List<Conversation>?>(null)
    private val conversationResults = MutableStateFlow<List<Conversation>?>(null)
    private val pendingConversationDeletes = MutableStateFlow<Set<String>>(emptySet())
    private val conversationCacheLock = Any()
    private var conversationGeneration = 0L
    private val observationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hasObservedConversations = AtomicBoolean()
    private val contactGeneration = AtomicLong()
    private var loadedContactGeneration = -1L

    private fun invalidateConversations() = synchronized(conversationCacheLock) {
        conversationGeneration++
        conversationsCache.set(null)
    }

    private fun updateCachedConversations(transform: (List<Conversation>) -> List<Conversation>) =
        synchronized(conversationCacheLock) {
            conversationGeneration++
            conversationsCache.get()?.let { current ->
                val updated = transform(current)
                conversationsCache.set(updated)
                conversationResults.value = updated
            }
        }
    private val messagesCache = object : LruCache<String, List<Message>>(MESSAGE_CACHE_BUDGET_BYTES) {
        override fun sizeOf(key: String, value: List<Message>): Int = messageCacheBytes(value)
    }

    private fun messageCacheBytes(messages: List<Message>): Int {
        val bytes = messages.sumOf { message ->
            256L + 2L * (message.text.length + (message.subject?.length ?: 0)) +
                512L * message.attachments.size
        }
        return bytes.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }
    private val favoritesCache = LruCache<String, Set<String>>(100)
    private val simCardsCache = AtomicReference<List<SimCardInfo>?>(null)
    private val lastDefaultSmsStatus = AtomicReference<Boolean?>(null)
    private val contactDetailsCache = LruCache<String, ContactDetails>(1_024)
    private val batchContactsByNormalized = ConcurrentHashMap<String, ContactDetails>()
    private val batchContactsBySuffix = ConcurrentHashMap<String, ContactDetails>()
    private val dateFormatterCache = ThreadLocal.withInitial { HashMap<String, SimpleDateFormat>() }

    @Volatile
    private var contactsPreloaded = false

    @Volatile
    private var lastMessageFormatKey: MessageFormatKey? = null

    @Volatile
    private var suppressObserverClearUntilMs: Long = 0L

    override fun getCachedConversations(): List<Conversation> =
        conversationsCache.get().orEmpty()

    override fun getCachedConversation(threadId: String): Conversation? =
        conversationsCache.get()?.findConversationForRoute(threadId)

    override fun getCachedMessagesForThread(threadId: String): List<Message>? {
        messagesCache.get(threadId)?.let { return it }
        val resolvedId = getCachedConversation(threadId)?.id
        if (resolvedId != null) {
            messagesCache.get(resolvedId)?.let { return it }
        }
        return null
    }

    override fun getCachedFavoriteMessageIds(threadId: String): Set<String>? =
        favoritesCache.get(threadId)

    override fun getCachedSimCards(): List<SimCardInfo>? =
        simCardsCache.get()

    private fun invalidateThreadMessages(threadId: String?, address: String? = null) {
        if (!threadId.isNullOrBlank()) {
            messagesCache.remove(threadId)
        }
        if (!address.isNullOrBlank()) {
            messagesCache.remove(address)
            val norm = BlocklistUtils.normalizePhoneNumber(address)
            if (norm.isNotEmpty()) {
                messagesCache.remove(norm)
            }
            getCachedConversation(address)?.id?.let { messagesCache.remove(it) }
        }
    }

    private fun ensureFormatCacheValid(settings: AppSettings) {
        val key = MessageFormatKey(
            use24HourTime = settings.use24HourTime,
            dateFormat = settings.dateFormat,
            smartMessaging = settings.smartMessaging
        )
        val previous = lastMessageFormatKey
        if (previous != null && previous != key) {
            messagesCache.evictAll()
        }
        lastMessageFormatKey = key
    }

    private fun observeTelephonySmsChanges(): Flow<Long> = callbackFlow {
        val tick = AtomicLong()
        fun signalChange() {
            trySend(tick.incrementAndGet())
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (System.currentTimeMillis() > suppressObserverClearUntilMs) {
                    if (!isDefaultSmsAppSync()) {
                        messagesCache.evictAll()
                    }
                    invalidateConversations()
                }
                signalChange()
            }
        }

        val registeredSms = runCatching {
            context.contentResolver.registerContentObserver(
                Uri.parse("content://sms"),
                true,
                observer
            )
            true
        }.getOrDefault(false)

        val registeredMms = runCatching {
            context.contentResolver.registerContentObserver(
                Uri.parse("content://mms"),
                true,
                observer
            )
            true
        }.getOrDefault(false)

        val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                contactGeneration.incrementAndGet()
                invalidateConversations()
                signalChange()
            }
        }
        val registeredContacts = runCatching {
            context.contentResolver.registerContentObserver(
                ContactsContract.AUTHORITY_URI, true, contactsObserver
            )
            true
        }.getOrDefault(false)
        trySend(tick.get())

        val eventJob = launch {
            smsEventBus.events.collect { event ->
                when (event) {
                    is SmsEvent.IncomingSms -> {
                        if (event.threadId.isNotBlank()) {
                            launch(Dispatchers.IO) {
                                val meta = runCatching { threadMetadataDao.getByThreadId(event.threadId) }.getOrNull()
                                if (meta?.isArchived == true) {
                                    runCatching {
                                        threadMetadataDao.upsert(
                                            meta.copy(isArchived = false, updatedAt = System.currentTimeMillis())
                                        )
                                    }
                                }
                            }
                        }
                        invalidateThreadMessages(event.threadId, event.address)
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.IncomingMms -> {
                        if (event.threadId.isNotBlank()) {
                            launch(Dispatchers.IO) {
                                val meta = runCatching { threadMetadataDao.getByThreadId(event.threadId) }.getOrNull()
                                if (meta?.isArchived == true) {
                                    runCatching {
                                        threadMetadataDao.upsert(
                                            meta.copy(isArchived = false, updatedAt = System.currentTimeMillis())
                                        )
                                    }
                                }
                            }
                        }
                        invalidateThreadMessages(event.threadId, event.from)
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.MessageStatusChanged -> {
                        for ((threadId, messages) in messagesCache.snapshot()) {
                            if (messages.none { it.id == event.id || it.id == event.nativeId }) continue
                            synchronized(messagesCache) {
                                val current = messagesCache.get(threadId) ?: return@synchronized
                                messagesCache.put(threadId, current.map { message ->
                                    if (message.id == event.id || message.id == event.nativeId) {
                                        message.copy(
                                            status = event.status,
                                            lastError = event.error ?: message.lastError,
                                            mmsErrorReason = if (message.isMms) event.error ?: message.mmsErrorReason else message.mmsErrorReason
                                        )
                                    } else message
                                })
                            }
                        }
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.ScheduledMessageSent -> {
                        invalidateThreadMessages(event.item.conversationId, event.item.recipientAddress)
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.ContactMuted -> {
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.MessageDeletedFromNotification -> {
                        if (event.msgId.isNotBlank()) {
                            messagesCache.get(event.threadId)?.let { existing ->
                                messagesCache.put(event.threadId, existing.filterNot { it.id == event.msgId })
                            }
                        } else {
                            invalidateThreadMessages(event.threadId)
                        }
                        invalidateConversations()
                        signalChange()
                    }
                    is SmsEvent.ConversationRead -> {
                        signalChange()
                    }
                    is SmsEvent.DefaultSmsRoleChanged -> {
                        invalidateConversations()
                        if (event.isDefault) {
                            messagesCache.evictAll()
                        }
                        signalChange()
                    }
                    else -> Unit
                }
            }
        }

        awaitClose {
            eventJob.cancel()
            if (registeredContacts) {
                runCatching { context.contentResolver.unregisterContentObserver(contactsObserver) }
            }
            if (registeredSms || registeredMms) {
                runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    private val telephonyChanges = observeTelephonySmsChanges()
        .shareIn(observationScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    @OptIn(FlowPreview::class)
    private val observedOtpMessages = flow {
        var index = emptyMap<String, Pair<String, OtpDetectionResult>>()
        val manual = settingsDataStore.settingsFlow.map { settings ->
            settings.inboxOverrides.filterValues { it == HomeMessageFilter.OTP.id }.keys
        }.distinctUntilChanged()
        combine(telephonyChanges, deletedTombstoneDao.observeAll().distinctUntilChanged(), manual) { _, tombstones, keys ->
            tombstones to keys
        }.debounce(90).collect { (tombstones, keys) ->
            val ids = keys.mapTo(hashSetOf()) { it.substringBefore(':') }
            val removedMessages = tombstones
                .filter { it.type == DeletedTombstoneEntity.TYPE_MESSAGE }
                .mapTo(HashSet()) { it.targetId }
            val removedThreads = tombstones
                .filter { it.type == DeletedTombstoneEntity.TYPE_CONVERSATION }
                .mapTo(HashSet()) { it.targetId }
            val candidates = try {
                if (hasReadSmsPermission()) {
                    val sms = queryOtpSmsCandidates(manualIds = ids)
                    val mms = try {
                        mmsProviderRepository.queryOtpMmsCandidates(ids)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                    sms + mms
                } else {
                    emptyList()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            val nextIndex = HashMap<String, Pair<String, OtpDetectionResult>>()
            val matches = candidates.mapNotNull { candidate ->
                if (candidate.id in removedMessages || candidate.threadId in removedThreads) return@mapNotNull null
                val previouslyClassified = index[candidate.id]?.takeIf { it.first == candidate.text }
                val entry = previouslyClassified ?: (candidate.text to OtpExtractor.classifyForCategory(candidate.text))
                nextIndex[candidate.id] = entry
                val paymentCode = com.flowmessage.data.model.SmartInbox.paymentOtp(candidate.text)
                candidate.copy(code = entry.second.otpCode ?: paymentCode).takeIf {
                    entry.second.isOtp || paymentCode != null || candidate.correctionKey in keys
                }
            }
            index = nextIndex
            emit(matches.sortedByDescending(OtpMessage::timestamp))
        }
    }.distinctUntilChanged().shareIn(observationScope, SharingStarted.Lazily, replay = 1)

    private suspend fun queryOtpSmsCandidates(before: Long? = null, manualIds: Set<String> = emptySet()): List<OtpMessage> {
        val coroutine = currentCoroutineContext()
        val hints = OtpExtractor.categoryHints
        val ids = manualIds.mapNotNull { it.removePrefix("msg_").toLongOrNull() }
        val keywords = hints.joinToString(" OR ") { "body LIKE ?" } +
            if (ids.isEmpty()) "" else " OR _id IN (${ids.joinToString()})"
        val age = if (before != null) " AND date < ?" else ""
        val args = arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString()) + hints.map { "%$it%" } + listOfNotNull(before?.toString())
        return buildList {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date"),
                "type = ? AND ($keywords)$age",
                args,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutine.ensureActive()
                    val id = cursor.getString(0) ?: continue
                    val address = cursor.getString(2)
                    val thread = cursor.getString(1) ?: address ?: continue
                    val text = cursor.getString(3) ?: continue
                    add(OtpMessage("msg_$id", thread, address, text, cursor.getLong(4)))
                }
            }
        }
    }

    override fun observeOtpMessages(): Flow<List<OtpMessage>> = observedOtpMessages

    override suspend fun trashExpiredOtpSms(before: Long, allowed: suspend (OtpMessage) -> Boolean) {
        val hidden = deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toSet()
        val hiddenThreads = deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_CONVERSATION).toSet()
        queryOtpSmsCandidates(before)
            .filter { it.id !in hidden && it.threadId !in hiddenThreads }
            .groupBy(OtpMessage::threadId)
            .forEach { (threadId, candidates) ->
                val messages = candidates.filter {
                    val classification = OtpExtractor.classifyForCategory(it.text)
                    classification.isOtp && classification.otpCode != null && allowed(it)
                }
                if (messages.isNotEmpty()) deleteMessages(threadId, messages.map(OtpMessage::id))
            }
    }

    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val observedConversations: Flow<List<Conversation>> = channelFlow {
        launch {
            combine(conversationResults.filterNotNull(), pendingConversationDeletes) { conversations, pending ->
                if (pending.isEmpty()) conversations else conversations.filterNot { it.id in pending }
            }.distinctUntilChanged().collect { send(it) }
        }
        val relevantSettings = settingsDataStore.settingsFlow.map { settings ->
            Triple(
                settings.blockedEntries to settings.exceptionEntries,
                settings.use24HourTime to settings.dateFormat,
                settings.showProfilePhotos to settings.hasHomeDateTabs()
            )
        }.distinctUntilChanged()
        val reconnecting = hasObservedConversations.getAndSet(true)
        var first = true
        var previousInputs: Triple<List<ThreadMetadataEntity>, List<DeletedTombstoneEntity>, Any>? = null
        combine(
            telephonyChanges,
            threadMetadataDao.observeAll().distinctUntilChanged(),
            deletedTombstoneDao.observeAll().distinctUntilChanged(),
            relevantSettings
        ) { tick, metadata, tombstones, settings -> tick to Triple(metadata, tombstones, settings) }
            .distinctUntilChanged()
            .debounce { if (first) 0L else 75L }
            .collect { (_, inputs) ->
                val forceRefresh = (first && reconnecting) ||
                    (previousInputs != null && previousInputs != inputs)
                first = false
                previousInputs = inputs
                loadConversationSummaries(forceRefresh, publishInitial = conversationResults.value == null)
            }
    }.shareIn(observationScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    override fun observeConversations(): Flow<List<Conversation>> = observedConversations
    override fun observeConversationChanges(): Flow<Long> = telephonyChanges

    private fun AppSettings.hasHomeDateTabs(): Boolean =
        HomeMessageFilter.dateTabs.any { it.id in enabledHomeDateTabs }

    private suspend fun collectSmsMessageDates(
        deletedIds: Set<String>,
        sentOrReceivedOnly: Boolean = false,
        threadIds: Set<String> = emptySet(),
        record: (String, Long) -> Unit
    ) {
        val coroutine = currentCoroutineContext()
        val condition = if (sentOrReceivedOnly) "type IN (?, ?)" else "type > 0 AND type != ?"
        val types = if (sentOrReceivedOnly) {
            arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString(), Telephony.Sms.MESSAGE_TYPE_SENT.toString())
        } else {
            arrayOf(Telephony.Sms.MESSAGE_TYPE_DRAFT.toString())
        }
        val threads = threadIds.takeIf { it.size in 1..64 }.orEmpty()
        val threadFilter = if (threads.isEmpty()) "" else " AND thread_id IN (${threads.joinToString { "?" }})"
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "date"),
            "date > 0 AND $condition$threadFilter",
            types + threads,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                if (deletedIds.isNotEmpty() && "msg_${cursor.getString(0)}" in deletedIds) continue
                val threadId = cursor.getString(1) ?: cursor.getString(2) ?: continue
                record(threadId, cursor.getLong(3))
            }
        }
    }

    override suspend fun getShortcutMessageActivity(
        threadIds: Set<String>,
        recentSince: Long?
    ): Map<String, com.flowmessage.data.repository.ShortcutMessageActivity> = withContext(Dispatchers.IO) {
        if (threadIds.isEmpty() || !isDefaultSmsAppSync()) return@withContext emptyMap()
        val deleted = deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toHashSet()
        val latest = HashMap<String, Long>()
        val counts = HashMap<String, Int>()
        fun record(threadId: String, date: Long) {
            if (threadId !in threadIds || date <= 0L) return
            if (date > (latest[threadId] ?: 0L)) latest[threadId] = date
            if (recentSince != null && date >= recentSince) counts[threadId] = (counts[threadId] ?: 0) + 1
        }
        collectSmsMessageDates(deleted, sentOrReceivedOnly = true, threadIds = threadIds, record = ::record)
        mmsProviderRepository.collectMmsMessageDates(
            deleted, sentOrReceivedOnly = true, threadIds = threadIds, record = ::record
        )
        latest.mapValues { (id, date) -> com.flowmessage.data.repository.ShortcutMessageActivity(date, counts[id] ?: 0) }
    }

    private suspend fun loadLatestMessageDates(
        visibleThreadIds: Set<String>,
        deletedIds: Set<String>
    ): Map<String, Long> {
        // The platform thread date can reflect when the provider last wrote a row.
        // Read only message metadata and keep one actual timestamp per Home conversation.
        val dates = HashMap<String, Long>()
        fun record(threadId: String, timestamp: Long) {
            if (threadId in visibleThreadIds && timestamp > (dates[threadId] ?: 0L)) {
                dates[threadId] = timestamp
            }
        }
        try {
            collectSmsMessageDates(deletedIds, record = ::record)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Could not read latest SMS dates", error)
        }
        try {
            mmsProviderRepository.collectMmsMessageDates(deletedIds, record = ::record)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Could not read latest MMS dates", error)
        }
        return dates
    }

    override suspend fun getThreadIdsWithMessages(bounds: MessageDateBounds): Set<String> =
        withContext(Dispatchers.IO) {
            val deletedIds = deletedTombstoneDao
                .getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toHashSet()
            val threads = mutableSetOf<String>()
            val coroutine = currentCoroutineContext()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address"),
                "date >= ? AND date < ? AND type != ?",
                arrayOf(
                    bounds.startMillis.toString(),
                    bounds.endExclusiveMillis.toString(),
                    Telephony.Sms.MESSAGE_TYPE_DRAFT.toString()
                ),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutine.ensureActive()
                    val messageId = cursor.getString(0)
                    if (deletedIds.isNotEmpty() && "msg_$messageId" in deletedIds) continue
                    val threadId = cursor.getString(1) ?: cursor.getString(2) ?: continue
                    threads.add(threadId)
                }
            }
            mmsProviderRepository.collectMmsDateMatches(bounds, deletedIds, threads)
            threads
        }

    override suspend fun getOldestMessageTimestamp(): Long? = withContext(Dispatchers.IO) {
        val sms = context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("date"),
            "date != 0 AND type != ?",
            arrayOf(Telephony.Sms.MESSAGE_TYPE_DRAFT.toString()),
            "date ASC"
        )?.use { if (it.moveToFirst()) it.getLong(0) else null }
        listOfNotNull(sms, mmsProviderRepository.getOldestMmsTimestamp()).minOrNull()
    }

    override suspend fun searchInboxMessages(
        search: InboxMessageSearch,
        threadIds: Set<String>
    ): Map<String, InboxMessageMatch> = withContext(Dispatchers.IO) {
        if (threadIds.isEmpty() || !hasReadSmsPermission()) return@withContext emptyMap()

        val deletedIds = deletedTombstoneDao
            .getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toHashSet()
        val matches = mutableMapOf<String, InboxMessageMatch>()
        val matcher = InboxSearchMatcher(search, linkPreviewRepository)
        val coroutine = currentCoroutineContext()
        if (search.type != InboxMessageType.IMAGE && search.type != InboxMessageType.VIDEO) {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date", "sub_id"),
                "type != ?",
                arrayOf(Telephony.Sms.MESSAGE_TYPE_DRAFT.toString()),
                "date DESC, _id DESC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutine.ensureActive()
                    val threadId = cursor.getString(1) ?: cursor.getString(2) ?: continue
                    if (threadId !in threadIds || threadId in matches) continue
                    val id = "msg_${cursor.getString(0) ?: continue}"
                    val subId = if (cursor.isNull(5)) null else cursor.getInt(5)
                    if (id in deletedIds || !matcher.acceptsSubscription(subId)) continue
                    val text = cursor.getString(3).orEmpty()
                    if (matcher.matches(text)) {
                        matches[threadId] = InboxMessageMatch(id, text, cursor.getLong(4))
                    }
                }
            }
        }
        mmsProviderRepository.collectInboxMatches(matcher, threadIds, deletedIds, matches)
        matches
    }

    private fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    override suspend fun loadConversations(forceRefresh: Boolean): List<Conversation> =
        loadConversationSummaries(forceRefresh, publishInitial = false)

    override suspend fun warmUpConversationSummaries() {
        loadConversationSummaries(forceRefresh = false, publishInitial = conversationResults.value == null)
    }

    private suspend fun loadConversationSummaries(
        forceRefresh: Boolean,
        publishInitial: Boolean
    ): List<Conversation> = withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                if (hasReadSmsPermission()) conversationsCache.get()?.let { return@withContext it }
            }
            loadConversationsMutex.withLock {
                if (!hasReadSmsPermission()) {
                    invalidateConversations()
                    conversationResults.value = emptyList()
                    return@withLock emptyList()
                }
                if (!forceRefresh) {
                    conversationsCache.get()?.let { return@withLock it }
                }

                val generation = synchronized(conversationCacheLock) { conversationGeneration }
                val dbT0 = android.os.SystemClock.elapsedRealtime()
                val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
                ensureFormatCacheValid(settings)
                val metadataMap = runCatching {
                    threadMetadataDao.getAll().associateBy { it.threadId }
                }.getOrDefault(emptyMap())
                val tombstones = runCatching {
                    deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_CONVERSATION).toSet()
                }.getOrDefault(emptySet())
                val deletedMessageIds = runCatching {
                    deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toSet()
                }.getOrDefault(emptySet())
                val mutedSet = settingsDataStore.getMutedContacts()
                val subToSlotMap = buildSubIdToSlotMap()
                com.flowmessage.util.StartupProfiler.logStage(
                    "room_and_settings_init",
                    android.os.SystemClock.elapsedRealtime() - dbT0
                )

                data class ThreadAccumulator(
                    val threadId: String,
                    val address: String,
                    var groupAddresses: List<String> = emptyList(),
                    var snippet: String,
                    var mediaType: String? = null,
                    var latestDate: Long,
                    var unreadCount: Int,
                    var simSlot: Int
                )

                val threads = LinkedHashMap<String, ThreadAccumulator>()
                var loadedFromFastThreads = false

                val smsProviderT0 = android.os.SystemClock.elapsedRealtime()
                // Fast path: query pre-indexed Telephony.Threads table (O(threads) instead of O(all_messages))
                if (deletedMessageIds.isEmpty()) {
                    try {
                        val canonicalMap = loadCanonicalAddresses()
                        val threadsUri = Telephony.Threads.CONTENT_URI.buildUpon()
                            .appendQueryParameter("simple", "true")
                            .build()
                        val projection = arrayOf(
                            "_id",
                            "date",
                            "message_count",
                            "recipient_ids",
                            "snippet",
                            "read",
                            "has_attachment"
                        )
                        var anyUnread = false
                        context.contentResolver.query(
                            threadsUri,
                            projection,
                            "message_count > 0",
                            null,
                            "date DESC"
                        )?.use { cursor ->
                            val idIdx = cursor.getColumnIndex("_id")
                            val dateIdx = cursor.getColumnIndex("date")
                            val recipIdx = cursor.getColumnIndex("recipient_ids")
                            val snippetIdx = cursor.getColumnIndex("snippet")
                            val readIdx = cursor.getColumnIndex("read")
                            val attachIdx = cursor.getColumnIndex("has_attachment")

                            while (cursor.moveToNext()) {
                                val threadId = if (idIdx >= 0) cursor.getString(idIdx) else null
                                if (threadId.isNullOrBlank() || tombstones.contains(threadId)) continue

                                val recipIdsRaw = if (recipIdx >= 0) cursor.getString(recipIdx).orEmpty() else ""
                                val resolvedAddrs = recipIdsRaw.trim()
                                    .split(' ')
                                    .mapNotNull { token ->
                                        token.toLongOrNull()?.let { canonicalMap[it] }
                                    }
                                val primaryAddr = resolvedAddrs.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown"
                                val rawSnippet = if (snippetIdx >= 0) cursor.getString(snippetIdx).orEmpty() else ""
                                val hasAttachment = if (attachIdx >= 0) cursor.getInt(attachIdx) > 0 else false
                                val snippet = when {
                                    rawSnippet.isNotBlank() -> rawSnippet
                                    hasAttachment -> "Attachment"
                                    else -> ""
                                }
                                if (snippet.isBlank()) continue

                                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                                val isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true
                                if (!isRead) anyUnread = true

                                threads[threadId] = ThreadAccumulator(
                                    threadId = threadId,
                                    address = primaryAddr,
                                    groupAddresses = if (resolvedAddrs.size > 1) resolvedAddrs else emptyList(),
                                    snippet = snippet,
                                    mediaType = if (hasAttachment && rawSnippet.isBlank()) "image" else null,
                                    latestDate = date,
                                    unreadCount = if (!isRead) 1 else 0,
                                    simSlot = 1
                                )
                            }
                            loadedFromFastThreads = true
                        }

                        if (loadedFromFastThreads && anyUnread && threads.isNotEmpty()) {
                            val unreadCounts = queryUnreadCountsByThread()
                            for ((tid, count) in unreadCounts) {
                                threads[tid]?.unreadCount = count
                            }
                        }

                        if (loadedFromFastThreads && subToSlotMap.size > 1 && threads.isNotEmpty()) {
                            val recentSlots = queryRecentSimSlots(threads.size, subToSlotMap)
                            for ((tid, slot) in recentSlots) {
                                threads[tid]?.simSlot = slot
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Fast threads query unavailable, falling back to full scan: ${e.message}")
                        threads.clear()
                        loadedFromFastThreads = false
                    }
                }

                if (!loadedFromFastThreads) {
                    try {
                        context.contentResolver.query(
                            Uri.parse("content://sms"),
                            arrayOf("_id", "thread_id", "address", "body", "date", "read", "type", "sub_id"),
                            null,
                            null,
                            "date DESC"
                        )?.use { cursor ->
                            val idIdx = cursor.getColumnIndex("_id")
                            val threadIdx = cursor.getColumnIndex("thread_id")
                            val addressIdx = cursor.getColumnIndex("address")
                            val bodyIdx = cursor.getColumnIndex("body")
                            val dateIdx = cursor.getColumnIndex("date")
                            val readIdx = cursor.getColumnIndex("read")
                            val subIdx = cursor.getColumnIndex("sub_id")

                            while (cursor.moveToNext()) {
                                val rawId = if (idIdx >= 0) cursor.getString(idIdx) ?: "" else ""
                                if (rawId.isNotEmpty() && deletedMessageIds.contains("msg_$rawId")) {
                                    continue
                                }
                                val threadId = (if (threadIdx >= 0) cursor.getString(threadIdx) else null)
                                    ?: (if (addressIdx >= 0) cursor.getString(addressIdx) else null)
                                    ?: continue
                                if (tombstones.contains(threadId)) continue

                                val address = (if (addressIdx >= 0) cursor.getString(addressIdx) else null) ?: "Unknown"
                                val body = (if (bodyIdx >= 0) cursor.getString(bodyIdx) else null) ?: ""
                                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                                val read = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true
                                val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1
                                val resolvedSlot = subToSlotMap[subId] ?: 1

                                val existing = threads[threadId]
                                if (existing == null) {
                                    threads[threadId] = ThreadAccumulator(
                                        threadId = threadId,
                                        address = address,
                                        snippet = body,
                                        latestDate = date,
                                        unreadCount = if (!read) 1 else 0,
                                        simSlot = resolvedSlot
                                    )
                                } else {
                                    if (!read) existing.unreadCount += 1
                                    if (existing.snippet.isBlank() && body.isNotBlank()) {
                                        existing.snippet = body
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "loadConversations error: ${e.message}", e)
                    }

                    // Merge MMS thread summaries into conversation list
                    val mmsSummaries = runCatching {
                        mmsProviderRepository.queryMmsThreadSummaries(tombstones, deletedMessageIds)
                    }.getOrDefault(emptyList())

                    for (mms in mmsSummaries) {
                        val resolvedSlot = subToSlotMap[mms.subId] ?: 1
                        val primaryAddr = mms.addresses.firstOrNull() ?: "Unknown"
                        val existing = threads[mms.threadId]
                        if (existing == null) {
                            threads[mms.threadId] = ThreadAccumulator(
                                threadId = mms.threadId,
                                address = primaryAddr,
                                groupAddresses = if (mms.addresses.size > 1) mms.addresses else emptyList(),
                                snippet = mms.snippet,
                                mediaType = mms.mediaType,
                                latestDate = mms.dateMillis,
                                unreadCount = if (!mms.read) 1 else 0,
                                simSlot = resolvedSlot
                            )
                        } else {
                            if (!mms.read) existing.unreadCount += 1
                            if (mms.addresses.size > 1 && existing.groupAddresses.isEmpty()) {
                                existing.groupAddresses = mms.addresses
                            }
                            if (mms.dateMillis >= existing.latestDate) {
                                existing.latestDate = mms.dateMillis
                                existing.snippet = mms.snippet
                                existing.mediaType = mms.mediaType
                                existing.simSlot = resolvedSlot
                            }
                        }
                    }
                }

                com.flowmessage.util.StartupProfiler.logStage(
                    "sms_mms_provider_query",
                    android.os.SystemClock.elapsedRealtime() - smsProviderT0,
                    "fast=$loadedFromFastThreads threads=${threads.size}"
                )
                val legacyBlocks = metadataMap.values.mapNotNull { metadata ->
                    val thread = threads[metadata.threadId]
                    if (metadata.isBlocked && thread != null && thread.groupAddresses.size <= 1) {
                        metadata.threadId to thread.address
                    } else {
                        null
                    }
                }
                val blockSettings = try {
                    if (legacyBlocks.isEmpty()) settings else migrateLegacyBlocks(legacyBlocks)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.w(TAG, "Could not migrate existing conversation blocks", failure)
                    settings
                }
                val todayStartMs = computeTodayStartMillis()
                val latestMessageDates = if (settings.hasHomeDateTabs() && threads.isNotEmpty()) {
                    loadLatestMessageDates(threads.keys, deletedMessageIds)
                } else emptyMap()
                val blockRegion = BlockAddress.region(context)
                val result = ArrayList<Conversation>(threads.size)
                for ((threadId, acc) in threads) {
                    if (acc.snippet.isBlank()) continue
                    val meta = metadataMap[threadId]
                    val blockEval = BlocklistEvaluator.evaluateSmsBlockStatus(
                        senderOrNumber = acc.address,
                        blockedEntries = blockSettings.blockedEntries,
                        exceptionEntries = blockSettings.exceptionEntries,
                        region = blockRegion
                    )
                    val isBlocked = meta?.isBlocked == true || blockEval.isBlocked
                    val isMuted = (meta?.isMuted == true) ||
                        mutedSet.contains(threadId) ||
                        mutedSet.contains(acc.address)

                    result.add(
                        Conversation(
                            id = threadId,
                            title = acc.groupAddresses.takeIf { it.size > 1 }?.joinToString(", ") ?: acc.address,
                            subtitle = if (acc.groupAddresses.size > 1) "${acc.groupAddresses.size} recipients" else null,
                            phoneNumber = acc.address,
                            lastMessage = acc.snippet,
                            lastMessageMediaType = acc.mediaType,
                            timestamp = formatConversationTimestamp(acc.latestDate, settings, todayStartMs),
                            lastMessageTimestamp = acc.latestDate,
                            latestValidMessageTimestamp = latestMessageDates[threadId],
                            unreadCount = acc.unreadCount,
                            simSlot = meta?.simSlot ?: acc.simSlot,
                            isPinned = meta?.isPinned ?: false,
                            isBlocked = isBlocked,
                            isMuted = isMuted,
                            isFavorite = meta?.isFavorite ?: false,
                            isArchived = meta?.isArchived ?: false,
                            isGroup = acc.groupAddresses.size > 1,
                            participantAddresses = acc.groupAddresses
                        )
                    )
                }

                val sorted = result.sortedWith(
                    compareByDescending<Conversation> { it.isPinned }
                        .thenByDescending { it.lastMessageTimestamp }
                )
                if (publishInitial) {
                    synchronized(conversationCacheLock) {
                        if (conversationGeneration == generation) conversationResults.value = sorted
                    }
                    com.flowmessage.util.StartupProfiler.logStage("initial_conversation_summaries", extra = "count=${sorted.size}")
                }

                // Preload all phone contacts in 1 batch query instead of N individual PhoneLookup IPC calls
                val contactT0 = android.os.SystemClock.elapsedRealtime()
                val contactVersion = contactGeneration.get()
                if (loadedContactGeneration != contactVersion) {
                    contactDetailsCache.evictAll()
                    batchContactsByNormalized.clear()
                    batchContactsBySuffix.clear()
                    contactsPreloaded = false
                    loadedContactGeneration = contactVersion
                }
                preloadContactsIntoCache()
                com.flowmessage.util.StartupProfiler.logStage(
                    "contact_preload",
                    android.os.SystemClock.elapsedRealtime() - contactT0
                )

                val enriched = sorted.map { summary ->
                    currentCoroutineContext().ensureActive()
                    val thread = threads.getValue(summary.id)
                    if (thread.groupAddresses.size > 1) {
                        val contacts = thread.groupAddresses.map(::getContactDetails)
                        val title = thread.groupAddresses.zip(contacts).joinToString(", ") { (address, contact) ->
                            contact.name ?: address
                        }
                        summary.copy(title = title, hasSavedContact = contacts.any { it.saved })
                    } else {
                        val contact = getContactDetails(thread.address)
                        val photo = contact.photoUri.takeIf { settings.showProfilePhotos }
                        if (!contact.saved && contact.name == null && photo == null) summary else summary.copy(
                            title = contact.name ?: thread.address,
                            subtitle = thread.address.takeIf { contact.name != null && contact.name != it },
                            photoUri = photo,
                            hasSavedContact = contact.saved
                        )
                    }
                }
                synchronized(conversationCacheLock) {
                    if (conversationGeneration == generation) {
                        conversationsCache.set(enriched)
                        conversationResults.value = enriched
                    }
                }
                if (publishInitial) com.flowmessage.util.StartupProfiler.logStage("conversation_background_complete")
                enriched
            }
        }

    override suspend fun getMessagesForThread(threadId: String, forceRefresh: Boolean): List<Message> =
        loadThreadMessages(threadId, forceRefresh)

    private suspend fun loadThreadMessages(
        threadId: String,
        forceRefresh: Boolean,
        trashRead: TrashRead? = null
    ): List<Message> =
        withContext(Dispatchers.IO) {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return@withContext emptyList()
            }

            val settings = trashRead?.settings
                ?: runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
            if (trashRead == null) ensureFormatCacheValid(settings)

            if (!forceRefresh) {
                getCachedMessagesForThread(threadId)?.let { return@withContext it }
            }
            val deletedMessageIds = trashRead?.deletedMessageIds ?: runCatching {
                deletedTombstoneDao.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toSet()
            }.getOrDefault(emptySet())
            val subToSlotMap = trashRead?.subToSlotMap ?: buildSubIdToSlotMap()

            val isNumericThread = threadId.isNotEmpty() && threadId != "null" && threadId.all { it.isDigit() }
            val projection = arrayOf("_id", "thread_id", "address", "body", "date", "read", "type", "status", "sub_id")
            var cursor = if (isNumericThread) {
                runCatching {
                    context.contentResolver.query(
                        Uri.parse("content://sms/conversations/$threadId"),
                        projection,
                        null,
                        null,
                        "date ASC"
                    )
                }.getOrNull()
            } else {
                null
            }

            if ((cursor == null || cursor.count == 0) && isNumericThread) {
                cursor?.close()
                cursor = runCatching {
                    context.contentResolver.query(
                        Uri.parse("content://sms"),
                        projection,
                        "thread_id = ?",
                        arrayOf(threadId),
                        "date ASC"
                    )
                }.getOrNull()
            }

            if (cursor == null || cursor.count == 0) {
                cursor?.close()
                val cleanAddr = threadId.replace(Regex("[^0-9+]"), "")
                cursor = runCatching {
                    if (cleanAddr.isNotEmpty() && cleanAddr != threadId) {
                        context.contentResolver.query(
                            Uri.parse("content://sms"),
                            projection,
                            "address = ? OR address = ?",
                            arrayOf(threadId, cleanAddr),
                            "date ASC"
                        )
                    } else {
                        context.contentResolver.query(
                            Uri.parse("content://sms"),
                            projection,
                            "address = ?",
                            arrayOf(threadId),
                            "date ASC"
                        )
                    }
                }.getOrNull()
            }

            val messages = mutableListOf<Message>()
            var resolvedNumericThreadId = if (isNumericThread) threadId else ""
            cursor?.use { c ->
                val idIdx = c.getColumnIndex("_id")
                val threadColIdx = c.getColumnIndex("thread_id")
                val senderAddressIdx = c.getColumnIndex("address")
                val bodyIdx = c.getColumnIndex("body")
                val dateIdx = c.getColumnIndex("date")
                val readIdx = c.getColumnIndex("read")
                val typeIdx = c.getColumnIndex("type")
                val statusIdx = c.getColumnIndex("status")
                val subIdx = c.getColumnIndex("sub_id")

                while (c.moveToNext()) {
                    val rawId = if (idIdx >= 0) c.getString(idIdx) ?: "" else ""
                    val msgId = "msg_$rawId"
                    if (deletedMessageIds.contains(msgId)) continue
                    if (resolvedNumericThreadId.isEmpty() && threadColIdx >= 0) {
                        val tid = c.getString(threadColIdx)
                        if (!tid.isNullOrBlank()) resolvedNumericThreadId = tid
                    }

                    val body = if (bodyIdx >= 0) c.getString(bodyIdx) ?: "" else ""
                    val date = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    val read = if (readIdx >= 0) c.getInt(readIdx) == 1 else true
                    val type = if (typeIdx >= 0) c.getInt(typeIdx) else 1
                    if (type == Telephony.Sms.MESSAGE_TYPE_DRAFT) continue
                    val statusVal = if (statusIdx >= 0) c.getInt(statusIdx) else -1
                    val subId = if (subIdx >= 0) c.getInt(subIdx) else -1

                    val isMe = type == 2 || type == 4 || type == 5 || type == 6
                    val sender = if (isMe) MessageSender.ME else MessageSender.THEM
                    val status = when {
                        type == 5 -> MessageStatus.FAILED
                        type == 4 || type == 6 -> MessageStatus.SENDING
                        type == 2 && statusVal == Telephony.Sms.STATUS_COMPLETE -> MessageStatus.DELIVERED
                        type == 2 && statusVal == Telephony.Sms.STATUS_FAILED -> MessageStatus.FAILED
                        type == 2 -> MessageStatus.SENT
                        read -> MessageStatus.READ
                        else -> MessageStatus.DELIVERED
                    }

                    val otp = OtpExtractor.detectOtp(body, !isMe && settings.smartMessaging)
                    val timeStr = formatTimeOnly(date, settings.use24HourTime)
                    val dateLabel = formatDateLabel(date, timeStr, settings)

                    messages.add(
                        Message(
                            id = msgId,
                            sender = sender,
                            text = body,
                            timestamp = timeStr,
                            dateTimestamp = date,
                            dateLabel = dateLabel,
                            simSlot = subToSlotMap[subId] ?: 1,
                            isOtp = otp.isOtp,
                            otpCode = otp.otpCode,
                            otpWarning = otp.otpWarning,
                            status = status,
                            outgoingRecipients = if (isMe && senderAddressIdx >= 0) listOfNotNull(c.getString(senderAddressIdx)) else emptyList(),
                            senderAddress = if (senderAddressIdx >= 0 && !isMe) c.getString(senderAddressIdx) else null
                        )
                    )
                }
            }

            if (resolvedNumericThreadId.isEmpty() && threadId.isNotBlank()) {
                resolvedNumericThreadId = getCachedConversation(threadId)?.id
                    ?.takeIf { it.all { ch -> ch.isDigit() } }
                    ?: runCatching { Telephony.Threads.getOrCreateThreadId(context, threadId).toString() }.getOrDefault("")
            }
            if (resolvedNumericThreadId.isNotEmpty() && resolvedNumericThreadId.all { it.isDigit() }) {
                val mmsMessages = mmsProviderRepository.queryMmsMessagesForThread(
                    threadId = resolvedNumericThreadId,
                    settings = settings,
                    subToSlotMap = subToSlotMap,
                    deletedMessageIds = deletedMessageIds
                )
                messages.addAll(mmsMessages)
            }

            val merged = messages.sortedBy { it.dateTimestamp }
            if (trashRead == null) {
                val cacheKey = getCachedConversation(threadId)?.id ?: threadId
                if (messageCacheBytes(merged) <= messagesCache.maxSize()) messagesCache.put(cacheKey, merged)
                else messagesCache.remove(cacheKey)
            }
            merged
        }

    override suspend fun sendSms(
        recipientAddress: String,
        body: String,
        simSlot: Int,
        subId: Int,
        threadId: String?,
        feedbackBatch: SmsFeedbackBatch?,
        retry: Message?
    ): Result<Message> = withContext(Dispatchers.IO) {
        var storedBody: String? = null
        var outboxUri: Uri? = null
        runCatching {
            check(isDefaultSmsAppSync()) { "Default SMS role required" }
            val cleanDest = recipientAddress.trim()
            require(cleanDest.isNotEmpty()) { "Recipient address cannot be empty" }
            require(body.isNotBlank()) { "Message body cannot be empty" }

            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                throw SecurityException("SEND_SMS permission is not granted")
            }

            val now = System.currentTimeMillis()
            val msgId = "msg_$now"
            val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
            val existing = retry?.takeUnless { it.id.startsWith("pending-") }
            val cleanBody = if (existing == null) settings.withSmsSignature(body) else existing.text

            storedBody = cleanBody
            val isAirplaneMode = Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0

            if (isAirplaneMode) {
                if (retry == null) runCatching {
                    val failValues = ContentValues().apply {
                        put("address", cleanDest)
                        put("body", cleanBody)
                        put("date", now)
                        put("read", 1)
                        put("type", 5)
                        put("status", 64)
                    }
                    outboxUri = context.contentResolver.insert(Uri.parse("content://sms/failed"), failValues)
                }
                val errMsg = "Airplane mode is active. Turn off airplane mode to send SMS."
                smsEventBus.tryEmit(SmsEvent.MessageStatusChanged(msgId, MessageStatus.FAILED, errMsg))
                throw IllegalStateException(errMsg)
            }

            val resolvedSubId = resolveSubId(simSlot, subId)
            val smsManager = resolveSmsManager(resolvedSubId)

            val initialValues = ContentValues().apply {
                put("address", cleanDest)
                put("body", cleanBody)
                put("date", now)
                put("read", 1)
                put("type", 4) // MESSAGE_TYPE_OUTBOX
                put("status", -1)
                if (resolvedSubId > 0) put("sub_id", resolvedSubId)
            }

            var resolvedThreadId = threadId?.takeIf { it.isNotBlank() } ?: ""
            val uri = if (existing != null) {
                context.contentResolver.retryFailedSms(existing, cleanDest, resolvedSubId)
            } else checkNotNull(context.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, initialValues)) {
                "Unable to save outgoing SMS"
            }
            outboxUri = uri
            val rowId = ContentUris.parseId(uri)
            val insertedId = "msg_$rowId"
            runCatching {
                context.contentResolver.query(uri, arrayOf("thread_id"), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val tid = c.getString(0)
                        if (!tid.isNullOrBlank()) resolvedThreadId = tid
                    }
                }
            }

            if (resolvedThreadId.isEmpty()) {
                resolvedThreadId = createOrGetThreadId(cleanDest)
            }

            // Clear any deletion tombstone for this thread
            runCatching {
                deletedTombstoneDao.deleteByTarget(resolvedThreadId, DeletedTombstoneEntity.TYPE_CONVERSATION)
            }

            val attempt = if (existing == null) insertedId else "$insertedId-$now"
            val sentIntent = Intent(context, ScheduledSmsReceiver::class.java).apply {
                putExtra(ScheduledSmsReceiver.EXTRA_SEND_ATTEMPT, attempt)
                action = ScheduledSmsReceiver.ACTION_SMS_SENT
                putExtra(ScheduledSmsReceiver.EXTRA_NORMAL_MSG_ID, insertedId)
                putExtra(ScheduledSmsReceiver.EXTRA_SMS_ROW_ID, rowId)
                feedbackBatch?.let {
                    putExtra(ScheduledSmsReceiver.EXTRA_FEEDBACK_BATCH_ID, it.id)
                    putExtra(ScheduledSmsReceiver.EXTRA_FEEDBACK_BATCH_INDEX, it.index)
                    putExtra(ScheduledSmsReceiver.EXTRA_FEEDBACK_BATCH_SIZE, it.size)
                }
            }
            val parts = smsManager.divideMessage(cleanBody)
            val sentIntents = ScheduledSmsReceiver.partCallbacks(context, sentIntent, attempt, parts.size)

            val deliveryIntents = if (settings.deliveryReportsEnabled) {
                val deliveryIntent = Intent(sentIntent).apply {
                    action = ScheduledSmsReceiver.ACTION_SMS_DELIVERED
                }
                ScheduledSmsReceiver.partCallbacks(context, deliveryIntent, attempt, parts.size)
            } else {
                null
            }

            val resolvedThreadIdFinal = resolvedThreadId
            val timeStr = formatTimeOnly(now, settings.use24HourTime)
            val sentMessage = Message(
                id = insertedId,
                outgoingRecipients = listOf(recipientAddress),
                sender = MessageSender.ME,
                text = cleanBody,
                timestamp = timeStr,
                dateTimestamp = now,
                dateLabel = "TODAY, $timeStr",
                simSlot = simSlot,
                status = MessageStatus.SENDING
            )
            suppressObserverClearUntilMs = System.currentTimeMillis() + 1500L
            if (resolvedThreadIdFinal.isNotEmpty()) {
                messagesCache.get(resolvedThreadIdFinal)?.let { existing ->
                    messagesCache.put(resolvedThreadIdFinal, existing.filterNot { it.id == insertedId } + sentMessage)
                }
            }
            invalidateConversations()
            smsEventBus.tryEmit(SmsEvent.MessageStatusChanged(insertedId, MessageStatus.SENDING, null, msgId))
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(cleanDest, null, parts, sentIntents, deliveryIntents)
            } else {
                smsManager.sendTextMessage(cleanDest, null, cleanBody, sentIntents.single(), deliveryIntents?.single())
            }
            sentMessage
        }.onFailure {
            outboxUri?.let { uri ->
                runCatching {
                    context.contentResolver.update(uri, ContentValues().apply {
                        put("type", Telephony.Sms.MESSAGE_TYPE_FAILED)
                        put("status", Telephony.Sms.STATUS_FAILED)
                    }, "type = 4", null)
                }
                invalidateConversations()
                smsEventBus.tryEmit(SmsEvent.MessageStatusChanged("msg_${uri.lastPathSegment}", MessageStatus.FAILED))
            }
            if (feedbackBatch != null) ScheduledSmsReceiver.playSendResult(
                context, feedbackBatch, SmsManager.RESULT_ERROR_GENERIC_FAILURE
            )
        }.recoverCatching { error ->
            val id = outboxUri?.lastPathSegment ?: throw error
            throw com.flowmessage.data.model.StoredSendFailure("msg_$id", storedBody, error)
        }
    }

    override suspend fun getMmsCapabilities(subId: Int): MmsCapabilities =
        withContext(Dispatchers.IO) {
            mmsCapabilityChecker.check(subId)
        }

    override suspend fun sendMms(
        recipients: List<String>,
        body: String?,
        attachments: List<PendingAttachment>,
        subject: String?,
        simSlot: Int,
        subId: Int,
        threadId: String?,
        retry: Message?
    ): Result<Message> = withContext(Dispatchers.IO) {
        val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
        val resolvedSubId = mmsCapabilityChecker.resolveActiveSubId(subId, simSlot)
        if (resolvedSubId <= 0) return@withContext Result.failure(IllegalStateException("Select an active MMS SIM."))
        val result = mmsSender.sendMms(
            recipients = recipients,
            body = body,
            attachments = attachments,
            subject = subject,
            simSlot = simSlot,
            requestedSubId = resolvedSubId,
            retry = retry?.takeUnless { it.id.startsWith("pending-") },
            threadId = threadId,
            settings = settings
        )
        result.onSuccess { sentMessage ->
            val resolvedThreadId = threadId?.takeIf { it.isNotBlank() }
                ?: mmsProviderRepository.getOrCreateThreadId(recipients)
            runCatching {
                deletedTombstoneDao.deleteByTarget(resolvedThreadId, DeletedTombstoneEntity.TYPE_CONVERSATION)
            }
            suppressObserverClearUntilMs = System.currentTimeMillis() + 1500L
            if (resolvedThreadId.isNotEmpty()) {
                // A fast callback may already have committed a terminal state.
                invalidateThreadMessages(resolvedThreadId)
            }
            invalidateConversations()
        }
        result
    }

    override suspend fun retrieveMms(mmsId: String, subId: Int): Result<List<MmsAttachment>> =
        withContext(Dispatchers.IO) {
            val cleanId = mmsId.removePrefix("mms_")
            val result = mmsSender.retrieveMms(cleanId, subId)
            val localThread = mmsProviderRepository.getLocalState(cleanId).threadId
            if (!localThread.isNullOrBlank()) {
                invalidateThreadMessages(localThread)
            }
            invalidateConversations()
            result
        }

    override suspend fun getMmsAttachmentUri(mmsId: String, partId: String): Uri? =
        withContext(Dispatchers.IO) {
            mmsProviderRepository.getMmsAttachmentFileOrUri(mmsId.removePrefix("mms_"), partId)
        }

    override suspend fun markConversationRead(threadId: String): Boolean = withContext(Dispatchers.IO) {
        if (!isDefaultSmsAppSync()) return@withContext false
        suppressObserverClearUntilMs = System.currentTimeMillis() + 1500L
        val updatedSms = runCatching {
            val values = ContentValues().apply {
                put("read", 1)
                put("seen", 1)
            }
            val column = if (threadId.isNotEmpty() && threadId.all { it.isDigit() }) "thread_id" else "address"
            context.contentResolver.update(
                Uri.parse("content://sms"),
                values,
                "$column = ? AND (COALESCE(read, 0) != 1 OR COALESCE(seen, 0) != 1)",
                arrayOf(threadId)
            )
        }.getOrDefault(0)
        val updatedMms = mmsProviderRepository.markThreadMmsRead(threadId, true)
        val updated = updatedSms + updatedMms

        updateCachedConversations { list ->
            list.map { if (it.id == threadId && it.unreadCount != 0) it.copy(unreadCount = 0) else it }
        }
        SmsReceiver.clearThreadHistory(threadId)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null) {
            val convoTag = "conversation_$threadId"
            val convoNotifId = NotificationHelper.BASE_NOTIFICATION_ID + (abs(threadId.hashCode()) % 10000)
            nm.cancel(convoTag, convoNotifId)
            NotificationHelper.updateGroupSummary(context, nm)
        }
        smsEventBus.tryEmit(SmsEvent.ConversationRead(threadId))
        updated > 0
    }

    override suspend fun markMessageRead(threadId: String, messageId: String, timestamp: Long): Boolean =
        withContext(Dispatchers.IO) {
            if (!isDefaultSmsAppSync()) return@withContext false
            val nativeThread = threadId.toLongOrNull() ?: return@withContext false
            val mms = messageId.startsWith("mms_")
            val prefix = if (mms) "mms_" else "msg_"
            val nativeId = messageId.removePrefix(prefix).takeIf { messageId.startsWith(prefix) }
                ?.toLongOrNull() ?: return@withContext false
            val updated = runCatching {
                context.contentResolver.update(
                    Uri.parse(if (mms) "content://mms/$nativeId" else "content://sms/$nativeId"),
                    ContentValues().apply { put("read", 1); put("seen", 1) },
                    "thread_id = ? AND read = 0 AND ${if (mms) "msg_box" else "type"} = 1 AND (date = ? OR date = ?)",
                    arrayOf(nativeThread.toString(), timestamp.toString(), (if (mms) timestamp / 1000L else timestamp).toString())
                )
            }.getOrDefault(0)
            if (updated > 0) {
                invalidateThreadMessages(threadId)
                invalidateConversations()
            }
            updated > 0
        }

    override suspend fun markConversationUnread(threadId: String): Boolean = withContext(Dispatchers.IO) {
        if (!isDefaultSmsAppSync()) return@withContext false
        suppressObserverClearUntilMs = System.currentTimeMillis() + 1500L
        val updated = runCatching {
            val values = ContentValues().apply {
                put("read", 0)
                put("seen", 0)
            }
            if (threadId.all { it.isDigit() } && threadId.isNotEmpty()) {
                context.contentResolver.update(Uri.parse("content://sms"), values, "thread_id = ?", arrayOf(threadId))
            } else {
                context.contentResolver.update(Uri.parse("content://sms"), values, "address = ?", arrayOf(threadId))
            }
        }.getOrDefault(0)
        val updatedMms = mmsProviderRepository.markThreadMmsRead(threadId, false)
        invalidateConversations()
        smsEventBus.tryEmit(SmsEvent.ConversationRead(threadId))
        (updated + updatedMms) > 0
    }

    override suspend fun createOrGetThreadId(address: String): String = withContext(Dispatchers.IO) {
        try {
            Telephony.Threads.getOrCreateThreadId(context, address).toString()
        } catch (_: Exception) {
            address
        }
    }

    override suspend fun clearConversationMessages(threadId: String): Boolean =
        moveToTrash(threadId, groupAsConversation = true)

    override suspend fun deleteConversation(threadId: String): Boolean =
        deleteConversations(listOf(threadId))

    override suspend fun deleteConversations(threadIds: List<String>): Boolean = withContext(Dispatchers.IO) {
        val requested = threadIds.toSet()
        if (requested.isEmpty()) return@withContext true
        trashMutex.withLock {
            pendingConversationDeletes.value = requested
            try {
                val conversations = conversationResults.value.orEmpty().associateBy { it.id }
                val trashRead = TrashRead(
                    settings = settingsDataStore.getSettings(),
                    deletedMessageIds = deletedTombstoneDao
                        .getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toSet(),
                    subToSlotMap = buildSubIdToSlotMap()
                )
                val now = System.currentTimeMillis()
                val entries = requested.mapNotNull { threadId ->
                    val messages = loadThreadMessages(threadId, forceRefresh = true, trashRead = trashRead)
                        .filterNot { it.isScheduled }
                    messages.takeIf { it.isNotEmpty() }?.let {
                        trashEntry(threadId, conversations[threadId], it, now, groupAsConversation = true)
                    }
                }
                if (entries.isNotEmpty()) {
                    saveTrashEntries(entries)
                    val moved = entries.mapTo(HashSet()) { it.threadId }
                    synchronized(conversationCacheLock) {
                        invalidateConversations()
                        conversationResults.value = conversationResults.value?.filterNot { it.id in moved }
                    }
                    entries.forEach { entry ->
                        SmsReceiver.clearThreadHistory(entry.threadId)
                        notifyMessagesMovedToTrash(entry.threadId, entry.messageIds().toSet())
                    }
                }
                entries.size == requested.size
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not move conversations to Trash", error)
                false
            } finally {
                pendingConversationDeletes.value = emptySet()
            }
        }
    }

    override suspend fun deleteMessage(threadId: String, messageId: String): Boolean =
        deleteMessages(threadId, listOf(messageId))

    override suspend fun deleteMessages(threadId: String, messageIds: List<String>): Boolean =
        messageIds.isEmpty() || moveToTrash(threadId, selectedIds = messageIds.toSet())

    private suspend fun moveToTrash(
        threadId: String,
        selectedIds: Set<String>? = null,
        groupAsConversation: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        trashMutex.withLock {
            val messages = getMessagesForThread(threadId, forceRefresh = true)
                .filter { !it.isScheduled && (selectedIds == null || it.id in selectedIds) }
            if (messages.isEmpty()) return@withLock false

            val now = System.currentTimeMillis()
            val conversation = conversationResults.value?.firstOrNull { it.id == threadId }
            val groups = if (groupAsConversation) listOf(messages) else messages.map(::listOf)
            val entries = groups.map { group ->
                trashEntry(threadId, conversation, group, now, groupAsConversation)
            }
            saveTrashEntries(entries)
            refreshTrashedThreads(listOf(threadId))
            notifyMessagesMovedToTrash(threadId, messages.mapTo(HashSet()) { it.id })
            true
        }
    }

    private fun trashEntry(
        threadId: String,
        conversation: Conversation?,
        messages: List<Message>,
        now: Long,
        groupAsConversation: Boolean
    ): TrashedItemEntity {
        val latest = messages.last()
        val itemKey = if (groupAsConversation) "conv:$threadId" else "msg:${latest.id}"
        return TrashedItemEntity(
            id = "$itemKey:$now",
            threadId = threadId,
            title = conversation?.title?.ifBlank { threadId } ?: threadId,
            subtitle = conversation?.subtitle,
            previewText = latest.text.ifBlank { latest.subject.orEmpty().ifBlank { "Attachment" } },
            simSlot = latest.simSlot ?: conversation?.simSlot,
            messageTimestampMs = latest.dateTimestamp,
            deletedAt = now,
            expiresAt = now + TrashedItemEntity.RETENTION_MS,
            providerMessageIds = messages.joinToString(",") { it.id }
        )
    }

    private suspend fun saveTrashEntries(entries: List<TrashedItemEntity>) = database.withTransaction {
        trashedItemDao.upsertAll(entries)
        entries.forEach { entry ->
            deletedTombstoneDao.upsertAll(entry.messageIds().map(DeletedTombstoneEntity::forMessage))
        }
    }

    private fun notifyMessagesMovedToTrash(threadId: String, messageIds: Set<String>) {
        invalidateThreadMessages(threadId)
        com.flowmessage.system.OtpNotification.invalidate(context, threadId, messageIds)
        smsEventBus.tryEmit(SmsEvent.MessagesMovedToTrash(threadId, messageIds))
    }

    override fun observeTrashedItems(): Flow<List<TrashedItem>> =
        trashedItemDao.observeActive(System.currentTimeMillis())
            .onStart {
                observationScope.launch {
                    trashMutex.withLock {
                        try {
                            deleteTrashEntries(trashedItemDao.getExpired(System.currentTimeMillis()))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w(TAG, "Could not clean up expired Trash items", error)
                        }
                    }
                }
            }
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun restoreTrashedItems(ids: List<String>): Int = withContext(Dispatchers.IO) {
        trashMutex.withLock {
            val now = System.currentTimeMillis()
            val restorable = ids.distinct().chunked(500).flatMap { trashedItemDao.getByIds(it) }
                .filter { it.expiresAt > now && it.messageIds().isNotEmpty() }
            database.withTransaction {
                restorable.flatMap { it.messageIds() }.chunked(500).forEach { messageIds ->
                    deletedTombstoneDao.deleteByTargets(messageIds, DeletedTombstoneEntity.TYPE_MESSAGE)
                }
                restorable.map { it.id }.chunked(500).forEach { trashedItemDao.deleteByIds(it) }
            }
            if (restorable.isNotEmpty()) refreshTrashedThreads(restorable.map { it.threadId })
            restorable.size
        }
    }

    override suspend fun permanentlyDeleteTrashedItems(ids: List<String>): Int = withContext(Dispatchers.IO) {
        trashMutex.withLock {
            deleteTrashEntries(ids.distinct().chunked(500).flatMap { trashedItemDao.getByIds(it) })
        }
    }

    override suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        trashMutex.withLock { deleteTrashEntries(trashedItemDao.getAll()) }
    }

    private suspend fun deleteTrashEntries(entries: List<TrashedItemEntity>): Int {
        if (entries.isEmpty()) return 0
        val messageIdsByEntry = entries.associateWith { it.messageIds() }
        val removed = HashSet<String>()
        if (isDefaultSmsAppSync()) {
            val (mmsIds, smsIds) = messageIdsByEntry.values.flatten().distinct()
                .partition { it.startsWith("mms_") }
            for (batch in smsIds.chunked(500)) {
                currentCoroutineContext().ensureActive()
                removed.addAll(deleteRetainedSms(batch))
            }
            for (id in mmsIds) {
                currentCoroutineContext().ensureActive()
                if (deleteRetainedMessage(id, isMms = true)) removed.add(id)
            }
        }

        val deletedEntries = mutableListOf<String>()
        val partialEntries = mutableListOf<TrashedItemEntity>()
        for ((entry, ids) in messageIdsByEntry) {
            val remaining = ids.filterNot(removed::contains)
            if (remaining.isEmpty()) {
                deletedEntries.add(entry.id)
            } else if (remaining.size < ids.size) {
                partialEntries.add(entry.copy(providerMessageIds = remaining.joinToString(",")))
            }
        }
        if (removed.isEmpty() && deletedEntries.isEmpty()) return 0
        database.withTransaction {
            removed.chunked(500).forEach { ids ->
                deletedTombstoneDao.deleteByTargets(ids, DeletedTombstoneEntity.TYPE_MESSAGE)
                val smsIds = ids.filterNot { it.startsWith("mms_") }
                if (smsIds.isNotEmpty()) smsReplyEvidenceDao.deleteEvidence(smsIds)
            }
            deletedEntries.chunked(500).forEach { trashedItemDao.deleteByIds(it) }
            if (partialEntries.isNotEmpty()) trashedItemDao.upsertAll(partialEntries)
        }
        return deletedEntries.size
    }

    private fun deleteRetainedSms(messageIds: List<String>): List<String> {
        val providerIds = messageIds.mapNotNull { id ->
            id.substringAfter('_').toLongOrNull()?.let { id to it.toString() }
        }.toMap()
        if (providerIds.isEmpty()) return emptyList()
        val args = providerIds.values.distinct().toTypedArray()
        val selection = "_id IN (${args.joinToString(",") { "?" }})"
        val resolver = context.contentResolver
        val uri = Telephony.Sms.CONTENT_URI
        try {
            if (resolver.delete(uri, selection, args) == args.size) return providerIds.keys.toList()
            val remaining = resolver.query(uri, arrayOf("_id"), selection, args, null)?.use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            if (remaining != null) return providerIds.filterValues { it !in remaining }.keys.toList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Bulk SMS deletion failed, retrying by message URI", error)
        }
        return providerIds.keys.filter { deleteRetainedMessage(it, isMms = false) }
    }

    private fun deleteRetainedMessage(messageId: String, isMms: Boolean): Boolean {
        val id = messageId.substringAfter('_').toLongOrNull() ?: return false
        val source = if (isMms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
        val uri = ContentUris.withAppendedId(source, id)
        return try {
            val count = if (isMms) mmsProviderRepository.deleteMmsMessage(messageId)
            else context.contentResolver.delete(uri, null, null)
            count > 0 || context.contentResolver.query(uri, arrayOf("_id"), null, null, null)
                ?.use { !it.moveToFirst() } == true
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            Log.w(TAG, "Could not permanently delete a message from Trash", error)
            false
        }
    }

    private fun refreshTrashedThreads(threadIds: List<String>) {
        threadIds.distinct().forEach { invalidateThreadMessages(it) }
        invalidateConversations()
    }

    override suspend fun setPinned(threadId: String, pinned: Boolean) {
        updateMetadata(threadId) { it.copy(isPinned = pinned) }
    }

    override suspend fun setMuted(threadId: String, muted: Boolean) {
        updateMetadata(threadId) { it.copy(isMuted = muted) }
        val currentMuted = settingsDataStore.getMutedContacts().toMutableSet()
        if (muted) currentMuted.add(threadId) else currentMuted.remove(threadId)
        settingsDataStore.syncMutedContacts(currentMuted)
        smsEventBus.tryEmit(SmsEvent.ContactMuted(threadId, ""))
    }

    private val blocklistMutex = Mutex()

    override suspend fun setBlocked(conversation: Conversation, blocked: Boolean): Boolean = try {
        blocklistMutex.withLock {
            if (conversation.isGroup) {
                updateMetadata(conversation.id) { it.copy(isBlocked = blocked) }
                return@withLock true
            }
            val address = conversation.phoneNumber.orEmpty()
            val number = BlocklistEvaluator.normalizePhoneNumber(address)
            if (number.isBlank() || number == "+" || address.equals("Unknown", ignoreCase = true)) {
                return@withLock false
            }

            // Clear an old thread flag before removing its rule so an interrupted unblock cannot migrate it back.
            if (!blocked) threadMetadataDao.clearBlocked(listOf(conversation.id))
            val updated = settingsDataStore.updateSettings { current ->
                val blockRegion = BlockAddress.region(context)
                val status = BlocklistEvaluator.evaluateSmsBlockStatus(
                    address, current.blockedEntries, current.exceptionEntries, blockRegion
                )
                when {
                    blocked && status.isBlocked -> current
                    blocked -> current.withBlockedNumbers(listOf(number))
                    else -> current.copy(blockedEntries = current.blockedEntries.filterNot { entry ->
                        BlocklistEvaluator.evaluateSmsBlockStatus(address, listOf(entry), emptyList(), blockRegion).isBlocked
                    })
                }
            }
            if (blocked && !BlocklistEvaluator.evaluateSmsBlockStatus(
                    address, updated.blockedEntries, updated.exceptionEntries, BlockAddress.region(context)
                ).isBlocked
            ) {
                return@withLock false
            }
            if (blocked) threadMetadataDao.clearBlocked(listOf(conversation.id))
            true
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Log.w(TAG, "Could not update sender block status")
        false
    }

    private suspend fun migrateLegacyBlocks(legacyBlocks: List<Pair<String, String>>): AppSettings =
        blocklistMutex.withLock {
            val stillBlocked = threadMetadataDao.getAll().filter { it.isBlocked }.mapTo(hashSetOf()) { it.threadId }
            val resolved = legacyBlocks.mapNotNull { (threadId, address) ->
                if (threadId !in stillBlocked || address.equals("Unknown", ignoreCase = true)) return@mapNotNull null
                val number = BlocklistEvaluator.normalizePhoneNumber(address)
                if (number.isBlank() || number == "+") null else threadId to number
            }
            if (resolved.isEmpty()) return@withLock settingsDataStore.getSettings()

            val updated = settingsDataStore.updateSettings { it.withBlockedNumbers(resolved.map { pair -> pair.second }) }
            // Keep the thread block until the number rule is durable.
            resolved.map { it.first }.chunked(500).forEach { threadMetadataDao.clearBlocked(it) }
            updated
        }

    private fun AppSettings.withBlockedNumbers(numbers: List<String>): AppSettings {
        val known = blockedEntries.mapTo(hashSetOf()) {
            BlocklistEvaluator.normalizePhoneNumber(it.number).lowercase()
        }
        val newNumbers = numbers.filter { known.add(it.lowercase()) }
        if (newNumbers.isEmpty()) return this
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        return copy(blockedEntries = blockedEntries + newNumbers.map { number ->
            BlockedEntry(id = UUID.randomUUID().toString(), number = number, addedAt = today)
        })
    }

    override suspend fun setFavorite(threadId: String, favorite: Boolean) {
        updateMetadata(threadId) { it.copy(isFavorite = favorite) }
    }

    override suspend fun setArchived(threadId: String, archived: Boolean) {
        updateMetadata(threadId) { it.copy(isArchived = archived) }
        updateCachedConversations { cached ->
            cached.map { conv ->
                if (conv.id == threadId) conv.copy(isArchived = archived) else conv
            }
        }
    }

    override suspend fun setArchivedBatch(threadIds: List<String>, archived: Boolean) {
        if (threadIds.isEmpty()) return
        val idSet = threadIds.toSet()
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            for (threadId in idSet) {
                val current = threadMetadataDao.getByThreadId(threadId)
                    ?: ThreadMetadataEntity(threadId = threadId)
                if (current.isArchived != archived) {
                    threadMetadataDao.upsert(current.copy(isArchived = archived, updatedAt = now))
                }
            }
        }
        updateCachedConversations { cached ->
            cached.map { conv ->
                if (conv.id in idSet) conv.copy(isArchived = archived) else conv
            }
        }
    }

    override suspend fun setSimSlot(threadId: String, simSlot: Int) {
        val slot = simSlot.coerceIn(1, 2)
        updateMetadata(threadId) { it.copy(simSlot = slot) }
        updateCachedConversations { conversations ->
            conversations.map { if (it.id == threadId) it.copy(simSlot = slot) else it }
        }
    }

    override suspend fun toggleFavoriteMessage(threadId: String, messageId: String) {
        withContext(Dispatchers.IO) {
            val existing = threadMetadataDao.getByThreadId(threadId) ?: ThreadMetadataEntity(threadId = threadId)
            val set = decodeStringSet(existing.favoriteMessageIdsJson).toMutableSet()
            if (!set.add(messageId)) {
                set.remove(messageId)
            }
            val frozen = set.toSet()
            favoritesCache.put(threadId, frozen)
            threadMetadataDao.upsert(
                existing.copy(
                    favoriteMessageIdsJson = json.encodeToString(frozen.toList()),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun getFavoriteMessageIds(threadId: String): Set<String> = withContext(Dispatchers.IO) {
        favoritesCache.get(threadId)?.let { return@withContext it }
        val existing = threadMetadataDao.getByThreadId(threadId)
        val decoded = if (existing != null) decodeStringSet(existing.favoriteMessageIdsJson) else emptySet()
        favoritesCache.put(threadId, decoded)
        decoded
    }

    override suspend fun getSimCards(): List<SimCardInfo> = withContext(Dispatchers.IO) {
        simCardsCache.get()?.let { return@withContext it }
        val list = mutableListOf<SimCardInfo>()
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val activeSubs = runCatching { subManager?.activeSubscriptionInfoList }.getOrNull()
            if (!activeSubs.isNullOrEmpty()) {
                for (sub in activeSubs) {
                    @Suppress("DEPRECATION")
                    val api33Number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching { subManager?.getPhoneNumber(sub.subscriptionId) }.getOrNull()
                    } else {
                        null
                    }
                    @Suppress("DEPRECATION")
                    val subNumber = runCatching { sub.number }.getOrNull()
                    @Suppress("DEPRECATION")
                    val line1Number = runCatching {
                        telephonyManager?.createForSubscriptionId(sub.subscriptionId)?.line1Number
                    }.getOrNull()
                    val number = listOf(api33Number, subNumber, line1Number)
                        .firstOrNull { !it.isNullOrBlank() }
                        .orEmpty()
                    list.add(
                        SimCardInfo(
                            slotIndex = sub.simSlotIndex,
                            carrierName = sub.displayName?.toString()
                                ?: sub.carrierName?.toString()
                                ?: "SIM ${sub.simSlotIndex + 1}",
                            phoneNumber = number,
                            subId = sub.subscriptionId
                        )
                    )
                }
            }
        }
        if (list.isEmpty()) {
            list.add(SimCardInfo(slotIndex = 0, carrierName = "Primary SIM", phoneNumber = "", subId = -1))
        }
        val sorted = list.sortedBy { it.slotIndex }
        simCardsCache.set(sorted)
        sorted
    }

    override suspend fun getDeviceContacts(includeAllNumbers: Boolean): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext emptyList()
        }

        val result = mutableListOf<DeviceContact>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val seen = HashSet<String>()

                while ((includeAllNumbers || result.size < 500) && cursor.moveToNext()) {
                    val id = if (idIdx >= 0) cursor.getString(idIdx) ?: "" else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Unknown" else "Unknown"
                    val number = if (numberIdx >= 0) cursor.getString(numberIdx) ?: "" else ""
                    val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val cleanNum = BlockAddress.asciiDigits(number).filter { it in '0'..'9' || it == '+' }

                    val key = if (includeAllNumbers) "$id:$cleanNum" else cleanNum
                    if (cleanNum.isNotEmpty() && seen.add(key)) {
                        result.add(
                            DeviceContact(
                                id = id,
                                name = name,
                                phoneNumber = number,
                                photoUri = photoUri
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            Log.w(TAG, "Could not read device contacts")
        }
        result
    }

    override suspend fun isDefaultSmsApp(): Boolean = NotificationHelper.isDefaultSmsApp(context)

    override fun isDefaultSmsAppSync(): Boolean = NotificationHelper.isDefaultSmsApp(context).also {
        lastDefaultSmsStatus.compareAndSet(null, it)
    }

    override suspend fun requestDefaultSmsRole(): RoleRequestResult {
        if (isDefaultSmsApp()) {
            return RoleRequestResult(
                isDefault = true,
                success = true,
                status = RoleRequestStatus.ALREADY_DEFAULT
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager == null || !roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                return RoleRequestResult(
                    isDefault = false,
                    success = false,
                    status = RoleRequestStatus.ROLE_UNAVAILABLE,
                    canOpenSettings = true,
                    reason = "RoleManager.ROLE_SMS is not available on this device"
                )
            }
        }
        return RoleRequestResult(
            isDefault = false,
            success = false,
            status = RoleRequestStatus.NO_ACTIVITY,
            canOpenSettings = true,
            reason = "Launch buildDefaultSmsRoleIntent() from ActivityResultLauncher"
        )
    }

    override fun buildDefaultSmsRoleIntent(): Intent? {
        if (isDefaultSmsAppSync()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                } else {
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun refreshDefaultSmsStatus(): Boolean {
        val isDefault = NotificationHelper.isDefaultSmsApp(context)
        val previous = lastDefaultSmsStatus.getAndSet(isDefault)
        if (previous != null && previous != isDefault) {
            smsEventBus.tryEmit(SmsEvent.DefaultSmsRoleChanged(isDefault))
        }
        return isDefault
    }

    override suspend fun getNotificationDiagnostics(): NotificationDiagnostics =
        withContext(Dispatchers.IO) {
            NotificationHelper.getNotificationDiagnostics(context)
        }

    override suspend fun sendTestNotification(): Boolean = withContext(Dispatchers.IO) {
        try {
            NotificationHelper.postTest(context)
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun setActiveConversation(conversationId: String?) {
        SmsForegroundState.activeConversationId = conversationId
    }

    private suspend fun updateMetadata(
        threadId: String,
        transform: (ThreadMetadataEntity) -> ThreadMetadataEntity
    ) {
        withContext(Dispatchers.IO) {
            val current = threadMetadataDao.getByThreadId(threadId)
                ?: ThreadMetadataEntity(threadId = threadId)
            threadMetadataDao.upsert(
                transform(current).copy(updatedAt = System.currentTimeMillis())
            )
        }
    }

    private fun decodeStringSet(rawJson: String): Set<String> {
        return runCatching {
            json.decodeFromString<List<String>>(rawJson).toSet()
        }.getOrDefault(emptySet())
    }

    private fun buildSubIdToSlotMap(): Map<Int, Int> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyMap()
        }
        return try {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            subManager?.activeSubscriptionInfoList?.associate { it.subscriptionId to (it.simSlotIndex + 1) }
                ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun resolveSubId(simSlot: Int, fallbackSubId: Int): Int {
        if (fallbackSubId > 0) return fallbackSubId
        var subId = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                val activeSubs = subManager?.activeSubscriptionInfoList
                if (!activeSubs.isNullOrEmpty()) {
                    val targetSlot = if (simSlot > 1) 1 else 0
                    activeSubs.firstOrNull { it.simSlotIndex == targetSlot }?.let {
                        subId = it.subscriptionId
                    }
                }
            }
        }
        return subId
    }

    private fun resolveSmsManager(subId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && subId > 0) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
        } else if (subId > 0) {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun loadCanonicalAddresses(): Map<Long, String> {
        val map = HashMap<Long, String>(256)
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms-sms/canonical-addresses"),
                arrayOf("_id", "address"),
                null,
                null,
                null
            )?.use { c ->
                val idIdx = c.getColumnIndex("_id")
                val addrIdx = c.getColumnIndex("address")
                while (c.moveToNext()) {
                    if (idIdx >= 0 && addrIdx >= 0) {
                        val id = c.getLong(idIdx)
                        val addr = c.getString(addrIdx)
                        if (!addr.isNullOrBlank()) {
                            map[id] = addr
                        }
                    }
                }
            }
        }
        return map
    }

    private fun queryUnreadCountsByThread(): Map<String, Int> {
        val counts = HashMap<String, Int>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://sms"),
                arrayOf("thread_id"),
                "read = 0",
                null,
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val tid = c.getString(0) ?: continue
                    counts[tid] = (counts[tid] ?: 0) + 1
                }
            }
        }
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms"),
                arrayOf("thread_id"),
                "read = 0 AND msg_box != 3",
                null,
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val tid = c.getString(0) ?: continue
                    counts[tid] = (counts[tid] ?: 0) + 1
                }
            }
        }
        return counts
    }

    private fun queryRecentSimSlots(
        threadCount: Int,
        subToSlotMap: Map<Int, Int>
    ): Map<String, Int> {
        val slots = HashMap<String, Int>(threadCount)
        val scanLimit = (threadCount * 4).coerceIn(100, 1000)
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://sms"),
                arrayOf("thread_id", "sub_id"),
                null,
                null,
                "date DESC"
            )?.use { c ->
                var scanned = 0
                while (c.moveToNext() && scanned < scanLimit && slots.size < threadCount) {
                    scanned++
                    val tid = c.getString(0) ?: continue
                    if (!slots.containsKey(tid)) {
                        val subId = c.getInt(1)
                        slots[tid] = subToSlotMap[subId] ?: 1
                    }
                }
            }
        }
        return slots
    }

    private fun preloadContactsIntoCache() {
        if (contactsPreloaded) return
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                ),
                null,
                null,
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val rawNumber = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val photoUri = if (c.columnCount > 2) c.getString(2) else null
                    val details = ContactDetails(name = name, photoUri = photoUri, saved = true)
                    val normalized = BlocklistUtils.normalizePhoneNumber(rawNumber)
                    if (normalized.isNotEmpty()) {
                        batchContactsByNormalized.putIfAbsent(normalized, details)
                        if (normalized.length >= 7) {
                            val suffix = normalized.takeLast(minOf(10, normalized.length))
                            batchContactsBySuffix.putIfAbsent(suffix, details)
                        }
                    }
                }
            }
            contactsPreloaded = true
        }
    }

    private fun getContactDetails(phoneNumber: String): ContactDetails {
        if (phoneNumber.isBlank()) return ContactDetails(null, null)
        if (!phoneNumber.any { it.isDigit() }) return ContactDetails(phoneNumber, null)
        contactDetailsCache.get(phoneNumber)?.let { return it }

        if (contactsPreloaded) {
            val normalized = BlocklistUtils.normalizePhoneNumber(phoneNumber)
            val fromBatch = batchContactsByNormalized[normalized]
                ?: if (normalized.length >= 7) {
                    batchContactsBySuffix[normalized.takeLast(minOf(10, normalized.length))]
                } else {
                    null
                }
            if (fromBatch != null) {
                contactDetailsCache.put(phoneNumber, fromBatch)
                return fromBatch
            }
            val miss = ContactDetails(null, null)
            contactDetailsCache.put(phoneNumber, miss)
            return miss
        }

        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return ContactDetails(null, null)
        }
        val resolved = try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
                ),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    ContactDetails(
                        name = c.getString(0)?.takeIf { it.isNotBlank() },
                        photoUri = if (c.columnCount > 1) c.getString(1) else null,
                        saved = true
                    )
                } else {
                    ContactDetails(null, null)
                }
            } ?: ContactDetails(null, null)
        } catch (_: Exception) {
            ContactDetails(null, null)
        }
        contactDetailsCache.put(phoneNumber, resolved)
        return resolved
    }

    private fun computeTodayStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun getCachedFormatter(pattern: String): SimpleDateFormat {
        val map = dateFormatterCache.get()!!
        return map.getOrPut(pattern) { SimpleDateFormat(pattern, Locale.getDefault()) }
    }

    private fun isToday(millis: Long): Boolean {
        if (millis <= 0L) return false
        return millis >= computeTodayStartMillis()
    }

    private fun formatTimeOnly(millis: Long, use24Hour: Boolean): String {
        if (millis <= 0L) return ""
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return getCachedFormatter(pattern).format(Date(millis))
    }

    private fun formatConversationTimestamp(
        millis: Long,
        settings: AppSettings,
        todayStartMs: Long = computeTodayStartMillis()
    ): String {
        if (millis <= 0L) return ""
        return if (millis >= todayStartMs) {
            formatTimeOnly(millis, settings.use24HourTime)
        } else {
            formatDateByOption(millis, settings.dateFormat)
        }
    }

    private fun formatDateLabel(millis: Long, timeStr: String, settings: AppSettings): String {
        if (millis <= 0L) return "Recent"
        return if (isToday(millis)) {
            "TODAY, $timeStr"
        } else {
            "${formatDateByOption(millis, settings.dateFormat)}, $timeStr"
        }
    }

    private fun formatDateByOption(millis: Long, option: DateFormatOption): String {
        val locale = Locale.getDefault()
        if (locale.language == "fa" || locale.language == "ar") {
            return com.flowmessage.util.DateFormatter.formatDate(millis, option, locale)
        }
        val pattern = when (option) {
            DateFormatOption.DD_DOT_MM_DOT_YYYY -> "dd.MM.yyyy"
            DateFormatOption.DD_SLASH_MM_SLASH_YYYY -> "dd/MM/yyyy"
            DateFormatOption.MM_SLASH_DD_SLASH_YYYY -> "MM/dd/yyyy"
            DateFormatOption.DD_DASH_MM_DASH_YYYY -> "dd-MM-yyyy"
            DateFormatOption.MM_DASH_DD_DASH_YYYY -> "MM-dd-yyyy"
            DateFormatOption.YYYY_DASH_MM_DASH_DD -> "yyyy-MM-dd"
            DateFormatOption.DD_MONTH_YYYY -> "dd MMMM yyyy"
            DateFormatOption.MONTH_DD_YYYY -> "MMMM dd, yyyy"
        }
        return getCachedFormatter(pattern).format(Date(millis))
    }
}

internal fun android.content.ContentResolver.retryFailedSms(
    existing: Message, cleanDest: String, resolvedSubId: Int
): Uri {
    val cleanBody = existing.text
    require(existing.id.startsWith("msg_") && existing.status == MessageStatus.FAILED)
    val id = existing.id.removePrefix("msg_").toLong()
    val values = ContentValues().apply {
        put("type", Telephony.Sms.MESSAGE_TYPE_OUTBOX)
        put("status", Telephony.Sms.STATUS_NONE)
        put("error_code", 0)
        if (resolvedSubId > 0) put("sub_id", resolvedSubId)
    }
    val updated = update(Telephony.Sms.CONTENT_URI, values,
        "_id = ? AND address = ? AND body = ? AND (type = 5 OR (type = 2 AND status = 64))",
        arrayOf(id.toString(), cleanDest, cleanBody))
    check(updated == 1) { "Message is no longer available for retry" }
    return ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
}
