package com.flowmessage.ui.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal enum class PaneUse { Messaging, Settings, Notes, Onboarding, Single }

internal data class WindowFold(
    val bounds: IntRect,
    val vertical: Boolean,
    val separating: Boolean = true,
    val occluding: Boolean = false,
    val halfOpen: Boolean = false
)

internal enum class AdaptiveWidth { Compact, Medium, Expanded, Large, ExtraLarge }
internal enum class AdaptiveHeight { Compact, Medium, Expanded }

internal data class PanePlacement(
    val detail: IntRect,
    val master: IntRect? = null,
    val divider: IntRect? = null
)

internal data class AdaptiveWindow(
    val size: IntSize,
    val safeArea: IntRect,
    val density: Float,
    val fontScale: Float,
    val rtl: Boolean,
    val folds: List<WindowFold>
) {
    val widthClass = when {
        safeArea.width / density >= 1600 -> AdaptiveWidth.ExtraLarge
        safeArea.width / density >= 1200 -> AdaptiveWidth.Large
        safeArea.width / density >= 840 -> AdaptiveWidth.Expanded
        safeArea.width / density >= 600 -> AdaptiveWidth.Medium
        else -> AdaptiveWidth.Compact
    }
    val heightClass = when {
        safeArea.height / density >= 900 -> AdaptiveHeight.Expanded
        safeArea.height / density >= 480 -> AdaptiveHeight.Medium
        else -> AdaptiveHeight.Compact
    }

    fun placement(use: PaneUse): PanePlacement {
        val full = IntRect(0, 0, size.width, size.height)
        if (safeArea.width <= 0 || safeArea.height <= 0) return PanePlacement(full)

        var regions = listOf(full)
        for ((fold, vertical) in folds.filter { it.separating || it.occluding }) {
            regions = regions.flatMap { region ->
                if (vertical && fold.left >= region.left && fold.right <= region.right &&
                    fold.bottom > region.top && fold.top < region.bottom
                ) {
                    listOf(region.copy(right = fold.left), region.copy(left = fold.right)).filter { it.width > 0 }
                } else if (!vertical && fold.top >= region.top && fold.bottom <= region.bottom &&
                    fold.right > region.left && fold.left < region.right
                ) {
                    listOf(region.copy(bottom = fold.top), region.copy(top = fold.bottom)).filter { it.height > 0 }
                } else {
                    listOf(region)
                }
            }
        }

        fun usableWidth(region: IntRect) = region.intersect(safeArea).width
        fun usableHeight(region: IntRect) = region.intersect(safeArea).height
        val largest = regions.maxByOrNull { usableWidth(it).coerceAtLeast(0).toLong() * usableHeight(it).coerceAtLeast(0) }
            ?: return PanePlacement(full)
        val minMaster = ((when (use) {
            PaneUse.Settings -> 280
            PaneUse.Onboarding -> 320
            else -> 264
        }) * fontScale.coerceAtLeast(1f)).px()
        val minDetail = ((if (use == PaneUse.Settings) 360 else 344) * fontScale.coerceAtLeast(1f)).px()
        val minHeight = 320.px()
        if (use != PaneUse.Single && widthClass != AdaptiveWidth.Compact) {
            if (regions.size > 1) {
                val ordered = regions.sortedBy { if (rtl) -it.right else it.left }
                val pairs = ordered.flatMapIndexed { index, master ->
                    ordered.drop(index + 1).map { master to it }
                }
                val pair = pairs.filter { (master, detail) ->
                    (if (rtl) detail.right <= master.left else master.right <= detail.left) &&
                        master.top == detail.top && master.bottom == detail.bottom &&
                        usableHeight(master) >= minHeight && usableWidth(master) >= minMaster &&
                        usableWidth(detail) >= minDetail
                }.maxByOrNull { (master, detail) -> usableWidth(master) + usableWidth(detail) }
                if (pair != null) return PanePlacement(pair.second, pair.first)
            } else if (safeArea.height >= minHeight) {
                val divider = 1.px().coerceAtLeast(1)
                val allowance = safeArea.width - divider - minDetail
                if (allowance >= minMaster) {
                    val desired = when {
                        use == PaneUse.Settings -> 340
                        use == PaneUse.Onboarding -> 420
                        widthClass == AdaptiveWidth.ExtraLarge -> 420
                        widthClass == AdaptiveWidth.Large -> 380
                        widthClass == AdaptiveWidth.Expanded -> 328
                        else -> 280
                    }.px().coerceIn(minMaster, allowance)
                    val start = if (rtl) safeArea.right - desired - divider else safeArea.left + desired
                    val left = full.copy(right = start)
                    val right = full.copy(left = start + divider)
                    return PanePlacement(
                        detail = if (rtl) left else right,
                        master = if (rtl) right else left,
                        divider = full.copy(left = start, right = start + divider)
                    )
                }
            }
        }
        val tabletop = folds.firstOrNull { !it.vertical && it.halfOpen && it.separating }
        val upper = tabletop?.let { feature ->
            regions.filter { it.bottom <= feature.bounds.top && usableHeight(it) >= minHeight }
                .maxByOrNull { usableWidth(it) }
        }
        return PanePlacement(upper ?: largest)
    }

    private fun Number.px(): Int = kotlin.math.ceil(toFloat() * density).toInt()
}

@Composable
internal fun rememberAdaptiveWindow(): AdaptiveWindow {
    val activity = LocalActivity.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val size = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safe = IntRect(
        insets.getLeft(density, direction), insets.getTop(density),
        size.width - insets.getRight(density, direction), size.height - insets.getBottom(density)
    )
    val layout = remember(activity) {
        activity?.let { WindowInfoTracker.getOrCreate(it).windowLayoutInfo(it).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>().map { feature ->
                val bounds = feature.bounds
                WindowFold(
                    bounds = IntRect(bounds.left, bounds.top, bounds.right, bounds.bottom),
                    vertical = feature.orientation == FoldingFeature.Orientation.VERTICAL,
                    separating = feature.isSeparating,
                    occluding = feature.occlusionType == FoldingFeature.OcclusionType.FULL,
                    halfOpen = feature.state == FoldingFeature.State.HALF_OPENED
                )
            }
        } } ?: flowOf(emptyList())
    }
    val folds by layout.collectAsStateWithLifecycle(emptyList())
    return remember(size, safe, density, direction, folds) {
        AdaptiveWindow(size, safe, density.density, density.fontScale, direction == LayoutDirection.Rtl, folds)
    }
}

internal val LocalAdaptivePaneWidth = staticCompositionLocalOf { 0.dp }
internal val LocalAdaptivePaneBounds = staticCompositionLocalOf<IntRect?> { null }

private const val TwoPaneLayoutScale = 0.88f

private class PaneDensity(val displayDensity: Density) : Density {
    override val density = displayDensity.density * TwoPaneLayoutScale
    // Compose text can snapshot the two density properties before measuring.
    override val fontScale = displayDensity.fontScale / TwoPaneLayoutScale
}

internal fun Density.retainTextSize(size: TextUnit): TextUnit {
    if (this !is PaneDensity || !size.isSp) return size
    val displayPixels = with(displayDensity) { size.toPx() }
    return displayPixels.toSp()
}

internal fun Density.retainLayoutSize(size: Dp): Dp =
    if (this is PaneDensity) size / TwoPaneLayoutScale else size

internal fun Density.withoutFontScaling(): Density = if (this is PaneDensity) {
    PaneDensity(Density(displayDensity.density, fontScale = 1f))
} else {
    Density(density, fontScale = 1f)
}

internal fun IntRect?.localAnchor(anchor: Rect?): Rect? =
    if (this == null) anchor else anchor?.translate(-left.toFloat(), -top.toFloat())

private fun Modifier.fitPane(region: IntRect, window: IntSize): Modifier = clipToBounds()
    .consumeWindowInsets(WindowInsets(region.left, region.top, window.width - region.right, window.height - region.bottom))

@Composable
internal fun AdaptivePanes(
    window: AdaptiveWindow,
    placement: PanePlacement,
    modifier: Modifier,
    master: @Composable () -> Unit,
    detail: @Composable () -> Unit
) {
    val masterRegion = placement.master
    val clippedDetail = masterRegion != null || placement.detail.size != window.size
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val minimumInteractiveSize = LocalMinimumInteractiveComponentSize.current
    val scalePaneLayout = masterRegion != null && density !is PaneDensity
    val paneDensity = remember(density, scalePaneLayout) {
        if (scalePaneLayout) PaneDensity(density) else density
    }
    val paneViewConfiguration = remember(viewConfiguration, scalePaneLayout) {
        if (!scalePaneLayout) viewConfiguration else object : ViewConfiguration by viewConfiguration {
            override val minimumTouchTargetSize = with(viewConfiguration.minimumTouchTargetSize) {
                DpSize(width / TwoPaneLayoutScale, height / TwoPaneLayoutScale)
            }
        }
    }
    Layout(
        modifier = modifier,
        content = {
            CompositionLocalProvider(
                LocalDensity provides paneDensity,
                LocalViewConfiguration provides paneViewConfiguration,
                LocalMinimumInteractiveComponentSize provides
                    if (scalePaneLayout) minimumInteractiveSize / TwoPaneLayoutScale else minimumInteractiveSize
            ) {
                Box(if (masterRegion != null) Modifier.fitPane(masterRegion, window.size) else Modifier) {
                    if (masterRegion != null) {
                        CompositionLocalProvider(
                            LocalAdaptivePaneWidth provides with(density) { masterRegion.width.toDp() },
                            LocalAdaptivePaneBounds provides masterRegion
                        ) {
                            master()
                        }
                    }
                }
                Box(if (clippedDetail) Modifier.fitPane(placement.detail, window.size) else Modifier) {
                    CompositionLocalProvider(
                        LocalAdaptivePaneWidth provides with(density) {
                            if (clippedDetail || window.safeArea.width >= 600.dp.roundToPx()) placement.detail.width.toDp() else 0.dp
                        },
                        LocalAdaptivePaneBounds provides placement.detail.takeIf { clippedDetail }
                    ) {
                        detail()
                    }
                }
            }
            Box(Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
        }
    ) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val regions = listOf(masterRegion, placement.detail, placement.divider)
        val placeables = children.mapIndexed { index, child ->
            val region = regions[index] ?: return@mapIndexed null
            val paneWidth = if (region.right == window.size.width) width - region.left else region.width
            val paneHeight = if (region.bottom == window.size.height) height - region.top else region.height
            child.measure(Constraints.fixed(paneWidth.coerceIn(0, width), paneHeight.coerceIn(0, height)))
        }
        layout(width, height) {
            placeables.forEachIndexed { index, child ->
                if (child != null) child.place(regions[index]!!.left, regions[index]!!.top)
            }
        }
    }
}

@Composable
internal fun EmptyDetail(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
