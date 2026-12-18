package com.flowmessage.system

import com.flowmessage.R

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.local.ThreadMetadataEntity
import com.flowmessage.data.repository.SmsEvent
import dagger.hilt.android.EntryPointAccessors

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = NotificationHelper.TAG

        const val ACTION_REPLY = "com.flowmessage.ACTION_REPLY"
        const val ACTION_MARK_AS_READ = "com.flowmessage.ACTION_MARK_AS_READ"
        const val ACTION_MUTE = "com.flowmessage.ACTION_MUTE"
        const val ACTION_COPY = "com.flowmessage.ACTION_COPY"
        const val ACTION_DELETE = "com.flowmessage.ACTION_DELETE"

        const val LEGACY_ACTION_MARK_AS_READ = "com.hyper.messages.ACTION_MARK_AS_READ"
        const val LEGACY_ACTION_MUTE = "com.hyper.messages.ACTION_MUTE"
        const val LEGACY_ACTION_COPY = "com.hyper.messages.ACTION_COPY"
        const val LEGACY_ACTION_DELETE = "com.hyper.messages.ACTION_DELETE"

        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_CONTACT_NAME = "extra_contact_name"
        const val EXTRA_COPY_TEXT = "extra_copy_text"
        const val EXTRA_COPY_LABEL = "extra_copy_label"
        const val EXTRA_MSG_ID = "extra_msg_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_NOTIFICATION_TAG = "extra_notification_tag"

        fun isContactMuted(context: Context, address: String?, threadId: String?): Boolean {
            val prefs = context.getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
            val mutedSet = prefs.getStringSet(SettingsDataStore.KEY_MUTED_CONTACTS, null) ?: return false
            if (!address.isNullOrEmpty() && mutedSet.contains(address.trim())) return true
            if (!threadId.isNullOrEmpty() && mutedSet.contains(threadId.trim())) return true
            return false
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val notificationTag = intent.getStringExtra(EXTRA_NOTIFICATION_TAG)
        val threadId = intent.getStringExtra(EXTRA_THREAD_ID)
            ?: notificationTag?.takeIf { it.startsWith("conversation_") }?.removePrefix("conversation_").orEmpty()
        if (action == OtpNotification.ACTION) {
            receiveAsync {
                OtpNotification.copy(context, intent, threadId) {
                    showToast(context, context.notificationResources().getString(R.string.notification_copied))
                }
            }
            return
        }
        val protection = context.flowPrivacy().state.value
        if (!protection.allowNotificationAction(threadId) || (threadId.isBlank() && protection.hasLockedChats)) return

        if (!NotificationHelper.isDefaultSmsApp(context)) return

        fun dismissThisNotification() {
            if (notificationTag != null && notificationId != -1) {
                notificationManager.cancel(notificationTag, notificationId)
            } else if (notificationId != -1) {
                notificationManager.cancel(notificationId)
            }
            if (threadId.isNotEmpty()) {
                SmsReceiver.clearThreadHistory(threadId)
            }
            NotificationHelper.updateGroupSummary(context, notificationManager)
        }

        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
        val eventBus = entryPoint.smsEventBus()

        when (action) {
            ACTION_REPLY, ACTION_MARK_AS_READ, LEGACY_ACTION_MARK_AS_READ -> {
                val app = context.applicationContext as com.flowmessage.FlowMessageApp
                receiveAsync {
                    if (action == ACTION_REPLY) {
                        val address = intent.getStringExtra(EXTRA_ADDRESS) ?: return@receiveAsync
                        val body = androidx.core.app.RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence("reply")?.toString()?.takeIf { it.isNotBlank() } ?: return@receiveAsync
                        if (!app.flowPrivacy().state.value.allowNotificationAction(threadId, address)) return@receiveAsync
                        val result = app.smsRepository.sendSms(address, body,
                            subId = intent.getIntExtra("subscription", -1), threadId = threadId)
                        if (result.isFailure) {
                            showToast(context, "Unable to send reply")
                            return@receiveAsync
                        }
                    }
                    if (threadId.isNotEmpty()) app.smsRepository.markConversationRead(threadId)
                }
            }

            ACTION_MUTE, LEGACY_ACTION_MUTE -> {
                val address = intent.getStringExtra(EXTRA_ADDRESS) ?: ""
                val contactName = intent.getStringExtra(EXTRA_CONTACT_NAME) ?: address
                dismissThisNotification()
                receiveAsync {
                    try {
                        val prefs = context.getSharedPreferences(SettingsDataStore.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
                        val currentSet = prefs.getStringSet(SettingsDataStore.KEY_MUTED_CONTACTS, emptySet())
                            ?.toMutableSet() ?: mutableSetOf()
                        if (address.isNotEmpty()) currentSet.add(address.trim())
                        if (threadId.isNotEmpty()) currentSet.add(threadId.trim())
                        prefs.edit().putStringSet(SettingsDataStore.KEY_MUTED_CONTACTS, currentSet).commit()

                        if (threadId.isNotEmpty()) {
                            val dao = entryPoint.threadMetadataDao()
                            val existing = dao.getByThreadId(threadId)
                            dao.upsert(
                                (existing ?: ThreadMetadataEntity(threadId = threadId)).copy(
                                    isMuted = true,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not mute contact")
                    } finally {
                        eventBus.tryEmit(SmsEvent.ContactMuted(threadId, address))
                        showToast(context, "Muted notifications for $contactName")
                    }
                }
            }

            ACTION_COPY, LEGACY_ACTION_COPY -> {
                val copyText = intent.getStringExtra(EXTRA_COPY_TEXT) ?: ""
                val label = intent.getStringExtra(EXTRA_COPY_LABEL) ?: "Text"
                if (copyText.isNotEmpty()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(label, copyText))
                    showToast(context, context.notificationResources().getString(R.string.notification_copied))
                }
            }

            ACTION_DELETE, LEGACY_ACTION_DELETE -> {
                val msgId = intent.getStringExtra(EXTRA_MSG_ID) ?: ""
                dismissThisNotification()
                receiveAsync {
                    try {
                        if (msgId.startsWith("mms_")) {
                            entryPoint.mmsProviderRepository().deleteMmsMessage(msgId)
                            entryPoint.deletedTombstoneDao().upsert(
                                DeletedTombstoneEntity.forMessage(msgId)
                            )
                        } else if (msgId.isNotEmpty()) {
                            val deleted = runCatching {
                                context.contentResolver.delete(Uri.parse("content://sms/$msgId"), null, null)
                            }.getOrDefault(0)
                            if (deleted > 0) runCatching {
                                entryPoint.smsReplyEvidenceDao().deleteEvidence(listOf("msg_$msgId"))
                            }
                            entryPoint.deletedTombstoneDao().upsert(
                                DeletedTombstoneEntity.forMessage("msg_$msgId")
                            )
                        } else if (threadId.isNotEmpty()) {
                            val deleted = runCatching {
                                context.contentResolver.delete(Uri.parse("content://sms/conversations/$threadId"), null, null)
                            }.getOrDefault(0)
                            runCatching {
                                val dao = entryPoint.smsReplyEvidenceDao()
                                if (deleted > 0) dao.deleteThreadEvidence(threadId)
                                dao.deleteThreadOverrides(threadId)
                            }
                            runCatching {
                                entryPoint.mmsProviderRepository().deleteMmsByThread(threadId)
                            }
                            entryPoint.deletedTombstoneDao().upsert(
                                DeletedTombstoneEntity.forConversation(threadId)
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not delete SMS from provider")
                    } finally {
                        eventBus.tryEmit(SmsEvent.MessageDeletedFromNotification(threadId, msgId))
                        showToast(context, "Message deleted")
                    }
                }
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }
}
