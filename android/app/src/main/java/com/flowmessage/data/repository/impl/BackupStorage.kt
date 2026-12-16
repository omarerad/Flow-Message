package com.flowmessage.data.repository.impl

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Telephony
import android.util.AtomicFile
import com.flowmessage.data.model.ExportFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupRecord(
    val fileName: String,
    val uri: String,
    val createdAt: Long,
    val format: ExportFormat,
    val automatic: Boolean,
    val folderPath: String,
    val treeUri: String?,
    val size: Long
)

data class BackupHistoryItem(val record: BackupRecord, val unavailableReason: String?)
data class BackupFolder(
    val path: String,
    val treeUri: Uri?,
    val unavailableReason: String?,
    val availableBytes: Long? = null,
    val totalBytes: Long? = null
)

@Singleton
class BackupStorage @Inject constructor(@param:ApplicationContext private val context: Context) {
    @Serializable
    private data class Registry(
        val folderUri: String? = null,
        val folderPath: String? = null,
        val records: List<BackupRecord> = emptyList()
    )

    private val resolver get() = context.contentResolver
    private val index = AtomicFile(File(context.filesDir, "backup-registry.json"))
    private val lock = Any()
    private val _changes = MutableStateFlow(0L)
    val changes = _changes.asStateFlow()

    suspend fun folder(): BackupFolder = withContext(Dispatchers.IO) {
        val registry = synchronized(lock) { readRegistry() }
        folderFor(registry)
    }

    private fun folderFor(registry: Registry): BackupFolder {
        val uri = registry.folderUri?.let(Uri::parse)
        val path = registry.folderPath ?: DEFAULT_PATH
        val error = if (uri != null) {
            runCatching { writableTree(uri) }.exceptionOrNull()?.message
        } else if (Build.VERSION.SDK_INT < 29 && !File(path).let { it.canWrite() || it.parentFile?.canWrite() == true }) {
            "Choose a folder to allow FlowMessage to save backups."
        } else if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            "Device storage is unavailable."
        } else null
        val space = runCatching { StatFs(Environment.getExternalStorageDirectory().absolutePath) }.getOrNull()
        return BackupFolder(path, uri, error, space?.availableBytes, space?.totalBytes)
    }

    suspend fun selectFolder(uri: Uri) = withContext(Dispatchers.IO) {
        val alreadyPersisted = hasTreeAccess(uri, write = true)
        resolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        try {
            val root = writableTree(uri)
            val id = DocumentsContract.getTreeDocumentId(uri)
            val folderName = displayName(root) ?: id
            val path = if (uri.authority == "com.android.externalstorage.documents" && ':' in id) {
                val volume = id.substringBefore(':')
                val base = if (volume == "primary") Environment.getExternalStorageDirectory().absolutePath
                    else "/storage/$volume"
                listOf(base, id.substringAfter(':')).filter { it.isNotEmpty() }.joinToString("/")
            } else {
                folderName
            }
            synchronized(lock) { writeRegistry(readRegistry().copy(folderUri = uri.toString(), folderPath = path)) }
        } catch (e: Exception) {
            if (!alreadyPersisted) {
                runCatching {
                    resolver.releasePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
            }
            throw e
        }
    }

    suspend fun history(): List<BackupHistoryItem> = withContext(Dispatchers.IO) {
        val records = synchronized(lock) { readRegistry().records }
        records.sortedByDescending { it.createdAt }.map { BackupHistoryItem(it, accessError(it)) }
    }

    fun accessError(record: BackupRecord): String? {
        if (record.treeUri != null && !hasTreeAccess(Uri.parse(record.treeUri), write = false)) {
            return "Folder access was removed. Select the original folder again to restore access."
        }
        return try {
            val uri = Uri.parse(record.uri)
            if (uri.scheme == "file" && !File(requireNotNull(uri.path)).isFile) {
                "Backup file not found."
            } else {
                val descriptor = resolver.openAssetFileDescriptor(uri, "r")
                    ?: return "Unable to read backup file."
                descriptor.use {
                    if (it.length >= 0 && it.length != record.size) "This backup file is corrupted or invalid."
                    else null
                }
            }
        } catch (_: FileNotFoundException) {
            "Backup file not found."
        } catch (_: SecurityException) {
            "Folder access was removed. Select the original folder again to restore access."
        } catch (_: IOException) {
            "Unable to read backup file."
        } catch (_: IllegalArgumentException) {
            "Unable to read backup file."
        }
    }

    fun lastAutomaticRecord(): BackupRecord? = synchronized(lock) {
        readRegistry().records.filter { it.automatic }.maxByOrNull { it.createdAt }
    }

    suspend fun lastSavedTime(): Long? = withContext(Dispatchers.IO) {
        synchronized(lock) { readRegistry().records.maxOfOrNull { it.createdAt } }
    }

    suspend fun countSms(): Int? = withContext(Dispatchers.IO) {
        resolver.query(Telephony.Sms.CONTENT_URI, arrayOf("_id"), null, null, null)?.use { it.count }
    }

    suspend fun recoverLegacyAutomaticBackup(fileName: String?) = withContext(Dispatchers.IO) {
        // The previous scheduler recorded just its most recent successful backup.
        if (fileName == null || !LEGACY_NAME.matches(fileName)) return@withContext
        val file = File(File(context.filesDir, "backups"), fileName)
        if (!file.isFile) return@withContext
        val marker = file.bufferedReader().use { reader ->
            val header = CharArray(160)
            val count = reader.read(header)
            count > 0 && String(header, 0, count).contains("File Created By FlowMessage SMS Backup & Restore")
        }
        if (!marker) return@withContext
        val uri = Uri.fromFile(file).toString()
        val record = BackupRecord(fileName, uri, file.lastModified(), ExportFormat.XML,
            true, file.parentFile?.absolutePath.orEmpty(), null, file.length())
        synchronized(lock) {
            val registry = readRegistry()
            if (registry.records.none { it.uri == uri }) writeRegistry(registry.copy(records = registry.records + record))
        }
    }

    suspend fun save(staged: File, fileName: String, format: ExportFormat, automatic: Boolean, createdAt: Long): BackupRecord =
        withContext(Dispatchers.IO) {
            val folder = folder()
            folder.unavailableReason?.let { throw IOException(it) }
            val bytes = staged.length()
            val uri = createDestination(folder, fileName, format)
            try {
                val actualName = if (uri.scheme == "file") fileName else displayName(uri) ?: fileName
                if (!actualName.startsWith(fileName.substringBeforeLast('.')) ||
                    !actualName.endsWith(".${format.id}", ignoreCase = true)
                ) throw IOException("The selected folder could not keep the backup filename.")
                resolver.openOutputStream(uri, "w")?.use { output ->
                    staged.inputStream().use { it.copyTo(output) }
                } ?: throw IOException("Unable to write to the backup folder.")
                resolver.openAssetFileDescriptor(uri, "r")?.use {
                    if (it.length >= 0 && it.length != bytes) throw IOException("The backup file was not fully saved.")
                } ?: throw IOException("Unable to verify the saved backup file.")
                if (folder.treeUri == null && uri.scheme == "content" && Build.VERSION.SDK_INT >= 29) {
                    if (resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) != 1) {
                        throw IOException("Unable to publish the backup file.")
                    }
                }
                val record = BackupRecord(actualName, uri.toString(), createdAt, format, automatic,
                    folder.path, folder.treeUri?.toString(), bytes)
                synchronized(lock) {
                    val registry = readRegistry()
                    writeRegistry(registry.copy(records = registry.records + record))
                }
                record
            } catch (e: Exception) {
                runCatching {
                    when {
                        folder.treeUri != null -> DocumentsContract.deleteDocument(resolver, uri)
                        uri.scheme == "file" -> File(requireNotNull(uri.path)).delete()
                        else -> resolver.delete(uri, null, null)
                    }
                }
                throw e
            }
        }

    private fun createDestination(folder: BackupFolder, name: String, format: ExportFormat): Uri {
        folder.treeUri?.let {
            return DocumentsContract.createDocument(resolver, writableTree(it), format.mimeType, name)
                ?: throw IOException("Unable to create a file in the backup folder.")
        }
        if (Build.VERSION.SDK_INT >= 29) {
            return resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: throw IOException("Unable to create the default backup folder. Choose a folder in Backup Storage Location.")
        }
        val directory = File(folder.path)
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Unable to create the default backup folder. Choose a folder in Backup Storage Location.")
        }
        val target = File(directory, name)
        if (!target.createNewFile()) throw IOException("A backup with this filename already exists.")
        return Uri.fromFile(target)
    }

    private fun writableTree(uri: Uri): Uri {
        if (!hasTreeAccess(uri, write = true)) {
            throw IOException("Folder access was removed. Choose the original folder again or select another location.")
        }
        val root = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
        val supportsCreate = resolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)
            ?.use { it.moveToFirst() && it.getInt(0) and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0 }
        if (supportsCreate != true) throw IOException("The backup folder is unavailable or read-only. Choose a writable folder.")
        return root
    }

    private fun hasTreeAccess(uri: Uri, write: Boolean): Boolean =
        resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && (!write || it.isWritePermission) }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun readRegistry(): Registry =
        if (index.baseFile.exists() || File("${index.baseFile.path}.bak").exists()) {
            Json.decodeFromString<Registry>(index.readFully().decodeToString())
        } else Registry()

    private fun writeRegistry(registry: Registry) {
        val stream = index.startWrite()
        try {
            stream.write(Json.encodeToString(registry).encodeToByteArray())
            index.finishWrite(stream)
        } catch (e: Exception) {
            index.failWrite(stream)
            throw e
        }
        _changes.value++
    }

    companion object {
        private const val RELATIVE_PATH = "Documents/flowmessage/"
        private val LEGACY_NAME = Regex("flowmessage_backup_[0-9]{8}_[0-9]{6}\\.xml")
        const val DEFAULT_PATH = "/storage/emulated/0/Documents/flowmessage"
        val initialPickerUri: Uri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:Documents"
        )
    }
}

internal val ExportFormat.mimeType: String
    get() = when (this) {
        ExportFormat.XML -> "text/xml"
        ExportFormat.CSV -> "text/csv"
        ExportFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        ExportFormat.JSON -> "application/json"
    }

