package com.flowmessage.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.flowmessage.data.model.OtpRetention
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

@HiltWorker
class OtpCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
    private val sms: SmsRepository,
    private val privacy: PrivacyController
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        clean()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Result.retry()
    }

    private suspend fun clean() {
        if (!sms.isDefaultSmsApp()) return
        val retention = settings.getSettings().otpRetention
        val cutoff = retention.cutoff(ZonedDateTime.now()) ?: return
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED) return
        privacy.state.first { it.ready }
        sms.trashExpiredOtpSms(cutoff) { message ->
            val state = privacy.state.value
            val current = settings.getSettings()
            !state.unavailable && !state.appLocked &&
                !state.notificationTargetsLockedChat(message.threadId, message.address) &&
                current.otpRetention == retention && message.correctionKey !in current.hiddenOtpMessages
        }
    }

    companion object {
        private const val WORK_NAME = "otp-cleanup"

        internal fun schedule(context: Context, retention: OtpRetention) {
            val manager = WorkManager.getInstance(context)
            if (retention == OtpRetention.OFF) {
                manager.cancelUniqueWork(WORK_NAME)
            } else {
                manager.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<OtpCleanupWorker>(1, TimeUnit.DAYS).build()
                )
            }
        }
    }
}
