package com.flowmessage.system

import android.app.Activity
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.flowmessage.MainActivity
import com.flowmessage.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemNavigator @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    fun openChannelNotificationSettings(): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.getActiveIncomingChannelId(context))
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            openAppNotificationSettings()
        }
    }

    fun openAppNotificationSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            openAppDetailsSettings()
        }
    }

    fun openAppDetailsSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openBatterySettings(): Boolean = try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        openAppDetailsSettings()
    }

    internal fun openHyperOsPermissions(): Boolean {
        val editor = Intent("miui.intent.action.APP_PERM_EDITOR")
            .putExtra("extra_pkgname", context.packageName)
        val explicitEditor = Intent(editor).setClassName(
            "com.miui.securitycenter",
            "com.miui.permcenter.permissions.PermissionsEditorActivity"
        )
        return launchExternalIntent(explicitEditor) || launchExternalIntent(editor) || openAppDetailsSettings()
    }

    fun resolveTtsSettingsIntent(): Intent? {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent("android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (candidate in candidates) {
            try {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (candidate.resolveActivity(context.packageManager) != null) {
                    return candidate
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun launchExternalIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openTtsSettings(): Boolean {
        val intent = resolveTtsSettingsIntent() ?: return false
        return launchExternalIntent(intent)
    }

    fun openDefaultAppsSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            openAppDetailsSettings()
        }
    }

    /**
     * Smoothly restarts the app's Activity task with a gentle crossfade transition
     * so Wallpaper Background window flags attach/detach immediately on a fresh window.
     */
    fun smoothRestart(
        restoreAppearance: Boolean = false,
        restartToast: String? = null,
        restoreCustomWallpaper: Boolean = false,
        activity: Activity? = null
    ): Boolean {
        return try {
            // Launcher aliases live in a separate task. Restart the task that owns the app window.
            val componentName = ComponentName(context, MainActivity::class.java)
            val restartIntent = Intent.makeRestartActivityTask(componentName).apply {
                putExtra(EXTRA_SMOOTH_RESTART, true)
                putExtra(EXTRA_RESTORE_APPEARANCE, restoreAppearance)
                putExtra(EXTRA_RESTORE_CUSTOM_WALLPAPER, restoreCustomWallpaper)
                if (!restartToast.isNullOrBlank()) {
                    putExtra(EXTRA_RESTART_TOAST, restartToast)
                }
            }
            val launchContext = activity ?: context
            val options = ActivityOptions.makeCustomAnimation(
                launchContext,
                R.anim.smooth_restart_enter,
                R.anim.smooth_restart_exit
            ).toBundle()
            launchContext.startActivity(restartIntent, options)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun restartApp(): Boolean {
        return smoothRestart(restoreAppearance = false, restartToast = null)
    }

    companion object {
        const val EXTRA_SMOOTH_RESTART = "extra_smooth_restart"
        const val EXTRA_RESTORE_CUSTOM_WALLPAPER = "extra_restore_custom_wallpaper"
        const val EXTRA_RESTORE_APPEARANCE = "extra_restore_appearance"
        const val EXTRA_RESTART_TOAST = "extra_restart_toast"
    }
}
