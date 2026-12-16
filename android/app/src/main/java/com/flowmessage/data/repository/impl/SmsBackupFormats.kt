package com.flowmessage.data.repository.impl

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.Xml
import com.flowmessage.data.model.ParsedBackupSms
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.xmlpull.v1.XmlPullParser

internal data class ExportSms(val sms: ParsedBackupSms, val subscriptionId: Int)

internal object SmsBackupFormats {
    private const val SHEET = "xl/worksheets/sheet1.xml"
    private const val SPREADSHEET = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val TAB_LIMIT = 1_048_576
    private const val PACKAGE_LIMIT = 256L * 1024 * 1024
    private val header = listOf("Address", "Contact Name", "Type", "Date", "Timestamp", "SIM", "Body", "Read")
    private val escaped = Regex("_x([0-9A-Fa-f]{4})_")
    private val literalEscape = Regex("_(?=x[0-9A-Fa-f]{4}_)")

    fun writeJson(output: OutputStream, rows: List<ExportSms>, checkActive: () -> Unit) {
        JsonWriter(output.writer(Charsets.UTF_8)).use { writer ->
            writer.beginObject().name("version").value(1).name("messages").beginArray()
            for ((sms, sim) in rows) {
                checkActive()
                writer.beginObject()
                    .name("address").value(sms.address)
                    .name("contactName").value(sms.contactName)
                    .name("type").value(sms.type.toLong())
                    .name("readableDate").value(sms.readableDate)
                    .name("timestamp").value(sms.date)
                    .name("subscriptionId").value(sim.toLong())
                    .name("body").value(sms.body)
                    .name("read").value(sms.read)
                    .endObject()
            }
            writer.endArray().endObject()
        }
    }

    fun readJson(input: InputStream, consume: (ParsedBackupSms) -> Unit) {
        JsonReader(input.reader(Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            var messagesRead = false
            while (reader.hasNext()) {
                if (reader.nextName() != "messages") {
                    reader.skipValue()
                    continue
                }
                require(!messagesRead)
                messagesRead = true
                reader.beginArray()
                while (reader.hasNext()) {
                    var address = ""
                    var name: String? = null
                    var date = -1L
                    var readable = ""
                    var type = 0
                    var body: String? = null
                    var read = true
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "address" -> address = reader.nextString()
                            "contactName" -> if (reader.peek() == JsonToken.NULL) reader.nextNull() else name = reader.nextString()
                            "timestamp" -> date = reader.nextLong()
                            "readableDate" -> readable = reader.nextString()
                            "type" -> type = reader.nextInt()
                            "body" -> body = reader.nextString()
                            "read" -> read = reader.nextBoolean()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    consume(message(address, name, date, readable, type, body, read))
                }
                reader.endArray()
            }
            reader.endObject()
            require(messagesRead && reader.peek() == JsonToken.END_DOCUMENT)
        }
    }

    fun writeXlsx(output: OutputStream, rows: List<ExportSms>, checkActive: () -> Unit) {
        require(rows.size < TAB_LIMIT) { "This backup exceeds the XLSX row limit." }
        ZipOutputStream(output).use { zip ->
            zip.part("[Content_Types].xml", """
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
            """.trimIndent())
            zip.part("_rels/.rels", """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
            """.trimIndent())
            zip.part("xl/workbook.xml", """
                <workbook xmlns="$SPREADSHEET" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                <sheets><sheet name="SMS" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
            """.trimIndent())
            zip.part("xl/_rels/workbook.xml.rels", """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>
            """.trimIndent())
            zip.putNextEntry(ZipEntry(SHEET))
            val xml = Xml.newSerializer()
            xml.setOutput(zip, "UTF-8")
            xml.startDocument("UTF-8", null)
            xml.setPrefix("", SPREADSHEET)
            xml.startTag(SPREADSHEET, "worksheet")
            xml.startTag(SPREADSHEET, "sheetData")

            fun writeRow(index: Int, fields: List<String>) {
                xml.startTag(SPREADSHEET, "row").attribute(null, "r", index.toString())
                fields.forEachIndexed { column, value ->
                    require(value.length <= 32767) { "An SMS exceeds the XLSX cell limit." }
                    val cell = ('A' + column).toString() + index
                    xml.startTag(SPREADSHEET, "c").attribute(null, "r", cell).attribute(null, "t", "inlineStr")
                    xml.startTag(SPREADSHEET, "is")
                    xml.startTag(SPREADSHEET, "t").attribute("http://www.w3.org/XML/1998/namespace", "space", "preserve")
                    xml.text(escapeCell(value))
                    xml.endTag(SPREADSHEET, "t")
                    xml.endTag(SPREADSHEET, "is")
                    xml.endTag(SPREADSHEET, "c")
                }
                xml.endTag(SPREADSHEET, "row")
            }
            writeRow(1, header)
            rows.forEachIndexed { index, (sms, sim) ->
                checkActive()
                writeRow(index + 2, listOf(sms.address, sms.contactName.orEmpty(),
                    when (sms.type) { 1 -> "Received"; 2 -> "Sent"; else -> "Draft" },
                    sms.readableDate, sms.date.toString(), sim.toString(), sms.body, if (sms.read) "1" else "0"))
            }
            xml.endTag(SPREADSHEET, "sheetData")
            xml.endTag(SPREADSHEET, "worksheet")
            xml.endDocument()
            zip.closeEntry()
        }
    }

    fun readXlsx(input: InputStream, consume: (ParsedBackupSms) -> Unit) {
        ZipInputStream(input).use { zip ->
            val limited = object : FilterInputStream(zip) {
                private var remaining = PACKAGE_LIMIT
                private fun account(count: Int): Int {
                    if (count > 0) remaining -= count
                    if (remaining < 0) throw IOException("The XLSX backup is too large.")
                    return count
                }
                override fun read(): Int = super.read().also { if (it != -1) account(1) }
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
                    account(super.read(bytes, offset, length))
            }
            var entries = 0
            val buffer = ByteArray(8192)
            while (true) {
                val entry = zip.nextEntry ?: throw IOException("The XLSX backup has no SMS sheet.")
                if (++entries > 64) throw IOException("The XLSX backup contains too many entries.")
                if (entry.name == SHEET) {
                    readSheet(limited, consume)
                    return
                }
                while (limited.read(buffer) >= 0) { /* Count skipped entries against the same limit. */ }
            }
        }
    }

    private fun readSheet(input: InputStream, consume: (ParsedBackupSms) -> Unit) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(input, "UTF-8")
        var row: MutableList<String>? = null
        var currentColumn: Int? = null
        var rows = 0
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> row = MutableList(header.size) { "" }
                    "c" -> {
                        require(parser.getAttributeValue(null, "t") == "inlineStr")
                        val address = parser.getAttributeValue(null, "r").orEmpty()
                        val index = address.firstOrNull()?.minus('A') ?: -1
                        require(index in header.indices && address.drop(1).toIntOrNull() != null)
                        currentColumn = index
                    }
                    "t" -> {
                        val value = parser.nextText()
                        require(value.length < 230_000)
                        val index = requireNotNull(currentColumn)
                        requireNotNull(row)[index] = escaped.replace(value) { it.groupValues[1].toInt(16).toChar().toString() }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "c" -> currentColumn = null
                    "row" -> {
                        val fields = requireNotNull(row)
                        require(++rows <= TAB_LIMIT)
                        if (rows == 1) require(fields == header)
                        else {
                            val type = when (fields[2]) { "Received" -> 1; "Sent" -> 2; "Draft" -> 3; else -> 0 }
                            consume(message(fields[0], fields[1].ifEmpty { null },
                                fields[4].toLongOrNull() ?: -1, fields[3], type, fields[6], fields[7] != "0"))
                        }
                        row = null
                    }
                }
            }
            parser.next()
        }
        require(rows > 0)
    }

    private fun message(address: String, name: String?, date: Long, readable: String, type: Int, body: String?, read: Boolean): ParsedBackupSms {
        require(date >= 0 && type in 1..3 && body != null) { "Invalid SMS backup row." }
        return ParsedBackupSms(address.ifBlank { "Unknown" }, name, date, readable, type, body, read)
    }

    private fun escapeCell(value: String): String = buildString {
        for (char in literalEscape.replace(value, "_x005F_")) {
            if (char == '\r' || char < ' ' && char != '\n' && char != '\t' || char == '\uFFFE' || char == '\uFFFF') {
                append("_x").append(char.code.toString(16).padStart(4, '0')).append('_')
            } else append(char)
        }
    }

    private fun ZipOutputStream.part(path: String, text: String) {
        putNextEntry(ZipEntry(path))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}
