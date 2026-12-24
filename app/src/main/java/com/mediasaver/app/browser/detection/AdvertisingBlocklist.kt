package com.mediasaver.app.browser.detection

/**
 * Data-driven advertising and tracking resource blocklist.
 *
 * Rules are expressed as configurable patterns rather than hostname conditionals in Kotlin code,
 * so the list can be extended without touching detection logic.
 *
 * Requirements:
 * - Block advertising and tracking hosts before they are contacted during scanning.
 * - Block advertising endpoint paths as well as advertising hosts.
 * - Never contact blocked hosts during media resolution.
 * - Never accidentally reject legitimate CDN media resources.
 * - Patterns are site-agnostic â€” this list covers broadly observed advertising infrastructure.
 *
 * Usage: call [isAdvertisingResource] with a URL to check before passing it to PageMediaResolver.
 */
object AdvertisingBlocklist {

    /**
     * Exact or suffix-matched advertising/tracking hostnames.
     * A URL whose host equals or ends with one of these strings is treated as advertising.
     */
    val blockedHosts: Set<String> = setOf(
        // TrafficJunky ad network (commonly observed on adult sites)
        "static.trafficjunky.com",
        "media.trafficjunky.net",
        "pix-cdn77.trafficjunky.net",
        "pix-ht.trafficjunky.net",
        "trafficjunky.com",
        "trafficjunky.net",

        // AdTNG
        "a.adtng.com",
        "adtng.com",

        // Google advertising
        "ad.doubleclick.net",
        "pagead2.googlesyndication.com",
        "www.googleadservices.com",
        "googleadservices.com",
        "googlesyndication.com",
        "doubleclick.net",

        // Generic programmatic advertising
        "ads.pubmatic.com",
        "ads.openx.net",
        "rtb.openx.net",
        "prebid.org",

        // Common tracker networks
        "analytics.google.com",
        "www.google-analytics.com",
        "google-analytics.com",

        // Additional ad, popunder, and tracker networks
        "exoclick.com",
        "juicyads.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "adnxs.com",
        "rubiconproject.com",
        "casalemedia.com",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mgid.com",
        "revcontent.com",
        "adsterra.com",
        "hilltopads.net",
        "yandexadexchange.net"
    )

    /**
     * URL path prefix patterns that identify advertising API endpoints.
     * Matched against the URL path regardless of host.
     */
    val blockedPathPrefixes: List<String> = listOf(
        "/_xa/ads",          // Advertising batch endpoints
        "/ads_batch",        // Advertising batch
        "/track/",           // Generic tracking
        "/pixel/",           // Tracking pixels
        "/beacon/",          // Tracking beacons
        "/impression/",      // Ad impression endpoints
        "/redirect"          // Tracking/ad navigation redirects (including YouTube event redirects)
    )

    /**
     * URL path suffix patterns that identify advertising resources.
     * Matched case-insensitively against the URL path before the query string.
     */
    val blockedPathSuffixes: List<String> = listOf(
        "/track.gif",
        "/track.png",
        "/pixel.gif",
        "/pixel.png",
        "/beacon.gif",
        "/impression.gif"
    )

    /**
     * Returns true if [url] should be treated as an advertising or tracking resource.
     *
     * Checks:
     * 1. Host is in [blockedHosts] (exact or suffix match).
     * 2. Path starts with a [blockedPathPrefixes] pattern.
     * 3. Path ends with a [blockedPathSuffixes] pattern.
     *
     * Never contacts the host â€” purely string-based classification.
     */
    fun isAdvertisingResource(url: String): Boolean {
        if (url.isBlank()) return false

        val lowerUrl = url.lowercase()

        // Extract host
        val host = try {
            java.net.URI(url).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (e: Exception) {
            return false
        }

        // Check exact host match or suffix match
        if (host.isNotEmpty()) {
            if (blockedHosts.any { blocked ->
                    host == blocked.removePrefix("www.") ||
                        host.endsWith("." + blocked.removePrefix("www."))
                }) {
                return true
            }
        }

        // Extract path
        val path = try {
            java.net.URI(url).path?.lowercase() ?: ""
        } catch (e: Exception) {
            lowerUrl.substringAfter("://").substringAfter("/").let { "/" + it.substringBefore("?") }
        }

        // Check path prefix patterns
        if (blockedPathPrefixes.any { prefix -> path.startsWith(prefix) || lowerUrl.contains(prefix) }) {
            return true
        }

        // Check path suffix patterns
        if (blockedPathSuffixes.any { suffix -> path.endsWith(suffix) }) {
            return true
        }

        return false
    }

    /**
     * Returns true if [url] could plausibly belong to a media CDN rather than advertising.
     *
     * This is used to guard against false-positive rejection: a URL that looks like
     * CDN media content should not be blocked by the advertising blocklist.
     * However, CDN origin alone does NOT mean the URL is a valid playable video â€”
     * it still must pass [PageMediaResolver.isExtractableUrl] and all other checks.
     */
    fun looksLikeMediaCdnUrl(url: String): Boolean =
        com.mediasaver.app.browser.detection.PageContextClassifier.isDirectMediaUrl(url)

    /**
     * Classify a URL as an advertising resource considering the CDN guard.
     *
     * If the URL is on a blocked host but looks like a real media file, it is still
     * flagged as advertising because:
     * - Ad networks serve video ads on CDN infrastructure.
     * - Extension alone does not prove it is a user-intended download target.
     *
     * The caller (resolver pipeline) must independently validate provenance.
     */
    fun classify(url: String): ResourceClass {
        return if (isAdvertisingResource(url)) ResourceClass.ADVERTISING else ResourceClass.UNKNOWN
    }

    enum class ResourceClass {
        /** URL identified as an advertising or tracking resource. Never download. */
        ADVERTISING,
        /** URL not positively identified as advertising. Must still pass all other checks. */
        UNKNOWN
    }
}
