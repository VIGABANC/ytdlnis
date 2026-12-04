package com.mediasaver.app.browser.model

/**
 * Represents a link detected on a web page.
 */
data class DetectedLink(
    val id: String,
    val url: String,
    val title: String,
    val pageUrl: String,
    val linkType: LinkType = LinkType.ANCHOR,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long? = null
) {
    enum class LinkType {
        ANCHOR,
        META_REFRESH,
        CANONICAL
    }

    companion object {
        fun generateId(pageUrl: String, url: String): String {
            return "$pageUrl|$url"
        }
    }
}
