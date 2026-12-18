package com.flowmessage.data.model

import androidx.annotation.StringRes
import com.flowmessage.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeColor(@StringRes val labelRes: Int, val basic: Boolean = false) {
    BACKGROUND(R.string.theme_color_background, true),
    CARD(R.string.theme_color_card, true),
    ACCENT(R.string.theme_color_accent, true),
    TEXT(R.string.theme_color_text, true),
    SECONDARY_TEXT(R.string.theme_color_secondary_text, true),
    ON_ACCENT(R.string.theme_color_on_accent, true),
    SENT_BUBBLE(R.string.theme_color_sent_bubble, true),
    RECEIVED_BUBBLE(R.string.theme_color_received_bubble, true),
    DIVIDER(R.string.theme_color_divider, true),
    ELEVATED(R.string.theme_color_elevated),
    MODAL(R.string.theme_color_modal),
    HEADER(R.string.theme_color_header),
    SELECTED(R.string.theme_color_selected),
    SELECTED_BORDER(R.string.theme_color_selected_border),
    INPUT(R.string.theme_color_input),
    INPUT_TEXT(R.string.theme_color_input_text),
    PLACEHOLDER(R.string.theme_color_placeholder),
    MUTED_TEXT(R.string.theme_color_muted_text),
    UNREAD(R.string.theme_color_unread),
    SENT_TEXT(R.string.theme_color_sent_text),
    RECEIVED_TEXT(R.string.theme_color_received_text),
    ERROR(R.string.theme_color_error),
    SUCCESS(R.string.theme_color_success),
    WARNING(R.string.theme_color_warning)
}

@Serializable
data class ThemePalette(
    val base: ThemeMode = ThemeMode.LIGHT,
    val colors: Map<ThemeColor, String> = emptyMap()
)

@Serializable
data class CustomAppTheme(val id: String, val name: String, val palette: ThemePalette)

enum class CollectionTheme(
    val id: String,
    @get:StringRes val titleRes: Int,
    @get:StringRes val descriptionRes: Int,
    isDark: Boolean,
    background: String,
    surface: String,
    text: String,
    secondary: String?,
    accent: String
) {
    MONOCHROME("monochrome", R.string.collection_monochrome_title, R.string.collection_monochrome_desc, true,
        "#0B0B0B", "#252525", "#F5F5F5", "#A5A5A5", "#E63C36"),
    HYPERCOLOR("hypercolor", R.string.collection_hypercolor_title, R.string.collection_hypercolor_desc, true,
        "#25124C", "#4B2876", "#FFFFFF", "#D5C8EA", "#E3FE45"),
    NORDIC("nordic", R.string.collection_nordic_title, R.string.collection_nordic_desc, false,
        "#DDE5E9", "#F2F5F7", "#344659", "#607080", "#557F91"),
    OBSIDIAN("obsidian", R.string.collection_obsidian_title, R.string.collection_obsidian_desc, true,
        "#000000", "#17171B", "#EEEEF2", "#A0A0AA", "#A9A9B5"),
    SAKURA("sakura", R.string.collection_sakura_title, R.string.collection_sakura_desc, false,
        "#F6E5EB", "#FFF2F6", "#67394C", "#896475", "#B85C84"),
    TERMINAL("terminal", R.string.collection_terminal_title, R.string.collection_terminal_desc, true,
        "#0B1710", "#17251C", "#B6E6B9", "#88B08B", "#68F293"),
    MIDNIGHT("midnight", R.string.collection_midnight_title, R.string.collection_midnight_desc, true,
        "#10182C", "#202D48", "#E3EAF8", "#A0B1CF", "#8BAEF6"),
    SOLAR("solar", R.string.collection_solar_title, R.string.collection_solar_desc, false,
        "#F1E6CD", "#FFF4DC", "#55452E", "#79684E", "#B47A27"),
    MATCHA("collection_matcha", R.string.collection_matcha_title, R.string.collection_matcha_desc, false,
        "#E9EDDF", "#C9D6B8", "#34432D", null, "#718B57"),
    LAVENDER_MIST("collection_lavender_mist", R.string.collection_lavender_mist_title, R.string.collection_lavender_mist_desc, false,
        "#EEEBF5", "#DAD1EB", "#453857", null, "#9A82C4"),
    OAT_MILK("collection_oat_milk", R.string.collection_oat_milk_title, R.string.collection_oat_milk_desc, false,
        "#F3EDE3", "#E4D6C5", "#554638", null, "#AD8965"),
    GLACIER("collection_glacier", R.string.collection_glacier_title, R.string.collection_glacier_desc, false,
        "#EAF3F8", "#D3E5F0", "#304E63", null, "#609FC5"),
    PEACH_FUZZ("collection_peach_fuzz", R.string.collection_peach_fuzz_title, R.string.collection_peach_fuzz_desc, false,
        "#F9E9E0", "#F2CEBC", "#69483E", null, "#D78B72"),
    SANDSTONE("collection_sandstone", R.string.collection_sandstone_title, R.string.collection_sandstone_desc, false,
        "#EAE2D3", "#D8C9AD", "#514839", null, "#A58B62"),
    BLACK_CHERRY("collection_black_cherry", R.string.collection_black_cherry_title, R.string.collection_black_cherry_desc, true,
        "#190D16", "#39202C", "#F1DCE5", null, "#B84D70"),
    DEEP_OCEAN("collection_deep_ocean", R.string.collection_deep_ocean_title, R.string.collection_deep_ocean_desc, true,
        "#071F29", "#143A47", "#D2EFF0", null, "#3CA7AE"),
    AMETHYST("collection_amethyst", R.string.collection_amethyst_title, R.string.collection_amethyst_desc, true,
        "#1D142D", "#38264E", "#E9DDF9", null, "#A17ADD"),
    COPPER_NOIR("collection_copper_noir", R.string.collection_copper_noir_title, R.string.collection_copper_noir_desc, true,
        "#1C1917", "#382D27", "#F0DFD2", null, "#C58B65"),
    JADE("collection_jade", R.string.collection_jade_title, R.string.collection_jade_desc, true,
        "#10251F", "#1D4034", "#D0EDE1", null, "#62B59A"),
    ECLIPSE("collection_eclipse", R.string.collection_eclipse_title, R.string.collection_eclipse_desc, true,
        "#141414", "#292722", "#EEE8DA", null, "#C9AD75"),
    ELECTRIC_LIME("collection_electric_lime", R.string.collection_electric_lime_title, R.string.collection_electric_lime_desc, true,
        "#131614", "#2C3520", "#E9F2DC", null, "#C4F542"),
    ULTRAVIOLET("collection_ultraviolet", R.string.collection_ultraviolet_title, R.string.collection_ultraviolet_desc, true,
        "#1B1040", "#432077", "#F4DFFF", null, "#ED60CA"),
    EMBER("collection_ember", R.string.collection_ember_title, R.string.collection_ember_desc, true,
        "#201411", "#51281D", "#FFE2CF", null, "#FF713B"),
    ACID_BLOOM("collection_acid_bloom", R.string.collection_acid_bloom_title, R.string.collection_acid_bloom_desc, false,
        "#DCD0F5", "#B8A1E4", "#352650", null, "#D5E83D"),
    COBALT_PUNCH("collection_cobalt_punch", R.string.collection_cobalt_punch_title, R.string.collection_cobalt_punch_desc, true,
        "#122C80", "#2445A1", "#F2F5FF", null, "#FF756D"),
    DIGITAL_ICE("collection_digital_ice", R.string.collection_digital_ice_title, R.string.collection_digital_ice_desc, true,
        "#05090D", "#142A38", "#D7F5FF", null, "#54D9FF");

    internal val derivesContrastColors = secondary == null

    val palette = ThemePalette(
        base = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT,
        colors = buildMap {
            put(ThemeColor.BACKGROUND, background)
            put(ThemeColor.CARD, surface)
            put(ThemeColor.TEXT, text)
            if (secondary != null) put(ThemeColor.SECONDARY_TEXT, secondary)
            put(ThemeColor.ACCENT, accent)
        }
    )

    companion object {
        fun fromId(id: String?): CollectionTheme? = entries.firstOrNull { it.id == id }
    }
}

internal val AppSettings.activeCustomTheme: CustomAppTheme?
    get() = activeCustomThemeId?.let { id -> customThemes.firstOrNull { it.id == id } }

internal val AppSettings.activeCollectionTheme: CollectionTheme?
    get() = CollectionTheme.fromId(collectionThemeId)

internal val AppSettings.activeThemePalette: ThemePalette?
    get() = activeCustomTheme?.palette ?: activeCollectionTheme?.palette

internal val AppSettings.effectiveSurfaceStyle: SurfaceStyle
    get() = if (activeThemePalette != null) SurfaceStyle.SOLID else style

internal fun AppSettings.useSolidPaletteStyle(): AppSettings {
    val solid = copy(
        style = SurfaceStyle.SOLID,
        wallpaperBackground = false,
        launcherIcon = resolvedLauncherIcon,
        retroIconsOverride = retroIconsOverride.takeUnless { style == SurfaceStyle.RETRO }
    )
    if (style != SurfaceStyle.RETRO) return solid
    return solid.copy(
        fontFamily = "System",
        customFontName = null,
        customFontUri = null,
        retroFontOverridden = false,
        nonRetroFontFamily = null,
        nonRetroCustomFontName = null,
        nonRetroCustomFontUri = null
    )
}

@Serializable
internal data class ThemeFile(
    val version: Int,
    val name: String,
    val palette: ThemePalette
)

internal object ThemeFiles {
    const val MAX_BYTES = 16_384
    const val MAX_NAME_LENGTH = 48
    private const val VERSION = 1
    private val hexColor = Regex("#[0-9a-fA-F]{6}")
    private val format = Json { prettyPrint = true }

    fun validName(name: String): Boolean =
        name.length in 1..MAX_NAME_LENGTH && name == name.trim() && name.none { it.isISOControl() }

    fun validColor(color: String): Boolean = hexColor.matches(color)

    fun decode(source: String): ThemeFile {
        require(source.toByteArray().size <= MAX_BYTES) { "This theme file is too large." }
        val file = format.decodeFromString<ThemeFile>(source)
        require(file.version == VERSION) { "Unsupported theme file version." }
        require(validName(file.name)) { "The theme name is invalid." }
        require(file.palette.colors.values.all(::validColor)) { "The theme contains an invalid color." }
        return file
    }

    fun encode(theme: CustomAppTheme): String =
        format.encodeToString(ThemeFile(VERSION, theme.name, theme.palette))
}
