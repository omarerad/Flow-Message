package com.flowmessage.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.model.LauncherAppName
import com.flowmessage.data.model.LauncherIconStyle
import com.flowmessage.data.model.LauncherIconStyle.*

internal object LauncherIcon {
    data class Option(val label: String, val alias: String, @field:DrawableRes val preview: Int)

    val options = mapOf(
        DEFAULT to Option("Default", "StandardLauncher", R.mipmap.ic_launcher),
        RETRO to Option("Retro", "RetroLauncher", R.mipmap.ic_launcher_retro),
        CORAL_WAVE to Option("Coral Wave", "CoralWaveLauncher", R.drawable.ic_launcher_coral_wave_preview),
        LIME_WAVE to Option("Lime Wave", "LimeWaveLauncher", R.drawable.ic_launcher_lime_wave_preview),
        OCEAN_WAVE to Option("Ocean Wave", "OceanWaveLauncher", R.drawable.ic_launcher_ocean_wave_preview),
        CREAM_WAVE to Option("Cream Wave", "CreamWaveLauncher", R.drawable.ic_launcher_cream_wave_preview),
        TANGERINE to Option("Tangerine", "TangerineLauncher", R.drawable.ic_launcher_tangerine_preview),
        EMBER to Option("Ember", "EmberLauncher", R.drawable.ic_launcher_ember_preview),
        MINT to Option("Mint", "MintLauncher", R.drawable.ic_launcher_mint_preview),
        SUNSET to Option("Sunset", "SunsetLauncher", R.drawable.ic_launcher_sunset_preview),
        LAGOON to Option("Lagoon", "LagoonLauncher", R.drawable.ic_launcher_lagoon_preview)
    )

    fun apply(context: Context, icon: LauncherIconStyle, name: LauncherAppName) {
        val manager = context.packageManager
        val namespace = MainActivity::class.java.name.substringBeforeLast('.')
        val chosenAlias = options.getValue(icon).alias + name.aliasSuffix
        val defaultAlias = options.getValue(DEFAULT).alias
        val target = ComponentName(context.packageName, "$namespace.$chosenAlias")
        val launcherIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        @Suppress("DEPRECATION")
        val enabledAliases = manager.queryIntentActivities(launcherIntent, 0).map {
            ComponentName(it.activityInfo.packageName, it.activityInfo.name)
        }
        val others = enabledAliases.filter { it != target }
        val changes = buildList {
            // Older Android releases apply these changes one at a time.
            if (target !in enabledAliases) {
                val state = if (chosenAlias == defaultAlias) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                add(target to state)
            }
            for (component in others) {
                val state = if (component.className == "$namespace.$defaultAlias") {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                } else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                add(component to state)
            }
        }
        if (changes.isEmpty()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.setComponentEnabledSettings(changes.map { (component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            changes.forEach { (component, state) ->
                manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
