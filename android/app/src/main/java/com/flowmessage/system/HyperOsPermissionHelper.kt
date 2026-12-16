package com.flowmessage.system

import android.app.AppOpsManager
import android.content.Context
import android.os.Build

internal object HyperOsPermissionHelper {
    private const val SHOW_WHEN_LOCKED = 10020
    private const val BACKGROUND_START_ACTIVITY = 10021

    fun needsReview(context: Context): Boolean {
        val xiaomiBrands = setOf("xiaomi", "redmi", "poco")
        if (Build.MANUFACTURER.lowercase() !in xiaomiBrands && Build.BRAND.lowercase() !in xiaomiBrands) {
            return false
        }
        return runCatching {
            val appOps = context.getSystemService(AppOpsManager::class.java)
            val check = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val uid = context.applicationInfo.uid
            listOf(SHOW_WHEN_LOCKED, BACKGROUND_START_ACTIVITY).any { op ->
                check.invoke(appOps, op, uid, context.packageName) != AppOpsManager.MODE_ALLOWED
            }
        }.getOrDefault(true)
    }
}
