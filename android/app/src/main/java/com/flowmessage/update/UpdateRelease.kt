package com.flowmessage.update

import com.flowmessage.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object FlowProject {
    const val owner = "omarerad"
    const val repository = "Flow-Message"
    const val developer = "AXEON"
    const val copyrightYear = 2026
    const val channel = "stable"
    const val repoUrl = "https://github.com/$owner/$repository"
    const val releasesUrl = "$repoUrl/releases"
    const val issuesUrl = "$repoUrl/issues"
    const val bugUrl = "$issuesUrl/new?template=bug_report.md"
    const val featureUrl = "$issuesUrl/new?template=feature_request.md"
    const val privacyUrl = "$repoUrl/blob/main/PRIVACY.md"
    const val downloadUrl = "$releasesUrl"
    const val latestApi = "https://api.github.com/repos/$owner/$repository/releases/latest"
    val githubUpdates get() = BuildConfig.DISTRIBUTION == "github"
}

internal val releaseJson = Json { ignoreUnknownKeys = true }

internal fun changelogNotes(changelog: String, versionName: String): String {
    val version = Regex.escape(versionName)
    val heading = Regex("""## (?:\[$version]|$version)(?:[ \t]*[-–—][ \t]*.*)?[ \t]*""")
    return changelog.lineSequence()
        .dropWhile { !heading.matches(it) }
        .drop(1)
        .takeWhile { !it.startsWith("## ") }
        .joinToString("\n")
        .trim()
}

private val shaPattern = Regex("[0-9a-fA-F]{64}")
private val apkNamePattern = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}\\.apk", RegexOption.IGNORE_CASE)

@Serializable
internal data class UpdateMetadata(
    val schemaVersion: Int,
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
    val minSdk: Int,
    val channel: String,
    val apkName: String,
    val apkSize: Long,
    val sha256: String
) {
    fun validFor(appId: String): Boolean =
        schemaVersion == 1 && channel == FlowProject.channel && packageName == appId &&
            versionCode in 1..Int.MAX_VALUE.toLong() &&
            versionName.isNotBlank() && versionName.length <= 80 && versionName.none(Char::isISOControl) &&
            minSdk >= 26 && apkNamePattern.matches(apkName) && apkSize in 1..512L * 1024L * 1024L &&
            shaPattern.matches(sha256)
}

@Serializable
internal data class GitHubAsset(
    val name: String,
    val size: Long,
    @SerialName("browser_download_url") val url: String,
    val digest: String? = null
)

@Serializable
internal data class GitHubRelease(
    val name: String? = null,
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val url: String,
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean,
    val prerelease: Boolean,
    val body: String? = null,
    val assets: List<GitHubAsset>
) {
    fun assetUrl(asset: GitHubAsset): HttpUrl? {
        val expected = FlowProject.releasesUrl.toHttpUrl().newBuilder()
            .addPathSegment("download").addPathSegment(tag).addPathSegment(asset.name).build()
        return expected.takeIf { it == asset.url.toHttpUrlOrNull() }
    }
}

@Serializable
internal data class UpdateRelease(
    val title: String,
    val tag: String,
    val publishedAt: String?,
    val notes: String,
    val metadata: UpdateMetadata,
    val downloadUrl: String
) {
    // Use the verified repository and tag, independent of any URL in release notes.
    val pageUrl: String get() = FlowProject.releasesUrl.toHttpUrl().newBuilder()
        .addPathSegment("tag").addPathSegment(tag).build().toString()
}

internal enum class UpdateResult {
    Idle, Checking, UpToDate, Available, Offline, Unavailable, RateLimited,
    NoRelease, InvalidMetadata, Incompatible, NotConfigured
}

internal fun GitHubRelease.resolveUpdate(
    metadata: UpdateMetadata,
    appId: String,
    supportedAbis: List<String> = emptyList()
): UpdateRelease? {
    if (draft || prerelease || tag.isBlank() || tag.length > 120 ||
        tag.split('/').any { it == "." || it == ".." || it.isBlank() } ||
        !metadata.validFor(appId)) return null
    // Older clients use the universal entry in update.json. GitHub supplies a
    // separate size and SHA-256 for each ABI asset in this same release.
    val prefix = metadata.apkName.removeSuffix("-universal.apk")
    if (prefix != metadata.apkName) {
        for (abi in supportedAbis) {
            val name = "$prefix-$abi.apk"
            val asset = assets.singleOrNull { it.name == name } ?: continue
            val digest = asset.digest?.takeIf { it.startsWith("sha256:") } ?: continue
            val variant = metadata.copy(apkName = name, apkSize = asset.size, sha256 = digest.removePrefix("sha256:"))
            if (variant.validFor(appId) && assetUrl(asset) != null) return resolvedRelease(variant, asset)
        }
    }
    val apk = assets.singleOrNull { it.name == metadata.apkName } ?: return null
    if (apk.size != metadata.apkSize ||
        (apk.digest != null && !apk.digest.equals("sha256:${metadata.sha256}", ignoreCase = true))) return null
    return resolvedRelease(metadata, apk)
}

private fun GitHubRelease.resolvedRelease(metadata: UpdateMetadata, apk: GitHubAsset): UpdateRelease? {
    val url = assetUrl(apk) ?: return null
    val result = UpdateRelease(
        title = name?.take(120)?.ifBlank { tag } ?: tag,
        tag = tag,
        publishedAt = publishedAt,
        notes = body.orEmpty().take(24_000),
        metadata = metadata,
        downloadUrl = url.toString()
    )
    return result.takeIf { it.pageUrl.toHttpUrl() == this.url.toHttpUrlOrNull() }
}

internal fun UpdateRelease.compareToInstalled(version: Long, sdk: Int): UpdateResult = when {
    metadata.versionCode <= version -> UpdateResult.UpToDate
    metadata.minSdk > sdk -> UpdateResult.Incompatible
    else -> UpdateResult.Available
}
