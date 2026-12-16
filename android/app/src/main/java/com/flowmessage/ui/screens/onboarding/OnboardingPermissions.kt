package com.flowmessage.ui.screens.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.flowmessage.R
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.SystemNavigator

internal enum class OnboardingPermission(
    @StringRes val title: Int,
    @StringRes val description: Int? = null,
    val runtimePermission: String? = null
) {
    SMS(R.string.onboarding_messaging_action),
    READ_SMS(R.string.onboarding_read_sms, R.string.onboarding_read_sms_description, Manifest.permission.READ_SMS),
    NOTIFICATIONS(R.string.onboarding_notifications_action, runtimePermission = Manifest.permission.POST_NOTIFICATIONS),
    CONTACTS(R.string.onboarding_contacts, R.string.onboarding_contacts_description, Manifest.permission.READ_CONTACTS),
    BACKGROUND(R.string.onboarding_background_action, R.string.onboarding_background_description)
}

internal fun hasRuntimePermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

internal fun hasBackgroundAccess(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) == true

@Composable
internal fun rememberOnboardingPermissions(
    activity: Activity,
    smsRepository: SmsRepository,
    navigator: SystemNavigator,
    onLeaveOnboarding: () -> Unit
): Pair<Set<OnboardingPermission>, (OnboardingPermission) -> Unit> {
    var revision by remember { mutableIntStateOf(0) }
    var requested by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var awaitingPermission by remember { mutableStateOf(false) }
    val runtimeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingPermission = false
        revision++
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingPermission = false
        smsRepository.refreshDefaultSmsStatus()
        revision++
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        awaitingPermission = false
        revision++
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!awaitingPermission && !activity.isChangingConfigurations) onLeaveOnboarding()
    }

    val granted = remember(activity, revision) {
        OnboardingPermission.entries.filterTo(mutableSetOf()) { item ->
            when (item) {
                OnboardingPermission.SMS -> NotificationHelper.isDefaultSmsApp(activity)
                OnboardingPermission.NOTIFICATIONS -> NotificationManagerCompat.from(activity).areNotificationsEnabled()
                OnboardingPermission.BACKGROUND -> hasBackgroundAccess(activity)
                else -> hasRuntimePermission(activity, checkNotNull(item.runtimePermission))
            }
        }
    }
    return granted to request@{ item ->
        if (item in granted) return@request
        if (item == OnboardingPermission.READ_SMS && !NotificationHelper.isDefaultSmsApp(activity)) return@request
        awaitingPermission = true
        val launched = when (item) {
            OnboardingPermission.SMS -> {
                val intent = smsRepository.buildDefaultSmsRoleIntent()
                (intent != null && runCatching { smsLauncher.launch(intent) }.isSuccess) ||
                    navigator.openDefaultAppsSettings()
            }
            OnboardingPermission.BACKGROUND -> navigator.openBatterySettings()
            else -> {
                val permission = checkNotNull(item.runtimePermission)
                val useSettings = item == OnboardingPermission.NOTIFICATIONS &&
                    (Build.VERSION.SDK_INT < 33 || hasRuntimePermission(activity, permission)) ||
                    permission in requested && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                if (useSettings) {
                    if (item == OnboardingPermission.NOTIFICATIONS) navigator.openAppNotificationSettings()
                    else navigator.openAppDetailsSettings()
                } else {
                    if (permission !in requested) requested = ArrayList(requested + permission)
                    runCatching { runtimeLauncher.launch(permission) }.isSuccess
                }
            }
        }
        if (!launched) awaitingPermission = false
    }
}
