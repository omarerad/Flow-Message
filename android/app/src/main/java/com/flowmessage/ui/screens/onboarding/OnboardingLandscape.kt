package com.flowmessage.ui.screens.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MotionEasings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class OnboardingColors(
    val ink: Color, val base: Color, val welcomeCaption: Color,
    val thumb: Color, val track: Color, val trackGranted: Color,
    val button: Color, val buttonShade: Color, val disc: Color,
    val accent: Color, val seal: Color, val check: Color
)

internal val LightOnboardingColors = OnboardingColors(
    ink = Color(0xFF112036), base = Color(0xFFF6F9FD), welcomeCaption = Color(0xFFF3F8FF),
    thumb = Color(0xFFFAFBFD), track = Color(0x3853739B), trackGranted = Color(0xFF2864C7),
    button = Color(0xFF2864C7), buttonShade = Color(0xFF1E4E9E), disc = Color(0xFFE3EDFC),
    accent = Color(0xFF2456A5), seal = Color(0xFFD6E6FB), check = Color(0xFF2456A5)
)

internal val DarkOnboardingColors = OnboardingColors(
    ink = Color(0xFFF2F7FF), base = Color(0xFF0D1728), welcomeCaption = Color(0xFFD6E7FF),
    thumb = Color(0xFFEEF5FF), track = Color(0x489DB5D3), trackGranted = Color(0xFF3D71D0),
    button = Color(0xFF3B6BCE), buttonShade = Color(0xFF2A51A5), disc = Color(0xFF243C60),
    accent = Color(0xFF93BBFA), seal = Color(0xFF25416B), check = Color(0xFFDBEAFF)
)

private data class Wave(
    val center: Float, val welcomeCenter: Float, val amplitude: Float, val welcomeAmplitude: Float,
    val phaseOffset: Float, val drift: Float,
    val light: Color, val dark: Color, val welcomeLight: Color, val welcomeDark: Color
)

private val onboardingWaves = listOf(
    Wave(596f, 451f, 24f, 33f, 0f, .9f,
        Color(0xFF8CB9FA), Color(0xFF294F8D), Color(0xFF7DA9D7), Color(0xFF345782)),
    Wave(644f, 515f, 21f, 27f, (PI / 2).toFloat(), -1f,
        Color(0xFFACC9F9), Color(0xFF1D3D70), Color(0xFFB5CBE7), Color(0xFF324968)),
    Wave(692f, 578f, 22f, 30f, PI.toFloat(), 1.1f,
        Color(0xFFD5E7FB), Color(0xFF284770), Color(0xFFE8EFF8), Color(0xFF243750))
)

internal class OnboardingWaveMotion(
    val welcomeMix: State<Float>,
    val darkMix: State<Float>,
    val phase: State<Float>
)

@Composable
internal fun rememberOnboardingWaveMotion(welcome: Boolean, dark: Boolean): OnboardingWaveMotion {
    val motion = LocalMotionConfig.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val welcomeMix = animateFloatAsState(
        targetValue = if (welcome) 1f else 0f,
        animationSpec = if (motion.allowsMovement) tween(500, easing = MotionEasings.EaseInOut) else motion.effects(500),
        label = "welcome waves"
    )
    val darkMix = animateFloatAsState(if (dark) 1f else 0f, motion.effects(380), label = "night waves")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycle, motion.allowsMovement) {
        if (!motion.allowsMovement) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previousFrame = withFrameNanos { it }
            while (true) {
                withFrameNanos { frame ->
                    val seconds = (frame - previousFrame).coerceAtMost(50_000_000L) / 1_000_000_000f
                    phase.floatValue += seconds * .14f
                    previousFrame = frame
                }
            }
        }
    }
    return remember(welcomeMix, darkMix, phase) { OnboardingWaveMotion(welcomeMix, darkMix, phase) }
}

@Composable
internal fun OnboardingLandscape(waves: OnboardingWaveMotion) {
    val motion = LocalMotionConfig.current
    Box(Modifier.fillMaxSize().drawWithCache {
        val mix = waves.welcomeMix.value
        val night = waves.darkMix.value
        val paper = lerp(LightOnboardingColors.base, DarkOnboardingColors.base, night)
        val welcomeTop = lerp(Color(0xFF4C7DB8), Color(0xFF131C2C), night)
        val welcomeMid = lerp(Color(0xFF315580), Color(0xFF192A46), night)
        val sky = Brush.verticalGradient(0f to lerp(paper, welcomeTop, mix), .56f to lerp(paper, welcomeMid, mix), 1f to paper,
            endY = size.height)
        val ribbon = Path()
        val brushes = waveBrushes(mix, night)
        onDrawBehind {
            val time = if (motion.allowsMovement) waves.phase.value else 0f
            drawRect(sky)
            scale(size.width / 393f, size.height / 852f, pivot = Offset.Zero) {
                drawWaves(mix, time, ribbon, brushes)
            }
        }
    })
}

@Composable
internal fun Modifier.behindOnboardingWaves(waves: OnboardingWaveMotion): Modifier {
    val motion = LocalMotionConfig.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { coordinates = it }.drawWithCache {
        val mask = Path()
        val matrix = Matrix()
        val ribbon = Path()
        val layerPaint = Paint()
        val layerBounds = Rect(Offset.Zero, size)
        val mix = waves.welcomeMix.value
        val brushes = waveBrushes(mix, waves.darkMix.value)
        onDrawWithContent {
            val local = coordinates
            if (local != null && local.isAttached) {
                val root = local.findRootCoordinates()
                val scaleX = root.size.width / 393f
                val scaleY = root.size.height / 852f
                val origin = local.localPositionOf(root, Offset.Zero)
                val time = if (motion.allowsMovement) waves.phase.value else 0f
                mask.rewind()
                mask.addWaveEdge(onboardingWaves[1], mix, time)
                mask.closeWave()
                matrix.reset()
                matrix.scale(scaleX, scaleY, 1f)
                mask.transform(matrix)
                mask.translate(origin)
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(layerBounds, layerPaint)
                    try {
                        clipPath(mask, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
                        // Tint the previews without drawing the same wave twice over the backdrop.
                        translate(origin.x, origin.y) {
                            scale(scaleX, scaleY, pivot = Offset.Zero) {
                                drawWaves(mix, time, ribbon, brushes, BlendMode.SrcAtop)
                            }
                        }
                    } finally {
                        canvas.restore()
                    }
                }
            }
        }
    }
}

private fun waveBrushes(mix: Float, night: Float): List<Brush> {
    val paper = lerp(LightOnboardingColors.base, DarkOnboardingColors.base, night)
    val crestOpacity = lerp(.68f, .92f, mix)
    val middleOpacity = lerp(lerp(.16f, .06f, night), .22f, mix)
    return onboardingWaves.mapIndexed { index, wave ->
        val crest = lerp(lerp(wave.light, wave.dark, night), lerp(wave.welcomeLight, wave.welcomeDark, night), mix)
        val clear = crest.copy(alpha = 0f)
        val middle = if (index == onboardingWaves.lastIndex) {
            lerp(crest.copy(alpha = lerp(.16f, .06f, night)), lerp(paper, crest, .35f), mix)
        } else crest.copy(alpha = middleOpacity)
        val bottom = if (index == onboardingWaves.lastIndex) lerp(clear, paper, mix) else clear
        Brush.verticalGradient(
            0f to crest.copy(alpha = crestOpacity), .55f to middle, 1f to bottom,
            startY = lerp(wave.center - wave.amplitude, wave.welcomeCenter - wave.welcomeAmplitude, mix),
            endY = 855f
        )
    }
}

private fun DrawScope.drawWaves(
    mix: Float,
    time: Float,
    ribbon: Path,
    brushes: List<Brush>,
    blendMode: BlendMode = BlendMode.SrcOver
) {
    onboardingWaves.forEachIndexed { index, wave ->
        ribbon.rewind()
        ribbon.addWaveEdge(wave, mix, time)
        ribbon.closeWave()
        drawPath(ribbon, brushes[index], blendMode = blendMode)
    }
}

private fun Path.addWaveEdge(wave: Wave, mix: Float, time: Float) {
    val swell = 3f * (sin(time + wave.phaseOffset) - sin(wave.phaseOffset))
    addSine(
        center = lerp(wave.center, wave.welcomeCenter, mix) + swell,
        amplitude = lerp(wave.amplitude, wave.welcomeAmplitude, mix),
        phase = wave.phaseOffset - time * wave.drift,
        wavelength = 540f
    )
}

private fun Path.closeWave() {
    lineTo(413f, 855f)
    lineTo(-20f, 855f)
    close()
}

private fun Path.addSine(center: Float, amplitude: Float, phase: Float, wavelength: Float) {
    val start = -20f
    val step = (413f - start) / 10f
    val radiansPerUnit = (2 * PI / wavelength).toFloat()
    val handle = step / 3f
    fun angle(x: Float) = phase + x * radiansPerUnit
    fun height(x: Float) = center + amplitude * sin(angle(x))
    fun tangent(x: Float) = amplitude * radiansPerUnit * cos(angle(x))

    var x = start
    var y = height(x)
    var slope = tangent(x)
    moveTo(x, y)
    // Share the sine's tangent at adjacent joins so each ribbon bends continuously.
    for (segment in 1..10) {
        val nextX = start + step * segment
        val nextY = height(nextX)
        val nextSlope = tangent(nextX)
        cubicTo(x + handle, y + handle * slope, nextX - handle, nextY - handle * nextSlope, nextX, nextY)
        x = nextX
        y = nextY
        slope = nextSlope
    }
}

@Composable
internal fun OnboardingSeal(colors: OnboardingColors, modifier: Modifier = Modifier) {
    val motion = LocalMotionConfig.current
    val progress = remember { Animatable(if (motion.allowsMovement) 0f else 1f) }
    val circle = remember { Animatable(if (motion.allowsMovement) 0f else 1f) }
    val path = remember { Path() }
    val segment = remember { Path() }
    val measure = remember { PathMeasure() }
    LaunchedEffect(motion) {
        if (motion.allowsMovement) coroutineScope {
            launch { circle.animateTo(1f, tween(300, easing = MotionEasings.SmoothOut)) }
            progress.animateTo(1f, tween(350, delayMillis = 230, easing = MotionEasings.SmoothOut))
        } else {
            circle.snapTo(1f)
            progress.snapTo(1f)
        }
    }
    Canvas(modifier.graphicsLayer {
        alpha = circle.value
        scaleX = .92f + .08f * circle.value
        scaleY = scaleX
    }) {
        drawCircle(colors.seal)
        path.rewind()
        path.moveTo(size.width * .33f, size.height * .5f)
        path.lineTo(size.width * .45f, size.height * .62f)
        path.lineTo(size.width * .68f, size.height * .38f)
        measure.setPath(path, false)
        segment.rewind()
        measure.getSegment(0f, measure.length * progress.value, segment)
        drawPath(segment, colors.check, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
