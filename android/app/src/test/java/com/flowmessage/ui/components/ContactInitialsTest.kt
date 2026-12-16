package com.flowmessage.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactInitialsTest {
    @Test
    fun initialsKeepLettersAndCombiningMarksAcrossScripts() {
        assertEquals("মোকা", getContactInitials("মোস্তাফিজ কামাল"))
        assertEquals("মোঃকা", getContactInitials("মোঃ কামাল"))
        assertEquals("আলী", getContactInitials("আলী"))
        assertEquals("E\u0301O", getContactInitials("e\u0301lodie O’Neil"))
        assertEquals("王小", getContactInitials("王小明"))
    }

    @Test
    fun initialsUseTheFirstAndLastWordsThatContainLetters() {
        assertEquals("BC", getContactInitials("Benchmark Contact 124"))
        assertEquals("KU", getContactInitials("Kamal\u00A0Uddin"))
        assertEquals("AL", getContactInitials("Alice"))
    }

    @Test
    fun numbersAndUnknownNamesUseTheGenericAvatar() {
        assertNull(getContactInitials("+880 (19) 555-0100"))
        assertNull(getContactInitials(" Unknown "))
        assertNull(getContactInitials("📞"))
        assertNull(getContactInitials(null))
    }
}
