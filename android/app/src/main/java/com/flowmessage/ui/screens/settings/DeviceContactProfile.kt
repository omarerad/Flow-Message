package com.flowmessage.ui.screens.settings

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Profile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

internal data class DeviceContactProfile(
    val name: String,
    val photoUri: Uri?,
    val phone: String,
    val email: String,
    val address: String
)

@Composable
internal fun rememberDeviceContactProfile(): State<DeviceContactProfile?> {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState<DeviceContactProfile?>(null, context, lifecycle) {
        val resolver = context.contentResolver
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                value = null
                return@repeatOnLifecycle
            }
            contactProfileChanges(resolver).collect {
                value = withContext(Dispatchers.IO) { readDeviceContactProfile(resolver) }
            }
        }
    }
}

private fun contactProfileChanges(resolver: ContentResolver) = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    try {
        resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
    } catch (_: SecurityException) {
        trySend(Unit)
        close()
        return@callbackFlow
    }
    trySend(Unit)
    awaitClose { resolver.unregisterContentObserver(observer) }
}.conflate()

private fun readDeviceContactProfile(resolver: ContentResolver): DeviceContactProfile? {
    try {
        val (name, photoUri) = resolver.query(
            Profile.CONTENT_URI,
            arrayOf(Profile.DISPLAY_NAME_PRIMARY, Profile.PHOTO_URI),
            null, null, null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            cursor.getString(0).orEmpty() to cursor.getString(1)?.let(Uri::parse)
        } ?: return null

        val details = mutableMapOf<String, String>()
        resolver.query(
            Profile.CONTENT_URI.buildUpon().appendPath(Contacts.Data.CONTENT_DIRECTORY).build(),
            arrayOf(Data.MIMETYPE, Data.DATA1),
            "${Data.MIMETYPE} IN (?, ?, ?)",
            arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, StructuredPostal.CONTENT_ITEM_TYPE),
            "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC, ${Data._ID} ASC"
        )?.use { cursor ->
            // Phone number, email address and formatted postal address each use DATA1.
            while (cursor.moveToNext()) {
                val type = cursor.getString(0)
                val detail = cursor.getString(1)
                if (!detail.isNullOrBlank() && type !in details) details[type] = detail
            }
        }
        return DeviceContactProfile(
            name = name,
            photoUri = photoUri,
            phone = details[Phone.CONTENT_ITEM_TYPE].orEmpty(),
            email = details[Email.CONTENT_ITEM_TYPE].orEmpty(),
            address = details[StructuredPostal.CONTENT_ITEM_TYPE].orEmpty()
        )
    } catch (_: SecurityException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    } catch (_: SQLiteException) {
        return null
    }
}
