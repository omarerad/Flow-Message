package com.flowmessage.system

import com.flowmessage.R
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class MmsCapabilities(
    val isSupported: Boolean,
    val reasonIfUnsupported: String? = null,
    val subId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    val maxMessageSizeBytes: Int = DEFAULT_MAX_MESSAGE_SIZE_BYTES,
    val maxImageWidth: Int = DEFAULT_MAX_IMAGE_WIDTH,
    val maxImageHeight: Int = DEFAULT_MAX_IMAGE_HEIGHT,
    val groupMmsEnabled: Boolean = true,
    val recipientLimit: Int = DEFAULT_RECIPIENT_LIMIT,
    val userAgent: String? = null,
    val uaProfUrl: String? = null
) {
    companion object {
        const val DEFAULT_MAX_MESSAGE_SIZE_BYTES = 307_200 // Conservative 300 KB fallback
        const val DEFAULT_MAX_IMAGE_WIDTH = 1024
        const val DEFAULT_MAX_IMAGE_HEIGHT = 1024
        const val DEFAULT_RECIPIENT_LIMIT = 20
    }
}

@Singleton
class MmsCapabilityChecker @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    fun check(requestedSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID): MmsCapabilities {
        val pm = context.packageManager
        val hasTelephonyMessaging = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING) ||
                pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        } else {
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        }
        if (!hasTelephonyMessaging) {
            return MmsCapabilities(
                isSupported = false,
                reasonIfUnsupported = AppLocales.localizedContext(context).getString(R.string.mms_device_unavailable)
            )
        }

        if (!NotificationHelper.isDefaultSmsApp(context)) {
            return MmsCapabilities(
                isSupported = false,
                reasonIfUnsupported = AppLocales.localizedContext(context).getString(R.string.mms_default_sms_required)
            )
        }

        val resolvedSubId = resolveActiveSubId(requestedSubId)
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPhoneState) {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val activeInfo = runCatching {
                if (resolvedSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && resolvedSubId > 0) {
                    subManager?.getActiveSubscriptionInfo(resolvedSubId)
                } else {
                    subManager?.activeSubscriptionInfoList?.firstOrNull()
                }
            }.getOrNull()

            if (activeInfo == null) {
                return MmsCapabilities(
                    isSupported = false,
                    reasonIfUnsupported = AppLocales.localizedContext(context).getString(R.string.mms_no_sim),
                    subId = resolvedSubId
                )
            }
        }

        val smsManager = resolveSmsManager(resolvedSubId)
        val carrierConfig: Bundle = runCatching { smsManager.carrierConfigValues }.getOrNull() ?: Bundle.EMPTY

        val mmsEnabled = if (carrierConfig.containsKey(SmsManager.MMS_CONFIG_MMS_ENABLED)) {
            carrierConfig.getBoolean(SmsManager.MMS_CONFIG_MMS_ENABLED, true)
        } else {
            true
        }

        if (!mmsEnabled) {
            return MmsCapabilities(
                isSupported = false,
                reasonIfUnsupported = AppLocales.localizedContext(context).getString(R.string.mms_carrier_disabled),
                subId = resolvedSubId
            )
        }

        val maxMessageSize = carrierConfig.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 0)
            .takeIf { it > 0 } ?: MmsCapabilities.DEFAULT_MAX_MESSAGE_SIZE_BYTES
        val maxWidth = carrierConfig.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_WIDTH, 0)
            .takeIf { it > 0 } ?: MmsCapabilities.DEFAULT_MAX_IMAGE_WIDTH
        val maxHeight = carrierConfig.getInt(SmsManager.MMS_CONFIG_MAX_IMAGE_HEIGHT, 0)
            .takeIf { it > 0 } ?: MmsCapabilities.DEFAULT_MAX_IMAGE_HEIGHT
        val groupMmsEnabled = if (carrierConfig.containsKey(SmsManager.MMS_CONFIG_GROUP_MMS_ENABLED)) {
            carrierConfig.getBoolean(SmsManager.MMS_CONFIG_GROUP_MMS_ENABLED, true)
        } else {
            true
        }
        val recipientLimit = carrierConfig.getInt(SmsManager.MMS_CONFIG_RECIPIENT_LIMIT, 0)
            .takeIf { it > 0 } ?: MmsCapabilities.DEFAULT_RECIPIENT_LIMIT
        val userAgent = carrierConfig.getString(SmsManager.MMS_CONFIG_USER_AGENT)?.takeIf { it.isNotBlank() }
        val uaProfUrl = carrierConfig.getString(SmsManager.MMS_CONFIG_UA_PROF_URL)?.takeIf { it.isNotBlank() }

        return MmsCapabilities(
            isSupported = true,
            reasonIfUnsupported = null,
            subId = resolvedSubId,
            maxMessageSizeBytes = maxMessageSize,
            maxImageWidth = maxWidth,
            maxImageHeight = maxHeight,
            groupMmsEnabled = groupMmsEnabled,
            recipientLimit = recipientLimit,
            userAgent = userAgent,
            uaProfUrl = uaProfUrl
        )
    }

    fun resolveActiveSubId(requestedSubId: Int, simSlot: Int? = null): Int {
        val canRead = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val slots = if (canRead) runCatching {
            context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList
                ?.associate { it.simSlotIndex + 1 to it.subscriptionId }
        }.getOrNull() else null
        return selectMmsSubscription(requestedSubId, simSlot, SubscriptionManager.getDefaultSmsSubscriptionId(), slots)
    }

    fun resolveSmsManager(subId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && subId > 0) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
        } else if (subId > 0) {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }
}

// Slot numbers in the composer are one-based. Never silently move a send to another SIM.
internal fun selectMmsSubscription(requested: Int, slot: Int?, default: Int, active: Map<Int, Int>?): Int {
    val invalid = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    if (requested > 0) return if (active == null || requested in active.values) requested else invalid
    if (slot != null && slot > 0 && active != null) return active[slot] ?: invalid
    if (slot != null && slot > 1 && active == null) return invalid
    if (default > 0 && (active == null || default in active.values)) return default
    return active?.values?.singleOrNull() ?: invalid
}
