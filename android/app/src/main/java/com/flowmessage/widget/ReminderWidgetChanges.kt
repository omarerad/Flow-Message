package com.flowmessage.widget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.util.Log
import com.flowmessage.FlowMessageApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Observe provider changes even when the app process is absent. Room handles in-app reminder writes. */
class ReminderWidgetChanges : JobService() {
    private var refresh: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as FlowMessageApp
        refresh = CoroutineScope(Dispatchers.Main).launch {
            try {
                WidgetBitmaps.invalidateContactPhotos()
                app.catalogWidgets.refresh(providerChange = true)
                app.reminderWidgets.refresh()
            } finally {
                if (refresh?.isCancelled == false) {
                    jobFinished(params, false)
                    if (WidgetUpdates.anyInstalled(this@ReminderWidgetChanges)) watch(this@ReminderWidgetChanges)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        refresh?.cancel()
        return true
    }

    companion object {
        private const val ID = 14140

        @Synchronized
        internal fun watch(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(ID) != null) return
            val pending = JobInfo.Builder(ID, ComponentName(context, ReminderWidgetChanges::class.java))
                .setTriggerContentUpdateDelay(500L)
                .setTriggerContentMaxDelay(2_000L)
            val sources: List<Uri> = listOf(Telephony.Sms.CONTENT_URI, Telephony.Mms.CONTENT_URI,
                Uri.parse("content://mms-sms"), ContactsContract.AUTHORITY_URI)
            sources.forEach {
                pending.addTriggerContentUri(JobInfo.TriggerContentUri(it, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
            }
            if (scheduler.schedule(pending.build()) != JobScheduler.RESULT_SUCCESS) {
                Log.w("ReminderWidget", "Could not observe message and contact changes")
            }
        }

        @Synchronized
        internal fun cancel(context: Context) {
            context.getSystemService(JobScheduler::class.java).cancel(ID)
        }
    }
}
