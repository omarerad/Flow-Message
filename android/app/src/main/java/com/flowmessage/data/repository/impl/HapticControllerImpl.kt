package com.flowmessage.data.repository.impl

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import com.flowmessage.BuildConfig
import com.flowmessage.R
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HapticConfig
import com.flowmessage.data.model.HapticPattern
import com.flowmessage.data.model.HapticStyle
import com.flowmessage.data.repository.HapticController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.util.EnumMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class HapticControllerImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    settingsDataStore: SettingsDataStore
) : HapticController {
    private val main = Handler(Looper.getMainLooper())
    private var settings = settingsDataStore.getInitialSnapshot()
    private var masterEnabled = settings.hapticEnabled
    private var view: View? = null
    private var wheelSoundId = 0
    private var streamId = 0
    private var lastWheelTickAt = -1000L
    private var busyUntil = 0L
    private var lastAction: HapticAction? = null
    private val lastHapticAt = EnumMap<HapticAction, Long>(HapticAction::class.java)
    private var directVibration = false
    private var previewUntil = 0L
    private var pendingSoftOutcome: HapticAction? = null
    private val playPendingSoftOutcome = Runnable {
        val action = pendingSoftOutcome
        pendingSoftOutcome = null
        val host = view
        if (action != null && host != null && settings.hapticStyle == HapticStyle.PIXEL) {
            playPreset(host, HapticStyle.PIXEL, action, SystemClock.elapsedRealtime())
        }
    }
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var soundPool: SoundPool? = null
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }
    private val debugHardware: String by lazy {
        val device = vibrator ?: return@lazy "vibrator=false"
        val primitives = if (Build.VERSION.SDK_INT >= 31) {
            val durations = device.getPrimitiveDurations(
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            )
            "lowTickMs=${durations[0]} tickMs=${durations[1]} clickMs=${durations[2]}"
        } else "primitives=unverified"
        val envelope = if (Build.VERSION.SDK_INT >= 36 && device.areEnvelopeEffectsSupported()) {
            val info = device.envelopeEffectInfo
            "envelope=true envelopePointMs=${info.minControlPointDurationMillis}..${info.maxControlPointDurationMillis}"
        } else "envelope=false"
        "vibrator=${device.hasVibrator()} amplitudeControl=${device.hasAmplitudeControl()} $primitives $envelope"
    }

    init {
        settingsDataStore.settingsFlow.onEach { updated ->
            if (settings.hapticStyle != updated.hapticStyle) {
                stopHaptics()
                lastHapticAt.clear()
            }
            settings = updated
            setEnabled(updated.hapticEnabled)
        }.launchIn(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    override fun attach(view: View) {
        this.view = view
        if (soundPool == null) {
            soundPool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(audioAttributes).build().also { pool ->
                pool.setOnLoadCompleteListener { _, id, status ->
                    if (status == 0) wheelSoundId = id
                }
                pool.load(context, R.raw.numberpicker_value_change, 1)
            }
        }
    }

    override fun detach(view: View) {
        if (this.view !== view) return
        this.view = null
        stopHaptics()
        if (streamId != 0) soundPool?.stop(streamId)
        streamId = 0
    }

    override fun setEnabled(enabled: Boolean) = onMain {
        if (masterEnabled && !enabled) stopHaptics()
        masterEnabled = enabled
    }

    override fun tick() = feedback(HapticAction.RADIO_SELECTION)
    override fun click() = feedback(HapticAction.BUTTON_TAP)
    override fun heavyClick() = feedback(HapticAction.LONG_PRESS)
    override fun success() = feedback(HapticAction.SUCCESS)
    override fun error() = feedback(HapticAction.GENERAL_ERROR)

    override fun feedback(action: HapticAction, afterConversationSwipe: Boolean) = onMain {
        val host = view ?: return@onMain
        val now = SystemClock.elapsedRealtime()
        val style = settings.hapticStyle
        if (style == HapticStyle.NOTHING) {
            if (!masterEnabled || afterConversationSwipe || action == HapticAction.SWIPE_CONVERSATION) return@onMain
            if (action == HapticAction.MESSAGE_RECEIVED) {
                if (now - (lastHapticAt[action] ?: -1000L) < 700L) return@onMain
                lastHapticAt[action] = now
            }
            host.performHapticFeedback(dynamicPulseConstant(action))
            return@onMain
        }
        if (style == HapticStyle.NATIVE || style == HapticStyle.PIXEL) {
            // The row already reports the swipe threshold. Ignore the library's extra pulse and the commit pulse.
            if (!afterConversationSwipe && action != HapticAction.SWIPE_CONVERSATION) {
                playPreset(host, style, action, now)
            } else {
                logHaptic(style, action, "suppressed-swipe-duplicate")
            }
            return@onMain
        }
        if (!canVibrate() || now < previewUntil) return@onMain
        if (isCoolingDown(action, now)) return@onMain
        if (now < busyUntil && (!action.outcome || lastAction?.outcome == true)) {
            // A real failure takes precedence over a pending confirmation.
            if (action.pattern != HapticPattern.WARNING_PATTERN ||
                lastAction?.pattern == HapticPattern.WARNING_PATTERN
            ) return@onMain
        }
        val config = settings.customHaptics[action.name] ?: action.customDefault
        if (!config.enabled || config.intensity == 0) return@onMain

        if (now < busyUntil) vibrator?.cancel()
        val duration = playPattern(action.pattern, config)
        lastAction = action
        lastHapticAt[action] = now
        busyUntil = now + duration.coerceAtLeast(32)
    }

    override fun conversationSwipeThresholdChanged(crossed: Boolean) = onMain {
        val host = view ?: return@onMain
        val style = settings.hapticStyle
        when (style) {
            HapticStyle.NOTHING -> if (masterEnabled) {
                host.performHapticFeedback(
                    if (crossed) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
                )
            }
            HapticStyle.NATIVE, HapticStyle.PIXEL -> if (crossed) {
                playPreset(host, style, HapticAction.SWIPE_CONVERSATION, SystemClock.elapsedRealtime())
            }
            HapticStyle.CUSTOM -> Unit
        }
    }

    private fun isCoolingDown(action: HapticAction, now: Long): Boolean {
        val interval = when (action) {
            HapticAction.MESSAGE_RECEIVED -> 700L
            HapticAction.MESSAGE_SENT, HapticAction.MESSAGE_SEND_FAILED -> 350L
            HapticAction.SLIDER_MOVEMENT -> 90L
            HapticAction.DATE_FILTER_TICK -> 55L
            else -> 45L
        }
        return now - (lastHapticAt[action] ?: -1000L) < interval
    }

    private fun playPreset(host: View, style: HapticStyle, action: HapticAction, now: Long) {
        if (!masterEnabled || !host.isAttachedToWindow || !host.isHapticFeedbackEnabled ||
            !systemTouchEnabled() || now < previewUntil
        ) {
            logHaptic(style, action, "suppressed-settings-or-preview")
            return
        }
        if (isCoolingDown(action, now)) {
            logHaptic(style, action, "suppressed-cooldown")
            return
        }
        if (style == HapticStyle.NATIVE) {
            val constant = nativeConstant(action)
            val submitted = host.performHapticFeedback(constant)
            logHaptic(style, action, "view-haptic", details = "constant=$constant accepted=$submitted")
            lastHapticAt[action] = now
            return
        }
        if (now < busyUntil) {
            // Finish the short pulse before an important result. Keep a pending failure over a success.
            val warningPending = pendingSoftOutcome?.pattern == HapticPattern.WARNING_PATTERN
            if (action.outcome && (!warningPending || action.pattern == HapticPattern.WARNING_PATTERN)) {
                pendingSoftOutcome = action
                main.removeCallbacks(playPendingSoftOutcome)
                main.postDelayed(playPendingSoftOutcome, busyUntil - now)
                logHaptic(style, action, "deferred-until-pulse-ends")
            } else {
                logHaptic(style, action, "suppressed-active-pulse")
            }
            return
        }
        // Give a queued outcome the next playback slot even if the main thread runs late.
        if (pendingSoftOutcome != null) return
        val duration = playSoftTouch(host, action)
        lastHapticAt[action] = now
        busyUntil = now + duration
    }

    private fun dynamicPulseConstant(action: HapticAction): Int = when (action) {
        HapticAction.DATE_FILTER_TICK, HapticAction.SLIDER_MOVEMENT, HapticAction.SLIDER_LIMIT ->
            HapticFeedbackConstants.CLOCK_TICK
        HapticAction.LONG_PRESS, HapticAction.LONG_PRESS_MESSAGE -> HapticFeedbackConstants.LONG_PRESS
        HapticAction.TEXT_SELECTION -> if (Build.VERSION.SDK_INT >= 27) {
            HapticFeedbackConstants.TEXT_HANDLE_MOVE
        } else HapticFeedbackConstants.VIRTUAL_KEY
        HapticAction.REACTION_SELECTED -> if (Build.VERSION.SDK_INT >= 30) {
            HapticFeedbackConstants.CONFIRM
        } else HapticFeedbackConstants.VIRTUAL_KEY
        else -> HapticFeedbackConstants.VIRTUAL_KEY
    }

    override fun preview(action: HapticAction, config: HapticConfig) = onMain {
        if (view == null || !canVibrate() || !config.enabled || config.intensity <= 0) return@onMain
        val now = SystemClock.elapsedRealtime()
        if (now < previewUntil) return@onMain
        if (now < busyUntil) vibrator?.cancel()
        val duration = playPattern(action.pattern, config)
        previewUntil = now + duration.coerceAtLeast(45)
        busyUntil = previewUntil
    }

    override fun dateFilterWheelTick() = onMain {
        val host = view ?: return@onMain
        val now = SystemClock.elapsedRealtime()
        if (!host.isAttachedToWindow || now - lastWheelTickAt < 55L) return@onMain
        lastWheelTickAt = now

        host.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (wheelSoundId != 0) {
            streamId = soundPool?.play(wheelSoundId, 0.68f, 0.68f, 1, 0, 1f) ?: 0
        }
    }

    private fun systemTouchEnabled(): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0

    private fun canVibrate(): Boolean = masterEnabled && vibrator?.hasVibrator() == true &&
        (Build.VERSION.SDK_INT < 31 || systemTouchEnabled())

    private fun stopHaptics() {
        main.removeCallbacks(playPendingSoftOutcome)
        pendingSoftOutcome = null
        if (directVibration && SystemClock.elapsedRealtime() < busyUntil) {
            vibrator?.cancel()
        }
        directVibration = false
        busyUntil = 0
        previewUntil = 0
    }

    private fun nativeConstant(action: HapticAction): Int {
        if (action == HapticAction.TEXT_SELECTION && Build.VERSION.SDK_INT >= 27) {
            return HapticFeedbackConstants.TEXT_HANDLE_MOVE
        }
        if (Build.VERSION.SDK_INT >= 34) {
            when (action) {
                HapticAction.TOGGLE_ON -> return HapticFeedbackConstants.TOGGLE_ON
                HapticAction.TOGGLE_OFF -> return HapticFeedbackConstants.TOGGLE_OFF
                HapticAction.SLIDER_LIMIT -> return HapticFeedbackConstants.SEGMENT_TICK
                HapticAction.SLIDER_MOVEMENT, HapticAction.DATE_FILTER_TICK ->
                    return HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                HapticAction.SWIPE_CONVERSATION, HapticAction.PULL_TO_REFRESH ->
                    return HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                else -> Unit
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            if (action.pattern == HapticPattern.WARNING_PATTERN) return HapticFeedbackConstants.REJECT
            if (action.outcome) return HapticFeedbackConstants.CONFIRM
        }
        return when (action) {
            HapticAction.LONG_PRESS, HapticAction.LONG_PRESS_MESSAGE -> HapticFeedbackConstants.LONG_PRESS
            HapticAction.SWIPE_CONVERSATION, HapticAction.PULL_TO_REFRESH, HapticAction.OPEN_SUBMENU,
            HapticAction.MODAL_OPEN, HapticAction.OPEN_DROPDOWN -> HapticFeedbackConstants.CONTEXT_CLICK
            HapticAction.SLIDER_MOVEMENT, HapticAction.SLIDER_LIMIT, HapticAction.DATE_FILTER_TICK,
            HapticAction.TEXT_SELECTION, HapticAction.RADIO_SELECTION, HapticAction.CHECKBOX_SELECTION,
            HapticAction.DROPDOWN_SELECTION -> HapticFeedbackConstants.CLOCK_TICK
            else -> HapticFeedbackConstants.VIRTUAL_KEY
        }
    }

    private fun playSoftTouch(host: View, action: HapticAction): Long {
        val style = HapticStyle.PIXEL
        val device = vibrator
        if (device == null || !device.hasVibrator()) {
            logHaptic(style, action, "unavailable", fallback = "no-vibrator")
            return 0
        }
        val profile = SoftTouchProfile.forAction(action)
        val envelopeSupported = Build.VERSION.SDK_INT >= 36 && device.areEnvelopeEffectsSupported()
        if (Build.VERSION.SDK_INT >= 36 && envelopeSupported) {
            val envelope = deviceEnvelope(device, profile)
            if (envelope != null) {
                val (effect, duration) = envelope
                val submitted = submitVibration(device, effect)
                logHaptic(
                    style, action, "basic-envelope", intensity = profile.envelopeIntensity,
                    sharpness = profile.sharpness, details = "durationMs=$duration submitted=$submitted"
                )
                return if (submitted) duration else 0
            }
        }
        val envelopeFallback = if (envelopeSupported) "envelope-limits" else "envelope-unavailable"
        // Android 11 reports composition support, but cannot reliably report each primitive.
        if (Build.VERSION.SDK_INT >= 31) {
            val composition = deviceComposition(device, profile)
            if (composition != null) {
                val (primitive, scale, duration) = composition
                val effect = VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
                val submitted = submitVibration(device, effect)
                val preferred = when (profile.primitive) {
                    SoftTouchProfile.Primitive.LOW_TICK -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    SoftTouchProfile.Primitive.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                logHaptic(
                    style, action, "primitive-composition", primitive = primitive, intensity = scale,
                    fallback = if (primitive == preferred) envelopeFallback else "$envelopeFallback,alternate-primitive",
                    details = "durationMs=$duration submitted=$submitted"
                )
                return if (submitted) duration else 0
            }
        }
        val fallback = "$envelopeFallback,no-verified-primitive"
        if (Build.VERSION.SDK_INT >= 30 &&
            device.areEffectsSupported(VibrationEffect.EFFECT_TICK).firstOrNull() == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
        ) {
            val submitted = submitVibration(device, VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            logHaptic(style, action, "predefined-tick", fallback = fallback, details = "submitted=$submitted")
            return if (submitted) 35L else 0
        }
        if (profile.frequent && Build.VERSION.SDK_INT < 34) {
            logHaptic(style, action, "suppressed-no-soft-tick", fallback = fallback)
            return 0
        }
        val constant = if (profile.frequent) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else HapticFeedbackConstants.CLOCK_TICK
        val submitted = host.performHapticFeedback(constant)
        logHaptic(style, action, "view-tick", fallback = fallback, details = "constant=$constant accepted=$submitted")
        return if (submitted) 35L else 0
    }

    private data class ScaledPrimitive(val id: Int, val scale: Float, val durationMs: Long)

    @RequiresApi(31)
    private fun deviceComposition(device: Vibrator, profile: SoftTouchProfile): ScaledPrimitive? {
        val (clickMs, lowTickMs, tickMs) = device.getPrimitiveDurations(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            VibrationEffect.Composition.PRIMITIVE_TICK
        )
        return when {
            profile.primitive == SoftTouchProfile.Primitive.CLICK && clickMs > 0 ->
                ScaledPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, profile.scale, clickMs.toLong())
            lowTickMs > 0 ->
                ScaledPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, profile.scale, lowTickMs.toLong())
            tickMs > 0 ->
                ScaledPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, profile.scale * 0.8f, tickMs.toLong())
            else -> null
        }
    }

    @RequiresApi(36)
    private fun deviceEnvelope(device: Vibrator, profile: SoftTouchProfile): Pair<VibrationEffect, Long>? {
        val info = device.envelopeEffectInfo
        val attack = profile.attackMs.coerceAtLeast(info.minControlPointDurationMillis)
        val release = profile.releaseMs.coerceAtLeast(info.minControlPointDurationMillis)
        val duration = attack + release
        // A slow actuator can turn a short envelope into a buzz. Prefer a primitive on those devices.
        if (info.maxSize < 2 || maxOf(attack, release) > info.maxControlPointDurationMillis ||
            duration > minOf(info.maxDurationMillis, 50L)
        ) return null
        return runCatching {
            val effect = VibrationEffect.BasicEnvelopeBuilder()
                .setInitialSharpness(profile.sharpness)
                .addControlPoint(profile.envelopeIntensity, profile.sharpness, attack)
                .addControlPoint(0f, profile.sharpness, release)
                .build()
            effect to duration
        }.getOrNull()
    }

    private fun logHaptic(
        style: HapticStyle,
        action: HapticAction,
        implementation: String,
        primitive: Int? = null,
        intensity: Float? = null,
        sharpness: Float? = null,
        fallback: String = "none",
        details: String = ""
    ) {
        if (!BuildConfig.DEBUG) return
        val primitiveName = when (primitive) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK -> "LOW_TICK"
            VibrationEffect.Composition.PRIMITIVE_TICK -> "TICK"
            VibrationEffect.Composition.PRIMITIVE_CLICK -> "CLICK"
            else -> "none"
        }
        Log.d(
            "FlowHaptics",
            "mode=${style.name} action=${action.name} implementation=$implementation primitive=$primitiveName " +
                "intensity=${intensity ?: "device"} sharpness=${sharpness ?: "device"} fallback=$fallback " +
                "sdk=${Build.VERSION.SDK_INT} $debugHardware $details"
        )
    }

    private fun submitVibration(device: Vibrator, effect: VibrationEffect): Boolean {
        directVibration = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                device.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                device.vibrate(effect)
            }
        }.onFailure {
            if (BuildConfig.DEBUG) Log.d("FlowHaptics", "Vibration request failed", it)
        }.isSuccess
        return directVibration
    }

    private fun playPattern(pattern: HapticPattern, raw: HapticConfig): Long {
        val device = vibrator ?: return 0
        val config = raw.normalized()
        if (config.intensity == 0) return 0

        val usePresetPulses = config.pulseCount == 0
        val shares = if (usePresetPulses) pattern.shares else List(config.pulseCount) { 1 }
        val scales = if (usePresetPulses) pattern.scales else List(shares.size) { 1f }
        val gap = (config.gapMs ?: if (shares.size > 1 && pattern.gapMs == 0) 45 else pattern.gapMs).toLong()
        val totalWeight = shares.sum()
        // Duration is the sum of active pulses. Silence is added between pulses.
        var distributed = 0
        var weight = 0
        val durations = shares.map { share ->
            weight += share
            val end = config.durationMs * weight / totalWeight
            (end - distributed).toLong().also { distributed = end }
        }
        val levels = scales.map { it * config.intensity / 100f }
        val timings = LongArray(shares.size * 2) { if (it == 0) 0 else if (it % 2 == 0) gap else durations[it / 2] }
        val amplitudes = IntArray(timings.size) {
            if (it % 2 == 0) 0
            else if (device.hasAmplitudeControl()) (levels[it / 2] * 255).roundToInt().coerceAtLeast(1)
            else VibrationEffect.DEFAULT_AMPLITUDE
        }
        val pulseDuration = if (device.hasAmplitudeControl() && Build.VERSION.SDK_INT >= 31) {
            timings[1]
        } else {
            timings[1].coerceAtLeast(24L)
        }
        val effect = if (shares.size == 1) VibrationEffect.createOneShot(pulseDuration, amplitudes[1])
        else VibrationEffect.createWaveform(timings, amplitudes, -1)
        submitVibration(device, effect)
        return if (shares.size == 1) pulseDuration else timings.sum()
    }

    private inline fun onMain(crossinline action: () -> Unit) {
        if (Looper.myLooper() == main.looper) action() else main.post { action() }
    }
}
