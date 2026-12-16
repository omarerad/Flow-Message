package com.flowmessage.data.local

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.CachePolicy
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

internal object ProfilePhotos {
    private const val PHOTO_SIZE = 512
    private val fileNamePattern = Regex("[0-9a-f-]{36}\\.png")

    fun file(context: Context, name: String?): File? =
        name?.takeIf(fileNamePattern::matches)?.let { File(directory(context), it) }

    suspend fun decode(context: Context, source: Any, useCache: Boolean = true): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(source)
            .size(PHOTO_SIZE)
            .allowHardware(false)
            .apply { if (!useCache) memoryCachePolicy(CachePolicy.DISABLED) }
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult
        return result?.image?.toBitmap()
    }

    suspend fun import(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val bitmap = decode(context, uri) ?: throw IOException("Unable to open profile photo")
        val directory = directory(context)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Unable to store profile photo")
        val photo = File(directory, "${UUID.randomUUID()}.png")
        try {
            photo.outputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                    throw IOException("Unable to save profile photo")
                }
            }
            photo
        } catch (failure: IOException) {
            photo.delete()
            throw failure
        }
    }

    private fun directory(context: Context) = File(context.filesDir, "profile_photos")
}
