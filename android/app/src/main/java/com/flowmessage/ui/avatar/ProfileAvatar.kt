package com.flowmessage.ui.avatar

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.flowmessage.data.local.ProfilePhotos
import com.flowmessage.data.model.UserProfile

internal const val PROFILE_AVATAR_SEED = "settings-profile"

internal suspend fun loadProfileAvatar(
    context: Context,
    profile: UserProfile,
    pendingPhoto: Uri? = null
): ImageBitmap? {
    val photo = pendingPhoto ?: ProfilePhotos.file(context, profile.photoFileName)
    return photo?.let { ProfilePhotos.decode(context, it)?.asImageBitmap() }
        ?: OfflineAvatarCache.getOrGenerate(
            context = context,
            address = PROFILE_AVATAR_SEED,
            name = null,
            style = profile.avatarStyle,
            isMonochrome = false
        )
}
