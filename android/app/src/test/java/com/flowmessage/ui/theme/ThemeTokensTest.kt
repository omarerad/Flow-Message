package com.flowmessage.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.CustomAppTheme
import com.flowmessage.data.model.FontSizeOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeColor
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.data.model.WallpaperMethod
import com.flowmessage.system.WallpaperRenderMode
import com.flowmessage.ui.components.headerBlurStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTokensTest {

    @Test
    fun `fresh settings use Solid Light and Liquid Glass off`() {
        val defaults = AppSettings()
        val tokens = buildThemeTokens(defaults)
        assertEquals(SurfaceStyle.SOLID, tokens.style)
        assertEquals(ThemeMode.LIGHT, tokens.mode)
        assertFalse(defaults.liquidGlassEnabled)
    }

    @Test
    fun `solid styles and saved Blur use the same header material`() {
        val standardStyles = listOf(
            SurfaceStyle.SOLID,
            SurfaceStyle.MONOCHROME,
            SurfaceStyle.RETRO,
            SurfaceStyle.MICA,
            SurfaceStyle.BLUR
        )
        standardStyles.forEach { assertEquals(SurfaceStyle.MICA, it.headerBlurStyle()) }
        assertEquals(SurfaceStyle.FROSTED_BLUR, SurfaceStyle.FROSTED_BLUR.headerBlurStyle())
    }

    @Test
    fun `buildThemeTokens supports all 8 ThemeModes with accurate dark and light flags`() {
        val darkModes = setOf(
            ThemeMode.DARK,
            ThemeMode.MIDNIGHT_BLUE,
            ThemeMode.CHARCOAL,
            ThemeMode.PITCH_BLACK
        )
        val lightModes = setOf(
            ThemeMode.LIGHT,
            ThemeMode.WARM_CREAM,
            ThemeMode.SOFT_GRAY,
            ThemeMode.SOFT_SAGE
        )

        assertEquals(8, ThemeMode.entries.size)
        for (mode in ThemeMode.entries) {
            val tokens = buildThemeTokens(AppSettings(themeMode = mode, style = SurfaceStyle.SOLID))
            assertEquals(mode, tokens.mode)
            if (mode in darkModes) {
                assertTrue("${mode.name} should be dark", tokens.isDark)
                assertEquals(Color.White, tokens.textPrimary)
            } else {
                assertTrue("${mode.name} should be in lightModes", mode in lightModes)
                assertFalse("${mode.name} should be light", tokens.isDark)
                assertEquals(Color(0xFF0A0A0A), tokens.textPrimary)
            }
            assertEquals(1.0f, tokens.bg.alpha, 0.001f)
            assertEquals(1.0f, tokens.surface.alpha, 0.001f)
        }
    }

    @Test
    fun `buildThemeTokens applies translucency and wallpaper state across SurfaceStyles`() {
        val solid = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.SOLID, wallpaperBackground = true)
        )
        assertFalse(solid.isWallpaperActive)
        assertFalse(solid.isMonochrome)
        assertEquals(1.0f, solid.bg.alpha, 0.001f)

        val micaLight = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.MICA, wallpaperBackground = true)
        )
        assertTrue(micaLight.isWallpaperActive)
        assertEquals(0.42f, micaLight.bg.alpha, 0.01f)
        assertEquals(0.75f, micaLight.surface.alpha, 0.01f)
        assertEquals(0.75f, micaLight.cardBg.alpha, 0.01f)
        assertEquals(0.12f, micaLight.border.alpha, 0.01f)

        val micaLightDefault = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.MICA, wallpaperBackground = false)
        )
        assertFalse(micaLightDefault.isWallpaperActive)
        assertEquals(0.65f, micaLightDefault.surface.alpha, 0.01f)

        val micaDark = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.MICA, wallpaperBackground = false)
        )
        assertFalse(micaDark.isWallpaperActive)
        assertEquals(0.46f, micaDark.bg.alpha, 0.01f)
        assertEquals(0.60f, micaDark.surface.alpha, 0.01f)

        val micaDarkWallpaper = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.MICA, wallpaperBackground = true)
        )
        assertTrue(micaDarkWallpaper.isWallpaperActive)
        assertEquals(0.70f, micaDarkWallpaper.surface.alpha, 0.01f)

        val frostedLight = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = true)
        )
        assertTrue(frostedLight.isWallpaperActive)
        assertEquals(0.58f, frostedLight.bg.alpha, 0.01f)
        assertEquals(0.90f, frostedLight.surface.alpha, 0.01f)
        assertEquals(0.08f, frostedLight.border.alpha, 0.01f)

        val frostedLightDefault = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = false)
        )
        assertEquals(0.85f, frostedLightDefault.surface.alpha, 0.01f)

        val frostedDark = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = true)
        )
        assertEquals(0.52f, frostedDark.bg.alpha, 0.01f)
        assertEquals(0.85f, frostedDark.surface.alpha, 0.01f)

        val frostedDarkDefault = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = false)
        )
        assertEquals(0.80f, frostedDarkDefault.surface.alpha, 0.01f)
    }

    @Test
    fun `buildThemeTokens applies Monochrome overrides for light dark and pitch black`() {
        val monoLight = buildThemeTokens(
            AppSettings(
                themeMode = ThemeMode.LIGHT,
                style = SurfaceStyle.MONOCHROME,
                accentColor = "#10b981",
                wallpaperBackground = false
            )
        )
        assertTrue(monoLight.isMonochrome)
        assertEquals(Color(0xFF09090B), monoLight.accent)
        assertEquals(Color.White, monoLight.accentText)
        assertEquals(Color(0xFFF6F6F6), monoLight.bg)
        assertEquals(Color.White, monoLight.surfaceSolid)
        assertNotEquals(Color(0xFF10B981), monoLight.accent)

        val monoDark = buildThemeTokens(
            AppSettings(
                themeMode = ThemeMode.DARK,
                style = SurfaceStyle.MONOCHROME,
                accentColor = "#2563eb",
                wallpaperBackground = false
            )
        )
        assertTrue(monoDark.isMonochrome)
        assertEquals(Color.White, monoDark.accent)
        assertEquals(Color(0xFF09090B), monoDark.accentText)
        assertEquals(Color(0xFF0B0B0C), monoDark.bg)

        val monoPitchBlack = buildThemeTokens(
            AppSettings(
                themeMode = ThemeMode.PITCH_BLACK,
                style = SurfaceStyle.MONOCHROME,
                wallpaperBackground = false
            )
        )
        assertEquals(Color.Black, monoPitchBlack.bg)
        assertEquals(Color.Black, monoPitchBlack.surfaceSolid)

        val monoWallpaper = buildThemeTokens(
            AppSettings(
                themeMode = ThemeMode.DARK,
                style = SurfaceStyle.MONOCHROME,
                wallpaperBackground = true
            )
        )
        assertFalse(monoWallpaper.isWallpaperActive)
        assertEquals(Color(0xFF0B0B0C), monoWallpaper.bg)
        assertEquals(Color(0xFF141416), monoWallpaper.surface)
    }

    @Test
    fun `buildThemeTokens propagates adaptive wallpaper luminance contrast metadata`() {
        val darkWallpaper = WallpaperInfo(
            supported = true,
            hasBitmap = true,
            uri = "file:///wallpaper.png",
            method = WallpaperMethod.BITMAP,
            isDarkWallpaper = true,
            luminance = 0.16f,
            supportsDarkText = false
        )
        val darkTokens = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = true),
            wallpaperInfo = darkWallpaper
        )
        assertEquals(true, darkTokens.isDarkWallpaper)
        assertEquals(0.16f, darkTokens.wallpaperLuminance!!, 0.001f)
        assertTrue(darkTokens.isWallpaperActive)

        val brightWallpaper = WallpaperInfo(
            supported = true,
            hasBitmap = true,
            uri = "file:///wallpaper_bright.png",
            method = WallpaperMethod.BITMAP,
            isDarkWallpaper = false,
            luminance = 0.88f,
            supportsDarkText = true
        )
        val lightTokens = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.MICA, wallpaperBackground = true),
            wallpaperInfo = brightWallpaper
        )
        assertEquals(false, lightTokens.isDarkWallpaper)
        assertEquals(0.88f, lightTokens.wallpaperLuminance!!, 0.001f)
    }

    @Test
    fun `buildThemeTokens locks fontScale to 1_0f on AppearanceScreen`() {
        val presetSettings = AppSettings(fontSize = FontSizeOption.EXTRA_LARGE)
        assertEquals(1.28f, buildThemeTokens(presetSettings, isAppearanceScreen = false).fontScale, 0.001f)
        assertEquals(1.0f, buildThemeTokens(presetSettings, isAppearanceScreen = true).fontScale, 0.001f)

        val customScaleSettings = AppSettings(fontSize = FontSizeOption.SMALL, customFontScale = 1.35f)
        assertEquals(1.35f, buildThemeTokens(customScaleSettings, isAppearanceScreen = false).fontScale, 0.001f)
        assertEquals(1.0f, buildThemeTokens(customScaleSettings, isAppearanceScreen = true).fontScale, 0.001f)
    }

    @Test
    fun `buildThemeTokens resolves hybrid blur modes and frosted fallback across API 30 to 37`() {
        val wallpaperBitmap = WallpaperInfo(
            supported = true,
            hasBitmap = true,
            uri = "file:///system_wallpaper_cache.jpg",
            blurredUri = "file:///system_wallpaper_blur_36.jpg",
            frostedBlurredUri = "file:///system_wallpaper_blur_64.jpg",
            method = WallpaperMethod.BITMAP
        )
        val restrictedWallpaper = WallpaperInfo(
            supported = true,
            hasBitmap = false,
            method = WallpaperMethod.WINDOW,
            isDarkWallpaper = true,
            luminance = 0.20f
        )

        // Wallpaper disabled always resolves to NONE regardless of SDK
        val disabledTokens = buildThemeTokens(
            settings = AppSettings(style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = false),
            wallpaperInfo = wallpaperBitmap,
            isCrossWindowBlurEnabled = false,
            sdkInt = 30
        )
        assertEquals(WallpaperRenderMode.NONE, disabledTokens.wallpaperRenderMode)

        // Android 11 with accessible bitmap -> cached software blur preserving original translucency
        val api30Software = buildThemeTokens(
            settings = AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.MICA, wallpaperBackground = true),
            wallpaperInfo = wallpaperBitmap,
            isCrossWindowBlurEnabled = false,
            sdkInt = 30
        )
        assertEquals(WallpaperRenderMode.SOFTWARE_BITMAP_BLUR, api30Software.wallpaperRenderMode)
        assertEquals(0.36f, api30Software.bg.alpha, 0.01f)

        // Android 12/13 with restricted bitmap & disabled cross-window blur -> frosted tint fallback
        val api33Fallback = buildThemeTokens(
            settings = AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.FROSTED_BLUR, wallpaperBackground = true),
            wallpaperInfo = restrictedWallpaper,
            isCrossWindowBlurEnabled = false,
            sdkInt = 33
        )
        assertEquals(WallpaperRenderMode.FROSTED_TINT_FALLBACK, api33Fallback.wallpaperRenderMode)
        assertTrue(api33Fallback.bg.alpha >= 0.70f)
        assertTrue(api33Fallback.surface.alpha >= 0.90f)
        assertFalse(api33Fallback.textPrimary == Color.White)

        // Custom fallback image upgrades restricted API 33 to HARDWARE_BITMAP_BLUR & API 30 to SOFTWARE_BITMAP_BLUR
        val customFallbackSettings = AppSettings(
            themeMode = ThemeMode.DARK,
            style = SurfaceStyle.FROSTED_BLUR,
            wallpaperBackground = true,
            customWallpaperUri = "file:///custom_wallpaper_cache.jpg"
        )
        assertEquals(
            WallpaperRenderMode.HARDWARE_BITMAP_BLUR,
            buildThemeTokens(customFallbackSettings, restrictedWallpaper, isCrossWindowBlurEnabled = false, sdkInt = 33).wallpaperRenderMode
        )
        assertEquals(
            WallpaperRenderMode.SOFTWARE_BITMAP_BLUR,
            buildThemeTokens(customFallbackSettings, restrictedWallpaper, isCrossWindowBlurEnabled = false, sdkInt = 30).wallpaperRenderMode
        )

        // Android 16/17 keeps live window blur when cross-window blur is enabled
        val api37Window = buildThemeTokens(
            settings = AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.MICA, wallpaperBackground = true),
            wallpaperInfo = restrictedWallpaper,
            isCrossWindowBlurEnabled = true,
            sdkInt = 37
        )
        assertEquals(WallpaperRenderMode.WINDOW_CROSS_BLUR, api37Window.wallpaperRenderMode)
    }

    @Test
    fun `wallpaper styles choose readable foreground across bitmap and system paths`() {
        for (sdkInt in listOf(30, 31, 32, 33, 37)) {
            for (style in listOf(SurfaceStyle.MICA, SurfaceStyle.BLUR, SurfaceStyle.FROSTED_BLUR)) {
                for (systemOnly in listOf(false, true).filter { !it || sdkInt >= 31 }) {
                    for (bright in listOf(false, true)) {
                        val mode = if (bright) ThemeMode.DARK else ThemeMode.LIGHT
                        val wallpaper = WallpaperInfo(
                            supported = true,
                            hasBitmap = !systemOnly,
                            uri = if (systemOnly) null else "file:///wallpaper.jpg",
                            luminance = if (bright) 0.99f else 0.01f,
                            isDarkWallpaper = !bright,
                            headerTintColorArgb = if (bright) 0xFFFDFDFD.toInt() else 0xFF020202.toInt()
                        )
                        val tokens = buildThemeTokens(
                            AppSettings(themeMode = mode, style = style, wallpaperBackground = true),
                            wallpaperInfo = wallpaper,
                            sdkInt = sdkInt
                        )
                        assertEquals(mode, tokens.mode)
                        assertEquals(!bright, tokens.isDark)
                        assertEquals(if (bright) Color(0xFF0A0A0A) else Color.White, tokens.textPrimary)
                    }
                }
            }
        }
    }

    @Test
    fun `theme controls foreground for non-wallpaper styles and unavailable wallpaper`() {
        val darkWallpaper = WallpaperInfo(
            supported = true,
            hasBitmap = true,
            uri = "file:///wallpaper.jpg",
            luminance = 0.01f,
            isDarkWallpaper = true
        )
        for (style in listOf(SurfaceStyle.SOLID, SurfaceStyle.RETRO, SurfaceStyle.MONOCHROME)) {
            val settings = AppSettings(themeMode = ThemeMode.LIGHT, style = style, wallpaperBackground = true)
            assertEquals(buildThemeTokens(settings).textPrimary, buildThemeTokens(settings, darkWallpaper).textPrimary)
        }
        val blur = AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.BLUR, wallpaperBackground = true)
        assertEquals(Color(0xFF0A0A0A), buildThemeTokens(blur, sdkInt = 30).textPrimary)
        assertEquals(Color(0xFF0A0A0A), buildThemeTokens(blur.copy(wallpaperBackground = false), darkWallpaper).textPrimary)
    }

    @Test
    fun `resolveHeaderBlurSpec uses neutral dark or light tint and differentiates Blur vs Frosted Blur`() {
        val darkTokens = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.DARK, style = SurfaceStyle.MICA, wallpaperBackground = true)
        )
        val darkBlurBrightWall = resolveHeaderBlurSpec(
            style = SurfaceStyle.MICA,
            mode = ThemeMode.DARK,
            isDark = true,
            isWallpaperActive = true,
            wallpaperLuminance = 0.90f,
            surfaceSolid = darkTokens.surfaceSolid,
            bg = darkTokens.bg
        )
        val darkFrostedBrightWall = resolveHeaderBlurSpec(
            style = SurfaceStyle.FROSTED_BLUR,
            mode = ThemeMode.DARK,
            isDark = true,
            isWallpaperActive = true,
            wallpaperLuminance = 0.90f,
            surfaceSolid = darkTokens.surfaceSolid,
            bg = darkTokens.bg
        )
        assertTrue(darkBlurBrightWall.tintColor.red <= 0.08f)
        assertTrue(darkBlurBrightWall.tintColor.green <= 0.08f)
        assertTrue(darkBlurBrightWall.tintColor.blue <= 0.08f)
        assertTrue(darkBlurBrightWall.tintColor.alpha in 0.25f..0.42f)
        assertTrue(darkFrostedBrightWall.tintColor.alpha > darkBlurBrightWall.tintColor.alpha)
        assertTrue(darkFrostedBrightWall.tintColor.alpha in 0.40f..0.55f)

        val lightTokens = buildThemeTokens(
            AppSettings(themeMode = ThemeMode.LIGHT, style = SurfaceStyle.MICA, wallpaperBackground = true)
        )
        val lightBlurBrightWall = resolveHeaderBlurSpec(
            style = SurfaceStyle.MICA,
            mode = ThemeMode.LIGHT,
            isDark = false,
            isWallpaperActive = true,
            wallpaperLuminance = 0.85f,
            surfaceSolid = lightTokens.surfaceSolid,
            bg = lightTokens.bg
        )
        val lightBlurDarkWall = resolveHeaderBlurSpec(
            style = SurfaceStyle.MICA,
            mode = ThemeMode.LIGHT,
            isDark = false,
            isWallpaperActive = true,
            wallpaperLuminance = 0.10f,
            surfaceSolid = lightTokens.surfaceSolid,
            bg = lightTokens.bg
        )
        val lightFrostedDarkWall = resolveHeaderBlurSpec(
            style = SurfaceStyle.FROSTED_BLUR,
            mode = ThemeMode.LIGHT,
            isDark = false,
            isWallpaperActive = true,
            wallpaperLuminance = 0.10f,
            surfaceSolid = lightTokens.surfaceSolid,
            bg = lightTokens.bg
        )
        assertTrue(lightBlurBrightWall.tintColor.red >= 0.96f)
        assertTrue(lightBlurBrightWall.tintColor.green >= 0.96f)
        assertTrue(lightBlurBrightWall.tintColor.blue >= 0.96f)
        assertTrue(lightBlurBrightWall.tintColor.alpha in 0.20f..0.30f)
        assertTrue(lightBlurDarkWall.tintColor.alpha > lightBlurBrightWall.tintColor.alpha)
        assertTrue(lightFrostedDarkWall.tintColor.alpha > lightBlurDarkWall.tintColor.alpha)
        assertTrue(lightFrostedDarkWall.tintColor.alpha in 0.35f..0.52f)
    }

    @Test
    fun `wallpaper acrylic uses a neutral tint on bitmap and window paths`() {
        for (mode in listOf(
            WallpaperRenderMode.SOFTWARE_BITMAP_BLUR,
            WallpaperRenderMode.HARDWARE_BITMAP_BLUR,
            WallpaperRenderMode.WINDOW_CROSS_BLUR
        )) {
            fun overlay(style: SurfaceStyle, dark: Boolean, luminance: Float) = resolveWallpaperOverlayColor(
                style = style,
                isDark = dark,
                isWallpaperActive = true,
                wallpaperLuminance = luminance,
                isDarkWallpaper = luminance < 0.5f,
                renderMode = mode,
                surfaceSolid = Color(0xFF1E293B)
            )

            assertEquals(Color.Transparent, overlay(SurfaceStyle.BLUR, false, 0.12f))
            assertEquals(Color.Transparent, overlay(SurfaceStyle.MICA, false, 0.12f))
            val lightAcrylic = overlay(SurfaceStyle.FROSTED_BLUR, false, 0.85f)
            assertEquals(Color.White, lightAcrylic.copy(alpha = 1f))
            assertTrue(lightAcrylic.alpha in 0.27f..0.29f)
            assertTrue(overlay(SurfaceStyle.FROSTED_BLUR, false, 0.12f).alpha > lightAcrylic.alpha)

            val darkAcrylic = overlay(SurfaceStyle.FROSTED_BLUR, true, 0.90f)
            assertEquals(Color.Black, darkAcrylic.copy(alpha = 1f))
            assertTrue(darkAcrylic.alpha > overlay(SurfaceStyle.BLUR, true, 0.90f).alpha)
        }
    }

    @Test
    fun `Retro inventory preserves saved IDs and resolves readable palettes`() {
        val original = listOf(
            "0x96f" to "Violet Console",
            "13th-floor" to "Crimson Terminal",
            "1k-confetti" to "Midnight Rose",
            "3024-day" to "Paper Coral",
            "3024-night" to "Obsidian Red",
            "5150-mode" to "Forest CRT",
            "aardvark-blue" to "Deep Cobalt",
            "aardvark-ink" to "Rose Slate",
            "abandoned" to "Vintage Brass",
            "classic-green" to "Phosphor Green",
            "retro-amber" to "Amber CRT",
            "cyber-blue" to "Cyber Cyan",
            "synthwave-purple" to "Synthwave",
            "nord" to "Nord",
            "gruvbox-dark" to "Gruvbox Dark",
            "light-terminal" to "Mint Console",
        )
        val added = listOf(
            "dracula 282A36 44475A F8F8F2 BD93F9 FF79C6 50FA7B F1FA8C FF5555",
            "catppuccin-mocha 1E1E2E 313244 CDD6F4 CBA6F7 F5C2E7 A6E3A1 F9E2AF F38BA8",
            "tokyo-night 1A1B26 292E42 C0CAF5 7AA2F7 BB9AF7 9ECE6A E0AF68 F7768E",
            "rose-pine 191724 26233A E0DEF4 EBBCBA C4A7E7 9CCFD8 F6C177 EB6F92",
            "solarized-dark 002B36 073642 93A1A1 B58900 2AA198 859900 CB4B16 DC322F",
            "monokai 272822 3E3D32 F8F8F2 A6E22E F92672 A6E22E E6DB74 F92672",
            "kanagawa-wave 1F1F28 2A2A37 DCD7BA 7E9CD8 E6C384 76946A E6C384 E82424",
            "ayu-mirage 1F2430 343A46 CCCAC2 FFCC66 F29E74 D5FF80 FFD173 F28779",
            "oxocarbon-dark 161616 262626 F2F4F8 FF7EB6 78A9FF 42BE65 F1C21B FA4D56",
            "adventure-time 1E1C44 39335C F8DBC0 EFBB00 DDA0DD 4AB118 E5DFAF BD0013",
            "cobalt2 193549 24465C FFFFFF FFC600 0088FF 3AD900 FFC600 FF628C",
            "tomorrow-night-eighties 2D2D2D 393939 CCCCCC F99157 CC99CC 99CC99 FFCC66 F2777A",
            "catppuccin-latte EFF1F5 E6E9EF 4C4F69 8839EF EA76CB 40A02B DF8E1D D20F39",
            "rose-pine-dawn FAF4ED F2E9E1 575279 D7827E 907AA9 56949F EA9D34 B4637A",
            "solarized-light FDF6E3 EEE8D5 657B83 268BD2 2AA198 859900 B58900 DC322F",
            "kanagawa-lotus F2ECBC E7DBA0 545464 4D699B B35B79 6F894E 836F4A C84053",
            "gruvbox-light FBF1C7 EBDBB2 3C3836 AF3A03 79740E 79740E B57614 9D0006",
            "everforest-light FDF6E3 EFEBD4 5C6A72 8DA101 DFA000 8DA101 DFA000 F85552",
            "flexoki-light FFFCF0 F2F0E5 100F0F BC5215 24837B 66800B AD8301 AF3029",
            "oxocarbon-light F2F4F8 DDE1E6 525F70 005DFF 9F1853 198038 8E6A00 DA1E28",
        )
        val ids = original.map { it.first } + added.map { it.substringBefore(' ') }
        assertEquals(36, RetroThemes.ALL.size)
        assertEquals(ids, RetroThemes.ALL.map { it.id })
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(original.map { it.second }, RetroThemes.ALL.take(original.size).map { it.name })
        assertEquals(ids.first(), RetroThemes.fromId("missing-retro").id)

        for (spec in added) {
            val (id, hex) = spec.split(' ', limit = 2)
            val def = RetroThemes.fromId(id)
            val configured = listOf(
                def.baseBackground, def.baseSurface, def.baseForeground, def.baseAccent,
                def.baseSecondary, def.baseSuccess, def.baseWarning, def.baseError
            )
            assertEquals(id, hex.split(' ').map { ("FF" + it).toLong(16).toInt() }, configured.map { it?.toArgb() })
        }

        val lightThemes = setOf(
            "3024-day", "light-terminal", "catppuccin-latte", "rose-pine-dawn", "solarized-light",
            "kanagawa-lotus", "gruvbox-light", "everforest-light", "flexoki-light", "oxocarbon-light"
        )
        for (def in RetroThemes.ALL) {
            val palette = RetroThemes.paletteFor(def.id)
            val tokens = buildThemeTokens(AppSettings(style = SurfaceStyle.RETRO, retroThemeId = def.id))
            assertEquals(def.id !in lightThemes, palette.isDark)
            assertEquals(palette, tokens.retroPalette)
            assertEquals(palette.background, tokens.bg)
            if (def.baseSurface != null) {
                assertEquals(def.baseSurface, tokens.cardBg)
                assertTrue(def.id, RetroThemes.contrastRatio(palette.onPrimary, palette.primary) >= 4.5f)
                assertTrue(def.id, RetroThemes.contrastRatio(palette.secondaryText, palette.surface) >= 4.5f)
                assertTrue(def.id, RetroThemes.contrastRatio(palette.composerText, palette.composerBackground) >= 4.5f)
            }
            assertNotEquals(palette.background, palette.surface)
            assertNotEquals(palette.incomingBubble, palette.outgoingBubble)
            assertTrue(
                "${def.name} mainText contrast on background must be >= 4.5",
                RetroThemes.contrastRatio(palette.mainText, palette.background) >= 4.5f
            )
            assertTrue(
                "${def.name} incomingMessageText contrast must be >= 4.5",
                RetroThemes.contrastRatio(palette.incomingMessageText, palette.incomingBubble) >= 4.5f
            )
            assertTrue(
                "${def.name} outgoingMessageText contrast must be >= 4.5",
                RetroThemes.contrastRatio(palette.outgoingMessageText, palette.outgoingBubble) >= 4.5f
            )
        }
    }

    @Test
    fun `Collection inventory includes all curated palettes with readable roles`() {
        val additions = listOf(
            "matcha E9EDDF C9D6B8 718B57 34432D",
            "lavender_mist EEEBF5 DAD1EB 9A82C4 453857",
            "oat_milk F3EDE3 E4D6C5 AD8965 554638",
            "glacier EAF3F8 D3E5F0 609FC5 304E63",
            "peach_fuzz F9E9E0 F2CEBC D78B72 69483E",
            "sandstone EAE2D3 D8C9AD A58B62 514839",
            "black_cherry 190D16 39202C B84D70 F1DCE5",
            "deep_ocean 071F29 143A47 3CA7AE D2EFF0",
            "amethyst 1D142D 38264E A17ADD E9DDF9",
            "copper_noir 1C1917 382D27 C58B65 F0DFD2",
            "jade 10251F 1D4034 62B59A D0EDE1",
            "eclipse 141414 292722 C9AD75 EEE8DA",
            "electric_lime 131614 2C3520 C4F542 E9F2DC",
            "ultraviolet 1B1040 432077 ED60CA F4DFFF",
            "ember 201411 51281D FF713B FFE2CF",
            "acid_bloom DCD0F5 B8A1E4 D5E83D 352650",
            "cobalt_punch 122C80 2445A1 FF756D F2F5FF",
            "digital_ice 05090D 142A38 54D9FF D7F5FF",
        )
        val original = listOf("monochrome", "hypercolor", "nordic", "obsidian", "sakura", "terminal", "midnight", "solar")
        val ids = original + additions.map { "collection_" + it.substringBefore(' ') }
        assertEquals(26, CollectionTheme.entries.size)
        assertEquals(ids, CollectionTheme.entries.map { it.id })
        val allIds = ids + RetroThemes.ALL.map { it.id } + ThemeMode.entries.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)

        for (preset in CollectionTheme.entries) {
            val tokens = buildThemeTokens(AppSettings(collectionThemeId = preset.id))
            assertEquals(preset.id, tokens.bg, tokens.headerBg)
            assertEquals(preset.id, tokens.bg, tokens.opaqueHeaderBackground)
            val transitioning = tokens.copy(bg = Color.Magenta)
            assertEquals(preset.id, transitioning.bg, transitioning.opaqueHeaderBackground)
        }

        for (spec in additions) {
            val (suffix, hex) = spec.split(' ', limit = 2)
            val id = "collection_$suffix"
            val tokens = buildThemeTokens(AppSettings(style = SurfaceStyle.RETRO, collectionThemeId = id))
            val colors = checkNotNull(tokens.collectionColors)
            val core = listOf(tokens.bg, tokens.cardBg, tokens.accent, tokens.textPrimary)
            assertEquals(id, hex.split(' ').map { ("FF" + it).toLong(16).toInt() }, core.map { it.toArgb() })
            assertEquals(id, SurfaceStyle.SOLID, tokens.style)
            assertFalse(id, tokens.isRetro)
            assertNotEquals(colors.sent, colors.received)
            assertTrue("$id ${colors.contrastIssues()}", colors.contrastIssues().isEmpty())
        }
    }

    @Test
    fun `custom theme retains its explicit header surface`() {
        val palette = CollectionTheme.MATCHA.palette
        val custom = CustomAppTheme(
            id = "custom-header",
            name = "Custom header",
            palette = palette.copy(colors = palette.colors + (ThemeColor.HEADER to "#AABBCC"))
        )
        val tokens = buildThemeTokens(AppSettings(customThemes = listOf(custom), activeCustomThemeId = custom.id))
        assertEquals(Color(0xFFAABBCC), tokens.opaqueHeaderBackground)
        assertNotEquals(tokens.bg, tokens.opaqueHeaderBackground)
    }

    @Test
    fun `buildThemeTokens applies Retro and Material You only to their respective styles`() {
        val lightRetro = buildThemeTokens(
            AppSettings(
                style = SurfaceStyle.RETRO,
                retroThemeId = "3024-day",
                themeMode = ThemeMode.DARK,
                wallpaperBackground = true
            )
        )
        assertTrue(lightRetro.isRetro)
        assertFalse(lightRetro.isDark)
        assertFalse(lightRetro.isWallpaperActive)
        assertFalse(lightRetro.isMaterialYou)
        assertEquals(RetroThemes.paletteFor("3024-day").background, lightRetro.bg)

        val darkRetro = buildThemeTokens(
            AppSettings(
                style = SurfaceStyle.RETRO,
                retroThemeId = "classic-green",
                themeMode = ThemeMode.LIGHT
            )
        )
        assertTrue(darkRetro.isRetro)
        assertTrue(darkRetro.isDark)
        assertEquals(RetroThemes.paletteFor("classic-green").accent, darkRetro.accent)

        val fallbackScheme = MaterialYouResolver.buildGenericMaterial3ColorScheme(isDark = false)
        val solidMaterialYou = buildThemeTokens(
            settings = AppSettings(
                style = SurfaceStyle.SOLID,
                themeMode = ThemeMode.LIGHT,
                materialYouEnabled = true
            ),
            materialYouColorScheme = fallbackScheme
        )
        assertTrue(solidMaterialYou.isMaterialYou)
        assertEquals(fallbackScheme.primary, solidMaterialYou.accent)
        assertEquals(fallbackScheme.background, solidMaterialYou.bg)

        // Material You must never override Retro, Blur, Frosted Blur, or Monochrome
        val retroWithMuPref = buildThemeTokens(
            settings = AppSettings(
                style = SurfaceStyle.RETRO,
                retroThemeId = "retro-amber",
                materialYouEnabled = true
            ),
            materialYouColorScheme = fallbackScheme
        )
        assertFalse(retroWithMuPref.isMaterialYou)
        assertEquals(RetroThemes.paletteFor("retro-amber").accent, retroWithMuPref.accent)
    }

    @Test
    fun `MaterialYouResolver tonal and generic schemes provide valid light and dark palettes`() {
        val seed = WallpaperSeedColors(
            primaryArgb = 0xFF2E7D32.toInt(),
            secondaryArgb = 0xFF00897B.toInt(),
            tertiaryArgb = 0xFF5E35B1.toInt()
        )
        val tonalLight = MaterialYouResolver.buildTonalColorSchemeFromSeed(seed, isDark = false)
        val tonalDark = MaterialYouResolver.buildTonalColorSchemeFromSeed(seed, isDark = true)
        assertTrue(RetroThemes.contrastRatio(tonalLight.onBackground, tonalLight.background) >= 4.5f)
        assertTrue(RetroThemes.contrastRatio(tonalDark.onBackground, tonalDark.background) >= 4.5f)
        assertNotEquals(tonalLight.background, tonalDark.background)

        val genericLight = MaterialYouResolver.buildGenericMaterial3ColorScheme(isDark = false)
        val genericDark = MaterialYouResolver.buildGenericMaterial3ColorScheme(isDark = true)
        assertTrue(RetroThemes.contrastRatio(genericLight.onBackground, genericLight.background) >= 4.5f)
        assertTrue(RetroThemes.contrastRatio(genericDark.onBackground, genericDark.background) >= 4.5f)
    }
}
