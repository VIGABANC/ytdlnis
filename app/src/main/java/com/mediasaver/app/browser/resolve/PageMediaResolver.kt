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
 * 1. `resolvePage(url)` — resolves an entire page URL (called on page load).
 * 2. `resolveCandidate(streamUrl, pageUrl, ...)` — resolves an individual detected media
 *    candidate URL (called from DOM detection, network interception, manifest parsing).
 *
 * Threading: [resolveCandidate] launches work on [Dispatchers.IO] via [SupervisorJob].
 * The caller may invoke it from any thread (e.g. WebView background thread in
 * shouldInterceptRequest). The launched coroutine is isolated: cancellation of one
 * candidate does not affect others.
 */
class PageMediaResolver(
    private val resultRepository: ResultRepository,
    private val context: Context
) {

    private val _resolvedResults = MutableStateFlow<List<ResultItem>>(emptyList())
    val resolvedResults: StateFlow<List<ResultItem>> = _resolvedResults.asStateFlow()

    private val _isResolving = MutableStateFlow(false)
    val isResolving: StateFlow<Boolean> = _isResolving.asStateFlow()

    private var currentJob: Job? = null
    private var lastResolvedUrl: String? = null

    // Candidate resolution tracking — capped at MAX_CANDIDATES_PER_PAGE
    private val candidateJobs = mutableMapOf<String, Job>()
    private val resolvedCandidateUrls = mutableSetOf<String>()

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
        _isResolving.value = true
        lastResolvedUrl = url

        currentJob = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                // Use the same extraction pipeline as Home.
                // resetResults = false: don't delete Home's results
                // addToResults = false: don't pollute the shared results table
                // headers: pass WebView session cookies so yt-dlp can access logged-in content
                val results = resultRepository.getResultsFromSource(
                    inputQuery = url,
                    resetResults = false,
                    addToResults = false,
                    singleItem = false,
                    headers = headers
                )

                if (isActive) {
                    // When resetResults=false, ResultRepository sets playlistTitle to MediaSaver_SEARCH.
                    // Keep all results — don't filter by playlistTitle since that would remove everything.
                    _resolvedResults.value = results
                    Log.d("PageMediaResolver", "Resolved ${results.size} items for $url")
                }
            } catch (e: CancellationException) {
                // Expected when navigation cancels the job
                Log.d("PageMediaResolver", "Extraction cancelled for $url")
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    Log.w("PageMediaResolver", "Extraction failed for $url: ${e.message}")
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
        headers: Map<String, String>? = null
    ) {
        // Filter internal URLs
        if (!isExtractableUrl(streamUrl)) {
            return
        }

        // De-duplicate: skip if already resolved or resolving this candidate
        if (resolvedCandidateUrls.contains(streamUrl)) {
            return
        }
        if (candidateJobs[streamUrl]?.isActive == true) {
            return
        }

        // Cap candidates to prevent resource exhaustion
        val totalTracked = resolvedCandidateUrls.size + candidateJobs.size
        if (totalTracked >= MAX_CANDIDATES_PER_PAGE) {
            val dropped = totalTracked - MAX_CANDIDATES_PER_PAGE + 1
            Log.w("PageMediaResolver", "Candidate cap reached ($MAX_CANDIDATES_PER_PAGE). Dropping $streamUrl [dropped so far: $dropped]")
            return
        }

        // Block DRM-protected candidates — show as error immediately
        if (isProtected) {
            addErrorCandidate(streamUrl, pageUrl, "Protected (DRM)")
            resolvedCandidateUrls.add(streamUrl)
            return
        }

        resolvedCandidateUrls.add(streamUrl)
        _isResolving.value = true

        // Build request headers: always set Referer to pageUrl, add WebView headers if provided
        val requestHeaders = mutableMapOf<String, String>()
        requestHeaders["Referer"] = pageUrl
        headers?.let { requestHeaders.putAll(it) }

        val job = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val results = resultRepository.getResultsFromSource(
                    inputQuery = streamUrl,
                    resetResults = false,
                    addToResults = false,
                    singleItem = false,
                    headers = if (requestHeaders.isEmpty()) null else requestHeaders
                )

                if (isActive && results.isNotEmpty()) {
                    // Merge results into the resolved list
                    _resolvedResults.update { current: List<ResultItem> ->
                        val existingUrls = current.map { item -> item.url }.toSet()
                        val newResults = results.filter { item -> item.url !in existingUrls }
                        if (newResults.isEmpty()) {
                            current
                        } else {
                            current + newResults
                        }
                    }
                    Log.d("PageMediaResolver", "Candidate $streamUrl resolved to ${results.size} items")
                } else if (isActive && results.isEmpty()) {
                    // Extraction returned no results — add a placeholder with error info
                    addErrorCandidate(streamUrl, pageUrl, "No media found at this URL")
                }
            } catch (e: CancellationException) {
                // Expected when navigation cancels the job
                Log.d("PageMediaResolver", "Candidate extraction cancelled for $streamUrl")
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    val message = e.message ?: "Extraction failed"
                    Log.w("PageMediaResolver", "Candidate extraction failed for $streamUrl: $message")
                    addErrorCandidate(streamUrl, pageUrl, message)
                }
            } finally {
                candidateJobs.remove(streamUrl)
                // Check if any jobs are still active
                if (candidateJobs.isEmpty() && currentJob?.isActive != true) {
                    _isResolving.value = false
                }
            }
        }

        candidateJobs[streamUrl] = job
    }

    /**
     * Add an error candidate to the resolved results.
     *
     * Error items are marked with id=-1 and empty formats so they cannot be downloaded.
     * [DetectedMediaAdapter] checks [ResultItem.formats].isEmpty() and id < 0 to
     * distinguish error items from valid results.
     */
    private fun addErrorCandidate(streamUrl: String, pageUrl: String, errorMessage: String) {
        val errorItem = ResultItem(
            id = -1,
            url = streamUrl,
            title = errorMessage,
            author = pageUrl,
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = System.currentTimeMillis() / 1000,
            availableSubtitles = emptyList()
        )
        _resolvedResults.update { current: List<ResultItem> ->
            if (current.any { item -> item.url == streamUrl }) {
                current
            } else {
                current + errorItem
            }
        }
    }

    /**
     * Get formats for a specific URL using the shared extraction pipeline.
     */
    suspend fun getFormats(url: String): List<Format> {
        return resultRepository.getFormats(url)
    }

    /**
     * Cancel any in-flight extraction.
     * Called when navigating away from the current page.
     */
    fun cancel() {
        currentJob?.cancel()
        candidateJobs.values.forEach { it.cancel() }
        candidateJobs.clear()
        resolvedCandidateUrls.clear()
        _isResolving.value = false
        lastResolvedUrl = null
    }

    /**
     * Clear resolved results. Called on navigation to prevent stale results.
     */
    fun clearResolvedResults() {
        _resolvedResults.value = emptyList()
        lastResolvedUrl = null
        resolvedCandidateUrls.clear()
        candidateJobs.values.forEach { it.cancel() }
        candidateJobs.clear()
        _isResolving.value = false
    }

    /**
     * Check if a URL is eligible for extraction.
     * Filters out internal URLs and non-HTTP URLs.
     * Direct media files (.mp4, .m3u8, .mpd, etc.) are allowed through so yt-dlp can handle them.
     */
    private fun isExtractableUrl(url: String): Boolean {
        if (url.isBlank()) return false
        if (url.startsWith("mediastart://")) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false

        // Must be a valid web URL — check the base part before any hash fragment
        // because YouTube SPA URLs like https://m.youtube.com/#watch?v=... have hash fragments
        val baseUrl = url.split("#").first()
        return Patterns.WEB_URL.matcher(baseUrl).matches()
    }
}
