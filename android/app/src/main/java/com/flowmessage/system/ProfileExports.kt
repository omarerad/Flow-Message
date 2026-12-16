package com.flowmessage.system

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.io.path.createTempDirectory

internal const val PROFILE_QR_FILENAME = "flowmessage_contact_qr.png"

internal suspend fun createProfileQr(vCard: String): Bitmap = withContext(Dispatchers.Default) {
    val matrix = QRCodeWriter().encode(
        vCard, BarcodeFormat.QR_CODE, 1024, 1024,
        mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
    )
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
        }
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

internal suspend fun shareProfileVCard(context: Context, vCard: String) {
    shareProfileFile(context, "flowmessage_contact.vcf", "text/x-vcard", "Share as vCard") {
        it.write(vCard.toByteArray(Charsets.UTF_8))
    }
}

internal suspend fun shareProfileQr(context: Context, bitmap: Bitmap) {
    shareProfileFile(context, PROFILE_QR_FILENAME, "image/png", "Share QR Image", bitmap::writePng)
}

internal suspend fun saveProfileQr(context: Context, uri: Uri, bitmap: Bitmap) = withContext(Dispatchers.IO) {
    val stream = context.contentResolver.openOutputStream(uri) ?: error("Could not open image destination")
    stream.use(bitmap::writePng)
}

private fun Bitmap.writePng(output: OutputStream) {
    check(compress(Bitmap.CompressFormat.PNG, 100, output))
}

private suspend fun shareProfileFile(
    context: Context,
    filename: String,
    mimeType: String,
    title: String,
    write: (OutputStream) -> Unit
) {
    val uri = withContext(Dispatchers.IO) {
        val cache = File(context.cacheDir, "profile-exports").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        cache.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        val folder = createTempDirectory(cache.toPath()).toFile()
        try {
            val file = File(folder, filename)
            file.outputStream().use(write)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (failure: Exception) {
            folder.deleteRecursively()
            throw failure
        }
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(filename, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}
