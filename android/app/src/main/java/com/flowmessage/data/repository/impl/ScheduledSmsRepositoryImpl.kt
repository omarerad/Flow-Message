package com.flowmessage.data.repository.impl

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.flowmessage.data.local.ScheduledSmsDao
import com.flowmessage.data.local.ScheduledSmsEntity
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.system.ScheduledSmsManager
import com.flowmessage.system.ScheduledSmsReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScheduledSmsRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: ScheduledSmsDao,
    private val eventBus: SmsEventBus
) : ScheduledSmsRepository {

    override fun observeScheduledMessages(): Flow<List<ScheduledMessage>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeForConversation(conversationId: String): Flow<List<ScheduledMessage>> =
        dao.observeForConversation(conversationId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun scheduleSms(
        conversationId: String,
        recipientAddress: String,
        recipientName: String?,
        body: String,
        scheduledTimeMs: Long,
        simSlot: Int,
        subId: Int
    ): Result<ScheduledMessage> = ScheduledSmsManager.coordinate {
        runCatching {
            val cleanRecipient = recipientAddress.trim()
            val cleanBody = body.trim()
            val now = System.currentTimeMillis()

            require(cleanRecipient.isNotEmpty()) { "Recipient address cannot be empty" }
            require(cleanBody.isNotEmpty()) { "Message body cannot be empty" }
            require(scheduledTimeMs > now) { "Scheduled time must be in the future" }

            val resolvedThreadId = conversationId.takeIf { it.isNotBlank() } ?: try {
                Telephony.Threads.getOrCreateThreadId(context, cleanRecipient).toString()
            } catch (_: Exception) {
                cleanRecipient
            }

            val resolvedName = recipientName?.takeIf { it.isNotBlank() } ?: resolveContactName(cleanRecipient)
            val item = ScheduledMessage(
                id = "sched_${UUID.randomUUID()}",
                conversationId = resolvedThreadId,
                recipientAddress = cleanRecipient,
                recipientName = resolvedName,
                messageBody = cleanBody,
                simSlot = if (simSlot > 1) 2 else 1,
                subId = subId,
                scheduledTime = scheduledTimeMs,
                status = ScheduledMessageStatus.SCHEDULED,
                attemptCount = 0,
                maxAttempts = ScheduledSmsReceiver.MAX_ATTEMPTS,
                nextRetryTime = 0L,
                lastError = null,
                sentTime = null,
                deliveredTime = null,
                createdAt = now,
                updatedAt = now
            )

            dao.upsert(ScheduledSmsEntity.fromDomain(item))
            ScheduledSmsManager.scheduleAlarm(context, item)
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(item))
            item
        }
    }

    override suspend fun updateScheduledSms(
        id: String,
        newBody: String,
        newTimeMs: Long
    ): Result<ScheduledMessage> = ScheduledSmsManager.coordinate {
        runCatching {
            val cleanBody = newBody.trim()
            val now = System.currentTimeMillis()
            require(cleanBody.isNotEmpty()) { "Message body cannot be empty" }
            require(newTimeMs > now) { "Scheduled time must be in the future" }

            val existing = dao.getById(id) ?: error("Scheduled message $id not found")
            check(existing.status != ScheduledMessageStatus.SENDING.id) { "Message is already sending" }
            ScheduledSmsManager.cancelAlarm(context, id)

            val updatedEntity = existing.copy(
                messageBody = cleanBody,
                scheduledTime = newTimeMs,
                status = ScheduledMessageStatus.SCHEDULED.id,
                attemptCount = 0,
                nextRetryTime = 0L,
                lastError = null,
                updatedAt = maxOf(now, existing.updatedAt + 1)
            )
            dao.upsert(updatedEntity)

            val domain = updatedEntity.toDomain()
            ScheduledSmsManager.scheduleAlarm(context, domain)
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(domain))
            domain
        }
    }

    override suspend fun sendScheduledSmsNow(id: String): Result<Unit> = ScheduledSmsManager.coordinate {
        runCatching {
            val existing = dao.getById(id) ?: error("Scheduled message $id not found")
            require(existing.status in setOf(ScheduledMessageStatus.SCHEDULED.id, ScheduledMessageStatus.FAILED.id, ScheduledMessageStatus.MISSED.id)) {
                "Message is no longer available to send"
            }
            ScheduledSmsManager.cancelAlarm(context, id)
            val updated = existing.copy(
                scheduledTime = System.currentTimeMillis(),
                status = ScheduledMessageStatus.SCHEDULED.id,
                nextRetryTime = 0L,
                updatedAt = maxOf(System.currentTimeMillis(), existing.updatedAt + 1)
            )
            dao.upsert(updated)
            context.sendBroadcast(ScheduledSmsManager.triggerIntent(context, updated.toDomain()))
        }
    }

    override suspend fun cancelScheduledSms(id: String): Boolean = ScheduledSmsManager.coordinate {
        val existing = dao.getById(id) ?: return@coordinate false
        if (existing.status == ScheduledMessageStatus.SENDING.id) return@coordinate false
        val updated = existing.copy(
            status = ScheduledMessageStatus.CANCELLED.id,
            nextRetryTime = 0L,
            updatedAt = maxOf(System.currentTimeMillis(), existing.updatedAt + 1)
        )
        dao.upsert(updated)
        ScheduledSmsManager.cancelAlarm(context, id)
        eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(updated.toDomain()))
        true
    }

    override suspend fun rescheduleSms(id: String, newTimeMs: Long): Result<ScheduledMessage> =
        ScheduledSmsManager.coordinate {
            runCatching {
                val now = System.currentTimeMillis()
                require(newTimeMs > now) { "Rescheduled time must be in the future" }
                val existing = dao.getById(id) ?: error("Scheduled message $id not found")
                check(existing.status != ScheduledMessageStatus.SENDING.id) { "Message is already sending" }
                ScheduledSmsManager.cancelAlarm(context, id)

                val updatedEntity = existing.copy(
                    scheduledTime = newTimeMs,
                    status = ScheduledMessageStatus.SCHEDULED.id,
                    attemptCount = 0,
                    nextRetryTime = 0L,
                    lastError = null,
                    updatedAt = maxOf(now, existing.updatedAt + 1)
                )
                dao.upsert(updatedEntity)

                val domain = updatedEntity.toDomain()
                ScheduledSmsManager.scheduleAlarm(context, domain)
                eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(domain))
                domain
            }
        }

    override suspend fun retryScheduledSms(id: String): Result<ScheduledMessage> =
        ScheduledSmsManager.coordinate {
            runCatching {
                val existing = dao.getById(id) ?: error("Scheduled message $id not found")
                check(existing.status != ScheduledMessageStatus.SENDING.id) { "Message is already sending" }
                ScheduledSmsManager.cancelAlarm(context, id)
                val now = System.currentTimeMillis()

                val updatedEntity = existing.copy(
                    scheduledTime = now,
                    status = ScheduledMessageStatus.SCHEDULED.id,
                    attemptCount = 0,
                    nextRetryTime = 0L,
                    lastError = null,
                    updatedAt = maxOf(now, existing.updatedAt + 1)
                )
                dao.upsert(updatedEntity)

                val domain = updatedEntity.toDomain()
                eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(domain))

                context.sendBroadcast(ScheduledSmsManager.triggerIntent(context, domain))
                domain
            }
        }

    override suspend fun deleteScheduledSms(id: String): Boolean = ScheduledSmsManager.coordinate {
        val existing = dao.getById(id) ?: return@coordinate false
        if (existing.status == ScheduledMessageStatus.SENDING.id) return@coordinate false
        dao.deleteById(existing.id)
        ScheduledSmsManager.cancelAlarm(context, id)
        true
    }

    private fun resolveContactName(phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
