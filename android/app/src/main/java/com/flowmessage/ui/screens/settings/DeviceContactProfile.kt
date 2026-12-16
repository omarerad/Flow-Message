package com.flowmessage.ui.screens.settings

import android.Manifest
import android.content.ContentResolver
import android.content.Context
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import com.flowmessage.data.local.ProfilePhotos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal data class DeviceContactProfile(
    val name: String,
    val photo: ImageBitmap?,
    val phone: String,
    val email: String,
    val address: String
)

internal class DeviceContactProfileStore(private val context: Context, scope: CoroutineScope) {
    private val canReadContacts = MutableStateFlow(hasContactsPermission())

    @OptIn(ExperimentalCoroutinesApi::class)
    val profile = canReadContacts.flatMapLatest { granted ->
        if (granted) {
            contactProfileChanges(context.contentResolver).map { readDeviceContactProfile(context) }
        } else {
            flowOf(null)
        }
    }.flowOn(Dispatchers.IO).stateIn(scope, SharingStarted.Eagerly, null)

    fun updatePermission() {
        canReadContacts.value = hasContactsPermission()
    }

    private fun hasContactsPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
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

private suspend fun readDeviceContactProfile(context: Context): DeviceContactProfile? {
    val resolver = context.contentResolver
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
            photo = photoUri?.let { ProfilePhotos.decode(context, it, useCache = false)?.asImageBitmap() },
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
