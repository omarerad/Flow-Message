package com.flowmessage.ui.theme

import androidx.compose.runtime.Composable
import androidx.annotation.StringRes
import com.flowmessage.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@Immutable
data class RetroThemeDefinition(
    val id: String,
    val name: String,
    val description: String,
    val isDark: Boolean,
    val isCustom: Boolean,
    val baseBackground: Color,
    val baseForeground: Color,
    val baseAccent: Color,
    val baseSecondary: Color,
    val baseSurface: Color? = null,
    val baseSuccess: Color? = null,
    val baseWarning: Color? = null,
    val baseError: Color? = null,
    @get:StringRes val titleRes: Int? = null,
    @get:StringRes val descriptionRes: Int? = null
) {
    val swatches: List<Color>
        get() = listOf(baseBackground, baseForeground, baseAccent, baseSecondary)
}

@Immutable
data class RetroPalette(
    val definition: RetroThemeDefinition,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val accent: Color,
    val mainText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val incomingBubble: Color,
    val incomingMessageText: Color,
    val outgoingBubble: Color,
    val outgoingMessageText: Color,
    val messageTimestamp: Color,
    val composerBackground: Color,
    val composerText: Color,
    val toolbarBackground: Color,
    val toolbarText: Color,
    val divider: Color,
    val border: Color,
    val selectedBackground: Color,
    val unreadIndicator: Color,
    val simBadgeBackground: Color,
    val simBadgeText: Color,
    val dialogBackground: Color,
    val danger: Color,
    val warning: Color,
    val success: Color,
    val accentForeground: Color = accent
)

object RetroThemes {
    val ALL: List<RetroThemeDefinition> = listOf(
        // Original TerminalThemes.com schemes retain their source names in their IDs.
        RetroThemeDefinition(
            id = "0x96f",
            name = "Violet Console",
            description = "Soft purple terminal palette",
            titleRes = R.string.retro_violet,
            descriptionRes = R.string.retro_violet_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF2A2A2C),
            baseForeground = Color(0xFFE2E0E5),
            baseAccent = Color(0xFF8A66BD),
            baseSecondary = Color(0xFF469AB1)
        ),
        RetroThemeDefinition(
            id = "13th-floor",
            name = "Crimson Terminal",
            description = "Deep crimson and aged amber",
            titleRes = R.string.retro_crimson,
            descriptionRes = R.string.retro_crimson_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF340105),
            baseForeground = Color(0xFFE0D0B2),
            baseAccent = Color(0xFFBF9454),
            baseSecondary = Color(0xFFD76D67)
        ),
        RetroThemeDefinition(
            id = "1k-confetti",
            name = "Midnight Rose",
            description = "Deep plum with pastel coral",
            titleRes = R.string.retro_midnight_rose,
            descriptionRes = R.string.retro_midnight_rose_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF191122),
            baseForeground = Color(0xFFD9D8DC),
            baseAccent = Color(0xFFE17A88),
            baseSecondary = Color(0xFF93C9A3)
        ),
        RetroThemeDefinition(
            id = "3024-day",
            name = "Paper Coral",
            description = "Warm paper with coral accents",
            titleRes = R.string.retro_paper_coral,
            descriptionRes = R.string.retro_paper_coral_desc,
            isDark = false,
            isCustom = false,
            baseBackground = Color(0xFFE7E5E3),
            baseForeground = Color(0xFF292929),
            baseAccent = Color(0xFFE5492D),
            baseSecondary = Color(0xFF4EB76C)
        ),
        RetroThemeDefinition(
            id = "3024-night",
            name = "Obsidian Red",
            description = "Near-black terminal with intense red",
            titleRes = R.string.retro_obsidian,
            descriptionRes = R.string.retro_obsidian_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF0F0702),
            baseForeground = Color(0xFF9A9892),
            baseAccent = Color(0xFFDA271C),
            baseSecondary = Color(0xFF3EC14B)
        ),
        RetroThemeDefinition(
            id = "5150-mode",
            name = "Forest CRT",
            description = "Vintage forest phosphor",
            titleRes = R.string.retro_forest,
            descriptionRes = R.string.retro_forest_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF145431),
            baseForeground = Color(0xFFD6E5BC),
            baseAccent = Color(0xFF72B67C),
            baseSecondary = Color(0xFFA3A24B)
        ),
        RetroThemeDefinition(
            id = "aardvark-blue",
            name = "Deep Cobalt",
            description = "Rich navy with cool blue accents",
            titleRes = R.string.retro_cobalt,
            descriptionRes = R.string.retro_cobalt_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF162A4F),
            baseForeground = Color(0xFFCCCCCC),
            baseAccent = Color(0xFF589DEB),
            baseSecondary = Color(0xFF0195C1)
        ),
        RetroThemeDefinition(
            id = "aardvark-ink",
            name = "Rose Slate",
            description = "Muted slate with dusty rose",
            titleRes = R.string.retro_rose_slate,
            descriptionRes = R.string.retro_rose_slate_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF282E38),
            baseForeground = Color(0xFF96A0B0),
            baseAccent = Color(0xFFAC5F63),
            baseSecondary = Color(0xFFB16AD1)
        ),
        RetroThemeDefinition(
            id = "abandoned",
            name = "Vintage Brass",
            description = "Warm olive and weathered brass",
            titleRes = R.string.retro_brass,
            descriptionRes = R.string.retro_brass_desc,
            isDark = true,
            isCustom = false,
            baseBackground = Color(0xFF403C2B),
            baseForeground = Color(0xFFBFB9A0),
            baseAccent = Color(0xFFB49D5F),
            baseSecondary = Color(0xFF87A37C)
        ),
        // B. Custom Retro themes (7)
        RetroThemeDefinition(
            id = "classic-green",
            name = "Phosphor Green",
            description = "Classic green CRT terminal",
            titleRes = R.string.retro_phosphor,
            descriptionRes = R.string.retro_phosphor_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF0C6628),
            baseForeground = Color(0xFFB1EDAB),
            baseAccent = Color(0xFF3ABF50),
            baseSecondary = Color(0xFF359437)
        ),
        RetroThemeDefinition(
            id = "retro-amber",
            name = "Amber CRT",
            description = "Warm amber monochrome CRT",
            titleRes = R.string.retro_amber,
            descriptionRes = R.string.retro_amber_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF1D1004),
            baseForeground = Color(0xFFEFC88A),
            baseAccent = Color(0xFFFA8810),
            baseSecondary = Color(0xFFA1662B)
        ),
        RetroThemeDefinition(
            id = "cyber-blue",
            name = "Cyber Cyan",
            description = "Deep teal with electric cyan",
            titleRes = R.string.retro_cyan,
            descriptionRes = R.string.retro_cyan_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF0B4256),
            baseForeground = Color(0xFFAAE3F1),
            baseAccent = Color(0xFF03C3FC),
            baseSecondary = Color(0xFF036B8E)
        ),
        RetroThemeDefinition(
            id = "synthwave-purple",
            name = "Synthwave",
            description = "Neon magenta and twilight violet",
            titleRes = R.string.retro_synthwave,
            descriptionRes = R.string.retro_synthwave_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF271330),
            baseForeground = Color(0xFFE1A2E9),
            baseAccent = Color(0xFFB467DD),
            baseSecondary = Color(0xFF7A3D94)
        ),
        RetroThemeDefinition(
            id = "nord",
            name = "Nord",
            description = "Arctic slate with frost blue",
            descriptionRes = R.string.retro_nord_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF384859),
            baseForeground = Color(0xFFD1D2D4),
            baseAccent = Color(0xFF74ACC2),
            baseSecondary = Color(0xFF576A81)
        ),
        RetroThemeDefinition(
            id = "gruvbox-dark",
            name = "Gruvbox Dark",
            description = "Earthy retro terminal tones",
            descriptionRes = R.string.retro_gruvbox_desc,
            isDark = true,
            isCustom = true,
            baseBackground = Color(0xFF373530),
            baseForeground = Color(0xFFD0BC93),
            baseAccent = Color(0xFFCF9F4D),
            baseSecondary = Color(0xFF8D7E6E)
        ),
        RetroThemeDefinition(
            id = "light-terminal",
            name = "Mint Console",
            description = "Soft mint daylight console",
            titleRes = R.string.retro_mint,
            descriptionRes = R.string.retro_mint_desc,
            isDark = false,
            isCustom = true,
            baseBackground = Color(0xFFF0F4E8),
            baseForeground = Color(0xFF183B2A),
            baseAccent = Color(0xFF179F40),
            baseSecondary = Color(0xFFA4C6A8)
        ),

        // Android adaptations of the named terminal schemes. See https://terminalthemes.com/themes
        // and https://github.com/mbadolato/iTerm2-Color-Schemes for terminal palette references.
        terminalTheme("dracula", "Dracula", "Dark charcoal with pink and violet accents.", true,
            0xFF282A36, 0xFF44475A, 0xFFF8F8F2, 0xFFBD93F9, 0xFFFF79C6, 0xFF50FA7B, 0xFFF1FA8C, 0xFFFF5555),
        terminalTheme("catppuccin-mocha", "Catppuccin Mocha", "Soft pastel lavender on midnight slate.", true,
            0xFF1E1E2E, 0xFF313244, 0xFFCDD6F4, 0xFFCBA6F7, 0xFFF5C2E7, 0xFFA6E3A1, 0xFFF9E2AF, 0xFFF38BA8),
        terminalTheme("tokyo-night", "Tokyo Night", "Midnight blue with luminous periwinkle.", true,
            0xFF1A1B26, 0xFF292E42, 0xFFC0CAF5, 0xFF7AA2F7, 0xFFBB9AF7, 0xFF9ECE6A, 0xFFE0AF68, 0xFFF7768E),
        terminalTheme("rose-pine", "Rosé Pine", "Muted rose, pine and dusty lavender.", true,
            0xFF191724, 0xFF26233A, 0xFFE0DEF4, 0xFFEBBCBA, 0xFFC4A7E7, 0xFF9CCFD8, 0xFFF6C177, 0xFFEB6F92),
        terminalTheme("solarized-dark", "Solarized Dark", "Classic petroleum blue with golden highlights.", true,
            0xFF002B36, 0xFF073642, 0xFF93A1A1, 0xFFB58900, 0xFF2AA198, 0xFF859900, 0xFFCB4B16, 0xFFDC322F),
        terminalTheme("monokai", "Monokai", "Charcoal with lime green and vivid pink.", true,
            0xFF272822, 0xFF3E3D32, 0xFFF8F8F2, 0xFFA6E22E, 0xFFF92672, 0xFFA6E22E, 0xFFE6DB74, 0xFFF92672),
        terminalTheme("kanagawa-wave", "Kanagawa Wave", "Japanese ink with muted indigo and gold.", true,
            0xFF1F1F28, 0xFF2A2A37, 0xFFDCD7BA, 0xFF7E9CD8, 0xFFE6C384, 0xFF76946A, 0xFFE6C384, 0xFFE82424),
        terminalTheme("ayu-mirage", "Ayu Mirage", "Deep slate with warm peach highlights.", true,
            0xFF1F2430, 0xFF343A46, 0xFFCCCAC2, 0xFFFFCC66, 0xFFF29E74, 0xFFD5FF80, 0xFFFFD173, 0xFFF28779),
        terminalTheme("oxocarbon-dark", "Oxocarbon Dark", "Near-black carbon with electric pink.", true,
            0xFF161616, 0xFF262626, 0xFFF2F4F8, 0xFFFF7EB6, 0xFF78A9FF, 0xFF42BE65, 0xFFF1C21B, 0xFFFA4D56),
        terminalTheme("adventure-time", "Adventure Time", "Deep violet with candy-colored accents.", true,
            0xFF1E1C44, 0xFF39335C, 0xFFF8DBC0, 0xFFEFBB00, 0xFFDDA0DD, 0xFF4AB118, 0xFFE5DFAF, 0xFFBD0013),
        terminalTheme("cobalt2", "Cobalt2", "Rich cobalt with golden yellow.", true,
            0xFF193549, 0xFF24465C, 0xFFFFFFFF, 0xFFFFC600, 0xFF0088FF, 0xFF3AD900, 0xFFFFC600, 0xFFFF628C),
        terminalTheme("tomorrow-night-eighties", "Tomorrow Night Eighties", "Vintage charcoal with muted sunset colors.", true,
            0xFF2D2D2D, 0xFF393939, 0xFFCCCCCC, 0xFFF99157, 0xFFCC99CC, 0xFF99CC99, 0xFFFFCC66, 0xFFF2777A),
        terminalTheme("catppuccin-latte", "Catppuccin Latte", "Soft porcelain with rich lavender.", false,
            0xFFEFF1F5, 0xFFE6E9EF, 0xFF4C4F69, 0xFF8839EF, 0xFFEA76CB, 0xFF40A02B, 0xFFDF8E1D, 0xFFD20F39),
        terminalTheme("rose-pine-dawn", "Rosé Pine Dawn", "Warm ivory with dusty rose.", false,
            0xFFFAF4ED, 0xFFF2E9E1, 0xFF575279, 0xFFD7827E, 0xFF907AA9, 0xFF56949F, 0xFFEA9D34, 0xFFB4637A),
        terminalTheme("solarized-light", "Solarized Light", "Vintage cream with blue and teal accents.", false,
            0xFFFDF6E3, 0xFFEEE8D5, 0xFF657B83, 0xFF268BD2, 0xFF2AA198, 0xFF859900, 0xFFB58900, 0xFFDC322F),
        terminalTheme("kanagawa-lotus", "Kanagawa Lotus", "Warm parchment with traditional ink colors.", false,
            0xFFF2ECBC, 0xFFE7DBA0, 0xFF545464, 0xFF4D699B, 0xFFB35B79, 0xFF6F894E, 0xFF836F4A, 0xFFC84053),
        terminalTheme("gruvbox-light", "Gruvbox Light", "Retro beige with burnt orange.", false,
            0xFFFBF1C7, 0xFFEBDBB2, 0xFF3C3836, 0xFFAF3A03, 0xFF79740E, 0xFF79740E, 0xFFB57614, 0xFF9D0006),
        terminalTheme("everforest-light", "Everforest Light", "Natural cream with botanical olive.", false,
            0xFFFDF6E3, 0xFFEFEBD4, 0xFF5C6A72, 0xFF8DA101, 0xFFDFA000, 0xFF8DA101, 0xFFDFA000, 0xFFF85552),
        terminalTheme("flexoki-light", "Flexoki Light", "Paper-like ivory with ink and copper.", false,
            0xFFFFFCF0, 0xFFF2F0E5, 0xFF100F0F, 0xFFBC5215, 0xFF24837B, 0xFF66800B, 0xFFAD8301, 0xFFAF3029),
        terminalTheme("oxocarbon-light", "Oxocarbon Light", "Cool porcelain with IBM-inspired blue.", false,
            0xFFF2F4F8, 0xFFDDE1E6, 0xFF525F70, 0xFF005DFF, 0xFF9F1853, 0xFF198038, 0xFF8E6A00, 0xFFDA1E28),
    )

    private val paletteCache = mutableMapOf<String, RetroPalette>()

    fun fromId(id: String?): RetroThemeDefinition =
        ALL.firstOrNull { it.id == id } ?: ALL.first()

    fun paletteFor(id: String?): RetroPalette = synchronized(paletteCache) {
        val def = fromId(id)
        paletteCache.getOrPut(def.id) { buildRetroPalette(def) }
    }

    private fun terminalTheme(
        id: String,
        name: String,
        description: String,
        isDark: Boolean,
        background: Long,
        surface: Long,
        foreground: Long,
        accent: Long,
        secondary: Long,
        success: Long,
        warning: Long,
        error: Long
    ) = RetroThemeDefinition(
        id, name, description, isDark, isCustom = false,
        baseBackground = Color(background),
        baseForeground = Color(foreground),
        baseAccent = Color(accent),
        baseSecondary = Color(secondary),
        baseSurface = Color(surface),
        baseSuccess = Color(success),
        baseWarning = Color(warning),
        baseError = Color(error)
    )

    fun contrastRatio(foreground: Color, background: Color): Float {
        val fgLum = foreground.luminance()
        val bgLum = background.luminance()
        val lighter = maxOf(fgLum, bgLum)
        val darker = minOf(fgLum, bgLum)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    fun bestOnColor(background: Color, preferredLight: Color = Color.White, preferredDark: Color = Color(0xFF0A0A0C)): Color {
        val lightContrast = contrastRatio(preferredLight, background)
        val darkContrast = contrastRatio(preferredDark, background)
        return if (lightContrast >= darkContrast) preferredLight else preferredDark
    }

    fun ensureReadableText(
        candidate: Color,
        background: Color,
        isDarkSurface: Boolean,
        minRatio: Float = 4.5f
    ): Color {
        if (contrastRatio(candidate, background) >= minRatio) return candidate
        val target = if (isDarkSurface) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        for (step in 1..10) {
            val blended = lerp(candidate, target, step / 10f)
            if (contrastRatio(blended, background) >= minRatio) return blended
        }
        return bestOnColor(background)
    }

    private fun buildRetroPalette(def: RetroThemeDefinition): RetroPalette {
        val bg = def.baseBackground
        val fg = def.baseForeground
        val accent = def.baseAccent
        val secondary = def.baseSecondary
        val isDark = def.isDark

        // Derive distinct tonal surfaces so cards, bubbles, and search/composer never blend flatly into bg.
        val surface = def.baseSurface ?: if (isDark) {
            lerp(bg, Color.White, 0.075f)
        } else {
            lerp(bg, Color.White, 0.58f)
        }
        val surfaceVariant = if (def.baseSurface != null) {
            lerp(surface, bg, 0.28f)
        } else if (isDark) {
            lerp(bg, Color.White, 0.13f)
        } else {
            lerp(bg, Color.Black, 0.055f)
        }
        val toolbarBg = if (isDark) {
            lerp(bg, Color.Black, 0.16f)
        } else {
            lerp(bg, Color.White, 0.35f)
        }
        val dialogBg = if (def.baseSurface != null) {
            lerp(surface, fg, 0.035f)
        } else if (isDark) {
            lerp(bg, Color.White, 0.10f)
        } else {
            lerp(bg, Color.White, 0.72f)
        }

        val selectedBg = lerp(bg, accent, 0.18f)
        val contentSurfaces = listOf(bg, surface, surfaceVariant, dialogBg, toolbarBg, selectedBg)
        fun readable(candidate: Color, minimum: Float = 4.5f): Color =
            readableOnSurfaces(candidate, contentSurfaces, minimum)

        val mainText = if (def.baseSurface == null) ensureReadableText(fg, bg, isDark) else readable(fg)
        val rawSecondaryText = lerp(mainText, bg, 0.28f)
        val secondaryText = if (def.baseSurface == null) {
            ensureReadableText(rawSecondaryText, bg, isDarkSurface = isDark, minRatio = 3.8f)
        } else {
            readable(rawSecondaryText)
        }
        val rawMutedText = lerp(mainText, bg, 0.44f)
        val mutedText = if (def.baseSurface == null) {
            ensureReadableText(rawMutedText, bg, isDarkSurface = isDark, minRatio = 3.0f)
        } else {
            readable(rawMutedText, 3f)
        }

        val onPrimary = if (def.baseSurface == null) bestOnColor(accent) else onComposeSurface(accent, fg)
        val onSecondary = if (def.baseSurface == null) bestOnColor(secondary) else onComposeSurface(secondary, fg)

        val incomingBubble = surface
        val incomingText = ensureReadableText(mainText, incomingBubble, isDarkSurface = isDark, minRatio = 4.5f)
        val outgoingBubble = if (contrastRatio(onPrimary, accent) >= 4.5f) {
            accent
        } else {
            val target = if (onPrimary == Color.White) Color.Black else Color.White
            var adjusted = accent
            for (step in 1..10) {
                val candidate = lerp(accent, target, step * 0.08f)
                if (contrastRatio(onPrimary, candidate) >= 4.5f) {
                    adjusted = candidate
                    break
                }
            }
            adjusted
        }
        val outgoingText = if (def.baseSurface == null) bestOnColor(outgoingBubble) else onPrimary

        val border = if (isDark) {
            lerp(bg, fg, 0.22f)
        } else {
            lerp(bg, fg, 0.18f)
        }
        val divider = border.copy(alpha = 0.65f)
        val simBadgeBg = lerp(surfaceVariant, secondary, 0.25f)
        val simBadgeText = ensureReadableText(mainText, simBadgeBg, isDarkSurface = isDark, minRatio = 4.2f)

        val danger = def.baseError?.let { readable(it) } ?: if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
        val warning = def.baseWarning?.let { readable(it) } ?: if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        val success = def.baseSuccess?.let { readable(it) } ?: if (isDark) Color(0xFF34D399) else Color(0xFF059669)

        return RetroPalette(
            definition = def,
            isDark = isDark,
            background = bg,
            surface = surface,
            surfaceVariant = surfaceVariant,
            primary = accent,
            onPrimary = onPrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            accent = accent,
            mainText = mainText,
            secondaryText = secondaryText,
            mutedText = mutedText,
            incomingBubble = incomingBubble,
            incomingMessageText = incomingText,
            outgoingBubble = outgoingBubble,
            outgoingMessageText = outgoingText,
            messageTimestamp = mutedText,
            composerBackground = surfaceVariant,
            composerText = mainText,
            toolbarBackground = toolbarBg,
            toolbarText = mainText,
            divider = divider,
            border = border,
            selectedBackground = selectedBg,
            unreadIndicator = if (def.baseSurface == null) accent else readable(accent, 3f),
            simBadgeBackground = simBadgeBg,
            simBadgeText = simBadgeText,
            dialogBackground = dialogBg,
            danger = danger,
            warning = warning,
            success = success,
            accentForeground = if (def.baseSurface == null) accent else readable(accent)
        )
    }
}

@Composable
internal fun RetroThemeDefinition.localizedName(): String = titleRes?.let { stringResource(it) } ?: name

@Composable
internal fun RetroThemeDefinition.localizedDescription(): String =
    descriptionRes?.let { stringResource(it) } ?: description
