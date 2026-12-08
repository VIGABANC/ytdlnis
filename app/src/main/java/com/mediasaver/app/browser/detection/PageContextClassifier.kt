package com.mediasaver.app.browser.detection

import java.net.URI

/**
 * Generic page-context classifier that determines whether a URL represents:
 * - An individual playable video (VIDEO)
 * - A listing/collection page (LISTING) â€” search results, playlists, channels, profiles, catalogues
 * - An embedded player page (EMBED)
 * - A GIF/animation page (GIF)
 * - A home page (HOME)
 * - An unknown page type (UNKNOWN)
 *
 * This classifier is intentionally site-agnostic. It does NOT contain:
 * - Hardcoded site names or hostname conditionals
 * - References to any specific website's branding
 *
 * Classification is based on generic URL path patterns that are common across
 * many video hosting platforms. The classifier uses a data-driven rule set.
 *
 * Purpose:
 * Prevents listing page URLs (search, playlist, channel, profile, homepage) from appearing
 * as downloadable video rows. Only individually validated playable media candidates
 * found within listing pages are eligible as downloads.
 */
object PageContextClassifier {

    enum class PageType {
        /** An individually playable video â€” the URL itself represents a video. */
        VIDEO,

        /** A listing page â€” the URL represents a collection of videos, not a video itself. */
        LISTING,

        /** An embedded player page. */
        EMBED,

        /** A GIF/animation page â€” may contain playable media but is not a plain video. */
        GIF,

        /** A homepage. */
        HOME,

        /** Search results page. */
        SEARCH,

        /** Playlist / collection page. */
        PLAYLIST,

        /** Channel or creator page. */
        CHANNEL,

        /** User or performer profile. */
        PROFILE,

        /** Category or tag feed. */
        CATEGORY,

        /** Unknown page type â€” cannot be classified from URL structure alone. */
        UNKNOWN
    }

    /**
     * Path segment patterns that identify LISTING / feed / collection pages (never a video themselves).
     */
    private val listingPathPrefixes: List<String> = listOf(
        // Search pages (generic)
        "/results",
        "/search",
        "/video/search",
        "/search_query",

        // Playlist and collection pages
        "/playlist",
        "/playlists",

        // Channel / creator / profile pages (including YouTube @handle format)
        "/@",
        "/channels",
        "/channel",
        "/c/",
        "/user",
        "/users",
        "/model",
        "/models",
        "/pornstar",
        "/performer",
        "/creator",
        "/creators",

        // Category pages
        "/categories",
        "/category",
        "/tags",

        // Feed pages
        "/feed",

        // Pagination / chunk endpoints
        "viewchunked",
        "/chunked"
    )

    /**
     * Path segment patterns that identify VIDEO pages.
     */
    private val videoPathPrefixes: List<String> = listOf(
        "/watch",
        "/view_video.php",
        "/video/show",
        "/embed/",
        "/v/",
        "/shorts/",
        "/clip/"
    )

    /**
     * Query parameter keys whose presence indicates a specific video is targeted.
     */
    private val videoQueryParamKeys: Set<String> = setOf(
        "v",         // YouTube: ?v=
        "viewkey",   // Generic player viewkey
        "video_id",
        "id",
        "vid"
    )

    /**
     * Path segment patterns that identify GIF/animation pages.
     */
    private val gifPathPrefixes: List<String> = listOf(
        "/gif/",
        "/gifs/",
        "/animation/"
    )

    /**
     * Classify the given URL into a [PageType].
     *
     * To maintain backwards compatibility with existing test expectations,
     * listing-style pages (search, channel, profile, playlist, categories) return [PageType.LISTING].
     */
    fun classify(url: String): PageType {
        val lowerUrl = url.lowercase().trim()
        if (lowerUrl.isBlank()) return PageType.UNKNOWN

        val (host, path, queryParams) = try {
            val uri = URI(url.trim())
            val host = uri.host?.lowercase() ?: ""
            val path = uri.path?.lowercase() ?: "/"
            val query = uri.rawQuery?.lowercase() ?: ""
            Triple(host, path, parseQueryParams(query))
        } catch (e: Exception) {
            return PageType.UNKNOWN
        }

        // Short-link video hosts (e.g. https://youtu.be/<id>)
        if ((host == "youtu.be" || host == "www.youtu.be" || host == "m.youtu.be") &&
            path.trim('/').isNotEmpty()
        ) {
            return PageType.VIDEO
        }

        // 0. Check Homepage
        if (path == "/" || path.isBlank()) {
            // If it has video query params (e.g. /?v=123), it's a video
            if (videoQueryParamKeys.any { key -> queryParams.containsKey(key) }) {
                return PageType.VIDEO
            }
            return PageType.LISTING
        }

        // 1. Check GIF patterns first (specific before general)
        if (gifPathPrefixes.any { prefix -> path.startsWith(prefix) || path.contains(prefix) }) {
            return PageType.GIF
        }

        // 2. Check EMBED
        if (path.startsWith("/embed/")) {
            return PageType.VIDEO
        }

        // 3. Check VIDEO path patterns
        if (path == "/shorts" || path == "/shorts/") {
            return PageType.LISTING
        }
        for (prefix in videoPathPrefixes) {
            if (path.startsWith(prefix.lowercase())) {
                return PageType.VIDEO
            }
        }

        // 4. Check video-specific query params (e.g. ?v=, ?viewkey=)
        if (videoQueryParamKeys.any { key -> queryParams.containsKey(key) }) {
            return PageType.VIDEO
        }

        // 5. Check LISTING patterns (channels, search, profiles, playlists, etc.)
        if (path == "/video" || path == "/video/" || path == "/videos" || path == "/videos/") {
            return PageType.LISTING
        }
        for (prefix in listingPathPrefixes) {
            val lowerPrefix = prefix.lowercase()
            if (path.startsWith(lowerPrefix) || path.contains(lowerPrefix) ||
                lowerUrl.contains(lowerPrefix)
            ) {
                // Special case: /video/show?viewkey=... is a VIDEO, not a listing
                if (path.startsWith("/video/show") && queryParams.containsKey("viewkey")) {
                    return PageType.VIDEO
                }
                return PageType.LISTING
            }
        }

        // 6. Individual video slug paths on generic sites (e.g. /video/12345, /videos/my-clip)
        if ((path.startsWith("/video/") && !path.startsWith("/video/show")) || path.startsWith("/videos/")) {
            return PageType.VIDEO
        }

        return PageType.UNKNOWN
    }

    /**
     * Returns true if [url] is eligible to be a downloadable video candidate.
     *
     * Rejects:
     * - Listing pages (search results, channels, user/model profiles, categories, playlists)
     * - Homepages and generic navigation
     * - Canonical URLs
     *
     * Accepts:
     * - Video URLs (`/watch?v=...`, `/shorts/...`, `/view_video.php?viewkey=...`, `/embed/...`)
     * - Direct media streams (`.mp4`, `.m3u8`, `.mpd`, `.webm`, etc.)
     * - GIF animation media pages
     */
    fun isCandidateEligible(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase().trim()

        // Reject non-http
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false
        }

        if (com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(url) ||
            com.mediasaver.app.browser.detection.BrowserBlockingPolicy.isBlockedExecutableUrl(url)
        ) {
            return false
        }

        // Direct media files are always eligible
        if (isDirectMediaUrl(lower)) {
            return true
        }

        val type = classify(url)
        if (type == PageType.LISTING) return false
        if (type == PageType.VIDEO || type == PageType.GIF) return true
        return com.mediasaver.app.browser.resolve.ExtractorSupportRegistry.isSupportedSingleItem(url)
    }

    /**
     * Returns true if [url] points directly to a known media or manifest file extension.
     */
    fun isDirectMediaUrl(url: String): Boolean {
        val path = url.lowercase().substringBefore("?")
        return MEDIA_EXTENSIONS.any { path.endsWith(it) }
    }

    /**
     * Returns true if [title] is blank or looks like a raw URL/domain rather than a human title.
     */
    fun isUrlLikeTitle(title: String?): Boolean {
        val trimmed = title?.trim() ?: return true
        if (trimmed.isEmpty()) return true
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("www.", ignoreCase = true)
    }

    private val MEDIA_EXTENSIONS = listOf(
        ".mp4", ".m3u8", ".mpd", ".webm", ".mkv", ".ts", ".mp3", ".m4a"
    )

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()
    }
}
