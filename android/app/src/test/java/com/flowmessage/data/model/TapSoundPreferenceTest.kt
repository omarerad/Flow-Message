package com.flowmessage.data.model

import com.flowmessage.di.AppModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TapSoundPreferenceTest {
    @Test
    fun appSettingsIgnoreLegacyTapSoundPreference() {
        val json = AppModule.provideJson()
        for (enabled in listOf(false, true)) {
            val settings = json.decodeFromString<AppSettings>(
                """{"tapSoundEnabled":$enabled,"hapticEnabled":false}"""
            )
            assertEquals(AppSettings(hapticEnabled = false), settings)
            assertFalse(json.encodeToString(settings).contains("tapSoundEnabled"))
        }
    }
}
