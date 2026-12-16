package com.flowmessage.ui.components

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalResources
import com.flowmessage.system.AppLocales
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.HapticAction
import com.flowmessage.system.PinResult
import com.flowmessage.system.PrivacyBiometricKey
import com.flowmessage.system.PrivacyController
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.system.PrivacyState
import com.flowmessage.ui.screens.settings.SettingsSelectionModal
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalPrivacyController = compositionLocalOf<PrivacyController?> { null }
val LocalPrivacyState = compositionLocalOf { PrivacyState(ready = true) }

@Composable
internal fun AppPrivacyGate(
    state: PrivacyState,
    controller: PrivacyController,
    onExit: () -> Unit
) {
    val theme = LocalFlowTheme.current
    BackHandler(onBack = onExit)
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 680.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(2f))
            Text(stringResource(R.string.app_name), color = theme.textPrimary, fontSize = scaledSp(20f),
                fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(if (compact) 48.dp else 80.dp))
            when {
                state.unavailable -> Text(
                    stringResource(R.string.privacy_open_failed),
                    color = theme.textSecondary, textAlign = TextAlign.Center
                )
                !state.ready -> Text(stringResource(R.string.app_opening), color = theme.textSecondary)
                else -> PinChallenge(controller, PrivacyCredential.APP, allowBiometrics = true,
                    fullPage = true, compact = compact) {
                    controller.acceptAppUnlock(it)
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun ChatPrivacyGate(
    credential: PrivacyCredential,
    required: Boolean,
    active: Boolean = true,
    title: String = stringResource(R.string.privacy_locked_chat),
    contactName: String? = null,
    initialGrant: Long = -1,
    onVerified: (Long) -> Unit = {},
    onCancel: () -> Unit,
    content: @Composable () -> Unit
) {
    val controller = LocalPrivacyController.current
    val privacy = LocalPrivacyState.current
    var grantedEpoch by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(active) { if (!active) grantedEpoch = -1 }
    if (!required || (active && (grantedEpoch == privacy.epoch || initialGrant == privacy.epoch))) {
        content()
    } else if (active) {
        val theme = LocalFlowTheme.current
        Box(Modifier.fillMaxSize().background(theme.bg.copy(alpha = 1f))) {
            if (controller == null) {
                BackHandler(onBack = onCancel)
                TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.Center)) {
                    Text(stringResource(R.string.privacy_unavailable_back))
                }
            } else {
                PrivacyPinModal(
                    controller = controller,
                    credential = credential,
                    title = title,
                    contactName = contactName,
                    allowBiometrics = true,
                    onCancel = onCancel,
                    onVerified = { grantedEpoch = it; onVerified(it) }
                )
            }
        }
    }
}

@Composable
internal fun PrivacyPinModal(
    controller: PrivacyController,
    credential: PrivacyCredential,
    title: String,
    contactName: String? = null,
    allowBiometrics: Boolean = false,
    onCancel: () -> Unit,
    onVerified: (Long) -> Unit
) {
    SettingsSelectionModal(
        visible = true,
        title = title,
        subtitle = when {
            credential == PrivacyCredential.APP -> stringResource(R.string.privacy_enter_app_pin)
            contactName != null -> stringResource(R.string.privacy_enter_chat_pin_contact, contactName)
            else -> stringResource(R.string.privacy_enter_chat_pin)
        },
        icon = Icons.Outlined.Lock,
        onDismiss = onCancel,
        drawShadow = false
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PinChallenge(controller, credential, allowBiometrics, showInstruction = false, onVerified = onVerified)
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun PinChallenge(
    controller: PrivacyController,
    credential: PrivacyCredential,
    allowBiometrics: Boolean,
    showInstruction: Boolean = true,
    fullPage: Boolean = false,
    compact: Boolean = false,
    onVerified: (Long) -> Unit
) {
    val activity = LocalActivity.current
    val resources = LocalResources.current
    val state by controller.state.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalInteractionFeedback.current
    val theme = LocalFlowTheme.current
    var digits by remember(credential, state.epoch) { mutableStateOf("") }
    var message by remember(credential, state.epoch) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(state.epoch) {
        onDispose { prompt?.cancel(); prompt = null }
    }
    val until = state.cooldownUntil(credential)
    var now by remember(until) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(until) {
        while (now < until) {
            delay(1_000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val seconds = ((until - now).coerceAtLeast(0) + 999) / 1000
    val length = state.pinLength(credential)
    val biometric = allowBiometrics && state.options.biometrics && activity != null && canUseStrongBiometrics(activity)
    if (showInstruction) {
        Text(stringResource(R.string.privacy_enter_pin), color = theme.textPrimary, fontSize = scaledSp(17f))
    }
    PinPad(
        length = length,
        entered = digits.length,
        fullPage = fullPage,
        compact = compact,
        enabled = !busy && seconds == 0L && length > 0,
        error = message != null,
        onBackspace = { digits = digits.dropLast(1) },
        onBiometric = if (biometric && activity != null) ({
            val epoch = state.epoch
            prompt?.cancel()
            prompt = promptBiometric(activity) { verified ->
                prompt = null
                if (verified && controller.state.value.epoch == epoch) onVerified(epoch)
            }
            if (prompt == null) message = resources.getString(R.string.privacy_biometric_pin_fallback)
        }) else null,
        onDigit = digitEntry@{ digit ->
            if (busy || digits.length >= length) return@digitEntry
            val value = digits + digit
            digits = value
            message = null
            if (value.length == length) {
                val epoch = state.epoch
                busy = true
                scope.launch {
                    val result = controller.verify(credential, value.toCharArray())
                    busy = false
                    if (result == PinResult.VERIFIED) {
                        if (controller.state.value.epoch == epoch) onVerified(epoch)
                    } else {
                        digits = ""
                        feedback?.feedback(HapticAction.GENERAL_ERROR)
                        message = when (result) {
                            PinResult.INCORRECT -> resources.getString(R.string.privacy_pin_incorrect)
                            PinResult.COOLDOWN -> resources.getString(R.string.privacy_too_many_attempts)
                            else -> resources.getString(R.string.privacy_pin_verify_failed)
                        }
                    }
                }
            }
        }
    )
    val status = if (seconds > 0) {
        val remaining = seconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        pluralStringResource(R.plurals.privacy_retry_seconds, remaining, remaining)
    } else message
    Text(
        status.orEmpty(),
        color = if (status != null) theme.dangerColor else theme.textSecondary,
        fontSize = scaledSp(13f),
        modifier = Modifier.height(34.dp).semantics {
            if (seconds == 0L) liveRegion = LiveRegionMode.Polite
        },
        textAlign = TextAlign.Center
    )
}

@Composable
internal fun PinPad(
    length: Int,
    entered: Int,
    enabled: Boolean = true,
    error: Boolean = false,
    fullPage: Boolean = false,
    compact: Boolean = false,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: (() -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val digitsDescription = stringResource(R.string.privacy_digits_entered, entered, length)
    val keySize = if (!fullPage) 54.dp else if (compact) 60.dp else 72.dp
    val spacing = if (fullPage) 22.dp else 16.dp
    val filled by animateColorAsState(
        if (error) theme.dangerColor else theme.textPrimary,
        motion.defaultEffects(),
        label = "pinIndicatorColor"
    )
    Column(
        Modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (fullPage && !compact) 12.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.padding(top = 8.dp, bottom = if (fullPage) 20.dp else 8.dp)
                .semantics { contentDescription = digitsDescription },
            horizontalArrangement = Arrangement.spacedBy(if (fullPage) 20.dp else 10.dp)
        ) {
            repeat(length) { index ->
                Box(
                    Modifier.size(12.dp).background(
                        if (index < entered) filled else theme.textSecondary.copy(alpha = 0.24f),
                        CircleShape
                    )
                )
            }
        }
        repeat(3) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                repeat(3) { column ->
                    val number = row * 3 + column + 1
                    NumberKey(number, keySize, enabled, fullPage, onDigit)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
            if (onBiometric != null) PinKey(keySize, enabled, false, onBiometric) {
                Icon(Icons.Outlined.Fingerprint, stringResource(R.string.privacy_biometric_unlock), tint = theme.textPrimary)
            } else Spacer(Modifier.size(keySize))
            NumberKey(0, keySize, enabled, fullPage, onDigit)
            PinKey(keySize, enabled, false, onBackspace) {
                Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.privacy_delete_digit), tint = theme.textSecondary)
            }
        }
    }
}

@Composable
private fun NumberKey(number: Int, size: androidx.compose.ui.unit.Dp, enabled: Boolean, fullPage: Boolean, onDigit: (Int) -> Unit) {
    val theme = LocalFlowTheme.current
    PinKey(size, enabled, true, { onDigit(number) }) {
        Text(number.toString(), color = theme.textPrimary, fontSize = scaledSp(if (fullPage) 32f else 21f),
            lineHeight = scaledSp(if (fullPage) 33f else 23f), fontWeight = FontWeight.Light, maxLines = 1)
    }
}

@Composable
private fun PinKey(size: androidx.compose.ui.unit.Dp, enabled: Boolean, surface: Boolean, action: () -> Unit, content: @Composable () -> Unit) {
    val theme = LocalFlowTheme.current
    val actualButton: @Composable () -> Unit = {
        TextButton(
            enabled = enabled, onClick = action, modifier = Modifier.size(size), shape = CircleShape,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
        ) { content() }
    }
    val keyModifier = Modifier.size(size).alpha(if (enabled) 1f else 0.52f)
    if (surface && LocalGlassTier.current != GlassTier.OFF) {
        ThemedMaterial(keyModifier, shape = CircleShape, allowLiquidGlass = true,
            glassBackdropWallpaperOnly = true, drawShadow = false) {
            actualButton()
        }
    } else {
        Box(if (surface) keyModifier.border(0.75.dp, theme.textSecondary.copy(alpha = 0.22f), CircleShape) else keyModifier) {
            actualButton()
        }
    }
}

internal fun canUseStrongBiometrics(activity: Activity): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        activity.getSystemService(BiometricManager::class.java)?.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        ) == BiometricManager.BIOMETRIC_SUCCESS

private fun promptBiometric(activity: Activity, onResult: (Boolean) -> Unit): CancellationSignal? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val cipher = PrivacyBiometricKey.authenticationCipher(activity) ?: return null
    val signal = CancellationSignal()
    val executor = activity.mainExecutor
    val resources = AppLocales.localizedContext(activity).resources
    return runCatching {
        BiometricPrompt.Builder(activity)
            .setTitle(resources.getString(R.string.privacy_unlock_app))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton(resources.getString(R.string.privacy_use_pin), executor) { _, _ -> onResult(false) }
            .build()
            .authenticate(BiometricPrompt.CryptoObject(cipher), signal, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val proof = runCatching { result.cryptoObject?.cipher?.doFinal(byteArrayOf(1)) }.getOrNull()
                    onResult(proof != null)
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
            })
        signal
    }.getOrNull()
}
