package com.flowmessage.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.BlockAddress
import com.flowmessage.system.BlockChanges
import com.flowmessage.system.SystemBlockedNumber
import com.flowmessage.system.SystemBlocklist
import com.flowmessage.system.SystemBlocklistSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

internal enum class BlockMethod { LOCAL, SYSTEM }

internal data class BlockCandidate(
    val id: String,
    val number: String,
    val name: String? = null,
    val photo: String? = null,
    val conversationId: String? = null,
    val group: Boolean = false,
    val conversation: Conversation? = null
)

internal data class BlockValidation(
    val entered: Int,
    val ready: List<String> = emptyList(),
    val already: Int = 0,
    val duplicates: Int = 0,
    val invalid: List<String> = emptyList(),
    val unsupported: List<String> = emptyList(),
    val overLimit: Boolean = false
)

internal const val BLOCK_BATCH_LIMIT = 1000

@HiltViewModel
internal class BlockingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val systemBlocklist: SystemBlocklist,
    private val haptics: HapticController
) : ViewModel() {
    val settings = settingsRepository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsRepository.getInitialSettings()
    )
    val system = systemBlocklist.snapshot
    val region: String? by lazy { BlockAddress.region(context) }

    fun resume() = systemBlocklist.resume()
    fun pause() = systemBlocklist.pause()
    fun refresh() {
        smsRepository.refreshDefaultSmsStatus()
        systemBlocklist.invalidateAccess()
    }
    fun roleIntent() = smsRepository.buildDefaultSmsRoleIntent()
    fun contactsGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED
    fun tick() = haptics.tick()
    fun click() = haptics.click()

    suspend fun contacts(): List<BlockCandidate> = withContext(Dispatchers.IO) {
        if (!contactsGranted()) return@withContext emptyList()
        smsRepository.getDeviceContacts(includeAllNumbers = true).mapNotNull { contact ->
            val number = contact.phoneNumber ?: return@mapNotNull null
            BlockCandidate("${contact.id}:$number", number, contact.name, contact.photoUri)
        }.distinctBy { it.id }
    }

    suspend fun conversations(selection: List<Conversation>?): List<BlockCandidate> = withContext(Dispatchers.IO) {
        val own = ownKeys()
        (selection ?: smsRepository.loadConversations()).flatMap { conversation ->
            val addresses = if (conversation.isGroup) conversation.participantAddresses
            else listOfNotNull(conversation.phoneNumber)
            addresses.distinct().mapNotNull { address ->
                if (invalidCandidate(address, own)) return@mapNotNull null
                BlockCandidate(
                    id = "${conversation.id}:$address",
                    number = address,
                    name = conversation.title,
                    photo = conversation.photoUri.takeIf { !conversation.isGroup && contactsGranted() },
                    conversationId = conversation.id,
                    group = conversation.isGroup,
                    conversation = conversation
                )
            }
        }
    }

    private suspend fun ownKeys(): Set<String> = smsRepository.getSimCards()
        .mapNotNull { BlockAddress.number(it.phoneNumber) }
        .mapTo(hashSetOf()) { BlockAddress.key(it, region) }

    private fun invalidCandidate(value: String, own: Set<String>): Boolean =
        (BlockAddress.number(value) == null && !BlockAddress.isSender(value)) ||
            BlockAddress.key(value, region) in own

    fun localKey(number: String): String = BlockAddress.key(number, region)

    private fun systemKeys(snapshot: SystemBlocklistSnapshot): Set<String> = buildSet {
        snapshot.numbers.forEach {
            add(originalKey(it.original))
            it.e164?.takeIf(String::isNotBlank)?.let(::add)
        }
    }

    private fun originalKey(value: String): String =
        BlockAddress.number(value) ?: value

    fun matchesSystem(number: String, row: SystemBlockedNumber): Boolean =
        originalKey(number) == originalKey(row.original) ||
            (row.e164?.isNotBlank() == true && localKey(number) == row.e164)

    fun blockedKeys(method: BlockMethod, settings: AppSettings, snapshot: SystemBlocklistSnapshot): Set<String> =
        if (method == BlockMethod.SYSTEM) systemKeys(snapshot)
        else settings.blockedEntries.mapTo(hashSetOf()) { it.e164 ?: localKey(it.number) }

    fun isListed(number: String, keys: Set<String>): Boolean =
        localKey(number) in keys || originalKey(number) in keys

    suspend fun validate(
        input: String?,
        choices: List<String>,
        method: BlockMethod,
        settings: AppSettings,
        snapshot: SystemBlocklistSnapshot
    ): BlockValidation = withContext(Dispatchers.IO) {
        if (input != null && input.length > 100_000) return@withContext BlockValidation(0, overLimit = true)
        val entries = input?.let(BlockAddress::split) ?: choices
        if (entries.size > BLOCK_BATCH_LIMIT) return@withContext BlockValidation(entries.size, overLimit = true)
        if (entries.isEmpty()) return@withContext BlockValidation(0)

        val own = ownKeys()
        val existing = blockedKeys(method, settings, snapshot)
        val exceptions = settings.exceptionEntries.mapTo(hashSetOf()) { localKey(it.number) }.apply {
            settings.exceptionEntries.mapNotNullTo(this) { it.name?.trim()?.lowercase(java.util.Locale.ROOT) }
        }
        val seen = hashSetOf<String>()
        val ready = mutableListOf<String>()
        val invalid = mutableListOf<String>()
        val unsupported = mutableListOf<String>()
        var already = 0
        var duplicates = 0
        for (entry in entries) {
            val number = BlockAddress.number(entry)
            val key = localKey(entry)
            when {
                number == null && !BlockAddress.isSender(entry) -> invalid += entry
                number?.startsWith('+') == true && BlockAddress.e164(number, region) == null -> invalid += entry
                key in own -> unsupported += entry
                method == BlockMethod.SYSTEM && (number == null || systemBlocklist.isEmergency(number)) ->
                    unsupported += entry
                method == BlockMethod.LOCAL && (key in exceptions || entry.lowercase(java.util.Locale.ROOT) in exceptions) ->
                    unsupported += entry
                !seen.add(key) -> duplicates++
                isListed(entry, existing) -> already++
                else -> ready += entry
            }
        }
        BlockValidation(entries.size, ready, already, duplicates, invalid, unsupported)
    }

    suspend fun add(method: BlockMethod, numbers: List<String>, label: String? = null): BlockChanges = runChange(numbers.size) {
        val own = ownKeys()
        val eligible = numbers.filterNot { invalidCandidate(it, own) }
        val result = if (method == BlockMethod.SYSTEM) systemBlocklist.add(eligible) else addLocal(eligible, label)
        result + BlockChanges(failed = numbers.size - eligible.size)
    }

    private suspend fun addLocal(numbers: List<String>, label: String?): BlockChanges {
        var result = BlockChanges()
        val today = DateFormat.getDateInstance(DateFormat.SHORT).format(Date())
        settingsRepository.updateSettings { current ->
            val known = blockedKeys(BlockMethod.LOCAL, current, SystemBlocklistSnapshot()).toMutableSet()
            val entries = numbers.mapNotNull { original ->
                val key = localKey(original)
                if (!known.add(key)) {
                    result += BlockChanges(alreadyApplied = 1)
                    null
                } else {
                    result += BlockChanges(succeeded = 1)
                    BlockedEntry(
                        id = UUID.randomUUID().toString(), number = original, addedAt = today,
                        name = label?.trim()?.takeIf { numbers.size == 1 && it.isNotEmpty() },
                        e164 = BlockAddress.number(original)?.let { BlockAddress.e164(it, region) }
                    )
                }
            }
            current.copy(blockedEntries = current.blockedEntries + entries)
        }
        return result
    }

    suspend fun remove(method: BlockMethod, ids: Set<String>): BlockChanges = runChange(ids.size) {
        if (method == BlockMethod.SYSTEM) return@runChange systemBlocklist.removeRows(ids.map(String::toLong))
        var count = 0
        settingsRepository.updateSettings { current ->
            val remaining = current.blockedEntries.filterNot { it.id in ids }
            count = current.blockedEntries.size - remaining.size
            current.copy(blockedEntries = remaining)
        }
        BlockChanges(succeeded = count, alreadyApplied = ids.size - count)
    }

    suspend fun unblockConversation(
        conversation: Conversation,
        local: Boolean,
        systemRows: List<SystemBlockedNumber>
    ): BlockChanges = runChange((if (local) 1 else 0) + systemRows.size) {
        val result = if (!local) BlockChanges()
        else if (smsRepository.setBlocked(conversation, false)) BlockChanges(succeeded = 1)
        else BlockChanges(failed = 1)
        result + if (systemRows.isEmpty()) BlockChanges()
        else systemBlocklist.unblock(systemRows.map { it.original })
    }

    suspend fun blockGroup(conversation: Conversation): BlockChanges = runChange(1) {
        if (smsRepository.setBlocked(conversation, true)) BlockChanges(succeeded = 1)
        else BlockChanges(failed = 1)
    }

    private suspend fun runChange(size: Int, change: suspend () -> BlockChanges): BlockChanges =
        withContext(Dispatchers.IO) {
            try {
                change().also { if (it.succeeded > 0) haptics.success() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                BlockChanges(failed = size)
            }
        }
}
