package com.flowmessage.update

import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdatesTest {
    @Test fun changelogMatchesExactVersionHeading() {
        val changelog = """
            ## 1.0.10
            - A different release

            ## [1.0.1] - 2026-12-16
            - The installed release

            ## 1.0.0
            - The production baseline
        """.trimIndent()
        assertEquals("- The installed release", changelogNotes(changelog, "1.0.1"))
        assertEquals("- The production baseline", changelogNotes(changelog, "1.0.0"))
        assertEquals("", changelogNotes(changelog, "1.0"))
    }

    private val appId = "com.axeon.flowmessage"
    private val sha = "0".repeat(64)
    private val metadata = UpdateMetadata(1, "1.0.10", 10, appId, 26, "stable", "Flow-Message-v1.0.10.apk", 4000, sha)
    private val document = releaseJson.encodeToString(metadata)
    private val download = "${FlowProject.releasesUrl}/download/v1.0.10"
    private val release = GitHubRelease(
        name = "Flow Message 1.0.10", tag = "v1.0.10", url = "${FlowProject.releasesUrl}/tag/v1.0.10",
        draft = false, prerelease = false,
        assets = listOf(
            GitHubAsset("unrelated.apk", 5000, "$download/unrelated.apk"),
            GitHubAsset("update.json", document.length.toLong(), "$download/update.json"),
            GitHubAsset(metadata.apkName, metadata.apkSize, "$download/${metadata.apkName}", "sha256:$sha")
        )
    )

    @Test fun usesNamedAssetAndNumericVersion() = runBlocking {
        val checked = mockRelease(release).latest(appId, null, null)
        val found = requireNotNull(checked.release)
        assertEquals("$download/${metadata.apkName}", found.downloadUrl)
        assertEquals(UpdateResult.Available, found.compareToInstalled(9, 26))
        assertEquals(UpdateResult.UpToDate, found.compareToInstalled(10, 26))
        assertEquals(UpdateResult.UpToDate, found.compareToInstalled(11, 26))
        assertEquals(UpdateResult.Incompatible, found.compareToInstalled(9, 25))
    }

    @Test fun separatesNoReleaseOfflineRateLimitAndServerFailure() = runBlocking {
        assertEquals(UpdateResult.NoRelease, client { response(it, 404) }.latest(appId, null, null).result)
        assertEquals(UpdateResult.Unavailable, client { response(it, 503) }.latest(appId, null, null).result)
        assertEquals(UpdateResult.Offline, client { throw UnknownHostException() }.latest(appId, null, null).result)
        val limited = client { response(it, 429).newBuilder().header("Retry-After", "600").build() }
            .latest(appId, null, null)
        assertEquals(UpdateResult.RateLimited, limited.result)
        assertTrue(limited.retryAt > System.currentTimeMillis())
    }

    @Test fun conditionalResponseUsesPreviouslyVerifiedRelease() = runBlocking {
        val prior = requireNotNull(release.resolveUpdate(metadata, appId))
        val api = client {
            assertEquals("\"valid\"", it.header("If-None-Match"))
            response(it, 304)
        }
        assertEquals(prior, api.latest(appId, prior, "\"valid\"").release)
        assertEquals(UpdateResult.InvalidMetadata, client { response(it, 304) }.latest(appId, null, null).result)
    }

    @Test fun rejectsPrereleasesAndMissingOrMalformedMetadata() = runBlocking {
        assertEquals(UpdateResult.NoRelease, mockRelease(release.copy(prerelease = true)).latest(appId, null, null).result)
        assertEquals(UpdateResult.NoRelease, mockRelease(release.copy(draft = true)).latest(appId, null, null).result)
        assertEquals(UpdateResult.InvalidMetadata,
            mockRelease(release.copy(assets = release.assets.filterNot { it.name == "update.json" }))
                .latest(appId, null, null).result)
        val wrongJson = "x".repeat(document.length)
        assertEquals(UpdateResult.InvalidMetadata, mockRelease(release, wrongJson).latest(appId, null, null).result)
    }

    @Test fun rejectsWrongPackageSizeDigestAndUntrustedAssets() {
        assertFalse(metadata.copy(schemaVersion = 2).validFor(appId))
        assertFalse(metadata.copy(packageName = "other.app").validFor(appId))
        assertFalse(metadata.copy(sha256 = "bad").validFor(appId))
        assertEquals(null, release.resolveUpdate(metadata.copy(apkSize = 1234), appId))
        val otherOrigin = release.assets.last().copy(url = "https://example.com/${metadata.apkName}")
        val badDigest = release.assets.last().copy(digest = "sha256:${"1".repeat(64)}")
        assertEquals(null, release.copy(assets = release.assets.dropLast(1) + otherOrigin).resolveUpdate(metadata, appId))
        assertEquals(null, release.copy(assets = release.assets.dropLast(1) + badDigest).resolveUpdate(metadata, appId))
    }

    @Test fun limitsRedirectsAndValidatesResumedRange() = runBlocking {
        val apkUrl = "$download/${metadata.apkName}".toHttpUrl()
        val trusted = client { request ->
            if (request.url.host == "github.com") {
                response(request, 302).newBuilder()
                    .header("Location", "https://release-assets.githubusercontent.com/example").build()
            } else {
                assertEquals("bytes=100-", request.header("Range"))
                response(request, 206)
            }
        }
        assertEquals(206, trusted.asset(apkUrl, 100) { it.code })
        val untrusted = client { response(it, 302).newBuilder().header("Location", "https://example.com/asset").build() }
        assertTrue(runCatching { untrusted.asset(apkUrl) { it.code } }.exceptionOrNull() is InvalidRelease)
        assertTrue(validRange("bytes 100-3999/4000", 100, 4000))
        assertFalse(validRange("bytes 0-3999/4000", 100, 4000))
    }

    private fun mockRelease(value: GitHubRelease, body: String = document) = client {
        when (it.url.host) {
            "api.github.com" -> response(it, 200, releaseJson.encodeToString(value))
            else -> response(it, 200, body)
        }
    }

    private fun client(handler: (Request) -> Response) = GitHubUpdates(
        OkHttpClient.Builder().addInterceptor { handler(it.request()) }.build()
    )

    private fun response(request: Request, code: Int, body: String = "") = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("Test response")
        .body(body.toResponseBody()).build()
}
