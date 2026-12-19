package com.flowmessage.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.graphics.fonts.Font as NativeFont
import android.graphics.fonts.FontFamily as NativeFontFamily
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.flowmessage.ui.navigation.retainTextSize
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import org.tukaani.xz.SingleXZInputStream

data class TypographyConfig(
    val fontScale: Float = 1.0f,
    val fontFamilyKey: String = "System",
    val customFontUri: String? = null,
    val isAppearancePage: Boolean = false
) {
    val effectiveScale: Float
        get() = if (isAppearancePage) 1.0f else fontScale
}

val LocalTypographyConfig = compositionLocalOf { TypographyConfig() }

@Composable
fun TypographyScope(
    fontScale: Float? = null,
    isAppearancePage: Boolean? = null,
    content: @Composable () -> Unit
) {
    val parent = LocalTypographyConfig.current
    val resolvedAppearance = isAppearancePage ?: parent.isAppearancePage
    val resolvedScale = if (resolvedAppearance) 1.0f else (fontScale ?: parent.fontScale)
    val updated = parent.copy(
        fontScale = resolvedScale,
        isAppearancePage = resolvedAppearance
    )
    CompositionLocalProvider(LocalTypographyConfig provides updated, content = content)
}

object FontRegistry {
    private val cache = ConcurrentHashMap<String, FontFamily>()
    private val files = ConcurrentHashMap<String, File>()

    // Each asset name includes the source digest so upgrades cannot reuse stale fonts.
    private fun bundledFile(context: Context, path: String): File {
        files[path]?.takeIf { it.isFile }?.let { return it }
        val name = path.removePrefix("fonts/")
        val asset = context.assets.list("fonts").orEmpty().single {
            it.startsWith("$name.") && it.endsWith(".xz")
        }
        val folder = File(context.cacheDir, "bundled-fonts").apply { mkdirs() }
        val target = File(folder, asset.removeSuffix(".xz"))
        if (!target.isFile) {
            val temp = File.createTempFile("font", ".tmp", folder)
            try {
                context.assets.open("fonts/$asset").use { input ->
                    SingleXZInputStream(input.buffered(), 10240).use { decoded ->
                        temp.outputStream().use { decoded.copyTo(it) }
                    }
                }
                check(temp.renameTo(target) || target.isFile)
            } finally {
                temp.delete()
            }
        }
        files[path] = target
        return target
    }

    internal fun warmFonts(context: Context) {
        context.assets.list("fonts").orEmpty().filter { it.endsWith(".xz") }.forEach {
            val name = it.removeSuffix(".xz").substringBeforeLast('.')
            runCatching { bundledFile(context, "fonts/$name") }
        }
    }

    fun resolveFontFamily(
        context: Context,
        fontFamilyKey: String?,
        customFontUri: String? = null
    ): FontFamily {
        if (!customFontUri.isNullOrBlank()) {
            return loadCustomFontFamily(context, customFontUri)
        }

        val raw = fontFamilyKey?.trim().orEmpty()
        if (raw.isEmpty() ||
            raw.equals("System", ignoreCase = true) ||
            raw.equals("Default", ignoreCase = true) ||
            raw.equals("System Font", ignoreCase = true)
        ) {
            return FontFamily.Default
        }

        val lower = raw.lowercase(Locale.US)
        if (lower == "monospace" || lower == "mono" || lower == "system monospace") {
            return FontFamily.Monospace
        }
        val cacheKey = lower
        cache[cacheKey]?.let { return it }

        val resolved = when {
            lower == "dot matrix" -> {
                loadAssetFontFamily(context, "fonts/DotMatrix-Regular.ttf" to FontWeight.Normal)
            }
            lower == "lexend" -> {
                loadVariableAssetFontFamily(
                    context,
                    "fonts/Lexend-Variable.ttf",
                    axisWeights = mapOf(
                        FontWeight.Medium to FontWeight.Normal,
                        FontWeight.SemiBold to FontWeight.Medium,
                        FontWeight.Bold to FontWeight.SemiBold,
                        FontWeight.ExtraBold to FontWeight.Bold
                    )
                )
            }
            lower.contains("google sans") || lower.contains("googlesans") || lower.contains("google-sans") -> {
                loadVariableAssetFontFamily(context, "fonts/GoogleSans-Variable.ttf")
            }
            lower in setOf("sf-pro", "sfpro", "sf pro", "sf-pro-regular", "sf-pro-bold") -> {
                loadAssetFontFamily(
                    context,
                    "fonts/SF-Pro-Regular.otf" to FontWeight.Normal,
                    "fonts/SF-Pro-Bold.otf" to FontWeight.Medium,
                    "fonts/SF-Pro-Bold.otf" to FontWeight.SemiBold,
                    "fonts/SF-Pro-Bold.otf" to FontWeight.Bold
                )
            }
            lower.contains("plus jakarta") || lower.contains("plus-jakarta") -> {
                loadAssetFontFamily(
                    context,
                    "fonts/PlusJakartaSans-Regular.ttf" to FontWeight.Normal,
                    "fonts/PlusJakartaSans-Regular.ttf" to FontWeight.Medium,
                    "fonts/PlusJakartaSans-Regular.ttf" to FontWeight.SemiBold,
                    "fonts/PlusJakartaSans-Regular.ttf" to FontWeight.Bold
                )
            }
            lower.contains("jetbrains") || lower.contains("jet-brains") -> {
                loadAssetFontFamily(
                    context,
                    "fonts/JetBrainsMono-Regular.ttf" to FontWeight.Normal,
                    "fonts/JetBrainsMono-Regular.ttf" to FontWeight.Medium,
                    "fonts/JetBrainsMono-Regular.ttf" to FontWeight.SemiBold,
                    "fonts/JetBrainsMono-Regular.ttf" to FontWeight.Bold
                )
            }
            lower.contains("misans") || lower.contains("mi sans") || lower.contains("mi-sans") -> {
                loadAssetFontFamily(
                    context,
                    "fonts/MiSans-Regular.ttf" to FontWeight.Normal,
                    "fonts/MiSans-Semibold.ttf" to FontWeight.Medium,
                    "fonts/MiSans-Semibold.ttf" to FontWeight.SemiBold,
                    "fonts/MiSans-Bold.ttf" to FontWeight.Bold
                )
            }
            lower == "roboto" || lower == "roboto-regular" || lower.startsWith("roboto") -> {
                loadAssetFontFamily(
                    context,
                    "fonts/Roboto-Regular.ttf" to FontWeight.Normal,
                    "fonts/Roboto-Medium.ttf" to FontWeight.Medium,
                    "fonts/Roboto-Medium.ttf" to FontWeight.SemiBold,
                    "fonts/Roboto-Bold.ttf" to FontWeight.Bold
                )
            }
            else -> loadCustomFontFamily(context, raw)
        }

        cache[cacheKey] = resolved
        return resolved
    }

    private fun loadAssetFontFamily(
        context: Context,
        vararg entries: Pair<String, FontWeight>
    ): FontFamily {
        return runCatching {
            val fonts = entries.map { (assetPath, weight) ->
                Font(file = bundledFile(context, assetPath), weight = weight)
            }
            FontFamily(fonts)
        }.getOrDefault(FontFamily.Default)
    }

    private fun loadVariableAssetFontFamily(
        context: Context,
        assetPath: String,
        axisWeights: Map<FontWeight, FontWeight> = emptyMap()
    ): FontFamily {
        return runCatching {
            val weights = listOf(
                FontWeight.Normal,
                FontWeight.Medium,
                FontWeight.SemiBold,
                FontWeight.Bold,
                FontWeight.ExtraBold
            )
            val fonts = weights.map { weight ->
                Font(
                    file = bundledFile(context, assetPath),
                    weight = weight,
                    variationSettings = FontVariation.Settings(
                        FontVariation.weight((axisWeights[weight] ?: weight).weight)
                    )
                )
            }
            FontFamily(fonts)
        }.getOrDefault(FontFamily.Default)
    }

    private fun loadCustomFontFamily(context: Context, pathOrUri: String): FontFamily {
        if (pathOrUri.isBlank()) return FontFamily.Default
        return runCatching {
            val filePath = when {
                pathOrUri.startsWith("file://") -> Uri.parse(pathOrUri).path
                else -> pathOrUri
            }
            val file = filePath?.let(::File)
            if (file != null && file.exists() && file.canRead()) {
                val nativeTypeface = if (Build.VERSION.SDK_INT >= 29) {
                    val family = NativeFontFamily.Builder(NativeFont.Builder(file).build()).build()
                    Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif").build()
                } else {
                    Typeface.Builder(file).build() ?: return FontFamily.Default
                }
                FontFamily(ComposeTypeface(nativeTypeface))
            } else {
                // Also try asset path fallback if someone passed a bundled font file name
                val assetCandidate = if (pathOrUri.startsWith("fonts/")) pathOrUri else "fonts/$pathOrUri"
                FontFamily(Font(file = bundledFile(context, assetCandidate)))
            }
        }.getOrDefault(FontFamily.Default)
    }
}

@Composable
fun rememberFlowFontFamily(
    fontFamilyKey: String,
    customFontUri: String? = null
): FontFamily {
    val context = LocalContext.current
    return remember(fontFamilyKey, customFontUri) {
        FontRegistry.resolveFontFamily(context, fontFamilyKey, customFontUri)
    }
}

internal const val MaxDisplayFontScalePercent = 170

fun buildFlowTypography(
    fontFamily: FontFamily,
    fontScale: Float,
    isAppearancePage: Boolean = false
): Typography {
    val scale = if (isAppearancePage) 1.0f else fontScale.coerceIn(0.75f, MaxDisplayFontScalePercent / 100f)
    fun s(value: Float): TextUnit = (value * scale).sp

    return Typography(
        displayLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = s(34f),
            lineHeight = s(40f),
            letterSpacing = (-0.6).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(28f),
            lineHeight = s(34f),
            letterSpacing = (-0.4).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(22f),
            lineHeight = s(28f),
            letterSpacing = (-0.3).sp
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = s(26f),
            letterSpacing = (-0.2).sp
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(16f),
            lineHeight = s(22f),
            letterSpacing = (-0.15).sp
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(15f),
            lineHeight = s(20f)
        ),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(15f),
            lineHeight = s(22f)
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(14f),
            lineHeight = s(20f)
        ),
        bodySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(13f),
            lineHeight = s(18f)
        ),
        labelLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(14f),
            lineHeight = s(18f)
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(12f),
            lineHeight = s(16f)
        ),
        labelSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(10.5f),
            lineHeight = s(14f)
        )
    )
}

@Composable
fun TextUnit.scaled(): TextUnit {
    val cfg = LocalTypographyConfig.current
    val size = if (this.isSp) (this.value * cfg.effectiveScale).sp else this
    return LocalDensity.current.retainTextSize(size)
}

@Composable
fun scaledSp(baseSp: Float): TextUnit {
    val cfg = LocalTypographyConfig.current
    return LocalDensity.current.retainTextSize((baseSp * cfg.effectiveScale).sp)
}
