package com.flowmessage.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledApp(val name: String, val code: Long) {
    companion object {
        @Suppress("DEPRECATION")
        fun read(context: Context): InstalledApp {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            return InstalledApp(info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info))
        }
    }
}

internal enum class Transfer { Idle, Downloading, Paused, Verifying, Ready, VerifyingInstall, AwaitingPermission, Installing, Failed }
internal enum class TransferError { Storage, Interrupted, Invalid, Permission, Installer }

internal data class UpdateState(
    val automatic: Boolean = false,
    val result: UpdateResult = UpdateResult.Idle,
    val release: UpdateRelease? = null,
    val transfer: Transfer = Transfer.Idle,
    val error: TransferError? = null,
    val downloaded: Long = 0,
    val total: Long? = null,
    val upgraded: Boolean = false,
    val dismissedInboxVersion: Long = 0
) {
    val inboxRelease: UpdateRelease?
        get() = release?.takeIf { automatic && !upgraded && it.metadata.versionCode > dismissedInboxVersion }
}

@Singleton
class UpdateManager @Inject internal constructor(
    @param:ApplicationContext private val context: Context,
    private val network: GitHubUpdates,
    private val apk: UpdateApk
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val preferences by lazy { context.getSharedPreferences("github_updates", Context.MODE_PRIVATE) }
    private val connectivity by lazy { context.getSystemService(ConnectivityManager::class.java) }
    val installed by lazy { InstalledApp.read(context) }
    private val mutableState = MutableStateFlow(UpdateState())
    internal val state = mutableState.asStateFlow()
    private var initialization: Job? = null
    private var currentCheck: Job? = null
    private var transfer: Job? = null
    private var cancelRequested = false

    fun foreground() {
        initialize()
        if (!FlowProject.githubUpdates) return
        scope.launch {
            initialization?.join()
            if (mutableState.value.automatic &&
                System.currentTimeMillis() - preferences.getLong("last_attempt", 0) >= DAY) {
                check()
            }
        }
    }

    private fun initialize() {
        if (initialization != null) return
        initialization = scope.launch {
            val (snapshot, needsCleanup) = withContext(Dispatchers.IO) {
                val version = installed.code
                // A pre-selection cache or a restored backup may target a different ABI.
                val abiOrder = Build.SUPPORTED_ABIS.joinToString(",")
                if (preferences.getString("abi_order", null) != abiOrder) {
                    preferences.edit().putString("abi_order", abiOrder)
                        .remove("release").remove("etag").remove("partial_key").remove("last_attempt").apply()
                }
                val previous = preferences.getLong("installed_code", 0)
                val upgraded = previous in 1L until version
                if (previous != version) {
                    preferences.edit().putLong("installed_code", version).putBoolean("show_whats_new", upgraded).apply()
                }
                val release = runCatching {
                    preferences.getString("release", null)?.let { releaseJson.decodeFromString<UpdateRelease>(it) }
                }.getOrNull()?.takeIf {
                    FlowProject.githubUpdates && it.metadata.validFor(context.packageName) &&
                        it.compareToInstalled(version, Build.VERSION.SDK_INT) == UpdateResult.Available
                }
                var status = Transfer.Idle
                var error: TransferError? = null
                if (release != null && previous == version) {
                    val file = apk.verifiedFile(context)
                    if (file.exists()) {
                        if (apk.verify(context, installed, release, file)) status = Transfer.Ready
                        else {
                            file.delete()
                            status = Transfer.Failed
                            error = TransferError.Invalid
                        }
                    } else if (apk.partialFile(context).length() in 1..release.metadata.apkSize &&
                        preferences.getString("partial_key", null) == release.metadata.sha256) status = Transfer.Paused
                }
                UpdateState(
                    automatic = FlowProject.githubUpdates && preferences.getBoolean("automatic", true),
                    result = if (release == null) UpdateResult.Idle else UpdateResult.Available,
                    release = release,
                    transfer = status,
                    error = error,
                    upgraded = preferences.getBoolean("show_whats_new", false),
                    dismissedInboxVersion = preferences.getLong("dismissed_inbox_version", 0)
                ) to (previous != version || release == null)
            }
            if (needsCleanup) withContext(Dispatchers.IO) { deleteDownloaded() }
            mutableState.value = snapshot
        }
    }

    internal fun setAutomatic(enabled: Boolean) {
        initialize()
        scope.launch {
            initialization?.join()
            if (!FlowProject.githubUpdates) return@launch
            preferences.edit().putBoolean("automatic", enabled).apply()
            mutableState.update { it.copy(automatic = enabled) }
        }
    }

    internal fun check() {
        initialize()
        if (currentCheck?.isActive == true || transfer?.isActive == true ||
            mutableState.value.transfer in setOf(Transfer.VerifyingInstall, Transfer.Installing)) return
        currentCheck = scope.launch {
            initialization?.join()
            val now = System.currentTimeMillis()
            if (!FlowProject.githubUpdates) {
                mutableState.update { it.copy(result = UpdateResult.NotConfigured) }
                return@launch
            }
            preferences.edit().putLong("last_attempt", now).apply()
            if (!hasInternetNetwork()) {
                mutableState.update { it.copy(result = UpdateResult.Offline) }
                return@launch
            }
            if (now < preferences.getLong("retry_at", 0)) {
                mutableState.update { it.copy(result = UpdateResult.RateLimited) }
                return@launch
            }
            val cached = runCatching {
                preferences.getString("release", null)?.let { releaseJson.decodeFromString<UpdateRelease>(it) }
            }.getOrNull()
            mutableState.update { it.copy(result = UpdateResult.Checking) }
            val result = network.latest(context.packageName, cached, preferences.getString("etag", null))
            val release = result.release
            val outcome = when {
                release != null -> release.compareToInstalled(installed.code, Build.VERSION.SDK_INT)
                result.result == UpdateResult.Unavailable && !hasInternetNetwork() -> UpdateResult.Offline
                else -> result.result
            }
            val available = outcome == UpdateResult.Available
            val clear = outcome in setOf(UpdateResult.UpToDate, UpdateResult.NoRelease, UpdateResult.Incompatible, UpdateResult.InvalidMetadata)
            if ((release != null && mutableState.value.release?.metadata != release.metadata) || clear) {
                withContext(Dispatchers.IO) { deleteDownloaded() }
                mutableState.update { it.copy(transfer = Transfer.Idle, error = null) }
            }
            when {
                release != null -> preferences.edit().putString("release", releaseJson.encodeToString(release))
                    .putString("etag", result.etag).apply()
                clear -> preferences.edit().remove("release").remove("etag").apply()
                result.result == UpdateResult.RateLimited -> preferences.edit().putLong("retry_at", result.retryAt).apply()
            }
            mutableState.update { it.copy(result = outcome, release = when {
                available -> release
                clear -> null
                else -> it.release
            }) }
        }
    }

    private fun hasInternetNetwork(): Boolean {
        val manager = connectivity ?: return true
        val active = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(active)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    internal fun isMetered(): Boolean = connectivity?.isActiveNetworkMetered == true

    internal fun download() {
        val candidate = mutableState.value.release ?: return
        if (!FlowProject.githubUpdates || transfer?.isActive == true || currentCheck?.isActive == true ||
            mutableState.value.transfer !in setOf(Transfer.Idle, Transfer.Paused, Transfer.Failed)) return
        cancelRequested = false
        transfer = scope.launch {
            mutableState.update { it.copy(transfer = Transfer.Downloading, error = null, downloaded = 0, total = null) }
            try {
                if (preferences.getString("partial_key", null) != candidate.metadata.sha256) {
                    withContext(Dispatchers.IO) { deleteDownloaded() }
                    preferences.edit().putString("partial_key", candidate.metadata.sha256).apply()
                }
                apk.download(context, installed, candidate) { bytes, total ->
                    mutableState.update {
                        it.copy(transfer = if (bytes == candidate.metadata.apkSize) Transfer.Verifying else Transfer.Downloading,
                            downloaded = bytes, total = total)
                    }
                }
                preferences.edit().remove("partial_key").apply()
                mutableState.update { it.copy(transfer = Transfer.Ready) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: InsufficientUpdateSpace) {
                mutableState.update { it.copy(transfer = Transfer.Failed, error = TransferError.Storage) }
            } catch (_: InvalidRelease) {
                withContext(Dispatchers.IO) { deleteDownloaded() }
                mutableState.update { it.copy(transfer = Transfer.Failed, error = TransferError.Invalid) }
            } catch (_: java.io.IOException) {
                mutableState.update { it.copy(transfer = Transfer.Paused, error = TransferError.Interrupted) }
            }
        }
    }

    internal fun cancelDownload() {
        if (cancelRequested) return
        val running = transfer
        cancelRequested = true
        val cleanup = scope.launch {
            running?.cancel()
            running?.join()
            withContext(Dispatchers.IO) { deleteDownloaded() }
            mutableState.update { it.copy(transfer = Transfer.Idle, error = null, downloaded = 0, total = null) }
            cancelRequested = false
        }
        transfer = cleanup
    }

    internal fun permissionReturned() {
        if (mutableState.value.transfer == Transfer.AwaitingPermission) {
            val granted = context.packageManager.canRequestPackageInstalls()
            mutableState.update { it.copy(transfer = Transfer.Ready, error = if (granted) null else TransferError.Permission) }
        }
    }

    internal fun installationReturned(resultCode: Int) {
        mutableState.update {
            if (it.transfer == Transfer.Installing) {
                it.copy(transfer = Transfer.Ready, error =
                    if (resultCode == Activity.RESULT_OK || resultCode == Activity.RESULT_CANCELED) null else TransferError.Installer)
            } else it
        }
    }

    internal suspend fun installationIntent(): Intent? {
        val candidate = mutableState.value.release ?: return null
        if (!FlowProject.githubUpdates || mutableState.value.transfer != Transfer.Ready || currentCheck?.isActive == true) return null
        mutableState.update { it.copy(transfer = Transfer.VerifyingInstall, error = null) }
        val file = apk.verifiedFile(context)
        try {
            if (!apk.verify(context, installed, candidate, file)) {
                withContext(Dispatchers.IO) { deleteDownloaded() }
                mutableState.update { it.copy(transfer = Transfer.Failed, error = TransferError.Invalid) }
                return null
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                mutableState.update { it.copy(transfer = Transfer.AwaitingPermission) }
                return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            mutableState.update { it.copy(transfer = Transfer.Installing) }
            @Suppress("DEPRECATION")
            return Intent(Intent.ACTION_INSTALL_PACKAGE, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        } finally {
            mutableState.update { if (it.transfer == Transfer.VerifyingInstall) it.copy(transfer = Transfer.Ready) else it }
        }
    }

    internal fun cannotLaunchInstaller() {
        mutableState.update { it.copy(transfer = Transfer.Ready, error = TransferError.Installer) }
    }

    internal fun dismissUpgrade() {
        preferences.edit().putBoolean("show_whats_new", false).apply()
        mutableState.update { it.copy(upgraded = false) }
    }

    internal fun dismissInboxUpdate(versionCode: Long) {
        val dismissedVersion = maxOf(versionCode, mutableState.value.dismissedInboxVersion)
        preferences.edit().putLong("dismissed_inbox_version", dismissedVersion).apply()
        mutableState.update { it.copy(dismissedInboxVersion = dismissedVersion) }
    }

    private fun deleteDownloaded() {
        apk.partialFile(context).delete()
        apk.verifiedFile(context).delete()
        preferences.edit().remove("partial_key").apply()
    }

    private companion object {
        const val DAY = 24L * 60L * 60L * 1000L
    }
}
