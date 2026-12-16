package com.flowmessage.ui.screens.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowmessage.R

private data class Feature(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    @StringRes val description: Int,
    @StringRes val category: Int? = null,
    @StringRes val time: Int? = null
)

private val planningFeatures = listOf(
    Feature(R.drawable.hi_note01, R.string.onboarding_note_title, R.string.onboarding_note_body,
        category = R.string.onboarding_note),
    Feature(R.drawable.hi_clock01, R.string.onboarding_reminder_sender, R.string.onboarding_reminder_body,
        category = R.string.onboarding_reminder, time = R.string.onboarding_reminder_time),
    Feature(R.drawable.hi_calendar_clock, R.string.onboarding_schedules_recipient, R.string.onboarding_schedules_body,
        category = R.string.onboarding_schedules_status, time = R.string.onboarding_schedules_time)
)

private val privacyFeatures = listOf(
    Feature(R.drawable.hi_phone_lock, R.string.app_lock, R.string.app_lock_description),
    Feature(R.drawable.hi_square_lock01, R.string.chat_lock, R.string.chat_lock_description),
    Feature(R.drawable.hi_notification_off01, R.string.onboarding_privacy_notifications,
        R.string.privacy_hide_notification_content)
)

@Composable
internal fun OnboardingFeature(page: OnboardingPage, colors: OnboardingColors, font: FontFamily) {
    val features = when (page) {
        OnboardingPage.PLAN_AHEAD -> planningFeatures
        OnboardingPage.PRIVACY -> privacyFeatures
        else -> return
    }
    val secondary = lerp(colors.ink, colors.base, .26f)
    val iconSize = 20.dp
    val gap = 12.dp
    Column(Modifier.fillMaxWidth().onboardingEntrance(2)) {
        features.forEachIndexed { index, feature ->
            if (index > 0) {
                HorizontalDivider(Modifier.padding(start = iconSize + gap), color = colors.ink.copy(alpha = .10f))
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                Icon(painterResource(feature.icon), contentDescription = null,
                    modifier = Modifier.padding(top = 2.dp).size(iconSize), tint = colors.accent)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    feature.category?.let {
                        Text(stringResource(it), color = colors.accent, fontFamily = font, fontSize = 12.sp,
                            lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(stringResource(feature.title), color = colors.ink, fontFamily = font, fontSize = 16.sp,
                        lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(feature.description), color = secondary, fontFamily = font,
                        fontSize = 14.sp, lineHeight = 19.sp)
                    feature.time?.let {
                        Text(stringResource(it), color = secondary, fontFamily = font, fontSize = 12.sp,
                            lineHeight = 16.sp)
                    }
                }
            }
        }
    }
}
