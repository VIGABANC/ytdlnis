package com.mediasaver.app.browser.resolve

import android.content.Context
import android.util.Log
import android.util.Patterns
import com.mediasaver.app.database.dao.CommandTemplateDao
import com.mediasaver.app.database.dao.ResultDao
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.repository.ResultRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Maximum number of candidate resolutions tracked per page.
 * When exceeded, new candidates are dropped to prevent resource exhaustion.
 */
const val MAX_CANDIDATES_PER_PAGE = 20

/**
 * Thin coordinator that wraps [ResultRepository] for browser page media extraction.
 *
 * Delegates to the same extraction pipeline used by Home (YTDLPUtil / NewPipeUtil),
 * so the Browser tab gets full metadata: formats, subtitles, chapters, thumbnails.
 *
 * Provides debouncing (skips duplicate URLs), cancellation for in-flight extraction,
 * and a StateFlow of resolved results.
 *
 * Supports two modes:
 * 1. `resolvePage(url)` â€” resolves an entire page URL (called on page load).
 * 2. `resolveCandidate(streamUrl, pageUrl, ...)` â€” resolves an individual detected media
 *    candidate URL (called from DOM detection, network interception, manifest parsing).
 *
 * Threading: [resolveCandidate] launches work on [Dispatchers.IO] via [SupervisorJob].
 * The caller may invoke it from any thread (e.g. WebView background thread in
 * shouldInterceptRequest). The launched coroutine is isolated: cancellation of one
 * candidate does not affect others.
 */
class PageMediaResolver internal constructor(
    private val fetchResults: suspend (
        inputQuery: String,
        resetResults: Boolean,
        addToResults: Boolean,
        singleItem: Boolean,
        headers: Map<String, String>?
    ) -> List<ResultItem>,
    private val fetchFormats: suspend (url: String) -> List<Format>,
    private val fetchHlsManifest: suspend (
        url: String,
        headers: Map<String, String>
    ) -> Pair<String?, String?> = { url, headers ->
        com.mediasaver.app.browser.detection.ManifestParser.defaultFetch(url, headers)
    },
    private val enforceDnsResolution: Boolean = false,
    private val probeDirectMedia: ((String, Map<String, String>) -> DirectMediaProbe.Metadata?)? = null
) {

    constructor(
        resultRepository: ResultRepository,
        context: Context,
        privateSession: Boolean = false
    ) : this(
        fetchResults = { inputQuery, resetResults, addToResults, singleItem, headers ->
            resultRepository.getResultsFromSource(
                inputQuery = inputQuery,
                resetResults = resetResults,
                addToResults = addToResults,
                singleItem = singleItem,
                headers = headers,
                privateSession = privateSession
            )
        },
        fetchFormats = { url -> resultRepository.getFormats(url, privateSession = privateSession) },
        enforceDnsResolution = true,
        probeDirectMedia = { url, headers ->
            DirectMediaProbe(com.mediasaver.app.core.packages.PackageBase.sharedClient).probe(url, headers)
        }
    )

    private val _resolvedResults =
        MutableStateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>>(emptyList())
    val resolvedResults: StateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>> =
        _resolvedResults.asStateFlow()

    private fun logDebug(msg: String) {
        runCatching { Log.d("PageMediaResolver", msg) }
    }

    private fun logWarn(msg: String) {
        runCatching { Log.w("PageMediaResolver", msg) }
    }

    private val _isResolving = MutableStateFlow(false)
    val isResolving: StateFlow<Boolean> = _isResolving.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var currentJob: Job? = null
    private var lastResolvedUrl: String? = null

    // Candidate resolution tracking â€” capped at MAX_CANDIDATES_PER_PAGE
    private val candidateLock = Any()
    private val candidateJobs = mutableMapOf<String, Job>()
    private val resolvedCandidateUrls = mutableSetOf<String>()
    private val resolverSemaphore = kotlinx.coroutines.sync.Semaphore(
        com.mediasaver.app.browser.lifecycle.ScanConfig().resolverConcurrency
    )

    /**
     * Resolve media for the given page URL using the shared extraction pipeline.
     *
     * Debounces duplicate URLs: if the same URL is already being resolved or was
     * just resolved, this call is a no-op.
     *
     * Cancels any in-flight extraction for a different URL before starting.
     *
     * @param url the page URL to resolve
     * @param headers optional HTTP headers to pass to yt-dlp (e.g. Referer, User-Agent, cookies).
     *        This enables browser session cookie sync so logged-in pages (age-restricted,
     *        member-only) can be extracted. Incognito tabs should pass null.
     */
    fun resolvePage(url: String, headers: Map<String, String>? = null) {
        // Filter internal URLs
        if (!isExtractableUrl(url)) {
            return
        }

        // Debounce: skip if already resolving this exact URL
        if (lastResolvedUrl == url && currentJob?.isActive == true) {
            return
        }

        // Cancel previous in-flight extraction
        currentJob?.cancel()

        _resolvedResults.value = emptyList()
        _lastError.value = null
        _isResolving.value = true
        lastResolvedUrl = url

        currentJob = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                if (enforceDnsResolution && !isResolvedHostSafe(url)) {
                    _lastError.value = "Media host resolves to a private or unavailable address"
                    return@launch
                }
                // Use the same extraction pipeline as Home.
                // resetResults = false: don't delete Home's results
                // addToResults = false: don't pollute the shared results table
                // headers: pass WebView session cookies so yt-dlp can access logged-in content
                val results = fetchResults(
                    url,
                    false,
                    false,
                    false,
                    headers
                )

                if (isActive) {
                    // When resetResults=false, ResultRepository sets playlistTitle to MediaSaver_SEARCH.
                    // Keep all results â€” don't filter by playlistTitle since that would remove everything.
                    _resolvedResults.value =
                        results.map { com.mediasaver.app.browser.model.CandidateMediaResult.Success(it) }
                    logDebug("Resolved ${results.size} items for $url")
                }
            } catch (e: CancellationException) {
                // Expected when navigation cancels the job
                logDebug("Extraction cancelled for $url")
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    val message = e.message ?: "Extraction failed"
                    logWarn("Extraction failed for $url: $message")
                    _lastError.value = message
                    _resolvedResults.value = emptyList()
                }
            } finally {
                if (isActive) {
                    _isResolving.value = false
                }
            }
        }
    }

    /**
     * Resolve an individual detected media candidate URL through the shared extraction pipeline.
     *
     * Called when detection (DOM, network interception, manifest parsing) finds a media URL.
     * De-duplicates by streamUrl: if the same candidate is already being resolved or was
     * just resolved, this call is a no-op.
     *
     * DRM-protected candidates (isProtected=true) are shown as error items immediately
     * without calling ResultRepository.
     *
     * The results are merged into [resolvedResults] so the bottom sheet shows all resolved
     * candidates together.
     *
     * If extraction fails, a placeholder ResultItem with the error message is added so the
     * user sees the reason. No fallback to direct download.
     *
     * @param streamUrl the candidate media URL to resolve
     * @param pageUrl the page URL where the candidate was found (used as Referer)
     * @param isProtected true if the candidate is DRM-protected (Widevine/PlayReady).
     *        Such candidates are not resolved and shown as "Protected (DRM)".
     * @param headers optional HTTP headers from the WebView (Referer, User-Agent, cookies).
     *        Passed to yt-dlp via --add-header for sites that require them.
     *
     * Threading: launches work on [Dispatchers.IO]. Safe to call from any thread,
     * including the WebView background thread used by shouldInterceptRequest.
     */
    fun resolveCandidate(
        streamUrl: String,
        pageUrl: String,
        isProtected: Boolean = false,
        headers: Map<String, String>? = null,
        quality: String? = null,
        fallbackThumbnailUrl: String? = null,
        fallbackTitle: String? = null
    ) {
        // Filter internal URLs / SSRF and Advertising
        if (!isExtractableUrl(streamUrl) || com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(
                streamUrl
            )
        ) {
            return
        }

        val dedupeKey = buildCandidateDedupeKey(streamUrl, quality)

        synchronized(candidateLock) {
            // De-duplicate by (normalizedUrl, quality): skip if already resolved or resolving
            if (resolvedCandidateUrls.contains(dedupeKey)) {
                return
            }
            if (candidateJobs[dedupeKey]?.isActive == true) {
                return
            }

            // Cap candidates to prevent resource exhaustion (resolvedCandidateUrls tracks both in-flight and completed)
            val totalTracked = resolvedCandidateUrls.size
            if (totalTracked >= MAX_CANDIDATES_PER_PAGE) {
                val dropped = totalTracked - MAX_CANDIDATES_PER_PAGE + 1
                logWarn("Candidate cap reached ($MAX_CANDIDATES_PER_PAGE). Dropping $streamUrl [dropped so far: $dropped]")
                return
            }

            // Block DRM-protected candidates â€” show as error immediately
            if (isProtected) {
                addErrorCandidate(streamUrl, pageUrl, "Protected (DRM)")
                resolvedCandidateUrls.add(dedupeKey)
                return
            }

            resolvedCandidateUrls.add(dedupeKey)
        }
        _isResolving.value = true

        // Build request headers: scope cookies only to candidate's own host (remove cross-host Cookie/X-Page-Url)
        val requestHeaders = sanitizeCandidateHeaders(streamUrl, pageUrl, headers)

        val job = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                if (enforceDnsResolution && !isResolvedHostSafe(streamUrl)) return@launch
                val directMetadata = if (DirectMediaProbe.isDirectFileUrl(streamUrl) && probeDirectMedia != null) {
                    // Reject HTML error pages and resolve a trustworthy total before presenting
                    // a detected direct file. The probe enforces the same host policy on redirects.
                    probeDirectMedia.invoke(streamUrl, requestHeaders) ?: return@launch
                } else null
                // PH-02: Expand master.m3u8 into quality variants via ManifestParser off the main thread
                var hlsManifest: com.mediasaver.app.browser.detection.ManifestParser.ManifestResult? = null
                if (com.mediasaver.app.browser.detection.ManifestParser.isHlsUrl(streamUrl)) {
                    hlsManifest = com.mediasaver.app.browser.detection.ManifestParser.getOrFetchHls(
                        url = streamUrl,
                        headers = requestHeaders,
                        fetcher = fetchHlsManifest
                    )
                    if (hlsManifest?.isProtected == true) {
                        addErrorCandidate(streamUrl, pageUrl, "Protected (DRM)")
                        return@launch
                    }
                }

                val results = resolverSemaphore.withPermit {
                    fetchResults(
                        streamUrl,
                        false,
                        false,
                        false,
                        if (requestHeaders.isEmpty()) null else requestHeaders
                    )
                }.map { item ->
                    if (directMetadata == null) item else item.copy(formats = item.formats.map { format ->
                        if (format.filesize > 0 || directMetadata.byteSize == null) format
                        else format.copy(filesize = directMetadata.byteSize)
                    })
                }

                val hlsFormats = hlsManifest?.variants?.mapIndexed { idx, v ->
                    val widthStr = v.resolution?.substringBefore("x")
                    val heightStr = v.resolution?.substringAfter("x")
                    Format(
                        format_id = "hls_${v.qualityLabel ?: idx}",
                        container = "mp4",
                        vcodec = v.codecs ?: "avc1",
                        acodec = "mp4a",
                        format_note = v.qualityLabel ?: v.formatHint ?: "HLS",
                        tbr = v.bandwidth?.let { (it / 1000).toString() } ?: "",
                        url = v.url,
                        _width = widthStr,
                        _height = heightStr
                    )
                }.orEmpty()

                val effectiveResults = if (results.isNotEmpty()) {
                    if (hlsFormats.isNotEmpty()) {
                        results.map { item ->
                            if (item.formats.isEmpty()) item.copy(formats = hlsFormats) else item
                        }
                    } else results
                } else if (hlsFormats.isNotEmpty()) {
                    val host = runCatching { java.net.URI(pageUrl).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } }.getOrNull()
                    val fallbackTitle = if (host != null) "HLS Video ($host)" else "HLS Video"
                    listOf(
                        ResultItem(
                            id = 0,
                            url = streamUrl,
                            title = fallbackTitle,
                            author = "",
                            duration = "",
                            thumb = "",
                            website = host ?: "",
                            playlistTitle = "",
                            formats = hlsFormats,
                            urls = streamUrl,
                            chapters = null
                        )
                    )
                } else emptyList()

                if (isActive && effectiveResults.isNotEmpty()) {
                    val sanitizedResults = effectiveResults.mapNotNull { item ->
                        if (item.formats.isEmpty() && !ExtractorSupportRegistry.isSupportedSingleItem(item.url)) {
                            return@mapNotNull null
                        }
                        val rawTitle = item.title.ifBlank { fallbackTitle ?: "" }
                        val cleanTitle = com.mediasaver.app.browser.model.MediaMetadataRules.cleanTitle(rawTitle).orEmpty()
                        if (cleanTitle.isBlank()) return@mapNotNull null

                        val rawThumb = item.thumb.ifBlank { fallbackThumbnailUrl ?: "" }
                        val cleanThumb = com.mediasaver.app.browser.model.MediaMetadataRules.validThumbnail(rawThumb)
                            ?.takeIf { isExtractableUrl(it) && !com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(it) }
                            .orEmpty()
                        item.copy(title = cleanTitle, thumb = cleanThumb)
                    }

                    if (sanitizedResults.isNotEmpty()) {
                        // Merge results into the resolved list
                        _resolvedResults.update { current ->
                            val updated = current.toMutableList()
                            sanitizedResults.forEach { item ->
                                val key = com.mediasaver.app.browser.model.CanonicalMediaUrl.of(item.playlistURL?.takeIf(String::isNotBlank) ?: item.url)
                                val index = updated.indexOfFirst { existing ->
                                    com.mediasaver.app.browser.model.CanonicalMediaUrl.of(
                                        (existing as? com.mediasaver.app.browser.model.CandidateMediaResult.Success)?.item?.playlistURL
                                            ?.takeIf(String::isNotBlank) ?: existing.url
                                    ) == key
                                }
                                val incoming = com.mediasaver.app.browser.model.CandidateMediaResult.Success(item)
                                if (index < 0) {
                                    updated += incoming
                                } else {
                                    val existing = updated[index] as? com.mediasaver.app.browser.model.CandidateMediaResult.Success
                                    if (existing == null) {
                                        updated[index] = incoming
                                    } else {
                                        val existingItem = existing.item
                                        updated[index] = com.mediasaver.app.browser.model.CandidateMediaResult.Success(
                                            existingItem.copy(
                                                title = com.mediasaver.app.browser.model.MediaMetadataRules.resolvedTitle(
                                                    existingItem.title,
                                                    item.title,
                                                    existingItem.website.ifBlank { item.website }
                                                ).orEmpty(),
                                                thumb = com.mediasaver.app.browser.model.MediaMetadataRules.validThumbnail(existingItem.thumb)
                                                    ?: com.mediasaver.app.browser.model.MediaMetadataRules.validThumbnail(item.thumb).orEmpty(),
                                                author = existingItem.author.ifBlank { item.author },
                                                duration = existingItem.duration.ifBlank { item.duration },
                                                formats = (existingItem.formats + item.formats).distinctBy { it.format_id }
                                            )
                                        )
                                    }
                                }
                            }
                            updated
                        }
                        logDebug("Candidate $streamUrl resolved to ${sanitizedResults.size} items")
                    } else {
                        logDebug("Discarding non-playable/invalid candidate $streamUrl")
                    }
                } else if (isActive && results.isEmpty()) {
                    logDebug("Discarding empty candidate $streamUrl")
                }
            } catch (e: CancellationException) {
                // Expected when navigation cancels the job
                logDebug("Candidate extraction cancelled for $streamUrl")
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    val message = e.message ?: "Extraction failed"
                    logWarn("Candidate extraction failed for $streamUrl: $message")
                    _lastError.value = message
                }
            } finally {
                synchronized(candidateLock) {
                    candidateJobs.remove(dedupeKey)
                    if (candidateJobs.isEmpty() && currentJob?.isActive != true) {
                        _isResolving.value = false
                    }
                }
            }
        }

        synchronized(candidateLock) {
            candidateJobs[dedupeKey] = job
        }
    }

    /**
     * Add an error candidate to the resolved results using [CandidateMediaResult.Failure].
     */
    private fun addErrorCandidate(streamUrl: String, pageUrl: String, errorMessage: String) {
        val failure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(streamUrl, errorMessage, pageUrl)
        _resolvedResults.update { current ->
            val key = com.mediasaver.app.browser.model.CanonicalMediaUrl.of(streamUrl)
            if (current.any { item -> com.mediasaver.app.browser.model.CanonicalMediaUrl.of(item.url) == key }) {
                current
            } else {
                current + failure
            }
        }
    }

    /**
     * Get formats for a specific URL using the shared extraction pipeline.
     */
    suspend fun getFormats(url: String): List<Format> {
        return fetchFormats(url)
    }

    /**
     * Cancel any in-flight extraction.
     * Called when navigating away from the current page.
     */
    fun cancel() {
        currentJob?.cancel()
        synchronized(candidateLock) {
            candidateJobs.values.forEach { it.cancel() }
            candidateJobs.clear()
            resolvedCandidateUrls.clear()
        }
        _isResolving.value = false
        _lastError.value = null
        lastResolvedUrl = null
    }

    /**
     * Clear resolved results. Called on navigation to prevent stale results.
     */
    fun clearResolvedResults() {
        _resolvedResults.value = emptyList()
        _lastError.value = null
        lastResolvedUrl = null
        synchronized(candidateLock) {
            candidateJobs.values.forEach { it.cancel() }
            candidateJobs.clear()
            resolvedCandidateUrls.clear()
        }
        _isResolving.value = false
    }

    /** Resolve every address before opening a candidate, preventing DNS rebinding to local networks. */
    private suspend fun isResolvedHostSafe(url: String): Boolean = withContext(Dispatchers.IO) {
        val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return@withContext false
        if (isExtractableUrl(url).not()) return@withContext false
        runCatching {
            java.net.InetAddress.getAllByName(host).all { address ->
                !address.isLoopbackAddress && !address.isLinkLocalAddress &&
                    !address.isSiteLocalAddress && !address.isAnyLocalAddress &&
                    !address.isMulticastAddress
            }
        }.getOrDefault(false)
    }

    companion object {
        internal fun buildCandidateDedupeKey(streamUrl: String, quality: String?): String {
            val normalized = com.mediasaver.app.browser.model.CanonicalMediaUrl.of(streamUrl)
            val q = quality?.trim()?.lowercase() ?: ""
            return "$normalized|$q"
        }

        /**
         * Sanitize headers for candidate extraction.
         * Enforces that cookies and X-Page-Url are ONLY sent to candidate URLs matching the page host.
         * Third-party candidates (CDNs, external hosts) have Cookie and X-Page-Url stripped.
         */
        fun sanitizeCandidateHeaders(
            streamUrl: String,
            pageUrl: String,
            headers: Map<String, String>?
        ): Map<String, String> {
            val sanitized = mutableMapOf<String, String>()
            sanitized["Referer"] = pageUrl
            if (headers != null) {
                sanitized.putAll(headers)
            }

            val streamHost = runCatching { java.net.URI(streamUrl).host?.lowercase() }.getOrNull()
            val pageHost = runCatching { java.net.URI(pageUrl).host?.lowercase() }.getOrNull()

            val isSameHost = streamHost != null && pageHost != null && streamHost == pageHost
            if (!isSameHost) {
                // Cross-host candidate: strip cookies and X-Page-Url to prevent leaking cookies
                val keysToRemove = sanitized.keys.filter {
                    it.equals("Cookie", ignoreCase = true) || it.equals("X-Page-Url", ignoreCase = true)
                }
                keysToRemove.forEach { sanitized.remove(it) }
            }
            return sanitized
        }

        /**
         * Validate if a URL is safe and extractable.
         * Only accepts http:// and https:// schemes.
         * Rejects loopback, link-local, private-range (IPv4 and IPv6), and local/internal hosts.
         * Allows public CDN domains and any valid public internet host.
         */
        fun isExtractableUrl(url: String): Boolean {
            if (url.isBlank()) return false
            if (url.startsWith("mediastart://", ignoreCase = true)) return false
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith(
                    "https://",
                    ignoreCase = true
                )
            ) return false

            val baseUrl = url.split("#").first()
            val uri = runCatching { java.net.URI(baseUrl) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false

            val rawHost = uri.host ?: return false
            val host = rawHost.removePrefix("[").removeSuffix("]").trim().lowercase()
            if (host.isEmpty()) return false

            // Reject local and internal hostnames
            if (host == "localhost" || host.endsWith(".localhost") ||
                host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan")
            ) {
                return false
            }

            // Reject loopback, link-local, private-range, multicast, and any-local IP addresses
            if (isBlockedIpAddress(host)) {
                return false
            }

            return true
        }

        private fun isBlockedIpAddress(host: String): Boolean {
            val isIpv6 = host.contains(':')
            val isIpv4 = host.split('.').let { parts ->
                parts.size == 4 && parts.all { it.toIntOrNull() != null }
            }
            val isNumeric = host.toLongOrNull() != null

            if (!isIpv6 && !isIpv4 && !isNumeric) {
                // Regular hostname (e.g. example.com, cdn.foo.bar) â€” allowed
                return false
            }

            val inetAddr = runCatching { java.net.InetAddress.getByName(host) }.getOrNull() ?: return true

            // Standard loopback check (127.0.0.0/8, ::1)
            if (inetAddr.isLoopbackAddress) return true

            // Link-local (169.254.0.0/16, fe80::/10)
            if (inetAddr.isLinkLocalAddress) return true

            // Site-local / private IPv4 (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16) and IPv6 site-local
            if (inetAddr.isSiteLocalAddress) return true

            // Any-local (0.0.0.0, ::)
            if (inetAddr.isAnyLocalAddress) return true

            // Multicast (224.0.0.0/4, ff00::/8)
            if (inetAddr.isMulticastAddress) return true

            val bytes = inetAddr.address
            if (bytes.size == 16) {
                // IPv6 ULA (fc00::/7 - private range fc00:: to fdff::)
                val firstByte = bytes[0].toInt() and 0xFF
                if ((firstByte and 0xFE) == 0xFC) return true
            } else if (bytes.size == 4) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                if (b0 == 0) return true // 0.0.0.0/8
                if (b0 == 127) return true // 127.0.0.0/8
                if (b0 == 10) return true // 10.0.0.0/8
                if (b0 == 172 && b1 in 16..31) return true // 172.16.0.0/12
                if (b0 == 192 && b1 == 168) return true // 192.168.0.0/16
                if (b0 == 169 && b1 == 254) return true // 169.254.0.0/16
            }

            return false
        }
    }
}
