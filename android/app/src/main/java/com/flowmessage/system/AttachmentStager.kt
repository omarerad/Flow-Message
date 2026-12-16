package com.flowmessage.system

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.PendingAttachment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class StagedAttachmentResult(
    val attachment: PendingAttachment,
    val warning: String? = null
)

@Singleton
class AttachmentStager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilityChecker: MmsCapabilityChecker
) {
    companion object {
        private const val PDU_OVERHEAD_BYTES = 4096
        private const val MIN_FREE_DISK_BYTES = 5L * 1024L * 1024L
        private const val MAX_SOURCE_BYTES = 32L * 1024L * 1024L
        private val MIME_TYPE = Regex("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+")
        private val JPEG_QUALITIES = intArrayOf(90, 80, 70, 60, 50)
    }

    private fun getStagingDir(): File =
        File(context.filesDir, "mms_staging").apply { if (!exists()) mkdirs() }

    fun createCameraCaptureTarget(): Pair<Uri, File> {
        val file = File(getStagingDir(), "cam_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }

    suspend fun stageUris(
        uris: List<Uri>,
        existingAttachments: List<PendingAttachment>,
        subId: Int,
        settings: AppSettings
    ): Result<List<StagedAttachmentResult>> = withContext(Dispatchers.IO) {
        val createdFiles = mutableListOf<File>()
        runCatching {
            val stagingDir = getStagingDir()
            require(stagingDir.usableSpace >= MIN_FREE_DISK_BYTES) {
                "Not enough internal storage available to attach media."
            }

            val caps = capabilityChecker.check(subId)
            val carrierLimit = caps.maxMessageSizeBytes.coerceAtLeast(100_000)
            val userLimit = if (settings.mmsMaxSizeKb > 0) settings.mmsMaxSizeKb * 1024 else carrierLimit
            val effectiveLimit = minOf(userLimit, carrierLimit)
            val existingSize = existingAttachments.sumOf { it.sizeBytes }

            val results = mutableListOf<StagedAttachmentResult>()
            var runningSize = existingSize

            for (uri in uris) {
                val rawName = queryDisplayName(uri) ?: "attachment_${UUID.randomUUID().toString().take(6)}"
                val initialMime = context.contentResolver.getType(uri)?.lowercase()
                val rawFile = File(stagingDir, "raw_${UUID.randomUUID()}_${sanitizeName(rawName)}")
                createdFiles.add(rawFile)

                val copiedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(rawFile).use { out ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_SOURCE_BYTES) { "File is too large to attach: $rawName" }
                            out.write(buffer, 0, count)
                        }
                        total
                    }
                } ?: error("Unable to read selected file: $rawName")

                require(copiedBytes > 0L && rawFile.exists() && rawFile.length() > 0L) {
                    "Selected file is empty: $rawName"
                }

                val detectedMime = detectMimeType(rawFile, initialMime, rawName)
                val isImage = detectedMime.startsWith("image/")
                val isAnimatedGif = detectedMime == "image/gif"
                val isSupportedCommon = isImage ||
                    detectedMime.startsWith("video/") ||
                    detectedMime.startsWith("audio/") ||
                    detectedMime == "text/plain" ||
                    detectedMime == "text/x-vcard" ||
                    detectedMime == "text/vcard" ||
                    detectedMime == "application/pdf"

                var finalFile = rawFile
                var finalMime = detectedMime
                var width: Int? = null
                var height: Int? = null
                var durationMs: Long? = null
                var warning: String? = null

                if (!isSupportedCommon) {
                    warning = "Attachment type ($detectedMime) delivery depends on carrier support."
                }

                if (isImage && !isAnimatedGif) {
                    val remainingBudget = (effectiveLimit - PDU_OVERHEAD_BYTES - runningSize).toInt()
                        .coerceAtLeast(64 * 1024)
                    val compressed = compressImageIfNeeded(
                        sourceFile = rawFile,
                        originalMime = detectedMime,
                        maxWidth = caps.maxImageWidth,
                        maxHeight = caps.maxImageHeight,
                        targetMaxBytes = remainingBudget,
                        stagingDir = stagingDir
                    )
                    if (compressed.file != rawFile) {
                        createdFiles.add(compressed.file)
                        rawFile.delete()
                        finalFile = compressed.file
                        finalMime = compressed.mimeType
                    }
                    width = compressed.width
                    height = compressed.height
                } else if (isImage) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(finalFile.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        width = opts.outWidth
                        height = opts.outHeight
                    }
                } else if (detectedMime.startsWith("video/") || detectedMime.startsWith("audio/")) {
                    durationMs = extractDurationMs(finalFile)
                }

                val stagedName = ensureExtension(rawName, finalMime)
                val sizeBytes = finalFile.length()
                runningSize += sizeBytes

                require(runningSize + PDU_OVERHEAD_BYTES <= effectiveLimit) {
                    "Attachments exceed the ${effectiveLimit / 1024} KB MMS limit."
                }

                results.add(
                    StagedAttachmentResult(
                        attachment = PendingAttachment(
                            id = UUID.randomUUID().toString(),
                            stagedUri = Uri.fromFile(finalFile),
                            mimeType = finalMime,
                            displayName = stagedName,
                            sizeBytes = sizeBytes,
                            width = width,
                            height = height,
                            durationMs = durationMs
                        ),
                        warning = warning
                    )
                )
            }

            results
        }.onFailure { failure ->
            createdFiles.forEach(File::delete)
            if (failure is CancellationException) throw failure
        }
    }

    fun removeStagedAttachment(attachment: PendingAttachment) {
        if (attachment.stagedUri.scheme == "file") {
            runCatching { File(attachment.stagedUri.path.orEmpty()).delete() }
        } else if (attachment.stagedUri.authority == "${context.packageName}.fileprovider") {
            runCatching { context.contentResolver.delete(attachment.stagedUri, null, null) }
        }
    }

    suspend fun stageContactVCard(contact: SharedContact): Result<PendingAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED) { "Allow Contacts access to attach a vCard." }
                require(contact.numbers.isNotEmpty()) { "Select at least one phone number." }
                val id = UUID.randomUUID().toString()
                val name = "${sanitizeName(contact.name)}.vcf"
                val file = File(getStagingDir(), "vcard_${id}_$name")
                try {
                    file.writeText(contact.asVCard())
                    PendingAttachment(
                        id = id,
                        stagedUri = FileProvider.getUriForFile(
                            context, "${context.packageName}.fileprovider", file
                        ),
                        mimeType = "text/x-vcard",
                        displayName = name,
                        sizeBytes = file.length(),
                        contactText = contact.asText()
                    )
                } catch (failure: Exception) {
                    file.delete()
                    throw failure
                }
            }
        }

    suspend fun stageContactVCard(contactUri: Uri): Result<PendingAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                error("Contacts permission is required to attach a vCard.")
            }

            var contactId: String? = null
            var displayName = "Contact"
            var lookupKey: String? = null

            context.contentResolver.query(
                contactUri,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME,
                    ContactsContract.Contacts.LOOKUP_KEY
                ),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    contactId = c.getString(0)
                    displayName = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Contact"
                    lookupKey = c.getString(2)
                }
            }

            val safeName = sanitizeName(displayName)
            val vcfFile = File(getStagingDir(), "vcard_${UUID.randomUUID()}_$safeName.vcf")

            var wrote = false
            if (!lookupKey.isNullOrBlank()) {
                val vcardUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey)
                wrote = runCatching {
                    context.contentResolver.openInputStream(vcardUri)?.use { input ->
                        FileOutputStream(vcfFile).use { out -> input.copyTo(out) }
                        true
                    } ?: false
                }.getOrDefault(false)
            }

            if (!wrote || vcfFile.length() == 0L) {
                val phones = mutableListOf<String>()
                if (!contactId.isNullOrBlank()) {
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId),
                        null
                    )?.use { pc ->
                        while (pc.moveToNext()) {
                            pc.getString(0)?.takeIf { it.isNotBlank() }?.let { phones.add(it) }
                        }
                    }
                }
                val vcardText = buildString {
                    append("BEGIN:VCARD\r\n")
                    append("VERSION:3.0\r\n")
                    append("FN:$displayName\r\n")
                    phones.distinct().forEach { p ->
                        append("TEL;TYPE=CELL:$p\r\n")
                    }
                    append("END:VCARD\r\n")
                }
                vcfFile.writeText(vcardText)
            }

            PendingAttachment(
                id = UUID.randomUUID().toString(),
                stagedUri = Uri.fromFile(vcfFile),
                mimeType = "text/x-vcard",
                displayName = "$safeName.vcf",
                sizeBytes = vcfFile.length()
            )
        }
    }

    private data class CompressedImageInfo(
        val file: File,
        val mimeType: String,
        val width: Int?,
        val height: Int?
    )

    private fun compressImageIfNeeded(
        sourceFile: File,
        originalMime: String,
        maxWidth: Int,
        maxHeight: Int,
        targetMaxBytes: Int,
        stagingDir: File
    ): CompressedImageInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) {
            return CompressedImageInfo(sourceFile, originalMime, null, null)
        }

        val needsResize = origW > maxWidth || origH > maxHeight || sourceFile.length() > targetMaxBytes
        if (!needsResize) {
            return CompressedImageInfo(sourceFile, originalMime, origW, origH)
        }

        var sampleSize = 1
        while (origW / sampleSize > maxWidth * 2 || origH / sampleSize > maxHeight * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            ?: return CompressedImageInfo(sourceFile, originalMime, origW, origH)

        val rotated = applyExifOrientation(decoded, sourceFile)
        val scaled = scaleDownKeepingAspect(rotated, maxWidth, maxHeight)
        if (scaled !== rotated) rotated.recycle()

        val outFile = File(stagingDir, "img_${UUID.randomUUID()}.jpg")
        var activeBitmap = scaled
        var bestWritten = false

        for (quality in JPEG_QUALITIES) {
            FileOutputStream(outFile).use { fos ->
                activeBitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos)
            }
            bestWritten = true
            if (outFile.length() <= targetMaxBytes) {
                break
            }
        }

        // If still over budget at quality 50, downscale dimensions 70% once more
        if (outFile.length() > targetMaxBytes && activeBitmap.width > 480 && activeBitmap.height > 480) {
            val smaller = Bitmap.createScaledBitmap(
                activeBitmap,
                (activeBitmap.width * 0.7f).toInt().coerceAtLeast(320),
                (activeBitmap.height * 0.7f).toInt().coerceAtLeast(320),
                true
            )
            if (smaller !== activeBitmap) {
                activeBitmap.recycle()
                activeBitmap = smaller
            }
            FileOutputStream(outFile).use { fos ->
                activeBitmap.compress(Bitmap.CompressFormat.JPEG, 60, fos)
            }
        }

        val finalW = activeBitmap.width
        val finalH = activeBitmap.height
        activeBitmap.recycle()

        return if (bestWritten && outFile.exists() && outFile.length() > 0L) {
            CompressedImageInfo(outFile, "image/jpeg", finalW, finalH)
        } else {
            CompressedImageInfo(sourceFile, originalMime, origW, origH)
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun scaleDownKeepingAspect(bitmap: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxW && h <= maxH) return bitmap
        val ratio = minOf(maxW.toFloat() / w.toFloat(), maxH.toFloat() / h.toFloat())
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun detectMimeType(file: File, resolverMime: String?, fileName: String): String {
        val header = ByteArray(16)
        val readCount = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)

        if (readCount >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (readCount >= 4 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (readCount >= 3 && header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte()) {
            return "image/gif"
        }
        if (readCount >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte()
        ) {
            return "image/webp"
        }
        if (readCount >= 4 && header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
        ) {
            return "application/pdf"
        }
        if (readCount >= 5 && String(header, 0, 5) == "#!AMR") {
            return "audio/amr"
        }
        if (readCount >= 4 && String(header, 0, 4) == "OggS") {
            return "audio/ogg"
        }
        if (readCount >= 8 && String(header, 4, 4) == "ftyp") {
            return if (resolverMime?.startsWith("audio/") == true) "audio/mp4" else "video/mp4"
        }

        val declaredMime = resolverMime?.substringBefore(';')?.trim()
        if (declaredMime != null && declaredMime != "application/octet-stream" && MIME_TYPE.matches(declaredMime)) {
            return declaredMime
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    private fun extractDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).name
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private fun sanitizeName(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(160).ifBlank { "file" }

    private fun ensureExtension(name: String, mime: String): String {
        val clean = name.substringAfterLast('/')
        if (mime == "image/jpeg" && !clean.lowercase().endsWith(".jpg") && !clean.lowercase().endsWith(".jpeg")) {
            return "${clean.substringBeforeLast('.')}.jpg"
        }
        if (clean.contains('.')) return clean
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        return if (!ext.isNullOrBlank()) "$clean.$ext" else clean
    }
}
