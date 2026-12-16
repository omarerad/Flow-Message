package com.flowmessage.data.repository.impl

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Telephony
import android.util.Xml
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.model.BackupFormat
import com.flowmessage.data.model.BackupFrequency
import com.flowmessage.data.model.BackupPreviewData
import com.flowmessage.data.model.DuplicateHandlingOption
import com.flowmessage.data.model.ExportFilterOptions
import com.flowmessage.data.model.ExportFormat
import com.flowmessage.data.model.ExportScope
import com.flowmessage.data.model.ParsedBackupSms
import com.flowmessage.data.repository.BackupRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.NotificationHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.BufferedInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

internal const val INVALID_BACKUP = "This backup file is corrupted or invalid."
internal const val EMPTY_BACKUP = "This backup contains no restorable messages."
internal const val PICK_BACKUP_FOLDER = "Unable to save to the backup folder. Check Backup Storage Location."

@Singleton
class BackupRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val storage: BackupStorage,
    private val settings: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val tombstones: DeletedTombstoneDao
) : BackupRepository {
    private val exportLock = Mutex()
    private val importLock = Mutex()
    private val resolver get() = context.contentResolver

    override suspend fun exportBackup(options: ExportFilterOptions, format: ExportFormat, share: Boolean): Result<Uri> =
        withContext(Dispatchers.IO) {
            backupResult {
                exportLock.withLock { generate(options, format, share = share, automatic = false).first }
            }
        }

    internal suspend fun runAutomaticBackup(frequency: BackupFrequency): Result<BackupRecord?> =
        withContext(Dispatchers.IO) {
            backupResult {
                exportLock.withLock {
                    val preferences = settings.getSettings().autoBackup
                    if (!preferences.enabled || preferences.frequency != frequency) return@withLock null
                    val now = System.currentTimeMillis()
                    val previous = storage.lastAutomaticRecord()
                    if (previous != null && now >= previous.createdAt &&
                        now - previous.createdAt < frequency.minimumBackupGapMillis
                    ) return@withLock null

                    generate(
                        options = ExportFilterOptions(
                            includeReceived = preferences.includeReceived,
                            includeSent = preferences.includeSent,
                            includeDrafts = preferences.includeDrafts
                        ),
                        format = ExportFormat.XML,
                        share = false,
                        automatic = true
                    ).second
                }
            }
        }

    private suspend fun generate(
        options: ExportFilterOptions,
        format: ExportFormat,
        share: Boolean,
        automatic: Boolean
    ): Pair<Uri, BackupRecord?> {
        val messages = loadSms(options)
        val createdAt = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(createdAt))
        val prefix = if (automatic) "flowmessage_autobackup" else "flowmessage_backup"
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(12)
        val fileName = "${prefix}_${stamp}_${uniqueSuffix}.${format.id}"
        val directory = File(context.cacheDir, "sms-backups")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Unable to prepare the backup file.")
        directory.listFiles()?.filter { it.lastModified() < createdAt - TimeUnit.DAYS.toMillis(1) }
            ?.forEach { it.delete() }
        val staged = File(directory, fileName)
        if (!staged.createNewFile()) throw IOException("Unable to create a unique backup file.")
        var keepForSharing = false
        try {
            val job = currentCoroutineContext()
            staged.outputStream().use { output ->
                when (format) {
                    ExportFormat.XML -> writeXml(output, messages, createdAt) { job.ensureActive() }
                    ExportFormat.CSV -> writeCsv(output, messages) { job.ensureActive() }
                    ExportFormat.JSON -> SmsBackupFormats.writeJson(output, messages) { job.ensureActive() }
                    ExportFormat.XLSX -> SmsBackupFormats.writeXlsx(output, messages) { job.ensureActive() }
                }
            }
            var validatedCount = 0
            staged.inputStream().buffered().use { input ->
                readMessages(input, format, fileName) {
                    job.ensureActive()
                    validatedCount++
                }
            }
            if (validatedCount != messages.size) throw IOException("Unable to verify the generated backup.")
            job.ensureActive()
            if (share) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
                keepForSharing = true
                return uri to null
            }
            val record = try {
                storage.save(staged, fileName, format, automatic, createdAt)
            } catch (e: IllegalArgumentException) {
                throw IOException(PICK_BACKUP_FOLDER, e)
            } catch (e: SecurityException) {
                throw IOException(PICK_BACKUP_FOLDER, e)
            }
            return Uri.parse(record.uri) to record
        } finally {
            if (!keepForSharing) staged.delete()
        }
    }

    private suspend fun loadSms(options: ExportFilterOptions): List<ExportSms> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            throw IOException("Allow SMS access before creating a backup.")
        }
        val types = buildList {
            if (options.includeReceived) add(1)
            if (options.includeSent) add(2)
            if (options.includeDrafts) add(3)
        }
        if (types.isEmpty()) return emptyList()
        val ignoredThreads = tombstones.getTargetIdsByType(DeletedTombstoneEntity.TYPE_CONVERSATION).toHashSet()
        val ignoredMessages = tombstones.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE).toHashSet()
        val contacts = smsRepository.loadConversations().associate { it.id to it.title }
        val job = currentCoroutineContext()
        val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        val cutoff = options.dateRangeDays?.let { System.currentTimeMillis() - TimeUnit.DAYS.toMillis(it.toLong()) }
        return resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "body", "date", "type", "read", "sub_id"),
            "type IN (${types.joinToString { "?" }})",
            types.map(Int::toString).toTypedArray(),
            "date ASC"
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    job.ensureActive()
                    val thread = cursor.getString(1)
                    if ("msg_${cursor.getLong(0)}" in ignoredMessages || thread in ignoredThreads) continue
                    val address = cursor.getString(2).orEmpty().ifBlank { "Unknown" }
                    if (options.scope == ExportScope.CONVERSATIONS && thread !in options.selectedConvIds) continue
                    if (options.scope == ExportScope.CONTACTS && address !in options.selectedNumbers) continue
                    val date = cursor.getLong(4)
                    if (cutoff != null && date < cutoff) continue
                    val contact = contacts[thread]?.takeUnless { it == address }
                    add(ExportSms(ParsedBackupSms(address, contact, date, formatter.format(Date(date)),
                        cursor.getInt(5), cursor.getString(3).orEmpty(), cursor.getInt(6) != 0), cursor.getInt(7)))
                }
            }
        } ?: throw IOException("Unable to read messages from the SMS store.")
    }

    private fun writeXml(output: OutputStream, messages: List<ExportSms>, createdAt: Long, checkActive: () -> Unit) {
        val xml = Xml.newSerializer()
        xml.setOutput(output, "UTF-8")
        xml.startDocument("UTF-8", true)
        xml.text("\n")
        xml.comment(" File Created By FlowMessage SMS Backup & Restore ")
        xml.text("\n")
        xml.startTag(null, "smses")
        xml.attribute(null, "count", messages.size.toString())
        xml.attribute(null, "backup_date", createdAt.toString())
        for ((sms, subId) in messages) {
            checkActive()
            xml.text("\n  ")
            xml.startTag(null, "sms")
            mapOf(
                "protocol" to "0",
                "address" to sms.address,
                "date" to sms.date.toString(),
                "type" to sms.type.toString(),
                "subject" to "null",
                "body" to sms.body,
                "toa" to "null",
                "sc_toa" to "null",
                "service_center" to "null",
                "read" to if (sms.read) "1" else "0",
                "status" to if (sms.type == 2) "0" else "-1",
                "locked" to "0",
                "date_sent" to if (sms.type == 2) sms.date.toString() else "0",
                "sub_id" to subId.toString(),
                "readable_date" to sms.readableDate,
                "contact_name" to (sms.contactName ?: "(Unknown)")
            ).forEach { (name, value) -> xml.attribute(null, name, value) }
            xml.endTag(null, "sms")
        }
        xml.text("\n")
        xml.endTag(null, "smses")
        xml.endDocument()
    }

    private fun writeCsv(output: OutputStream, messages: List<ExportSms>, checkActive: () -> Unit) {
        val writer = output.bufferedWriter(Charsets.UTF_8)
        writer.write("\"Address\",\"Contact Name\",\"Type\",\"Date\",\"Timestamp\",\"SIM\",\"Body\",\"Read\"\r\n")
        for ((sms, subId) in messages) {
            checkActive()
            val type = when (sms.type) {
                2 -> "Sent"
                3 -> "Draft"
                else -> "Received"
            }
            writer.write(listOf(sms.address, sms.contactName.orEmpty(), type, sms.readableDate,
                sms.date.toString(), subId.toString(), sms.body, if (sms.read) "1" else "0")
                .joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
            writer.write("\r\n")
        }
        writer.flush()
    }

    override suspend fun previewBackupFile(uri: Uri): Result<BackupPreviewData> = withContext(Dispatchers.IO) {
        backupResult {
            var name = uri.lastPathSegment ?: "Backup"
            var size = 0L
            if (uri.scheme == "content") {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                    if (it.moveToFirst()) {
                        name = it.getString(0) ?: name
                        size = it.getLong(1)
                    }
                }
            }
            val messages = mutableListOf<ParsedBackupSms>()
            val job = currentCoroutineContext()
            val format = resolver.openInputStream(uri)?.use { stream ->
                stream.buffered().use { input ->
                    readMessages(input, null, name) {
                        job.ensureActive()
                        messages.add(it)
                    }
                }
            } ?: throw IOException("Unable to read backup file.")
            if (messages.isEmpty()) throw IOException(EMPTY_BACKUP)
            val start = messages.minOf { it.date }
            val end = messages.maxOf { it.date }
            val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
            BackupPreviewData(
                fileName = name,
                fileSizeBytes = size,
                format = BackupFormat.valueOf(format.name),
                isValid = true,
                totalMessages = messages.size,
                receivedCount = messages.count { it.type == 1 },
                sentCount = messages.count { it.type == 2 },
                conversationCount = messages.mapTo(mutableSetOf()) { it.address }.size,
                dateSpan = if (start == end) date.format(Date(start)) else "${date.format(Date(start))} – ${date.format(Date(end))}",
                compatibilityStatus = "Compatible ${format.name} backup",
                parsedMessages = messages
            )
        }.recoverCatching { failure ->
            throw when (failure) {
                is FileNotFoundException -> IOException("Backup file not found.", failure)
                is SecurityException -> IOException("Permission to read this backup was removed. Select the file again.", failure)
                is XmlPullParserException, is CharacterCodingException -> IOException(INVALID_BACKUP, failure)
                is BackupValidationException -> failure
                else -> if (failure.message == EMPTY_BACKUP) failure else IOException("Unable to read backup file.", failure)
            }
        }
    }

    private fun readMessages(
        input: BufferedInputStream,
        knownFormat: ExportFormat?,
        fileName: String,
        consume: (ParsedBackupSms) -> Unit
    ): ExportFormat {
        input.mark(4096)
        val prefix = ByteArray(4096)
        var length = 0
        while (length < prefix.size) {
            val size = input.read(prefix, length, prefix.size - length)
            if (size < 0) break
            length += size
        }
        input.reset()
        if (length == 0) throw IOException(EMPTY_BACKUP)
        val utf16Le = prefix[0] == 0xff.toByte() && prefix[1] == 0xfe.toByte() ||
            prefix[0] == '<'.code.toByte() && prefix[1] == 0.toByte()
        val utf16Be = prefix[0] == 0xfe.toByte() && prefix[1] == 0xff.toByte() ||
            prefix[0] == 0.toByte() && prefix[1] == '<'.code.toByte()
        val charset = when {
            utf16Le -> Charsets.UTF_16LE
            utf16Be -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        val sample = String(prefix, 0, length, charset).removePrefix("\uFEFF").trimStart()
        if (length < prefix.size && sample.isBlank()) throw IOException(EMPTY_BACKUP)
        val format = knownFormat ?: when {
            length >= 4 && prefix[0] == 0x50.toByte() && prefix[1] == 0x4b.toByte() -> ExportFormat.XLSX
            sample.startsWith("{") -> ExportFormat.JSON
            sample.startsWith("<") -> ExportFormat.XML
            ',' in sample.substringBefore('\n') -> ExportFormat.CSV
            fileName.endsWith(".xml", ignoreCase = true) -> ExportFormat.XML
            fileName.endsWith(".csv", ignoreCase = true) -> ExportFormat.CSV
            else -> invalid("This backup format is unsupported. Choose an XML, CSV, XLSX, or JSON SMS backup.")
        }
        when (format) {
            ExportFormat.XML -> readXml(input, consume)
            ExportFormat.JSON -> SmsBackupFormats.readJson(input, consume)
            ExportFormat.XLSX -> SmsBackupFormats.readXlsx(input, consume)
            ExportFormat.CSV -> {
                val reader = InputStreamReader(input, charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)).buffered()
                reader.mark(1)
                if (reader.read() != 0xFEFF) reader.reset()
                readCsv(reader, consume)
            }
        }
        return format
    }

    private fun readXml(input: InputStream, consume: (ParsedBackupSms) -> Unit) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(input, null)
        var root = false
        var declared: Int? = null
        var elements = 0
        var event = parser.nextToken()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) invalid("XML backups with a document type declaration are unsupported.")
            if (event == XmlPullParser.START_TAG) {
                if (parser.depth == 1) {
                    if (root || !parser.name.equals("smses", ignoreCase = true)) invalid("Unsupported SMS backup XML structure.")
                    root = true
                    declared = parser.getAttributeValue(null, "count")?.let { it.toIntOrNull() ?: invalid() }
                } else if (parser.depth == 2) {
                    elements++
                    when (parser.name.lowercase(Locale.ROOT)) {
                        "sms" -> {
                            fun attribute(name: String) = parser.getAttributeValue(null, name)
                            val type = attribute("type")?.toIntOrNull() ?: invalid()
                            if (type !in 1..6) invalid()
                            val date = attribute("date")?.toLongOrNull()?.takeIf { it >= 0 } ?: invalid()
                            consume(ParsedBackupSms(
                                address = attribute("address")?.ifBlank { "Unknown" } ?: invalid(),
                                contactName = attribute("contact_name")?.takeUnless { it == "(Unknown)" },
                                date = date,
                                readableDate = attribute("readable_date").orEmpty(),
                                type = type,
                                body = attribute("body") ?: invalid(),
                                read = attribute("read") != "0"
                            ))
                        }
                        "mms" -> Unit // Compatible mixed archives can contain MMS. This importer restores SMS.
                        else -> invalid("Unsupported SMS backup XML structure.")
                    }
                }
            }
            event = parser.nextToken()
        }
        if (!root || (declared != null && declared != elements)) invalid()
    }

    private fun readCsv(reader: java.io.BufferedReader, consume: (ParsedBackupSms) -> Unit) {
        val rows = CsvRows(reader)
        val header = rows.next()?.map { it.trim().lowercase(Locale.ROOT) } ?: invalid()
        fun index(vararg names: String) = names.firstNotNullOfOrNull { name ->
            header.indexOf(name).takeIf { it >= 0 }
        } ?: -1
        val address = index("address", "phone", "phone number", "number")
        val contact = index("contact name", "contact")
        val body = index("body", "message", "text")
        val type = index("type", "direction", "message type")
        val timestamp = index("timestamp", "date timestamp", "date")
        val readable = index("date", "readable date")
        val read = index("read", "is read")
        if (listOf(address, body, type, timestamp).any { it < 0 }) invalid("Invalid CSV backup. Required columns are address, type, timestamp, and message.")
        while (true) {
            val row = rows.next() ?: break
            if (row.size == 1 && row[0].isBlank()) continue
            if (row.size != header.size) invalid()
            val typeNumber = when (row[type].trim().lowercase(Locale.ROOT)) {
                "1", "received", "incoming", "inbox" -> 1
                "2", "sent", "outgoing" -> 2
                "3", "draft" -> 3
                else -> invalid()
            }
            val value = row[timestamp].trim()
            val date = value.toLongOrNull()?.let { if (it in 1_000_000_000..9_999_999_999) it * 1000 else it }
                ?: runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            if (date == null || date < 0) invalid()
            consume(ParsedBackupSms(row[address].ifBlank { "Unknown" }, row.getOrNull(contact), date,
                row.getOrNull(readable).orEmpty(), typeNumber, row[body], row.getOrNull(read) != "0"))
        }
    }

    private class CsvRows(private val reader: java.io.BufferedReader) {
        fun next(): List<String>? {
            val fields = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var closedQuote = false
            while (true) {
                val ch = reader.read()
                if (ch == -1) {
                    if (quoted) invalid()
                    return if (fields.isEmpty() && field.isEmpty() && !closedQuote) null else fields + field.toString()
                }
                if (quoted) {
                    if (ch == '"'.code) {
                        reader.mark(1)
                        if (reader.read() == '"'.code) field.append('"') else {
                            reader.reset()
                            quoted = false
                            closedQuote = true
                        }
                    } else field.append(ch.toChar())
                    continue
                }
                when (ch.toChar()) {
                    ',' -> {
                        fields.add(field.toString())
                        field.clear()
                        closedQuote = false
                    }
                    '\n', '\r' -> {
                        if (ch == '\r'.code) {
                            reader.mark(1)
                            if (reader.read() != '\n'.code) reader.reset()
                        }
                        return fields + field.toString()
                    }
                    '"' -> {
                        if (closedQuote || field.isNotEmpty()) invalid()
                        quoted = true
                    }
                    else -> {
                        if (closedQuote) invalid()
                        field.append(ch.toChar())
                    }
                }
            }
        }
    }

    override suspend fun importBackupMessages(
        messages: List<ParsedBackupSms>,
        duplicateHandling: DuplicateHandlingOption
    ): Result<Int> = withContext(Dispatchers.IO) {
        backupResult {
            importLock.withLock {
                if (!NotificationHelper.isDefaultSmsApp(context)) {
                    throw IOException("Set FlowMessage as the default SMS app to restore messages.")
                }
                var imported = 0
                val smsUri = Telephony.Sms.CONTENT_URI
                val job = currentCoroutineContext()
                try {
                    for (sms in messages) {
                        job.ensureActive()
                        val type = if (sms.type == 2 || sms.type == 3) sms.type else 1
                        val identity = "address = ? AND date = ? AND body = ? AND type = ?"
                        val keys = arrayOf(sms.address, sms.date.toString(), sms.body, type.toString())
                        val existingId = if (duplicateHandling != DuplicateHandlingOption.IMPORT_ALL) {
                            val cursor = resolver.query(smsUri, arrayOf("_id"), identity, keys, "_id ASC")
                                ?: throw IOException("Unable to check existing messages.")
                            cursor.use { if (it.moveToFirst()) it.getLong(0) else null }
                        } else null
                        if (existingId != null) {
                            if (duplicateHandling == DuplicateHandlingOption.SKIP) continue
                            // Keep the existing row ID and its carrier and app metadata intact.
                            val updated = resolver.update(
                                ContentUris.withAppendedId(smsUri, existingId),
                                ContentValues().apply {
                                    put("read", if (sms.read) 1 else 0)
                                    put("seen", 1)
                                },
                                identity,
                                keys
                            )
                            if (updated > 0) {
                                imported++
                                continue
                            }
                        }
                        val values = ContentValues().apply {
                            put("address", sms.address)
                            put("body", sms.body)
                            put("date", sms.date)
                            put("type", type)
                            put("read", if (sms.read) 1 else 0)
                            put("seen", 1)
                            put("status", if (type == 2) 0 else -1)
                        }
                        resolver.insert(smsUri, values)
                            ?: throw IOException("The SMS store rejected a message.")
                        imported++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw IOException(if (imported == 0) "Unable to restore messages to the SMS store."
                        else "Restore stopped after importing $imported messages.", e)
                }
                imported
            }
        }
    }

    private class BackupValidationException(message: String) : IOException(message)

    companion object {
        private fun invalid(message: String = INVALID_BACKUP): Nothing = throw BackupValidationException(message)
    }
}

internal inline fun <T> backupResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

internal val BackupFrequency.minimumBackupGapMillis: Long
    get() = when (this) {
        BackupFrequency.DAILY -> TimeUnit.DAYS.toMillis(1)
        BackupFrequency.WEEKLY -> TimeUnit.DAYS.toMillis(7)
        BackupFrequency.MONTHLY -> TimeUnit.DAYS.toMillis(30)
        BackupFrequency.EVERY_APP_LAUNCH -> TimeUnit.MINUTES.toMillis(15)
    }
