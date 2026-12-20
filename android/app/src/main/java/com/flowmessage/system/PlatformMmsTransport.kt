package com.flowmessage.system

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.telephony.SmsManager

open class PlatformMmsTransport {
    open val deadlineSeconds: Long = 300

    open fun capabilities(checker: MmsCapabilityChecker, sub: Int) = checker.check(sub)

    open fun dispatch(context: Context, manager: SmsManager, uri: Uri, location: String?, callback: PendingIntent) {
        if (location == null) manager.sendMultimediaMessage(context, uri, null, null, callback)
        else manager.downloadMultimediaMessage(context, location, uri, null, callback)
    }
}
