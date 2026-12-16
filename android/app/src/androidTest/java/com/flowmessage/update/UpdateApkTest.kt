package com.flowmessage.update

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateApkTest {
    @Test fun comparesArchiveMetadataAndActualCertificate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = InstalledApp.read(context)
        val base = File(context.applicationInfo.sourceDir)
        val verifier = UpdateApk(GitHubUpdates(OkHttpClient()))
        val metadata = UpdateMetadata(
            schemaVersion = 1,
            versionName = installed.name,
            versionCode = installed.code,
            packageName = context.packageName,
            minSdk = context.applicationInfo.minSdkVersion,
            channel = FlowProject.channel,
            apkName = "fixture.apk",
            apkSize = base.length(),
            sha256 = checksum(base)
        )
        fun candidate(data: UpdateMetadata = metadata) = UpdateRelease(
            "Fixture", "fixture", null, "", data, ""
        )
        val older = installed.copy(code = installed.code - 1)
        val downloaded = verifier.partialFile(context)
        downloaded.parentFile?.mkdirs()
        base.copyTo(downloaded, overwrite = true)
        try {
            assertTrue(verifier.verify(context, older, candidate(), downloaded))
        } finally {
            downloaded.delete()
        }
        assertFalse(verifier.verify(context, installed, candidate(), base))
        assertFalse(verifier.verify(context, older, candidate(metadata.copy(sha256 = "0".repeat(64))), base))
        assertFalse(verifier.verify(context, older, candidate(metadata.copy(apkSize = base.length() + 1)), base))
        assertFalse(verifier.verify(context, older, candidate(metadata.copy(versionCode = installed.code + 1)), base))
        assertFalse(verifier.verify(context, older, candidate(metadata.copy(packageName = "com.example.other")), base))
        assertFalse(verifier.verify(context, older, candidate(metadata.copy(minSdk = Build.VERSION.SDK_INT + 1)), base))
        Unit
    }

    @Test fun rejectsDifferentlySignedApkEvenWithMatchingChecksum() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = File(context.filesDir, "about-update-test.apk")
        assumeTrue("Provide the same application and version signed with a different key", fixture.isFile)
        val installed = InstalledApp.read(context)
        val candidate = UpdateRelease("Fixture", "fixture", null, "", UpdateMetadata(
            schemaVersion = 1,
            versionName = installed.name,
            versionCode = installed.code,
            packageName = context.packageName,
            minSdk = context.applicationInfo.minSdkVersion,
            channel = FlowProject.channel,
            apkName = "fixture.apk",
            apkSize = fixture.length(),
            sha256 = checksum(fixture)
        ), "")
        assertFalse(UpdateApk(GitHubUpdates(OkHttpClient())).verify(
            context, installed.copy(code = installed.code - 1), candidate, fixture
        ))
        Unit
    }

    private fun checksum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val number = input.read(buffer)
                if (number < 0) break
                digest.update(buffer, 0, number)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
