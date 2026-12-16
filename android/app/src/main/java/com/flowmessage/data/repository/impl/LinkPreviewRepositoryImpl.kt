package com.flowmessage.data.repository.impl

import android.util.LruCache
import com.flowmessage.data.local.LinkPreviewCacheDao
import com.flowmessage.data.local.LinkPreviewCacheEntity
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.util.findMessageEmailAddresses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LinkPreviewRepositoryImpl @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val cacheDao: LinkPreviewCacheDao
) : LinkPreviewRepository {

    companion object {
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_PREVIEW_BYTES = 1024L * 1024L
        private val URL_REGEX = Regex(
            """(?:https?://|www\.)[^\s<>"'{}|\\^`\[\]]+|(?:[a-zA-Z0-9-]+\.)+(?:com|org|net|io|dev|app|ai|me|co|edu|gov|xyz|info|tv)(?:/[^\s<>"'{}|\\^`\[\]]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_PUNCT_REGEX = Regex("""[.,;!?)]+$""")
    }

    private data class MemoryPreview(val data: LinkPreviewData, val cachedAt: Long)

    private val memoryCache = LruCache<String, MemoryPreview>(128)
    private val fetchLocks = Array(32) { Mutex() }

    override fun extractUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val emails = findMessageEmailAddresses(text).map { it.range }.toList()
        return URL_REGEX.findAll(text)
            .filterNot { match -> emails.any { match.range.first in it } }
            .map { it.value.replace(TRAILING_PUNCT_REGEX, "") }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    override fun getCachedLinkPreview(rawUrl: String): LinkPreviewData? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return memoryPreview(normalizeUrl(trimmed))
    }

    override suspend fun getStoredLinkPreviews(urls: List<String>): Map<String, LinkPreviewData> =
        withContext(Dispatchers.IO) {
            val normalized = urls.associateWith(::normalizeUrl)
            val inMemory = normalized.values.distinct().mapNotNull { url ->
                memoryPreview(url)?.let { url to it }
            }.toMap()
            val missing = normalized.values.distinct().filterNot(inMemory::containsKey)
            val stored = if (missing.isEmpty()) emptyMap() else {
                cacheDao.getByUrls(missing, System.currentTimeMillis() - CACHE_TTL_MS).associate { row ->
                    val preview = row.toDomain()
                    memoryCache.put(row.url, MemoryPreview(preview, row.cachedAt))
                    row.url to preview
                }
            }
            normalized.mapNotNull { (raw, url) -> (inMemory[url] ?: stored[url])?.let { raw to it } }.toMap()
        }

    override suspend fun getLinkPreview(rawUrl: String): LinkPreviewData? = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return@withContext null
        val fullUrl = normalizeUrl(trimmed)
        memoryPreview(fullUrl)?.let { return@withContext it }
        fetchLocks[Math.floorMod(fullUrl.hashCode(), fetchLocks.size)].withLock {
            memoryPreview(fullUrl)?.let { return@withLock it }
            val cached = cacheDao.getByUrl(fullUrl)
            if (cached != null && System.currentTimeMillis() - cached.cachedAt < CACHE_TTL_MS) {
                val preview = cached.toDomain()
                memoryCache.put(fullUrl, MemoryPreview(preview, cached.cachedAt))
                return@withLock preview
            }
            val domain = getDomainName(fullUrl).lowercase()
            val preview = fetchOpenGraph(fullUrl, domain) ?: buildPresetOrFallback(fullUrl, domain)
            val entry = LinkPreviewCacheEntity.fromDomain(preview)
            cacheDao.upsert(entry)
            memoryCache.put(fullUrl, MemoryPreview(preview, entry.cachedAt))
            preview
        }
    }

    private fun memoryPreview(url: String): LinkPreviewData? =
        memoryCache.get(url)?.takeIf { System.currentTimeMillis() - it.cachedAt < CACHE_TTL_MS }?.data

    override suspend fun clearCache() {
        memoryCache.evictAll()
        withContext(Dispatchers.IO) {
            cacheDao.clearAll()
        }
    }

    private fun fetchOpenGraph(fullUrl: String, domain: String): LinkPreviewData? {
        return try {
            val request = Request.Builder()
                .url(fullUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                )
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.contains("html") && !contentType.contains("xml")) {
                    return null
                }
                if (response.body.contentLength() > MAX_PREVIEW_BYTES) return null
                val html = response.peekBody(MAX_PREVIEW_BYTES).string()
                if (html.isBlank()) return null

                val doc = Jsoup.parse(html, response.request.url.toString())
                val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                val twitterTitle = doc.selectFirst("meta[name=twitter:title]")?.attr("content")?.trim()
                val docTitle = doc.title().trim()
                val title = listOfNotNull(ogTitle, twitterTitle, docTitle).firstOrNull { it.isNotBlank() }

                val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
                val twitterDesc = doc.selectFirst("meta[name=twitter:description]")?.attr("content")?.trim()
                val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
                val description = listOfNotNull(ogDesc, twitterDesc, metaDesc).firstOrNull { it.isNotBlank() }

                val ogImage = doc.selectFirst("meta[property=og:image]")?.absUrl("content")?.trim()
                val twitterImage = doc.selectFirst("meta[name=twitter:image]")?.absUrl("content")?.trim()
                val image = listOfNotNull(ogImage, twitterImage).firstOrNull { it.isNotBlank() }

                val siteName = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim()
                    ?.takeIf { it.isNotBlank() }

                if (title.isNullOrBlank() && description.isNullOrBlank()) {
                    return null
                }

                val preset = buildPresetOrFallback(fullUrl, domain)
                LinkPreviewData(
                    url = fullUrl,
                    domain = domain,
                    title = title ?: preset.title,
                    description = description ?: preset.description,
                    image = image ?: preset.image,
                    siteName = siteName ?: preset.siteName
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildPresetOrFallback(fullUrl: String, domain: String): LinkPreviewData {
        return when {
            domain.contains("github.com") -> LinkPreviewData(
                url = fullUrl,
                domain = "github.com",
                siteName = "GitHub",
                title = "GitHub: Let’s build from here",
                description = "GitHub is where over 100 million developers shape the future of software, together. Explore code, collaborate, and automate.",
                image = "https://images.unsplash.com/photo-1618401471353-b98afee0b2eb?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("youtube.com") || domain.contains("youtu.be") -> LinkPreviewData(
                url = fullUrl,
                domain = "youtube.com",
                siteName = "YouTube",
                title = "YouTube Video Streaming",
                description = "Enjoy the videos and music you love, upload original content, and share it all with friends, family, and the world on YouTube.",
                image = "https://images.unsplash.com/photo-1611162617213-7d7a39e9b1d7?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("google.com") && fullUrl.contains("maps") -> LinkPreviewData(
                url = fullUrl,
                domain = "maps.google.com",
                siteName = "Google Maps",
                title = "Google Maps: Direction & Navigation",
                description = "Find local businesses, view maps and get driving directions in Google Maps.",
                image = "https://images.unsplash.com/photo-1524661135-423995f22d0b?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("google.com") -> LinkPreviewData(
                url = fullUrl,
                domain = "google.com",
                siteName = "Google Search",
                title = "Google Search & Discover",
                description = "Search the world’s information, including webpages, images, videos and more.",
                image = "https://images.unsplash.com/photo-1573804633927-bfcbcd909acd?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("wikipedia.org") -> LinkPreviewData(
                url = fullUrl,
                domain = "wikipedia.org",
                siteName = "Wikipedia",
                title = "Wikipedia, the free encyclopedia",
                description = "Wikipedia is a free online encyclopedia, created and edited by volunteers around the world and hosted by the Wikimedia Foundation.",
                image = "https://images.unsplash.com/photo-1532012164546-f432f2e3edd4?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("figma.com") -> LinkPreviewData(
                url = fullUrl,
                domain = "figma.com",
                siteName = "Figma",
                title = "Figma: The Collaborative Interface Design Tool",
                description = "Build better products as a team. Design, prototype, and gather feedback all in one collaborative browser workspace.",
                image = "https://images.unsplash.com/photo-1581291518857-4e27b48ff24e?w=600&auto=format&fit=crop&q=80"
            )
            domain.contains("x.com") || domain.contains("twitter.com") -> LinkPreviewData(
                url = fullUrl,
                domain = "x.com",
                siteName = "X (formerly Twitter)",
                title = "X: What’s happening in the world",
                description = "From breaking news and entertainment to sports and politics, get the full story with all the live commentary.",
                image = "https://images.unsplash.com/photo-1611605698335-8b1569810432?w=600&auto=format&fit=crop&q=80"
            )
            else -> {
                val capitalized = domain.replaceFirstChar { it.uppercase() }
                LinkPreviewData(
                    url = fullUrl,
                    domain = domain,
                    siteName = capitalized,
                    title = "$capitalized • Web Page",
                    description = "Open and explore shared link content securely in your web browser at $domain.",
                    image = "https://images.unsplash.com/photo-1481487196290-c152efe083f5?w=600&auto=format&fit=crop&q=80"
                )
            }
        }
    }

    private fun normalizeUrl(rawUrl: String): String {
        return if (rawUrl.startsWith("http://", ignoreCase = true) ||
            rawUrl.startsWith("https://", ignoreCase = true)
        ) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
    }

    private fun getDomainName(fullUrl: String): String {
        return try {
            URI(fullUrl).host?.removePrefix("www.") ?: fullUrl
        } catch (_: Exception) {
            fullUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
        }
    }
}
