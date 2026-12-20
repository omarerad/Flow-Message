package com.flowmessage

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.SystemNavigator
import com.flowmessage.ui.screens.onboarding.OnboardingProgress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class WallpaperRestartTest {
    @Test
    fun wallpaperToggleRestartsBackIntoAppearanceInBothDirections() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as FlowMessageApp
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val wallpaperLabel = app.getString(R.string.appearance_wallpaper_background)
        val systemWallpaperLabel = app.getString(R.string.appearance_wallpaper_system_active)
        val repository = app.settingsRepository
        OnboardingProgress.open(app)?.complete(skipped = false)
        val previousSettings = runBlocking { repository.getSettings() }
        var activity: MainActivity? = null

        try {
            runBlocking {
                repository.updateSettings {
                    it.copy(
                        style = SurfaceStyle.MICA,
                        wallpaperBackground = false,
                        useSystemWallpaper = true,
                        activeCustomThemeId = null,
                        collectionThemeId = null
                    )
                }
            }
            val openAppearance = Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SystemNavigator.EXTRA_RESTORE_APPEARANCE, true)
            activity = instrumentation.startActivitySync(openAppearance) as MainActivity
            waitFor("Appearance before enabling wallpaper") {
                findWallpaperSwitch(automation, wallpaperLabel, checked = false)
            }
            // Accessibility can expose Appearance before the Android 11 launch transition
            // stops blending the activity with the launcher. Wait for a stable baseline.
            var previousSamples: List<Int>? = null
            var stableSince = SystemClock.uptimeMillis()
            val withoutWallpaper = waitFor("A settled Appearance background with wallpaper off") {
                val samples = backgroundSamples(automation)
                val now = SystemClock.uptimeMillis()
                if (samples != previousSamples) {
                    previousSamples = samples
                    stableSince = now
                }
                samples.takeIf { now - stableSince >= 500 }
            }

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
                if (enabled) {
                    waitFor("Appearance showing the system wallpaper source") {
                        accessibilityNodes(automation).firstOrNull {
                            it.isVisibleToUser && it.text?.toString() == systemWallpaperLabel
                        }
                    }
                }
                var showsWallpaper = false
                var changed = 0
                waitFor({
                    "Wallpaper visibility after restarting with wallpaper $direction " +
                        "(window flag: $showsWallpaper, changed samples: $changed)"
                }) {
                    instrumentation.runOnMainSync {
                        showsWallpaper = restarted.window.attributes.flags and
                            WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER != 0
                    }
                    changed = backgroundSamples(automation).zip(withoutWallpaper).count { (current, before) ->
                        colorDistance(current, before) >= 36
                    }
                    Unit.takeIf { showsWallpaper == enabled && (changed >= 12) == enabled }
                }
                // An in-place recreation on the next toggle must not inherit the previous restart marker.
                instrumentation.runOnMainSync {
                    restarted.intent.removeExtra(SystemNavigator.EXTRA_SMOOTH_RESTART)
                }
            }
            pressBack(automation)
            waitFor("Settings after pressing Back from Appearance") {
                visibleLabel(automation, app.getString(R.string.general_settings))
            }
            pressBack(automation)
            waitForInboxOverflow(automation, app)

            if (android.os.Build.VERSION.SDK_INT in 30..32) {
                runBlocking { repository.updateSettings { it.copy(wallpaperBackground = true) } }
                val openInbox = Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                activity = instrumentation.startActivitySync(openInbox) as MainActivity
                val overflow = waitForInboxOverflow(automation, app)
                waitFor("Fine dithering in the rendered wallpaper") {
                    withScreenPixels(automation) { pixels ->
                        val x = pixels.width * 2 / 100
                        val y = pixels.height * 61 / 100
                        val changes = (1..64).count { offset ->
                            val left = Color.green(pixels.getPixel(x - 1, y + offset))
                            val center = Color.green(pixels.getPixel(x, y + offset))
                            val right = Color.green(pixels.getPixel(x + 1, y + offset))
                            abs(center * 2 - left - right) >= 2
                        }
                        Unit.takeIf { changes >= 8 }
                    }
                }
                clickSwitch(automation, overflow)
                val menuOpenedAt = SystemClock.uptimeMillis()
                val firstRow = waitFor("First overflow action") {
                    visibleLabel(automation, app.getString(R.string.date_filter))
                }
                val nextRow = waitFor("Second overflow action") {
                    visibleLabel(automation, app.getString(R.string.notes_reminders))
                }
                val thirdRow = waitFor("Third overflow action") {
                    visibleLabel(automation, app.getString(R.string.menu_scheduled))
                }
                val lastRow = waitFor("Last overflow action") {
                    visibleLabel(automation, app.getString(R.string.settings))
                }
                val rows = listOf(firstRow, nextRow, thirdRow, lastRow).map { Rect().also(it::getBoundsInScreen) }
                waitFor("Wallpaper color visible through the tinted overflow panel") {
                    // Opaque panels also transmit color while fading in. Check the settled surface.
                    if (SystemClock.uptimeMillis() - menuOpenedAt < 600) return@waitFor null
                    withScreenPixels(automation) { pixels ->
                        val swatches = rows.take(3).zipWithNext().flatMap { (above, below) ->
                            val y = (above.bottom + below.top) / 2
                            listOf(8, 16, 24).map { offset -> pixels.getPixel(above.left + offset, y) }
                        } + pixels.getPixel(rows.last().left + 8, rows.last().bottom + 4)
                        // Dither contributes only a few levels. A solid panel cannot carry
                        // the broader color variation of the wallpaper across these gaps.
                        Unit.takeIf { swatches.any { colorDistance(it, swatches.first()) > 12 } }
                    }
                }
            }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            runBlocking {
                repository.updateSettings {
                    it.copy(
                        style = previousSettings.style,
                        wallpaperBackground = previousSettings.wallpaperBackground,
                        useSystemWallpaper = previousSettings.useSystemWallpaper,
                        activeCustomThemeId = previousSettings.activeCustomThemeId,
                        collectionThemeId = previousSettings.collectionThemeId
                    )
                }
            }
        }
    }

    private fun visibleLabel(automation: UiAutomation, label: String) =
        accessibilityNodes(automation).firstOrNull {
            it.isVisibleToUser && (it.text?.toString() == label || it.contentDescription?.toString() == label)
        }

    private fun waitForInboxOverflow(automation: UiAutomation, app: FlowMessageApp): AccessibilityNodeInfo {
        val upgradeTitle = app.getString(R.string.about_upgraded)
        val continueLabel = app.getString(R.string.about_continue)
        return waitFor("Inbox overflow button") {
            if (visibleLabel(automation, upgradeTitle) != null) {
                visibleLabel(automation, continueLabel)?.let { clickSwitch(automation, it) }
                null
            } else {
                visibleLabel(automation, app.getString(R.string.more_options))
            }
        }
    }

    private fun pressBack(automation: UiAutomation) {
        AutoCloseInputStream(automation.executeShellCommand("input keyevent KEYCODE_BACK")).use { it.readBytes() }
    }

    private fun colorDistance(current: Int, before: Int) =
        abs(Color.red(current) - Color.red(before)) +
            abs(Color.green(current) - Color.green(before)) +
            abs(Color.blue(current) - Color.blue(before))

    private fun backgroundSamples(automation: UiAutomation): List<Int> = withScreenPixels(automation) { pixels ->
        // Sample both gutters outside settings cards, system bars and switch animations.
        (20..85 step 2).flatMap { y ->
            listOf(1, 98).map { x -> pixels.getPixel(pixels.width * x / 100, pixels.height * y / 100) }
        }
    }

    private fun <T> withScreenPixels(automation: UiAutomation, read: (Bitmap) -> T): T {
        val screenshot = checkNotNull(automation.takeScreenshot())
        val readable = if (screenshot.config == Bitmap.Config.HARDWARE) {
            checkNotNull(screenshot.copy(Bitmap.Config.ARGB_8888, false))
        } else screenshot
        try {
            return read(readable)
        } finally {
            if (readable !== screenshot) readable.recycle()
            screenshot.recycle()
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
        for (node in accessibilityNodes(automation)) {
            if (node.contentDescription?.toString() == label || node.text?.toString() == label) {
                // Older Android versions expose the switch label as a child of the checkable control.
                var control: AccessibilityNodeInfo? = node
                while (control != null && !control.isCheckable) control = control.parent
                if (control?.isVisibleToUser == true && control.isEnabled && control.isChecked == checked) {
                    return control
                }
            }
        }
        return null
    }

    private fun accessibilityNodes(automation: UiAutomation) = sequence {
        val root = automation.rootInActiveWindow ?: return@sequence
        val pending = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (pending.isNotEmpty()) {
            val node = pending.removeFirst()
            yield(node)
            repeat(node.childCount) { node.getChild(it)?.let(pending::addLast) }
        }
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

    private fun <T : Any> waitFor(description: String, read: () -> T?): T = waitFor({ description }, read)

    private fun <T : Any> waitFor(description: () -> String, read: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + 12_000
        do {
            read()?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for ${description()}")
    }
}
