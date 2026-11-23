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

/**
 * Thin coordinator that wraps [ResultRepository] for browser page media extraction.
 *
 * Delegates to the same extraction pipeline used by Home (YTDLPUtil / NewPipeUtil),
 * so the Browser tab gets full metadata: formats, subtitles, chapters, thumbnails.
 *
 * Provides debouncing (skips duplicate URLs), cancellation for in-flight extraction,
 * and a StateFlow of resolved results.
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

    /**
     * Resolve media for the given page URL using the shared extraction pipeline.
     *
     * Debounces duplicate URLs: if the same URL is already being resolved or was
     * just resolved, this call is a no-op.
     *
     * Cancels any in-flight extraction for a different URL before starting.
     */
    fun resolvePage(url: String) {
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
                val results = resultRepository.getResultsFromSource(
                    inputQuery = url,
                    resetResults = false,
                    addToResults = false,
                    singleItem = false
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
        _isResolving.value = false
        lastResolvedUrl = null
    }

    /**
     * Clear resolved results. Called on navigation to prevent stale results.
     */
    fun clearResolvedResults() {
        _resolvedResults.value = emptyList()
        lastResolvedUrl = null
    }

    /**
     * Check if a URL is eligible for extraction.
     * Filters out internal URLs, direct media files, and non-HTTP URLs.
     */
    private fun isExtractableUrl(url: String): Boolean {
        if (url.isBlank()) return false
        if (url.startsWith("mediastart://")) return false
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false

        val lower = url.lowercase()
        // Skip direct media files
        if (lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".mpd") ||
            lower.contains(".webm") || lower.contains(".mkv") || lower.contains(".mp3") ||
            lower.contains(".m4a") || lower.contains(".ogg")) {
            return false
        }

        // Must be a valid web URL — check the base part before any hash fragment
        // because YouTube SPA URLs like https://m.youtube.com/#watch?v=... have hash fragments
        val baseUrl = url.split("#").first()
        return Patterns.WEB_URL.matcher(baseUrl).matches()
    }
}
