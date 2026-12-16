package com.flowmessage.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.ThemeColor
import com.flowmessage.data.model.ThemeFiles
import com.flowmessage.data.model.ThemePalette

class CollectionColors private constructor(palette: ThemePalette, internal val derivesContrastColors: Boolean) {
    constructor(palette: ThemePalette) : this(palette, false)
    internal constructor(theme: CollectionTheme) : this(theme.palette, theme.derivesContrastColors)

    private val overrides = palette.colors
    private fun overrideColor(token: ThemeColor): Color? =
        overrides[token]?.takeIf(ThemeFiles::validColor)?.let {
            Color(0xFF000000 or it.substring(1).toLong(16))
        }

    private fun color(token: ThemeColor, fallback: Color): Color =
        overrideColor(token) ?: fallback

    val background = color(ThemeColor.BACKGROUND, parseColorHex(palette.base.bgHex))
    val isDark = background.luminance() < 0.179f
    val card = color(ThemeColor.CARD, parseColorHex(palette.base.cardBgHex))
    val accent = color(ThemeColor.ACCENT, Color(0xFF2563EB))
    val text = color(ThemeColor.TEXT, onComposeSurface(background))
    val onAccent = color(ThemeColor.ON_ACCENT, onComposeSurface(accent))
    val sent = color(ThemeColor.SENT_BUBBLE, accent)
    val received = color(ThemeColor.RECEIVED_BUBBLE, card)
    val divider = color(ThemeColor.DIVIDER, lerp(card, text, 0.18f))
    val elevated = color(ThemeColor.ELEVATED, lerp(card, background, 0.18f))
    val modal = color(ThemeColor.MODAL, elevated)
    internal val customHeaderBackground = overrideColor(ThemeColor.HEADER)
    val header = customHeaderBackground ?: background
    val selected = color(ThemeColor.SELECTED, lerp(card, accent, 0.18f))
    val input = color(ThemeColor.INPUT, lerp(card, text, 0.08f))
    private val contentSurfaces = listOf(background, card, elevated, modal, header, selected, input)
    private fun readable(candidate: Color, minimum: Float = 4.5f): Color =
        if (derivesContrastColors) readableOnSurfaces(candidate, contentSurfaces, minimum) else candidate

    val secondary = color(
        ThemeColor.SECONDARY_TEXT,
        if (derivesContrastColors) readable(lerp(text, card, 0.22f)) else readableTint(text, card, 0.22f)
    )
    internal val accentForeground = readable(accent)
    val selectedBorder = color(ThemeColor.SELECTED_BORDER, readable(accent, 3f))
    val inputText = color(ThemeColor.INPUT_TEXT, onComposeSurface(input, text))
    val placeholder = color(ThemeColor.PLACEHOLDER, onComposeSurface(input, secondary))
    val muted = color(
        ThemeColor.MUTED_TEXT,
        if (derivesContrastColors) readable(lerp(text, card, 0.34f), 3f) else readableTint(text, card, 0.34f)
    )
    val unread = color(ThemeColor.UNREAD, readable(accent, 3f))
    val unreadText = onComposeSurface(unread)
    val sentText = color(ThemeColor.SENT_TEXT, onComposeSurface(sent, onAccent))
    val receivedText = color(ThemeColor.RECEIVED_TEXT, onComposeSurface(received, text))
    val danger = color(ThemeColor.ERROR, readable(if (isDark) Color(0xFFFF8184) else Color(0xFFAA2432)))
    val success = color(ThemeColor.SUCCESS, readable(if (isDark) Color(0xFF6AD8AA) else Color(0xFF18684D)))
    val warning = color(ThemeColor.WARNING, readable(if (isDark) Color(0xFFFFCF77) else Color(0xFF855009)))

    fun get(token: ThemeColor): Color = when (token) {
        ThemeColor.BACKGROUND -> background
        ThemeColor.CARD -> card
        ThemeColor.ACCENT -> accent
        ThemeColor.TEXT -> text
        ThemeColor.SECONDARY_TEXT -> secondary
        ThemeColor.ON_ACCENT -> onAccent
        ThemeColor.SENT_BUBBLE -> sent
        ThemeColor.RECEIVED_BUBBLE -> received
        ThemeColor.DIVIDER -> divider
        ThemeColor.ELEVATED -> elevated
        ThemeColor.MODAL -> modal
        ThemeColor.HEADER -> header
        ThemeColor.SELECTED -> selected
        ThemeColor.SELECTED_BORDER -> selectedBorder
        ThemeColor.INPUT -> input
        ThemeColor.INPUT_TEXT -> inputText
        ThemeColor.PLACEHOLDER -> placeholder
        ThemeColor.MUTED_TEXT -> muted
        ThemeColor.UNREAD -> unread
        ThemeColor.SENT_TEXT -> sentText
        ThemeColor.RECEIVED_TEXT -> receivedText
        ThemeColor.ERROR -> danger
        ThemeColor.SUCCESS -> success
        ThemeColor.WARNING -> warning
    }

    internal fun contrastIssues(): List<ThemeContrastIssue> = buildList {
        fun check(token: ThemeColor, background: Color, surface: String, minimum: Float = 4.5f) {
            if (RetroThemes.contrastRatio(get(token), background) >= minimum) return
            add(ThemeContrastIssue(token, surface, minimum, onComposeSurface(background), minimum >= 4.5f))
        }
        check(ThemeColor.TEXT, background, "main background")
        check(ThemeColor.TEXT, card, "cards")
        check(ThemeColor.TEXT, modal, "dialogs")
        check(ThemeColor.TEXT, header, "headers")
        check(ThemeColor.TEXT, selected, "selected items")
        check(ThemeColor.SECONDARY_TEXT, card, "cards")
        check(ThemeColor.ON_ACCENT, accent, "accent buttons")
        check(ThemeColor.INPUT_TEXT, input, "input fields")
        check(ThemeColor.PLACEHOLDER, input, "input fields")
        check(ThemeColor.SENT_TEXT, sent, "sent bubbles")
        check(ThemeColor.RECEIVED_TEXT, received, "received bubbles")
        check(ThemeColor.SELECTED_BORDER, received, "received message outline", 3f)
        check(ThemeColor.UNREAD, card, "unread dot", 3f)
        check(ThemeColor.TEXT, background, "large titles", 3f)
    }
}

internal data class ThemeContrastIssue(
    val token: ThemeColor,
    val surface: String,
    val target: Float,
    val suggestedColor: Color,
    val blocksApply: Boolean
)

internal fun onComposeSurface(background: Color, preferred: Color? = null): Color {
    if (preferred != null && RetroThemes.contrastRatio(preferred, background) >= 4.5f) return preferred
    return RetroThemes.bestOnColor(background, preferredDark = Color.Black)
}

private fun readableTint(foreground: Color, background: Color, amount: Float): Color =
    onComposeSurface(background, lerp(foreground, background, amount))

internal fun readableOnSurfaces(candidate: Color, surfaces: List<Color>, minimum: Float): Color {
    fun lowestContrast(color: Color): Float = surfaces.minOf { RetroThemes.contrastRatio(color, it) }
    if (lowestContrast(candidate) >= minimum) return candidate
    val target = if (lowestContrast(Color.White) >= lowestContrast(Color.Black)) Color.White else Color.Black
    for (step in 1..20) {
        val tint = lerp(candidate, target, step / 20f)
        if (lowestContrast(tint) >= minimum) return tint
    }
    return target
}
