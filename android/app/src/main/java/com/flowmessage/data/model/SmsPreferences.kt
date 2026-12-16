package com.flowmessage.data.model

import androidx.annotation.StringRes
import com.flowmessage.R
import java.time.ZonedDateTime
import kotlinx.serialization.Serializable

@Serializable
enum class OtpRetention(@get:StringRes val labelRes: Int) {
    OFF(R.string.off),
    DAY(R.string.retention_one_day),
    THREE_DAYS(R.string.retention_three_days),
    WEEK(R.string.retention_week),
    FIFTEEN_DAYS(R.string.retention_fifteen_days),
    THIRTY_DAYS(R.string.retention_thirty_days),
    MONTH(R.string.retention_month),
    YEAR(R.string.retention_year);

    fun cutoff(now: ZonedDateTime): Long? = when (this) {
        OFF -> null
        DAY -> now.minusDays(1)
        THREE_DAYS -> now.minusDays(3)
        WEEK -> now.minusDays(7)
        FIFTEEN_DAYS -> now.minusDays(15)
        THIRTY_DAYS -> now.minusDays(30)
        MONTH -> now.minusMonths(1)
        YEAR -> now.minusYears(1)
    }?.toInstant()?.toEpochMilli()
}

internal fun AppSettings.withSmsSignature(body: String): String {
    val message = body.trim()
    val signature = smsSignature.trim()
    return if (smsSignatureEnabled && signature.isNotEmpty() && message.isNotEmpty()) {
        message + "\n\n" + signature
    } else message
}
