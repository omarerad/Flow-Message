package com.flowmessage.system

import android.app.Activity.RESULT_OK
import android.telephony.SmsManager.RESULT_ERROR_NO_SERVICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSendResultsTest {
    private val results = SmsSendResults { 0L }

    @Test
    fun successRequiresEveryDistinctPart() {
        assertNull(results.record("send", 2, 3, RESULT_OK))
        assertNull(results.record("send", 2, 3, RESULT_OK))
        assertNull(results.record("send", 0, 3, RESULT_OK))
        assertEquals(RESULT_OK, results.record("send", 1, 3, RESULT_OK))
        assertNull(results.record("send", 1, 3, RESULT_OK))
    }

    @Test
    fun scheduledPartialFailureIsDistinguishedFromTotalFailure() {
        assertNull(results.collect("partial", 1, 2, RESULT_ERROR_NO_SERVICE, waitForAll = true))
        val partial = checkNotNull(results.collect("partial", 0, 2, RESULT_OK, waitForAll = true))
        assertEquals(RESULT_ERROR_NO_SERVICE, partial.resultCode)
        assertTrue(partial.anySent)

        assertNull(results.collect("total", 0, 2, RESULT_ERROR_NO_SERVICE, waitForAll = true))
        val total = checkNotNull(results.collect("total", 1, 2, RESULT_ERROR_NO_SERVICE, waitForAll = true))
        assertEquals(RESULT_ERROR_NO_SERVICE, total.resultCode)
        assertFalse(total.anySent)
    }

    @Test
    fun staleAndInvalidPartsCannotCompleteAnotherAttempt() {
        assertNull(results.record("old", 0, 2, RESULT_OK))
        assertNull(results.record("new", 1, 2, RESULT_OK))
        assertNull(results.record("new", 2, 2, RESULT_OK))
        assertNull(results.record("new", 0, 3, RESULT_OK))
        assertEquals(RESULT_OK, results.record("new", 0, 2, RESULT_OK))
    }
}
