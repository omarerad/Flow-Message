package com.flowmessage.system

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import android.util.Log
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.concurrent.Executors
import javax.inject.Inject

/** Injected only for synthetic traffic in the debug process. No native fallback on errors. */
class MmsTransport @Inject constructor() : PlatformMmsTransport() {
    companion object {
        @Volatile var scenario: String? = null
        private val executor = Executors.newFixedThreadPool(2)
    }

    override val deadlineSeconds get() = if (scenario == "lost") 2L else super.deadlineSeconds

    override fun capabilities(checker: MmsCapabilityChecker, sub: Int) =
        if (scenario == null) super.capabilities(checker, sub) else MmsCapabilities(true, subId = sub)

    override fun dispatch(context: Context, manager: SmsManager, uri: Uri, location: String?, callback: PendingIntent) {
        val mode = scenario ?: return super.dispatch(context, manager, uri, location, callback)
        require(mode.matches(Regex("[a-z]+")))
        if (mode == "lost") return
        if (mode == "retry" || mode == "alwaysretry") {
            if (mode == "retry") scenario = "success"
            callback.send(context, SmsManager.MMS_ERROR_RETRY, Intent())
            return
        }
        executor.execute {
            val response = Intent()
            val http = URL("http://127.0.0.1:8765/$mode").openConnection(Proxy.NO_PROXY) as HttpURLConnection
            val result = try {
                http.instanceFollowRedirects = false
                http.connectTimeout = 3000
                http.readTimeout = 3000
                http.useCaches = false
                if (location == null) {
                    http.doOutput = true
                    http.setRequestProperty("Content-Type", "application/vnd.wap.mms-message")
                    context.contentResolver.openInputStream(uri)!!.use { src ->
                        http.outputStream.use { src.copyTo(it) }
                    }
                }
                val status = http.responseCode
                Log.d("MmsLab", "scenario=$mode http=$status")
                if (status != 200) {
                    response.putExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, status)
                    SmsManager.MMS_ERROR_HTTP_FAILURE
                } else {
                    require(http.contentLength in 1..(if (location == null) 65536 else 8388608))
                    val bytes = ByteArray(http.contentLength)
                    java.io.DataInputStream(http.inputStream).use { it.readFully(bytes) }
                    if (location == null) response.putExtra(SmsManager.EXTRA_MMS_DATA, bytes)
                    else context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                    Activity.RESULT_OK
                }
            } catch (e: Exception) {
                Log.d("MmsLab", "scenario=$mode failure=${e.javaClass.simpleName}")
                SmsManager.MMS_ERROR_IO_ERROR
            } finally {
                http.disconnect()
            }
            runCatching { callback.send(context, result, response) }
                .onFailure { Log.w("MmsLab", "Callback unavailable") }
        }
    }
}
