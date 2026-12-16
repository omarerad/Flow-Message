package com.flowmessage.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class ThemeFilesTest {
    @Test
    fun exportRoundTripsOnlyAppearanceData() {
        val custom = CustomAppTheme("internal-id", "My Nordic", CollectionTheme.NORDIC.palette)
        val json = ThemeFiles.encode(custom)

        assertFalse(json.contains(custom.id))
        assertEquals(ThemeFile(1, custom.name, custom.palette), ThemeFiles.decode(json))
    }

    @Test
    fun rejectsUnsupportedVersionAndUnexpectedFields() {
        assertThrows(IllegalArgumentException::class.java) {
            ThemeFiles.decode("""{"version":2,"name":"Theme","palette":{}}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ThemeFiles.decode("""{"version":1,"name":"Theme","palette":{},"messages":[]}""")
        }
    }

    @Test
    fun rejectsInvalidNamesColorsAndTokens() {
        val files = listOf(
            """{"version":1,"name":" ","palette":{}}""",
            """{"version":1,"name":"Test","palette":{"colors":{"ACCENT":"red"}}}""",
            """{"version":1,"name":"Test","palette":{"colors":{"UNKNOWN":"#123456"}}}"""
        )
        files.forEach { file ->
            assertThrows(IllegalArgumentException::class.java) { ThemeFiles.decode(file) }
        }
    }

    @Test
    fun activeCustomThemeResolvesSolidWithoutChangingSavedMaterial() {
        val custom = CustomAppTheme("saved", "Test theme", CollectionTheme.NORDIC.palette)
        val settings = AppSettings(
            style = SurfaceStyle.MICA,
            wallpaperBackground = true,
            liquidGlassEnabled = true,
            liquidGlassStyle = LiquidGlassStyle.FROSTED,
            customThemes = listOf(custom),
            activeCustomThemeId = custom.id
        )

        assertEquals(SurfaceStyle.SOLID, settings.effectiveSurfaceStyle)
        assertEquals(SurfaceStyle.MICA, settings.copy(activeCustomThemeId = null).effectiveSurfaceStyle)
        assertEquals(LiquidGlassStyle.FROSTED, settings.liquidGlassStyle)
        assertEquals(true, settings.wallpaperBackground)
    }
}
