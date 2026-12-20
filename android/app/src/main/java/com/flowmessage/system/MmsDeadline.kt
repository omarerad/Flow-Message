package com.flowmessage.system

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.TimeUnit

/** A unique transfer file identifies one attempt, even across process death. */
class MmsDeadline(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val TIMEOUT = -200
        private val lock = Mutex()
        private fun prefs(context: Context) =
            context.getSharedPreferences("mms_attempts", Context.MODE_PRIVATE)

        fun arm(context: Context, callback: Intent, seconds: Long) {
            val id = requireNotNull(callback.getStringExtra(MmsTransferReceiver.EXTRA_MMS_ID))
            val path = requireNotNull(callback.getStringExtra(MmsTransferReceiver.EXTRA_PDU_PATH))
            val work = OneTimeWorkRequestBuilder<MmsDeadline>()
                .setInputData(workDataOf("id" to id, "path" to path, "action" to callback.action,
                    "sub" to callback.getIntExtra(MmsTransferReceiver.EXTRA_SUB_ID, -1)))
                .setInitialDelay(seconds, TimeUnit.SECONDS)
                .build()
            check(prefs(context).edit().putString(id, path).commit())
            WorkManager.getInstance(context).enqueue(work).result.get(10, TimeUnit.SECONDS)
        }

        fun disarm(context: Context, id: String, path: String) {
            val store = prefs(context)
            if (store.getString(id, null) == path) store.edit().remove(id).apply()
        }

        suspend fun finish(context: Context, callback: Intent, block: suspend () -> Unit) {
            val id = callback.getStringExtra(MmsTransferReceiver.EXTRA_MMS_ID) ?: return
            val path = callback.getStringExtra(MmsTransferReceiver.EXTRA_PDU_PATH) ?: return
            lock.withLock {
                val prefs = prefs(context)
                if (prefs.getString(id, null) != path) return
                block()
                disarm(context, id, path)
                File(path).delete()
            }
        }
    }

    override suspend fun doWork(): Result {
        val callback = Intent(inputData.getString("action"))
            .putExtra(MmsTransferReceiver.EXTRA_MMS_ID, inputData.getString("id"))
            .putExtra(MmsTransferReceiver.EXTRA_PDU_PATH, inputData.getString("path"))
            .putExtra(MmsTransferReceiver.EXTRA_SUB_ID, inputData.getInt("sub", -1))
        MmsTransferReceiver().complete(applicationContext, callback, TIMEOUT)
        return Result.success()
    }
}
