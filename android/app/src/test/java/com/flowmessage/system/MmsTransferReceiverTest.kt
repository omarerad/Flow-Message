package com.flowmessage.system

import android.telephony.SmsManager
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsTransferReceiverTest {

    @Test
    fun `mapMmsError returns descriptive messages for carrier and network error codes`() {
        assertTrue(
            MmsTransferReceiver.mapMmsError(SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS)
                .contains("mobile data", ignoreCase = true)
        )
        assertTrue(
            MmsTransferReceiver.mapMmsError(SmsManager.MMS_ERROR_HTTP_FAILURE, 404)
                .contains("expired", ignoreCase = true)
        )
        assertTrue(
            MmsTransferReceiver.mapMmsError(SmsManager.MMS_ERROR_HTTP_FAILURE, 503)
                .contains("503")
        )
        assertTrue(
            MmsTransferReceiver.mapMmsError(SmsManager.MMS_ERROR_INVALID_APN)
                .contains("APN", ignoreCase = true)
        )
        assertTrue(
            MmsTransferReceiver.mapMmsError(SmsManager.MMS_ERROR_NO_DATA_NETWORK)
                .contains("data", ignoreCase = true)
        )
    }
}
