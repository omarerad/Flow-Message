package com.flowmessage.ui.screens.onboarding

import androidx.compose.ui.platform.LocalResources

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.BitmapImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.flowmessage.R
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.widget.WidgetConfig
import com.flowmessage.widget.WidgetDesign
import com.flowmessage.widget.WidgetExtent
import com.flowmessage.widget.WidgetKind
import com.flowmessage.widget.WidgetPreview
import com.flowmessage.widget.designHeight
import com.flowmessage.widget.designWidth
import com.flowmessage.widget.widgetExample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

private val themeSamples = listOf("lavender", "solid-light", "solid-dark", "blurred", "frosted", "retro", "dot-matrix", "monochrome")
private const val ThemePreviewWidthFraction = .47f
// Equivalent to the prototype's 1 - (1 - progress)^3.
private val CarouselEaseOut = CubicBezierEasing(1f / 3f, 1f, 2f / 3f, 1f)
private val widgetSamples = listOf(
    WidgetKind.INBOX to WidgetDesign.SOLID,
    WidgetKind.CONVERSATION to WidgetDesign.BLUR,
    WidgetKind.SLIDING to WidgetDesign.FROSTED
)

@Composable internal fun rememberThemePager() = rememberLoopingPager(themeSamples.size)
@Composable internal fun rememberWidgetPager() = rememberLoopingPager(widgetSamples.size)

@Composable
private fun rememberLoopingPager(count: Int): PagerState =
    rememberPagerState(initialPage = Int.MAX_VALUE / 2 / count * count) { Int.MAX_VALUE }

@Composable
internal fun OnboardingThemeCarousel(
    state: PagerState,
    dark: Boolean,
    active: Boolean,
    waves: OnboardingWaveMotion,
    sideInset: Dp,
    previews: List<ImageBitmap?>?
) {
    val bezel = if (dark) Color(0xFF484E64) else Color(0xFF242836)
    OnboardingCarousel(
        state, active && previews != null, ThemePreviewWidthFraction, 20f / 9f, .80f, 12f, sideInset,
        Modifier.behindOnboardingWaves(waves).onboardingEntrance(2, ready = previews != null)
    ) { page, width ->
        val number = page % themeSamples.size
        val shape = RoundedCornerShape(width * .094f)
        val edge = width * .012f
        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(9f / 20f).clip(shape)
                .background(bezel).border(edge, bezel, shape).padding(edge)
        ) {
            previews?.get(number)?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = stringResource(R.string.onboarding_theme_preview, number + 1, themeSamples.size),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true)
                        .height(maxHeight * 1.026f)
                )
            }
        }
    }
}

@Composable
internal fun rememberThemePreviews(): List<ImageBitmap?>? {
    val context = LocalContext.current
    val widthPx = with(LocalDensity.current) { (460.dp * ThemePreviewWidthFraction).roundToPx() }.coerceIn(1, 540)
    val previews by produceState<List<ImageBitmap?>?>(null, context, widthPx) {
        value = themeSamples.map { sample ->
            val request = ImageRequest.Builder(context)
                .data("file:///android_asset/onboarding/theme-$sample.webp")
                .size(widthPx, (widthPx * 20f / 9f).roundToInt())
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult
            (result?.image as? BitmapImage)?.bitmap?.asImageBitmap()
        }
    }
    return previews
}

@Composable
internal fun OnboardingWidgetCarousel(state: PagerState, dark: Boolean, active: Boolean, sideInset: Dp) {
    OnboardingCarousel(state, active, .62f, .88f, .85f, 18f, sideInset, Modifier.onboardingEntrance(2)) { page, width ->
        val (kind, style) = widgetSamples[page % widgetSamples.size]
        val height = width * (kind.designHeight.toFloat() / kind.designWidth)
        val name = stringResource(kind.titleRes)
        val resources = LocalResources.current
        val content = remember(kind, resources.configuration.locales) { widgetExample(kind, resources) }
        val config = remember(kind, style, dark) {
            WidgetConfig(design = style, dark = dark, max = if (kind == WidgetKind.INBOX) 3 else 2)
        }
        Box(Modifier.fillMaxWidth().height(height).semantics { contentDescription = name }) {
            WidgetPreview(kind, config, content, WidgetExtent(width.value.roundToInt(), height.value.roundToInt()))
        }
    }
}

@Composable
private fun OnboardingCarousel(
    state: PagerState,
    active: Boolean,
    widthFraction: Float,
    heightRatio: Float,
    adjacentScale: Float,
    spacing: Float,
    sideInset: Dp,
    modifier: Modifier = Modifier,
    preview: @Composable (Int, Dp) -> Unit
) {
    val motion = LocalMotionConfig.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val transition = motion.spatial(tween<Float>(250, easing = CarouselEaseOut))
    val pageScale = if (motion.allowsMovement) adjacentScale else 1f
    LaunchedEffect(state, lifecycle, active, motion) {
        if (!active || !motion.allowsMovement) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (state.currentPage < state.pageCount - 1) {
                snapshotFlow { state.isScrollInProgress }.first { !it }
                val interrupted = withTimeoutOrNull(3_000) { snapshotFlow { state.isScrollInProgress }.first { it } }
                if (interrupted == null) state.animateScrollToPage(state.currentPage + 1, animationSpec = transition)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val insets = sideInset.roundToPx()
        val width = constraints.maxWidth + insets * 2
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-insets, 0) }
    }.then(modifier)) {
        val width = maxWidth * widthFraction
        HorizontalPager(
            state = state,
            modifier = Modifier.fillMaxWidth().height(width * heightRatio),
            contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
            pageSize = PageSize.Fixed(width),
            pageSpacing = width * ((pageScale - 1f) / 2f + spacing / 240f),
            beyondViewportPageCount = 2,
            userScrollEnabled = active,
            flingBehavior = PagerDefaults.flingBehavior(state, snapAnimationSpec = transition),
            verticalAlignment = Alignment.CenterVertically
        ) { page ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val distance = abs((state.currentPage - page) + state.currentPageOffsetFraction)
                val adjacentDistance = distance.coerceAtMost(1f)
                scaleX = 1f - (1f - pageScale) * adjacentDistance
                scaleY = scaleX
                if (motion.allowsEffects) {
                    alpha = (1f - .28f * adjacentDistance) * ((1.5f - distance) * 2f).coerceIn(0f, 1f)
                }
            }.clickable(enabled = active && page != state.currentPage, indication = null, interactionSource = null) {
                scope.launch { state.animateScrollToPage(page, animationSpec = transition) }
            }, contentAlignment = Alignment.Center) { preview(page, width) }
        }
    }
}
