package com.flowmessage

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.system.AttachmentStager
import com.flowmessage.system.MmsCapabilityChecker
import com.flowmessage.system.SharedContact
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactSharingTest {
    @Test
    fun vCardUsesFileProviderAndCanBeRemoved(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED)
        val stager = AttachmentStager(context, MmsCapabilityChecker(context))
        val contact = SharedContact("QA Test Contact", listOf("+15550100100", "+15550100101"))
        val attachment = stager.stageContactVCard(contact).getOrThrow()
        try {
            assertEquals("content", attachment.stagedUri.scheme)
            assertEquals("${context.packageName}.fileprovider", attachment.stagedUri.authority)
            assertEquals("text/x-vcard", attachment.mimeType)
            assertEquals(contact.asText(), attachment.contactText)
            val content = context.contentResolver.openInputStream(attachment.stagedUri)
                ?.bufferedReader()?.use { it.readText() }
            assertEquals(contact.asVCard(), content)
        } finally {
            stager.removeStagedAttachment(attachment)
        }
        assertTrue(runCatching {
            context.contentResolver.openInputStream(attachment.stagedUri)?.close()
        }.exceptionOrNull() is java.io.FileNotFoundException)
    }
}
