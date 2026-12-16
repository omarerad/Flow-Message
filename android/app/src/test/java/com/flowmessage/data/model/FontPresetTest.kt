package com.flowmessage.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FontPresetTest {
    @Test
    fun renamedPresetMatchesExistingSavedSelections() {
        val presets = DesignPresets.FONT_PRESETS
        val renamed = presets.single { it.matches("SF-Pro") }
        assertEquals("Classic Sans", renamed.name)
        assertEquals("SF-Pro", renamed.family)
        assertEquals(renamed, presets.single { it.matches("SF Pro") })
    }
}
