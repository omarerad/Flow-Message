package com.flowmessage.system

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class SystemBlockedNumber(val id: Long, val original: String, val e164: String?)

internal enum class SystemBlocklistAccess { LOADING, AVAILABLE, SMS_ROLE_REQUIRED, UNAVAILABLE }

internal data class SystemBlocklistSnapshot(
    val access: SystemBlocklistAccess = SystemBlocklistAccess.LOADING,
    val numbers: List<SystemBlockedNumber> = emptyList()
)

internal data class BlockChanges(val succeeded: Int = 0, val alreadyApplied: Int = 0, val failed: Int = 0) {
    operator fun plus(other: BlockChanges) = BlockChanges(
        succeeded + other.succeeded, alreadyApplied + other.alreadyApplied, failed + other.failed
    )
}

@Singleton
internal class SystemBlocklist @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver = context.contentResolver
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val mutableSnapshot = MutableStateFlow(SystemBlocklistSnapshot())
    val snapshot = mutableSnapshot.asStateFlow()
    private var registered = false
    private val consumers = AtomicInteger()
    private val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) { changes.trySend(Unit) }
    }

    init {
        scope.launch {
            for (event in changes) {
                delay(180)
                changes.tryReceive()
                lock.withLock {
                    if (consumers.get() > 0) reload() else stopObserving()
                }
            }
        }
    }

    // Called by resumed blocklist surfaces. One observer is shared across all surfaces.
    fun resume() {
        if (consumers.incrementAndGet() != 1) return
        scope.launch {
            lock.withLock {
                if (consumers.get() > 0) reload()
            }
        }
    }

    fun pause() {
        if (consumers.decrementAndGet() != 0) return
        scope.launch {
            lock.withLock {
                if (consumers.get() == 0) stopObserving()
            }
        }
    }

    fun refresh() { changes.trySend(Unit) }

    fun invalidateAccess() {
        mutableSnapshot.value = SystemBlocklistSnapshot()
        refresh()
    }

    private fun stopObserving() {
        if (!registered) return
        runCatching { resolver.unregisterContentObserver(observer) }
        registered = false
    }

    private fun access(): SystemBlocklistAccess = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.N -> SystemBlocklistAccess.UNAVAILABLE
        !NotificationHelper.isDefaultSmsApp(context) -> SystemBlocklistAccess.SMS_ROLE_REQUIRED
        !BlockedNumberContract.canCurrentUserBlockNumbers(context) -> SystemBlocklistAccess.UNAVAILABLE
        else -> SystemBlocklistAccess.AVAILABLE
    }

    private fun reload(): SystemBlocklistSnapshot {
        val state = try {
            val access = access()
            if (access != SystemBlocklistAccess.AVAILABLE) {
                SystemBlocklistSnapshot(access)
            } else {
                if (consumers.get() > 0 && !registered) {
                    // A provider can support queries yet reject observer registration.
                    registered = runCatching {
                        resolver.registerContentObserver(BlockedNumbers.CONTENT_URI, true, observer)
                    }.isSuccess
                }
                val rows = resolver.query(
                    BlockedNumbers.CONTENT_URI,
                    arrayOf(BlockedNumbers.COLUMN_ID, BlockedNumbers.COLUMN_ORIGINAL_NUMBER, BlockedNumbers.COLUMN_E164_NUMBER),
                    null, null, null
                )?.use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val original = cursor.getString(1) ?: continue
                            add(SystemBlockedNumber(cursor.getLong(0), original, cursor.getString(2)))
                        }
                    }
                }
                if (rows == null) SystemBlocklistSnapshot(SystemBlocklistAccess.UNAVAILABLE)
                else SystemBlocklistSnapshot(SystemBlocklistAccess.AVAILABLE, rows)
            }
        } catch (_: RuntimeException) {
            SystemBlocklistSnapshot(SystemBlocklistAccess.UNAVAILABLE)
        }
        if (state.access != SystemBlocklistAccess.AVAILABLE) stopObserving()
        mutableSnapshot.value = state
        return state
    }

    @Suppress("DEPRECATION")
    fun isEmergency(number: String): Boolean {
        val manager = context.getSystemService(TelephonyManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { manager?.isEmergencyNumber(number) }.getOrNull()
                ?: PhoneNumberUtils.isEmergencyNumber(number)
        } else PhoneNumberUtils.isEmergencyNumber(number)
    }

    suspend fun add(numbers: List<String>): BlockChanges = mutate(numbers) { original ->
        val number = BlockAddress.number(original) ?: return@mutate BlockChanges(failed = 1)
        if (isEmergency(number)) return@mutate BlockChanges(failed = 1)
        val e164 = BlockAddress.e164(number, BlockAddress.region(context))
        val providerAddress = if (e164 == null) number else BlockAddress.asciiDigits(original)
        if (BlockedNumberContract.isBlocked(context, providerAddress) ||
            (providerAddress != number && BlockedNumberContract.isBlocked(context, number))
        ) {
            BlockChanges(alreadyApplied = 1)
        } else {
            val values = ContentValues().apply {
                put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, providerAddress)
                e164?.let {
                    put(BlockedNumbers.COLUMN_E164_NUMBER, it)
                }
            }
            val inserted = resolver.insert(BlockedNumbers.CONTENT_URI, values)
            if (inserted == null) BlockChanges(failed = 1) else BlockChanges(succeeded = 1)
        }
    }

    suspend fun removeRows(ids: List<Long>): BlockChanges = mutate(ids.distinct()) { id ->
        val removed = resolver.delete(ContentUris.withAppendedId(BlockedNumbers.CONTENT_URI, id), null, null)
        if (removed > 0) BlockChanges(succeeded = 1) else BlockChanges(alreadyApplied = 1)
    }

    suspend fun unblock(numbers: List<String>): BlockChanges = mutate(numbers.distinct()) { number ->
        if (BlockedNumberContract.unblock(context, number) > 0) BlockChanges(succeeded = 1)
        else if (BlockedNumberContract.isBlocked(context, number)) BlockChanges(failed = 1)
        else BlockChanges(alreadyApplied = 1)
    }

    private suspend fun <T> mutate(items: List<T>, operation: (T) -> BlockChanges): BlockChanges =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (reload().access != SystemBlocklistAccess.AVAILABLE) {
                    return@withLock BlockChanges(failed = items.size)
                }
                var result = BlockChanges()
                try {
                    for (item in items) {
                        currentCoroutineContext().ensureActive()
                        result += try {
                            operation(item)
                        } catch (_: RuntimeException) {
                            BlockChanges(failed = 1)
                        }
                    }
                } finally {
                    reload()
                }
                result
            }
        }
}
