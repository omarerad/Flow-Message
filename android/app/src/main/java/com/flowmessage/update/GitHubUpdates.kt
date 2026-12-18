package com.flowmessage.update

import android.os.Build
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl

internal data class ReleaseCheck(
    val result: UpdateResult,
    val release: UpdateRelease? = null,
    val etag: String? = null,
    val retryAt: Long = 0
)

@Singleton
internal class GitHubUpdates @Inject constructor(network: OkHttpClient) {
    private val client = network.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun latest(appId: String, previous: UpdateRelease?, etag: String?): ReleaseCheck {
        val request = Request.Builder().url(FlowProject.latestApi)
            .header("Accept", "application/vnd.github+json")
            .apply { if (previous != null && etag != null) header("If-None-Match", etag) }
            .build()
        return try {
            val responseData = client.newCall(request).consume { response ->
                when (response.code) {
                    200 -> {
                        val release = releaseJson.decodeFromString<GitHubRelease>(response.readLimited(1_048_576))
                        Latest.Release(release, response.header("ETag")?.takeIf { it.length <= 256 })
                    }
                    304 -> Latest.Result(ReleaseCheck(
                        if (previous != null) UpdateResult.Available else UpdateResult.InvalidMetadata, previous, etag
                    ))
                    404 -> Latest.Result(ReleaseCheck(UpdateResult.NoRelease))
                    429 -> Latest.Result(rateLimit(response))
                    403 -> Latest.Result(if (response.header("X-RateLimit-Remaining") == "0" ||
                        response.header("Retry-After") != null) rateLimit(response) else ReleaseCheck(UpdateResult.Unavailable))
                    else -> Latest.Result(ReleaseCheck(UpdateResult.Unavailable))
                }
            }
            when (responseData) {
                is Latest.Result -> responseData.value
                is Latest.Release -> readMetadata(responseData.value, appId, responseData.etag)
            }
        } catch (_: UnknownHostException) {
            ReleaseCheck(UpdateResult.Offline)
        } catch (_: InvalidRelease) {
            ReleaseCheck(UpdateResult.InvalidMetadata)
        } catch (_: SerializationException) {
            ReleaseCheck(UpdateResult.InvalidMetadata)
        } catch (_: IllegalArgumentException) {
            ReleaseCheck(UpdateResult.InvalidMetadata)
        } catch (_: IOException) {
            ReleaseCheck(UpdateResult.Unavailable)
        }
    }

    private suspend fun readMetadata(release: GitHubRelease, appId: String, etag: String?): ReleaseCheck {
        if (release.draft || release.prerelease) return ReleaseCheck(UpdateResult.NoRelease)
        val asset = release.assets.singleOrNull { it.name == "update.json" && it.size in 1..32_768 }
            ?: return ReleaseCheck(UpdateResult.InvalidMetadata)
        val url = release.assetUrl(asset) ?: return ReleaseCheck(UpdateResult.InvalidMetadata)
        val metadata = asset(url) { response ->
            if (!response.isSuccessful) throw InvalidRelease()
            val contents = response.readLimited(asset.size.toInt())
            if (contents.toByteArray().size.toLong() != asset.size) throw InvalidRelease()
            releaseJson.decodeFromString<UpdateMetadata>(contents)
        }
        return release.resolveUpdate(metadata, appId, Build.SUPPORTED_ABIS.orEmpty().toList())
            ?.let { ReleaseCheck(UpdateResult.Available, it, etag) }
            ?: ReleaseCheck(UpdateResult.InvalidMetadata)
    }

    suspend fun <T> asset(url: HttpUrl, offset: Long = 0, consume: (Response) -> T): T {
        if (!url.isOfficialAssetUrl()) throw InvalidRelease()
        var current = url
        repeat(6) {
            val request = Request.Builder().url(current)
                .header("Accept-Encoding", "identity")
                .apply { if (offset > 0) header("Range", "bytes=$offset-") }
                .build()
            when (val next = client.newCall(request).consume { response ->
                if (response.code in setOf(301, 302, 303, 307, 308)) {
                    val target = response.header("Location")?.let(current::resolve)?.takeIf(HttpUrl::isTrustedRedirect)
                        ?: throw InvalidRelease()
                    AssetResponse.Redirect(target)
                } else AssetResponse.Data(consume(response))
            }) {
                is AssetResponse.Data -> return next.value
                is AssetResponse.Redirect -> current = next.url
            }
        }
        throw InvalidRelease()
    }

    private fun rateLimit(response: Response): ReleaseCheck {
        val now = System.currentTimeMillis()
        val seconds = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 86_400)
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()?.takeIf { it in 1..9_999_999_999 }
        return ReleaseCheck(UpdateResult.RateLimited, retryAt = when {
            seconds != null -> now + seconds * 1000
            reset != null -> (reset * 1000).coerceIn(now + 1000, now + 86_400_000)
            else -> now + 60_000
        })
    }

    private sealed interface AssetResponse<out T> {
        data class Redirect(val url: HttpUrl) : AssetResponse<Nothing>
        data class Data<T>(val value: T) : AssetResponse<T>
    }

    private sealed interface Latest {
        data class Release(val value: GitHubRelease, val etag: String?) : Latest
        data class Result(val value: ReleaseCheck) : Latest
    }
}

internal class InvalidRelease : IOException()

private fun HttpUrl.isSafeHttps() = isHttps && port == 443 && username.isEmpty() && password.isEmpty() && fragment == null

private fun HttpUrl.isOfficialAssetUrl() = isSafeHttps() && host == "github.com" && query == null &&
    pathSegments.take(4) == listOf(FlowProject.owner, FlowProject.repository, "releases", "download")

private fun HttpUrl.isTrustedRedirect() = isSafeHttps() &&
    (isOfficialAssetUrl() || host in setOf("release-assets.githubusercontent.com",
        "objects.githubusercontent.com", "github-releases.githubusercontent.com"))

private fun Response.readLimited(limit: Int): String {
    val body = body
    if (body.contentLength() > limit) throw InvalidRelease()
    val source = body.source()
    if (source.request(limit.toLong() + 1)) throw InvalidRelease()
    return source.readUtf8()
}

/** Keep cancellation attached to the call until the response body has been consumed. */
private suspend fun <T> Call.consume(read: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                response.use { if (continuation.isActive) continuation.resume(read(it)) }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }
    })
}
