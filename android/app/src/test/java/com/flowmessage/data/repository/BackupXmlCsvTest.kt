package com.flowmessage.data.repository

import com.flowmessage.data.model.BackupFormat
import com.flowmessage.data.model.BackupPreviewData
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.DuplicateHandlingOption
import com.flowmessage.data.model.ExportFilterOptions
import com.flowmessage.data.model.ExportFormat
import com.flowmessage.data.model.ExportScope
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.ParsedBackupSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

class BackupXmlCsvTest {

    private fun sampleConversations(nowMs: Long): List<Conversation> = listOf(
        Conversation(
            id = "thread-1",
            title = "Alice",
            phoneNumber = "+15550001111",
            simSlot = 1,
            messages = listOf(
                Message(
                    id = "m1",
                    sender = MessageSender.THEM,
                    text = "Hey, check <this> & \"that\"",
                    timestamp = "10:15 AM",
                    dateTimestamp = nowMs - 2 * 86_400_000L,
                    simSlot = 1
                ),
                Message(
                    id = "m2",
                    sender = MessageSender.ME,
                    text = "Looks good, thanks!",
                    timestamp = "10:16 AM",
                    dateTimestamp = nowMs - 86_400_000L,
                    simSlot = 1
                )
            )
        ),
        Conversation(
            id = "thread-2",
            title = "Bank OTP",
            phoneNumber = "16216",
            simSlot = 2,
            messages = listOf(
                Message(
                    id = "m3",
                    sender = MessageSender.THEM,
                    text = "Your OTP is 492011",
                    timestamp = "09:00 AM",
                    dateTimestamp = nowMs - 60 * 86_400_000L,
                    simSlot = 2
                )
            )
        )
    )

    private fun filterMessages(
        conversations: List<Conversation>,
        options: ExportFilterOptions,
        nowMs: Long
    ): List<Pair<Conversation, Message>> {
        val result = mutableListOf<Pair<Conversation, Message>>()
        val maxAgeMs = options.dateRangeDays?.let { it.toLong() * 86_400_000L }

        for (conv in conversations) {
            if (options.scope == ExportScope.CONVERSATIONS && !options.selectedConvIds.contains(conv.id)) {
                continue
            }
            if (options.scope == ExportScope.CONTACTS &&
                !options.selectedNumbers.contains(conv.title) &&
                !options.selectedNumbers.contains(conv.phoneNumber)
            ) {
                continue
            }
            for (msg in conv.messages) {
                if (msg.sender == MessageSender.THEM && !options.includeReceived) continue
                if (msg.sender == MessageSender.ME && !options.includeSent) continue
                if (maxAgeMs != null && msg.dateTimestamp > 0L && nowMs - msg.dateTimestamp > maxAgeMs) continue
                result.add(conv to msg)
            }
        }
        return result
    }

    private fun escapeXmlAttr(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun buildXml(items: List<Pair<Conversation, Message>>, backupDateMs: Long): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<!-- File Created By FlowMessage SMS Backup & Restore -->\n")
        append("<smses count=\"${items.size}\" backup_date=\"$backupDateMs\">\n")
        for ((conv, msg) in items) {
            val isMe = msg.sender == MessageSender.ME
            val type = if (isMe) "2" else "1"
            val address = escapeXmlAttr(conv.phoneNumber?.takeIf { it.isNotBlank() } ?: conv.title)
            val contact = escapeXmlAttr(conv.title)
            val body = escapeXmlAttr(msg.text)
            val subId = if ((msg.simSlot ?: conv.simSlot) == 2) "1" else "0"
            append(
                """  <sms protocol="0" address="$address" date="${msg.dateTimestamp}" type="$type" """ +
                    """body="$body" read="1" status="${if (isMe) 0 else -1}" sub_id="$subId" """ +
                    """readable_date="${escapeXmlAttr(msg.timestamp)}" contact_name="$contact" />"""
            )
            append("\n")
        }
        append("</smses>\n")
    }

    private fun buildCsv(items: List<Pair<Conversation, Message>>): String = buildString {
        append("\"Address\",\"Contact Name\",\"Type\",\"Date\",\"Timestamp\",\"SIM\",\"Body\"\r\n")
        for ((conv, msg) in items) {
            val address = (conv.phoneNumber?.takeIf { it.isNotBlank() } ?: conv.title).replace("\"", "\"\"")
            val contact = conv.title.replace("\"", "\"\"")
            val type = if (msg.sender == MessageSender.ME) "Sent" else "Received"
            val readableDate = msg.timestamp.replace("\"", "\"\"")
            val sim = "SIM ${msg.simSlot ?: conv.simSlot}"
            val body = msg.text.replace("\"", "\"\"")
            append("\"$address\",\"$contact\",\"$type\",\"$readableDate\",\"${msg.dateTimestamp}\",\"$sim\",\"$body\"\r\n")
        }
    }

    private fun parseCsvRow(line: String): List<String> {
        val cols = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == ',' && !inQuotes) {
                cols.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
            i++
        }
        cols.add(current.toString())
        return cols
    }

    @Test
    fun `filterMessages respects scope sender direction and dateRangeDays`() {
        val now = 1_800_000_000_000L
        val conversations = sampleConversations(now)

        val all = filterMessages(conversations, ExportFilterOptions(), now)
        assertEquals(3, all.size)

        val sentOnly = filterMessages(
            conversations,
            ExportFilterOptions(includeReceived = false, includeSent = true),
            now
        )
        assertEquals(1, sentOnly.size)
        assertEquals("m2", sentOnly.first().second.id)

        val convScoped = filterMessages(
            conversations,
            ExportFilterOptions(scope = ExportScope.CONVERSATIONS, selectedConvIds = listOf("thread-2")),
            now
        )
        assertEquals(1, convScoped.size)
        assertEquals("16216", convScoped.first().first.phoneNumber)

        val recent30Days = filterMessages(
            conversations,
            ExportFilterOptions(scope = ExportScope.DATE_RANGE, dateRangeDays = 30),
            now
        )
        assertEquals(2, recent30Days.size)
        assertTrue(recent30Days.none { it.second.id == "m3" })
    }

    @Test
    fun `xml backup round-trips attributes and XML special characters`() {
        val now = 1_800_000_000_000L
        val items = filterMessages(sampleConversations(now), ExportFilterOptions(), now)
        val xml = buildXml(items, now)

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(xml)))
        val root = doc.documentElement
        assertEquals("smses", root.tagName)
        assertEquals("3", root.getAttribute("count"))

        val smsNodes = root.getElementsByTagName("sms")
        assertEquals(3, smsNodes.length)

        val parsed = (0 until smsNodes.length).map { idx ->
            val el = smsNodes.item(idx) as org.w3c.dom.Element
            ParsedBackupSms(
                address = el.getAttribute("address"),
                contactName = el.getAttribute("contact_name").takeIf { it.isNotBlank() },
                date = el.getAttribute("date").toLong(),
                readableDate = el.getAttribute("readable_date"),
                type = if (el.getAttribute("type") == "2") 2 else 1,
                body = el.getAttribute("body"),
                read = el.getAttribute("read") != "0"
            )
        }

        assertEquals("+15550001111", parsed[0].address)
        assertEquals("Alice", parsed[0].contactName)
        assertEquals(1, parsed[0].type)
        assertEquals("Hey, check <this> & \"that\"", parsed[0].body)
        assertEquals(2, parsed[1].type)
        assertEquals("Looks good, thanks!", parsed[1].body)
        assertEquals("16216", parsed[2].address)
    }

    @Test
    fun `csv backup round-trips header columns escaped quotes and commas`() {
        val now = 1_800_000_000_000L
        val items = filterMessages(sampleConversations(now), ExportFilterOptions(), now)
        val csv = buildCsv(items)

        val lines = csv.lines().filter { it.isNotBlank() }
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("\"Address\",\"Contact Name\",\"Type\""))

        val row1 = parseCsvRow(lines[1])
        assertEquals(7, row1.size)
        assertEquals("+15550001111", row1[0])
        assertEquals("Alice", row1[1])
        assertEquals("Received", row1[2])
        assertEquals("10:15 AM", row1[3])
        assertEquals((now - 2 * 86_400_000L).toString(), row1[4])
        assertEquals("SIM 1", row1[5])
        assertEquals("Hey, check <this> & \"that\"", row1[6])

        val row2 = parseCsvRow(lines[2])
        assertEquals("Sent", row2[2])
        assertEquals("Looks good, thanks!", row2[6])
    }

    @Test
    fun `backup models expose expected format and duplicate enums`() {
        val preview = BackupPreviewData(
            fileName = "backup.xml",
            fileSizeBytes = 1024L,
            format = BackupFormat.XML,
            isValid = true,
            totalMessages = 2,
            receivedCount = 1,
            sentCount = 1,
            conversationCount = 1,
            dateSpan = "Oct 24, 2026 – Oct 26, 2026",
            compatibilityStatus = "Valid Standard XML (SMS Backup & Restore)",
            parsedMessages = emptyList()
        )
        assertTrue(preview.isValid)
        assertFalse(preview.format == BackupFormat.CSV)
        assertEquals(listOf("xml", "csv", "xlsx", "json"), ExportFormat.entries.map { it.id })
        assertEquals(3, DuplicateHandlingOption.entries.size)
    }
}
