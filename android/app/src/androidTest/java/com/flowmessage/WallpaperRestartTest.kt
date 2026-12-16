package com.flowmessage

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.SystemNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperRestartTest {
    @Test
    fun wallpaperToggleRestartsBackIntoAppearanceInBothDirections() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as FlowMessageApp
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val wallpaperLabel = app.getString(R.string.appearance_wallpaper_background)
        val repository = app.settingsRepository
        val previousSettings = runBlocking { repository.getSettings() }
        var activity: MainActivity? = null

        try {
            runBlocking {
                repository.updateSettings {
                    it.copy(
                        style = SurfaceStyle.MICA,
                        wallpaperBackground = false,
                        activeCustomThemeId = null,
                        collectionThemeId = null
                    )
                }
            }
            val openAppearance = Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, true)
            activity = instrumentation.startActivitySync(openAppearance) as MainActivity

            for (enabled in listOf(true, false)) {
                val direction = if (enabled) "on" else "off"
                val originalActivity = activity
                val toggle = waitFor("Wallpaper background switch before turning $direction") {
                    findWallpaperSwitch(automation, wallpaperLabel, checked = !enabled)
                }
                clickSwitch(automation, toggle)

                val restarted = waitFor("A fresh activity after turning wallpaper $direction") {
                    resumedMainActivity(instrumentation)?.takeUnless { it === originalActivity }
                }
                activity = restarted
                assertTrue(
                    "Turning wallpaper $direction must launch the smooth restart",
                    restarted.intent.getBooleanExtra(SystemNavigator.EXTRA_SMOOTH_RESTART, false)
                )
                assertTrue(
                    "The restart must reopen Appearance",
                    restarted.intent.getBooleanExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, false)
                )
                assertEquals(enabled, runBlocking { repository.getSettings().wallpaperBackground })
                waitFor("Wallpaper background switch after turning $direction") {
                    findWallpaperSwitch(automation, wallpaperLabel, checked = enabled)
                }
                // An in-place recreation on the next toggle must not inherit the previous restart marker.
                instrumentation.runOnMainSync {
                    restarted.intent.removeExtra(SystemNavigator.EXTRA_SMOOTH_RESTART)
                }
            }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            runBlocking {
                repository.updateSettings {
                    it.copy(
                        style = previousSettings.style,
                        wallpaperBackground = previousSettings.wallpaperBackground,
                        activeCustomThemeId = previousSettings.activeCustomThemeId,
                        collectionThemeId = previousSettings.collectionThemeId
                    )
                }
            }
        }
    }

    private fun resumedMainActivity(instrumentation: Instrumentation): MainActivity? {
        var activity: MainActivity? = null
        instrumentation.runOnMainSync {
            activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>()
                .singleOrNull()
        }
        return activity
    }

    private fun findWallpaperSwitch(
        automation: UiAutomation,
        label: String,
        checked: Boolean
    ): AccessibilityNodeInfo? {
        val root = automation.rootInActiveWindow ?: return null
        val pending = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (pending.isNotEmpty()) {
            val node = pending.removeFirst()
            if (node.contentDescription?.toString() == label || node.text?.toString() == label) {
                // Older Android versions expose the switch label as a child of the checkable control.
                var control: AccessibilityNodeInfo? = node
                while (control != null && !control.isCheckable) control = control.parent
                if (control?.isVisibleToUser == true && control.isEnabled && control.isChecked == checked) {
                    return control
                }
            }
            repeat(node.childCount) { node.getChild(it)?.let(pending::addLast) }
        }
        return null
    }

    private fun clickSwitch(automation: UiAutomation, switch: AccessibilityNodeInfo) {
        if (runCatching { switch.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) return

        val bounds = Rect().also(switch::getBoundsInScreen)
        val downTime = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val tap = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0
            )
            try {
                tap.source = InputDevice.SOURCE_TOUCHSCREEN
                assertTrue("Could not tap the wallpaper switch", automation.injectInputEvent(tap, true))
            } finally {
                tap.recycle()
            }
        }
    }

    private fun <T : Any> waitFor(description: String, read: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + 12_000
        do {
            read()?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for $description")
    }
}
