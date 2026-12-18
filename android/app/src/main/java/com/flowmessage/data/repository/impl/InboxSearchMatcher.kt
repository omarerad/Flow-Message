package com.flowmessage.data.repository.impl

import android.net.Uri
import com.flowmessage.data.model.InboxMessageSearch
import com.flowmessage.util.SearchText
import com.flowmessage.data.model.InboxMessageType
import com.flowmessage.data.repository.LinkPreviewRepository

internal class InboxSearchMatcher(
    val search: InboxMessageSearch,
    private val links: LinkPreviewRepository
) {
    private val query = SearchText(search.query)

    fun acceptsSubscription(subscriptionId: Int?): Boolean =
        search.subscriptionId == null || search.subscriptionId == subscriptionId

    fun matches(text: String, mediaType: String? = null): Boolean {
        if (!query.matches(text)) return false
        return when (search.type) {
            InboxMessageType.IMAGE -> mediaType == "image"
            InboxMessageType.VIDEO -> mediaType == "video"
            InboxMessageType.LINK -> links.extractUrls(text).isNotEmpty()
            InboxMessageType.PLACE -> text.trimStart().startsWith("geo:", ignoreCase = true) ||
                links.extractUrls(text).any { link ->
                    val uri = Uri.parse(if (link.contains("://")) link else "https://$link")
                    when (uri.host?.lowercase()) {
                        "maps.google.com", "maps.app.goo.gl", "maps.apple.com" -> true
                        "goo.gl", "google.com", "www.google.com" -> uri.pathSegments.firstOrNull() == "maps"
                        else -> false
                    }
                }
            else -> true
        }
    }
}
