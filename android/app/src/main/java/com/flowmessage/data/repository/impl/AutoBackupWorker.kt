package com.flowmessage.data.repository.impl

import com.flowmessage.system.PrivacyController

import android.Manifest
import com.flowmessage.system.NotificationHelper
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.flowmessage.system.AppLocales
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.flowmessage.R
import com.flowmessage.data.model.AutoBackupSettings
import com.flowmessage.data.model.BackupFrequency
import com.flowmessage.data.repository.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.map

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val backupRepository: BackupRepositoryImpl,
    private val settings: SettingsRepository,
    private val privacy: PrivacyController
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val preferences = settings.getSettings().autoBackup
        val frequency = BackupFrequency.entries.firstOrNull { it.id == inputData.getString(FREQUENCY) }
            ?: preferences.frequency
        if (!preferences.enabled || preferences.frequency != frequency) return Result.success()
        val result = privacy.runBackupWhenUnprotected { backupRepository.runAutomaticBackup(frequency) }
        if (result == null) {
            settings.updateSettings { current ->
                current.copy(autoBackup = current.autoBackup.copy(lastStatus = "Paused by Privacy"))
            }
            return Result.success()
        }
        val now = Instant.now().toString()
        val failure = result.exceptionOrNull()
        val saved = result.getOrNull()
        if (saved == null && failure == null) return Result.success()

        val updated = settings.updateSettings { current ->
            if (!current.autoBackup.enabled || current.autoBackup.frequency != frequency) current
            else current.copy(autoBackup = current.autoBackup.copy(
                lastAttempt = now,
                lastStatus = if (saved != null) "Success" else "Failed: ${failure?.message ?: "Unable to create backup."}",
                lastFileName = saved?.fileName ?: current.autoBackup.lastFileName,
                consecutiveFailures = if (saved != null) 0 else current.autoBackup.consecutiveFailures + 1
            ))
        }.autoBackup

        if (saved != null) {
            applicationContext.getSystemService(NotificationManager::class.java).cancel(BACKUP_NOTIFICATION_ID)
            return Result.success()
        }
        if (updated.enabled && updated.frequency == frequency && updated.consecutiveFailures == 3) {
            notifyBackupFailure()
        }
        return if (runAttemptCount < 2) Result.retry() else Result.failure()
    }

    private fun notifyBackupFailure() {
        val context = AppLocales.localizedContext(applicationContext)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        NotificationHelper.ensureBackupChannel(context, manager)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val openApp = launchIntent?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        manager.notify(BACKUP_NOTIFICATION_ID, NotificationCompat.Builder(context, NotificationHelper.BACKUP_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_backup_failed))
            .setContentText(context.getString(R.string.notification_backup_details))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build())
    }

    companion object {
        internal const val FREQUENCY = "backup_frequency"
        private const val BACKUP_NOTIFICATION_ID = 1601
    }
}

object AutoBackupScheduler {
    private const val WORK_NAME = "flow_message_auto_backup"
    private const val LAUNCH_WORK_NAME = "flow_message_launch_backup"

    fun periodicScheduled(context: Context) =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK_NAME).map { requests ->
            requests.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        }

    fun sync(context: Context, settings: AutoBackupSettings) {
        val manager = WorkManager.getInstance(context)
        if (!settings.enabled || settings.frequency == BackupFrequency.EVERY_APP_LAUNCH) {
            manager.cancelUniqueWork(WORK_NAME)
            if (!settings.enabled) manager.cancelUniqueWork(LAUNCH_WORK_NAME)
            return
        }
        manager.cancelUniqueWork(LAUNCH_WORK_NAME)
        val days = when (settings.frequency) {
            BackupFrequency.DAILY -> 1L
            BackupFrequency.WEEKLY -> 7L
            BackupFrequency.MONTHLY -> 30L
            BackupFrequency.EVERY_APP_LAUNCH -> return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(days, TimeUnit.DAYS)
            .setInputData(workDataOf(AutoBackupWorker.FREQUENCY to settings.frequency.id))
            .setInitialDelay(days, TimeUnit.DAYS)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun onAppLaunch(context: Context, settings: AutoBackupSettings) {
        if (!settings.enabled || settings.frequency != BackupFrequency.EVERY_APP_LAUNCH) return
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInputData(workDataOf(AutoBackupWorker.FREQUENCY to settings.frequency.id))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(LAUNCH_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
