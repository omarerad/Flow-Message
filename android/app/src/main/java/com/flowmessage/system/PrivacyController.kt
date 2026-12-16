package com.flowmessage.system

import androidx.annotation.StringRes
import com.flowmessage.R
import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.os.Build
import android.provider.Settings
import android.util.AtomicFile
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.flowmessage.data.model.Conversation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

enum class PrivacyCredential { APP, CHAT }

@Serializable
enum class AutoLockDelay(@get:StringRes val labelRes: Int, val millis: Long) {
    IMMEDIATE(R.string.privacy_lock_now, 0),
    THIRTY_SECONDS(R.string.privacy_lock_30_seconds, 30_000),
    ONE_MINUTE(R.string.privacy_lock_1_minute, 60_000),
    FIVE_MINUTES(R.string.privacy_lock_5_minutes, 300_000),
    FIFTEEN_MINUTES(R.string.privacy_lock_15_minutes, 900_000)
}

@Serializable
data class PrivacyOptions(
    val autoLock: AutoLockDelay = AutoLockDelay.IMMEDIATE,
    val lockOnScreenOff: Boolean = true,
    val biometrics: Boolean = false,
    // Keep reading the legacy field from existing privacy records.
    private val randomizeKeypad: Boolean = false,
    val hideChatPreviews: Boolean = true,
    val hideNotifications: Boolean = true,
    val hideSearch: Boolean = true,
    val hideRecents: Boolean = true,
    val blockScreenshots: Boolean = false,
    // Keep reading older privacy records so their page protection survives an upgrade.
    private val lockNotes: Boolean = false,
    private val lockStorage: Boolean = false,
    val lockPrivatePages: Boolean? = null
) {
    val privatePagesLocked: Boolean get() = lockPrivatePages ?: (lockNotes || lockStorage)
}

@Serializable
private data class LockedThread(val address: String? = null, val group: Boolean = false)

data class PrivacyState internal constructor(
    val ready: Boolean = false,
    val unavailable: Boolean = false,
    val appEnabled: Boolean = false,
    val chatEnabled: Boolean = false,
    val sharedPin: Boolean = false,
    val appPinLength: Int = 0,
    val chatPinLength: Int = 0,
    val appLocked: Boolean = false,
    val epoch: Long = 0L,
    val options: PrivacyOptions = PrivacyOptions(),
    internal val lockedIds: Set<String> = emptySet(),
    internal val verifiedAddresses: Map<String, String> = emptyMap(),
    val appCooldownUntil: Long = 0L,
    val chatCooldownUntil: Long = 0L
) {
    val hasLockedChats: Boolean get() = chatEnabled && lockedIds.isNotEmpty()

    fun isChatLocked(threadId: String, address: String? = null): Boolean {
        if (!chatEnabled || threadId !in lockedIds) return false
        val stored = verifiedAddresses[threadId]
        val candidate = normalizePrivacyAddress(address)
        return stored == null || candidate == null || stored == candidate
    }

    fun cooldownUntil(credential: PrivacyCredential): Long =
        if (credential == PrivacyCredential.APP) appCooldownUntil else chatCooldownUntil

    fun pinLength(credential: PrivacyCredential): Int =
        if (credential == PrivacyCredential.APP) appPinLength else chatPinLength

    fun notificationTargetsLockedChat(threadId: String, fallbackAddress: String? = null): Boolean {
        if (isChatLocked(threadId)) return true
        if (!hasLockedChats) return false
        val address = normalizePrivacyAddress(fallbackAddress ?: threadId)
        return threadId.isBlank() || threadId.toLongOrNull() == null || threadId == fallbackAddress ||
            address != null && address in verifiedAddresses.values
    }

    fun redactNotification(threadId: String, fallbackAddress: String? = null): Boolean =
        !ready || unavailable || options.hideNotifications && (appEnabled || notificationTargetsLockedChat(threadId, fallbackAddress))

    fun allowNotificationAction(threadId: String, fallbackAddress: String? = null): Boolean =
        ready && !unavailable && !appEnabled && !notificationTargetsLockedChat(threadId, fallbackAddress)
}

private fun normalizePrivacyAddress(value: String?): String? {
    val address = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (address.all { it.isDigit() || it in "+-.() " }) {
        address.filter(Char::isDigit).takeIf(String::isNotEmpty)
    } else address.lowercase(Locale.ROOT)
}

@Serializable
private data class PinVerifier(val length: Int, val salt: String, val verifier: String)

@Serializable
private data class PinAttempts(
    val count: Int = 0,
    val bootCount: Int = -1,
    val recordedAt: Long = 0L,
    val waitMillis: Long = 0L
) {
    val until: Long get() = recordedAt + waitMillis
}

@Serializable
private data class PrivacyRecord(
    val appPin: PinVerifier? = null,
    val chatPin: PinVerifier? = null,
    val appEnabled: Boolean = false,
    val chatEnabled: Boolean = false,
    val sharedPin: Boolean = false,
    val threads: Map<String, LockedThread> = emptyMap(),
    val options: PrivacyOptions = PrivacyOptions(),
    val appAttempts: PinAttempts = PinAttempts(),
    val chatAttempts: PinAttempts = PinAttempts()
) {
    fun usesAppPin(credential: PrivacyCredential) = credential == PrivacyCredential.APP || sharedPin
}

enum class PinResult { VERIFIED, INCORRECT, COOLDOWN, UNAVAILABLE }

@Singleton
class PrivacyController @Inject constructor(@ApplicationContext private val context: Context) {
    private val storage = PrivacyStorage(context)
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bootCount by lazy {
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }
            .getOrDefault(-1)
    }
    private var saved = PrivacyRecord()
    private val _state = MutableStateFlow(PrivacyState())
    val state = _state.asStateFlow()
    private var backgroundAt: Long? = null

    init {
        scope.launch {
            lock.withLock {
                try {
                    saved = storage.read()
                    val now = SystemClock.elapsedRealtime()
                    val rebased = saved.copy(
                        appAttempts = rebase(saved.appAttempts, now),
                        chatAttempts = rebase(saved.chatAttempts, now)
                    )
                    if (rebased != saved) storage.write(rebased)
                    saved = rebased
                    publish(forceLock = saved.appEnabled)
                } catch (_: Exception) {
                    _state.update { it.copy(ready = true, unavailable = true) }
                }
            }
        }
    }

    fun background() {
        if (backgroundAt != null) return
        backgroundAt = SystemClock.elapsedRealtime()
        _state.update { it.copy(epoch = it.epoch + 1) }
    }

    fun foreground() {
        val enteredBackground = backgroundAt ?: return
        backgroundAt = null
        val elapsed = SystemClock.elapsedRealtime() - enteredBackground
        _state.update {
            if (it.appEnabled && elapsed >= it.options.autoLock.millis) it.copy(appLocked = true) else it
        }
    }

    fun screenOff() {
        _state.update {
            it.copy(appLocked = it.appLocked || (it.appEnabled && it.options.lockOnScreenOff), epoch = it.epoch + 1)
        }
    }

    fun acceptAppUnlock(epoch: Long) {
        _state.update { if (it.epoch == epoch && !it.unavailable) it.copy(appLocked = false) else it }
    }

    suspend fun verify(credential: PrivacyCredential, pin: CharArray): PinResult {
        return try {
            state.first { it.ready }
            withContext(Dispatchers.IO) {
                lock.withLock {
                    if (_state.value.unavailable) return@withLock PinResult.UNAVAILABLE
                    val useApp = saved.usesAppPin(credential)
                    val verifier = (if (useApp) saved.appPin else saved.chatPin) ?: return@withLock PinResult.UNAVAILABLE
                    val now = SystemClock.elapsedRealtime()
                    val attempts = if (useApp) saved.appAttempts else saved.chatAttempts
                    if (attempts.until > now) return@withLock PinResult.COOLDOWN
                    val match = verifier.matches(pin)
                    val next = if (match) PinAttempts() else {
                        val count = (attempts.count + 1).coerceAtMost(12)
                        PinAttempts(count, bootCount, now, lockoutDuration(count))
                    }
                    if (next != attempts) {
                        commit(if (useApp) saved.copy(appAttempts = next) else saved.copy(chatAttempts = next))
                    }
                    when {
                        match -> PinResult.VERIFIED
                        next.waitMillis > 0 -> PinResult.COOLDOWN
                        else -> PinResult.INCORRECT
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            PinResult.UNAVAILABLE
        } finally {
            pin.fill('\u0000')
        }
    }

    suspend fun savePin(credential: PrivacyCredential, pin: CharArray, enable: Boolean): Boolean = try {
        change {
            val verifier = createVerifier(pin)
            if (credential == PrivacyCredential.APP) {
                it.copy(appPin = verifier, appEnabled = enable || it.appEnabled, appAttempts = PinAttempts())
            } else {
                it.copy(chatPin = verifier, chatEnabled = enable || it.chatEnabled, sharedPin = false, chatAttempts = PinAttempts())
            }
        }
    } finally {
        pin.fill('\u0000')
    }

    suspend fun setAppEnabled(enabled: Boolean): Boolean = change {
        require(!enabled || it.appPin != null)
        it.copy(appEnabled = enabled)
    }

    suspend fun setPrivatePagesLock(enabled: Boolean): Boolean = change {
        require(!enabled || it.appPin != null)
        it.copy(options = it.options.copy(lockPrivatePages = enabled))
    }

    suspend fun createPrivatePagesLock(pin: CharArray): Boolean = try {
        change {
            require(it.appPin == null)
            it.copy(appPin = createVerifier(pin), options = it.options.copy(lockPrivatePages = true))
        }
    } finally {
        pin.fill('\u0000')
    }

    suspend fun useAppPinForChat(): Boolean = change {
        require(it.appPin != null)
        it.copy(chatEnabled = true, sharedPin = true, chatAttempts = PinAttempts())
    }

    suspend fun disableChatLock(): Boolean = change {
        it.copy(chatEnabled = false, threads = emptyMap())
    }

    suspend fun lockChat(conversation: Conversation): Boolean = change {
        require(it.chatEnabled && conversation.id.toLongOrNull()?.let { id -> id > 0 } == true)
        val thread = LockedThread(
            address = normalizePrivacyAddress(conversation.phoneNumber).takeUnless { conversation.isGroup },
            group = conversation.isGroup
        )
        it.copy(threads = it.threads + (conversation.id to thread))
    }

    suspend fun unlockChatPermanently(threadId: String): Boolean = change {
        it.copy(threads = it.threads - threadId)
    }

    suspend fun updateOptions(transform: (PrivacyOptions) -> PrivacyOptions): Boolean =
        change {
            val next = transform(it.options)
            if (next.biometrics && !it.options.biometrics) PrivacyBiometricKey.enroll(context)
            it.copy(options = next)
        }

    internal suspend fun <T> runBackupWhenUnprotected(operation: suspend () -> Result<T>): Result<T>? {
        state.first { it.ready }
        return lock.withLock {
            val protection = _state.value
            if (protection.unavailable || protection.appEnabled || protection.hasLockedChats) null else operation()
        }
    }

    private suspend fun change(transform: (PrivacyRecord) -> PrivacyRecord): Boolean {
        return try {
            state.first { it.ready }
            withContext(Dispatchers.IO) {
                lock.withLock {
                    if (_state.value.unavailable) return@withLock false
                    val previous = saved
                    val candidate = transform(saved)
                    commit(candidate)
                    if (candidate != previous) {
                        _state.update { it.copy(epoch = it.epoch + 1) }
                        if (candidate.appEnabled && !previous.appEnabled ||
                            candidate.threads.keys.any { it !in previous.threads } ||
                            candidate.options.hideNotifications && !previous.options.hideNotifications
                        ) {
                            context.getSystemService(NotificationManager::class.java)?.cancelAll()
                            NotificationHelper.clearConversationShortcuts(context)
                            SmsReceiver.clearAllHistory()
                        }
                    }
                    true
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private fun commit(record: PrivacyRecord) {
        if (record != saved) {
            storage.write(record)
            saved = record
        }
        publish()
    }

    private fun publish(forceLock: Boolean = false) {
        _state.update {
            PrivacyState(
                ready = true,
                appEnabled = saved.appEnabled,
                chatEnabled = saved.chatEnabled,
                sharedPin = saved.sharedPin,
                appPinLength = saved.appPin?.length ?: 0,
                chatPinLength = (if (saved.sharedPin) saved.appPin else saved.chatPin)?.length ?: 0,
                appLocked = saved.appEnabled && (forceLock || it.appLocked),
                epoch = it.epoch,
                options = saved.options,
                lockedIds = saved.threads.keys,
                verifiedAddresses = saved.threads.mapNotNull { (id, thread) -> thread.address?.let { id to it } }.toMap(),
                appCooldownUntil = saved.appAttempts.until,
                chatCooldownUntil = if (saved.sharedPin) saved.appAttempts.until else saved.chatAttempts.until
            )
        }
    }

    private fun rebase(attempts: PinAttempts, now: Long): PinAttempts {
        if (attempts.waitMillis == 0L) return attempts
        val restarted = now < attempts.recordedAt ||
            (bootCount >= 0 && attempts.bootCount >= 0 && bootCount != attempts.bootCount)
        return if (restarted) attempts.copy(recordedAt = now, bootCount = bootCount) else attempts
    }
}

internal fun lockoutDuration(failures: Int): Long =
    if (failures < 5) 0L else (30_000L shl (failures - 5).coerceAtMost(5)).coerceAtMost(900_000L)

private fun createVerifier(pin: CharArray): PinVerifier {
    require(pin.size in listOf(4, 6) && pin.all { it in '0'..'9' })
    val salt = ByteArray(16).also(SecureRandom()::nextBytes)
    val candidate = derivePin(pin, salt)
    return try {
        PinVerifier(pin.size, Base64.encodeToString(salt, Base64.NO_WRAP), Base64.encodeToString(candidate, Base64.NO_WRAP))
    } finally {
        candidate.fill(0)
    }
}

private fun PinVerifier.matches(pin: CharArray): Boolean {
    val saltBytes = Base64.decode(salt, Base64.NO_WRAP)
    val expected = Base64.decode(verifier, Base64.NO_WRAP)
    val actual = derivePin(pin, saltBytes)
    return try {
        MessageDigest.isEqual(expected, actual) && pin.size == length
    } finally {
        expected.fill(0)
        actual.fill(0)
    }
}

private fun derivePin(pin: CharArray, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(pin, salt, 310_000, 256)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

private class PrivacyStorage(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "privacy-v1"))
    private val keyAlias = "${context.packageName}.privacy.v1"

    fun read(): PrivacyRecord {
        val data = try {
            file.readFully()
        } catch (missing: java.io.FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return PrivacyRecord()
        }
        require(data.size >= 29 && data[0] == 1.toByte())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, data, 1, 12))
        val bytes = cipher.doFinal(data, 13, data.size - 13)
        return try {
            Json.decodeFromString(bytes.decodeToString())
        } finally {
            bytes.fill(0)
        }
    }

    fun write(record: PrivacyRecord) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        val bytes = Json.encodeToString(record).encodeToByteArray()
        val ciphertext = try {
            cipher.doFinal(bytes)
        } finally {
            bytes.fill(0)
        }
        val stream = file.startWrite()
        try {
            stream.write(1)
            stream.write(cipher.iv)
            stream.write(ciphertext)
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(
                keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
}

internal object PrivacyBiometricKey {
    private fun alias(context: Context) = "${context.packageName}.privacy.biometric.v1"

    fun enroll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) error("Strong biometric authentication is unavailable.")
        val keyAlias = alias(context)
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(keyAlias)) store.deleteEntry(keyAlias)
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build())
            generateKey()
        }
    }

    fun authenticationCipher(context: Context): Cipher? = runCatching {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = store.getKey(alias(context), null) as? SecretKey ?: return null
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }.getOrNull()
}
