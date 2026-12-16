package com.flowmessage.ui.screens.onboarding

import android.app.Activity
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Box
import com.flowmessage.ui.navigation.AdaptivePanes
import com.flowmessage.ui.navigation.PaneUse
import com.flowmessage.ui.navigation.rememberAdaptiveWindow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.flowmessage.R
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.SystemNavigator
import com.flowmessage.ui.theme.FontRegistry
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MotionConfig
import com.flowmessage.ui.theme.MotionEasings

// The Expressive web preset runs its 500 ms animations at 0.75× speed.
private const val OnboardingPageExitMillis = 213
private const val OnboardingPageEnterMillis = 453
private const val OnboardingContentEnterMillis = 667
private const val OnboardingContentStaggerMillis = 133
private val OnboardingEaseOut = CubicBezierEasing(.23f, 1f, .32f, 1f)
private val LocalOnboardingEntranceDelay = compositionLocalOf { 0 }

@Composable
internal fun OnboardingScreen(
    activity: Activity,
    progress: OnboardingProgress,
    smsRepository: SmsRepository,
    navigator: SystemNavigator,
    onFinish: (appearance: Boolean?, skipped: Boolean) -> Unit
) {
    var page by remember { mutableStateOf(OnboardingPage.WELCOME) }
    var appearance by remember { mutableStateOf(progress.darkAppearance) }
    val dark = appearance == true
    val welcome = page == OnboardingPage.WELCOME
    val complete = page == OnboardingPage.COMPLETE
    val motion = LocalMotionConfig.current
    val colors = if (dark) DarkOnboardingColors else LightOnboardingColors
    val ink by animateColorAsState(colors.ink, motion.effects(320), label = "onboarding ink")
    val font = remember(activity) { FontRegistry.resolveFontFamily(activity, "Lexend") }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val (granted, requestPermission) = rememberOnboardingPermissions(activity, smsRepository, navigator) {
        page = OnboardingPage.WELCOME
    }
    val messagingReady = OnboardingPermission.SMS in granted && OnboardingPermission.READ_SMS in granted
    val waves = rememberOnboardingWaveMotion(welcome, dark)
    val themes = rememberThemePager()
    val themePreviews = rememberThemePreviews()
    val widgets = rememberWidgetPager()

    val controller = remember(activity) { WindowCompat.getInsetsController(activity.window, activity.window.decorView) }
    DisposableEffect(controller) {
        val previousStatus = controller.isAppearanceLightStatusBars
        val previousNavigation = controller.isAppearanceLightNavigationBars
        onDispose {
            controller.isAppearanceLightStatusBars = previousStatus
            controller.isAppearanceLightNavigationBars = previousNavigation
        }
    }
    LaunchedEffect(welcome, dark) {
        controller.isAppearanceLightStatusBars = !welcome && !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    fun goTo(next: OnboardingPage) {
        val destination = if (next > OnboardingPage.MESSAGING &&
            (!NotificationHelper.isDefaultSmsApp(activity) || !hasRuntimePermission(activity, Manifest.permission.READ_SMS))
        ) OnboardingPage.MESSAGING else next
        page = destination
    }
    LaunchedEffect(page, messagingReady) {
        if (page > OnboardingPage.MESSAGING && !messagingReady) goTo(OnboardingPage.MESSAGING)
    }

    fun goBack() {
        OnboardingPage.entries.getOrNull(page.ordinal - 1)?.let(::goTo)
    }
    BackHandler(enabled = !welcome) { goBack() }

    Box(Modifier.fillMaxSize()) {
        OnboardingLandscape(waves)
        val window = rememberAdaptiveWindow()
        val hasPreview = page == OnboardingPage.PERSONALIZATION ||
            page == OnboardingPage.PRIVACY || page == OnboardingPage.WIDGETS
        val placement = window.placement(if (hasPreview) PaneUse.Onboarding else PaneUse.Single)
        val inlinePreview = placement.master == null
        AdaptivePanes(window, placement.copy(divider = null), Modifier.fillMaxSize(), master = {
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
                    OnboardingPreview(page, colors, dark, true, font, waves, themes, widgets, 8.dp, themePreviews)
                }
            }
        }) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val screenHeight = maxHeight
                val designWidth = maxWidth.coerceAtMost(460.dp)
                val pageTravel = with(LocalDensity.current) { (designWidth * (24f / 393)).roundToPx() } * direction
                val sideInset = designWidth * .074f
                val systemInsets = WindowInsets.safeDrawing.asPaddingValues()
                val safeTop = systemInsets.calculateTopPadding()
                val safeBottom = systemInsets.calculateBottomPadding()
                val chromeTop = ((screenHeight - safeTop - safeBottom) * .027f).coerceIn(4.dp, 22.dp)
                val pageStart = safeTop + chromeTop + 48.dp
                val indicatorBottom = (screenHeight * .058f).coerceAtLeast(safeBottom)
                val actionClearance = if (welcome || complete) safeBottom else indicatorBottom + designWidth * .024f + 8.dp
                val actionBottom = (screenHeight * .1095f).coerceAtLeast(actionClearance)
                val actionHeight = (designWidth * if (welcome || complete) .146f else .124f).coerceAtLeast(48.dp)
                Column(
                    Modifier.safeDrawingPadding().widthIn(max = designWidth).fillMaxSize()
                        .padding(top = chromeTop, bottom = actionBottom - safeBottom + actionHeight)
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = sideInset),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (!welcome) {
                            IconButton(onClick = ::goBack) {
                                Icon(painterResource(R.drawable.hi_arrow_left01), stringResource(R.string.onboarding_back), tint = ink)
                            }
                            IconButton(onClick = {
                                appearance = !dark
                                progress.selectAppearance(!dark)
                            }) {
                                Icon(
                                    painterResource(if (dark) R.drawable.hi_sun01 else R.drawable.hi_moon02),
                                    stringResource(if (dark) R.string.onboarding_light_mode else R.string.onboarding_dark_mode),
                                    tint = ink, modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = {
                            val travel = if (targetState > initialState) pageTravel else -pageTravel
                            motion.onboardingPageTransition(travel).using(null)
                        },
                        label = "onboarding page"
                    ) { shown ->
                        val entering = remember { transition.currentState == EnterExitState.PreEnter }
                        val entranceDelay = if (entering && motion.allowsMovement) OnboardingPageExitMillis else 0
                        CompositionLocalProvider(LocalOnboardingEntranceDelay provides entranceDelay) {
                            OnboardingContent(shown, shown == page, screenHeight, designWidth, pageStart, sideInset,
                                ink, colors, dark, font, granted, waves, themes, widgets, inlinePreview, themePreviews) { permission ->
                                if (shown == page) requestPermission(permission)
                            }
                        }
                    }

                }
                Box(Modifier.align(Alignment.BottomCenter).width(designWidth)
                    .padding(start = sideInset, end = sideInset, bottom = actionBottom)) {
                    when {
                        welcome -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            OnboardingButton(stringResource(R.string.onboarding_get_started), font, ink, colors, designWidth,
                                modifier = Modifier.onboardingEntrance(2), welcome = true,
                                onClick = { goTo(OnboardingPage.PERSONALIZATION) })
                        }
                        complete -> OnboardingButton(stringResource(R.string.onboarding_finish), font, Color.White,
                            colors, designWidth, modifier = Modifier.fillMaxWidth(), onClick = {
                                if (NotificationHelper.isDefaultSmsApp(activity) &&
                                    hasRuntimePermission(activity, Manifest.permission.READ_SMS)
                                ) onFinish(appearance, false) else goTo(OnboardingPage.MESSAGING)
                            })
                        else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            OnboardingButton(stringResource(R.string.onboarding_skip), font, ink, colors, designWidth,
                                arrow = false, compact = true, onClick = { onFinish(appearance, true) })
                            OnboardingButton(stringResource(R.string.onboarding_next), font, Color.White, colors, designWidth, compact = true,
                                enabled = page != OnboardingPage.MESSAGING || messagingReady,
                                onClick = { OnboardingPage.entries.getOrNull(page.ordinal + 1)?.let(::goTo) })
                        }
                    }
                }
                if (!welcome && !complete) {
                    val count = OnboardingPage.COMPLETE.ordinal - 1
                    val stepDescription = stringResource(R.string.onboarding_step, page.ordinal, count)
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = indicatorBottom)
                            .semantics { contentDescription = stepDescription },
                        horizontalArrangement = Arrangement.spacedBy(designWidth * .008f)
                    ) {
                        for (step in 1..count) {
                            val active = step == page.ordinal
                            val scale by animateFloatAsState(if (active) 1f else .43f,
                                motion.effects(240), label = "progress pill")
                            Box(Modifier.width(designWidth * .056f).height(designWidth * .024f)
                                .drawBehind {
                                    val width = (size.width * scale).coerceAtLeast(size.height)
                                    drawRoundRect(
                                        color = ink.copy(alpha = .28f + .72f * (scale - .43f) / .57f),
                                        topLeft = Offset((size.width - width) / 2f, 0f),
                                        size = Size(width, size.height),
                                        cornerRadius = CornerRadius(size.height / 2f)
                                    )
                                })
                        }
                    }
                }
            }
        }
    }
}

private fun MotionConfig.onboardingPageTransition(travel: Int) = when {
    !allowsEffects -> EnterTransition.None togetherWith ExitTransition.None
    !allowsMovement -> fadeIn(fastEffects()) togetherWith fadeOut(fastEffects())
    else -> {
        val enter = fadeIn(tween(OnboardingPageEnterMillis, OnboardingPageExitMillis, OnboardingEaseOut)) +
            slideInHorizontally(tween(OnboardingPageEnterMillis, OnboardingPageExitMillis, OnboardingEaseOut)) { travel }
        val exit = fadeOut(tween(OnboardingPageExitMillis, easing = OnboardingEaseOut)) +
            slideOutHorizontally(tween(OnboardingPageExitMillis, easing = OnboardingEaseOut)) { -travel }
        enter togetherWith exit
    }
}

@Composable
private fun OnboardingContent(
    page: OnboardingPage,
    active: Boolean,
    screenHeight: Dp,
    designWidth: Dp,
    pageStart: Dp,
    sideInset: Dp,
    ink: Color,
    colors: OnboardingColors,
    dark: Boolean,
    font: FontFamily,
    granted: Set<OnboardingPermission>,
    waves: OnboardingWaveMotion,
    themes: PagerState,
    widgets: PagerState,
    inlinePreview: Boolean,
    themePreviews: List<ImageBitmap?>?,
    requestPermission: (OnboardingPermission) -> Unit
) {
    val (title, description) = when (page) {
        OnboardingPage.WELCOME -> R.string.onboarding_welcome_title to R.string.onboarding_welcome_description
        OnboardingPage.PERSONALIZATION -> R.string.onboarding_personalization_title to R.string.onboarding_personalization_description
        OnboardingPage.PLAN_AHEAD -> R.string.onboarding_plan_title to R.string.onboarding_plan_description
        OnboardingPage.PRIVACY -> R.string.onboarding_privacy_title to R.string.onboarding_privacy_description
        OnboardingPage.WIDGETS -> R.string.onboarding_widgets_title to R.string.onboarding_widgets_description
        OnboardingPage.MESSAGING -> R.string.onboarding_messaging_title to R.string.onboarding_messaging_description
        OnboardingPage.NOTIFICATIONS -> R.string.onboarding_connected_title to R.string.onboarding_connected_description
        OnboardingPage.COMPLETE -> R.string.onboarding_ready_title to R.string.onboarding_ready_description
    }
    val welcome = page == OnboardingPage.WELCOME
    val topFraction = when (page) {
        OnboardingPage.WELCOME -> .32f
        OnboardingPage.PERSONALIZATION -> .167f
        OnboardingPage.PLAN_AHEAD, OnboardingPage.PRIVACY, OnboardingPage.MESSAGING, OnboardingPage.NOTIFICATIONS -> .171f
        OnboardingPage.COMPLETE -> .178f
        else -> .195f
    }
    val compact = screenHeight < 650.dp
    val headingSize = designWidth.value * if (welcome) .108f else .10f
    val descriptionSize = designWidth.value * .048f
    val descriptionGap = if (welcome) .057f else .035f
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = sideInset)
            .padding(top = (screenHeight * topFraction - pageStart - designWidth * .014f).coerceAtLeast(0.dp), bottom = 10.dp),
        horizontalAlignment = if (welcome) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Text(stringResource(title), Modifier.onboardingEntrance(0).semantics { heading() },
            color = if (welcome) Color.White else ink, fontFamily = font, fontWeight = FontWeight(660),
            fontSize = headingSize.sp, lineHeight = (headingSize * 1.015f).sp,
            letterSpacing = (designWidth.value * -.0049f).sp,
            textAlign = if (welcome) TextAlign.Center else TextAlign.Start)
        Spacer(Modifier.height(designWidth * descriptionGap))
        Text(stringResource(description), modifier = Modifier.onboardingEntrance(1),
            color = if (welcome) colors.welcomeCaption.copy(alpha = .86f) else ink.copy(alpha = .78f),
            fontFamily = font, fontWeight = FontWeight(350), fontSize = descriptionSize.sp, lineHeight = (descriptionSize * 1.68f).sp,
            letterSpacing = (designWidth.value * -.0018f).sp, textAlign = if (welcome) TextAlign.Center else TextAlign.Start)

        val permissions = when (page) {
            OnboardingPage.MESSAGING -> listOf(OnboardingPermission.SMS, OnboardingPermission.READ_SMS)
            OnboardingPage.NOTIFICATIONS -> listOf(
                OnboardingPermission.NOTIFICATIONS,
                OnboardingPermission.CONTACTS,
                OnboardingPermission.BACKGROUND
            )
            else -> emptyList()
        }
        if (permissions.isNotEmpty()) {
            Spacer(Modifier.height(if (compact) 16.dp else 22.dp))
            Column {
                permissions.forEachIndexed { index, permission ->
                    Column(Modifier.onboardingEntrance(2, extraDelayMillis = index * 60, travel = 13.dp)) {
                        if (index > 0) HorizontalDivider(color = ink.copy(alpha = .10f))
                        val available = permission != OnboardingPermission.READ_SMS || OnboardingPermission.SMS in granted
                        OnboardingPermissionRow(permission, permission in granted, available, colors, ink, font) {
                            requestPermission(permission)
                        }
                    }
                }
            }
        }
        if (page == OnboardingPage.PERSONALIZATION) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.onboardingEntrance(2), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                OnboardingStat(5, false, stringResource(R.string.onboarding_styles_short), colors, font)
                OnboardingStat(60, true, stringResource(R.string.onboarding_themes_short), colors, font)
            }
            if (inlinePreview) Spacer(Modifier.height(if (compact) 66.dp else 78.dp))
        }
        if (inlinePreview) {
            when (page) {
                OnboardingPage.PLAN_AHEAD, OnboardingPage.PRIVACY ->
                    Spacer(Modifier.height(if (compact) 14.dp else 20.dp))
                OnboardingPage.WIDGETS -> Spacer(Modifier.height(28.dp))
                else -> Unit
            }
            OnboardingPreview(page, colors, dark, active, font, waves, themes, widgets, sideInset, themePreviews)
        }
        if (page == OnboardingPage.COMPLETE) {
            Spacer(Modifier.height(if (compact) 24.dp else 50.dp))
            OnboardingSeal(colors, Modifier.align(Alignment.CenterHorizontally).size(94.dp).onboardingEntrance(2))
        }
    }
}

@Composable
private fun OnboardingPreview(
    page: OnboardingPage,
    colors: OnboardingColors,
    dark: Boolean,
    active: Boolean,
    font: FontFamily,
    waves: OnboardingWaveMotion,
    themes: PagerState,
    widgets: PagerState,
    sideInset: Dp,
    themePreviews: List<ImageBitmap?>?
) {
    when (page) {
        OnboardingPage.PERSONALIZATION -> OnboardingThemeCarousel(themes, dark, active, waves, sideInset, themePreviews)
        OnboardingPage.PLAN_AHEAD, OnboardingPage.PRIVACY -> OnboardingFeature(page, colors, font)
        OnboardingPage.WIDGETS -> OnboardingWidgetCarousel(widgets, dark, active, sideInset)
        else -> Unit
    }
}

@Composable
private fun OnboardingStat(target: Int, plus: Boolean, label: String, colors: OnboardingColors, font: FontFamily) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(target.toString() + if (plus) "+" else "",
            Modifier.width(if (plus) 56.dp else 23.dp),
            color = colors.accent, fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text(label, color = colors.ink, fontFamily = font, fontSize = 15.sp)
    }
}

@Composable
private fun OnboardingPermissionRow(
    item: OnboardingPermission,
    granted: Boolean,
    available: Boolean,
    colors: OnboardingColors,
    ink: Color,
    font: FontFamily,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(granted, enabled = available && !granted, role = Role.Switch, onValueChange = { onClick() })
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(stringResource(item.title), color = ink, fontFamily = font,
                fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-.45).sp)
            item.description?.let {
                Text(stringResource(it), color = ink.copy(alpha = .72f), fontFamily = font,
                    fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Switch(checked = granted, enabled = available, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedThumbColor = colors.thumb, checkedTrackColor = colors.trackGranted,
                uncheckedThumbColor = colors.thumb, uncheckedTrackColor = colors.track, uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
private fun OnboardingButton(
    label: String,
    font: FontFamily,
    ink: Color,
    colors: OnboardingColors,
    designWidth: Dp,
    modifier: Modifier = Modifier,
    welcome: Boolean = false,
    arrow: Boolean = true,
    compact: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalMotionConfig.current
    val scale by animateFloatAsState(if (pressed) motion.pressScale(.97f) else 1f, motion.fastEffects(), label = "onboarding press")
    val primary = arrow && !welcome
    val arrowSize = designWidth * if (compact) .058f else .07f
    val button = if (primary) Modifier.background(Brush.verticalGradient(listOf(colors.button, colors.buttonShade))) else Modifier
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else .48f }
            .clip(CircleShape).then(button)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = (designWidth * if (compact) .124f else .146f).coerceAtLeast(48.dp))
            .widthIn(min = if (primary && compact) designWidth * .39f else 48.dp)
            .padding(horizontal = designWidth * if (welcome) .03f else .052f, vertical = if (welcome) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(designWidth * if (welcome) .075f else .069f, Alignment.CenterHorizontally)
    ) {
        Text(label, color = ink, fontFamily = font, fontWeight = if (welcome) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = (designWidth.value * if (welcome) .058f else if (compact) .047f else .053f).sp,
            letterSpacing = (designWidth.value * -.0019f).sp)
        if (arrow) {
            Box(Modifier.size(if (welcome) designWidth * .146f else arrowSize)
                .then(if (welcome) Modifier.background(colors.disc, CircleShape) else Modifier),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.hi_arrow_right02), null, tint = ink, modifier = Modifier.size(arrowSize))
            }
        }
    }
}

@Composable
internal fun Modifier.onboardingEntrance(
    index: Int,
    ready: Boolean = true,
    extraDelayMillis: Int = 0,
    travel: Dp = 24.dp
): Modifier {
    val motion = LocalMotionConfig.current
    val pageDelay = LocalOnboardingEntranceDelay.current
    val amount = remember { Animatable(if (!motion.allowsEffects && ready) 1f else 0f) }
    LaunchedEffect(motion, ready) {
        when {
            !ready -> amount.snapTo(0f)
            motion.allowsMovement -> amount.animateTo(1f, tween(
                OnboardingContentEnterMillis,
                pageDelay + index * OnboardingContentStaggerMillis + extraDelayMillis,
                OnboardingEaseOut
            ))
            motion.allowsEffects -> amount.animateTo(1f, motion.fastEffects())
            else -> amount.snapTo(1f)
        }
    }
    return graphicsLayer {
        alpha = amount.value
        translationY = if (motion.allowsMovement) (1f - amount.value) * travel.toPx() else 0f
    }
}
