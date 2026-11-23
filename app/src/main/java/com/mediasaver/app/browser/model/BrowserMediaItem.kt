package com.mediasaver.app.browser.model

import com.mediasaver.app.database.models.ResultItem

/**
 * Unified media item for the Browser tab that can represent either:
 * - A yt-dlp/NewPipe extracted result (full metadata: formats, subtitles, chapters)
 * - A DOM-detected media item (from MediaDetector JavaScript injection)
 *
 * This allows the Browser UI to display both types with appropriate detail levels.
 */
sealed class BrowserMediaItem {

    /** Unique identifier for deduplication */
    abstract val uniqueId: String

    /** Display title */
    abstract val displayTitle: String

    /** Thumbnail URL (may be null) */
    abstract val thumbnailUrl: String?

    /** Duration in seconds (may be null) */
    abstract val durationSeconds: Long?

    /** Source label for UI display */
    abstract val sourceLabel: String

    /**
     * yt-dlp/NewPipe extracted result with full metadata.
     * Supports format selection, subtitles, chapters.
     */
    data class YtDlpResult(val resultItem: ResultItem) : BrowserMediaItem() {
        override val uniqueId: String = resultItem.url
        override val displayTitle: String = resultItem.title.ifBlank { "Untitled" }
        override val thumbnailUrl: String? = resultItem.thumb.ifBlank { null }
        override val durationSeconds: Long? = try {
            val parts = resultItem.duration.split(":")
            when (parts.size) {
                2 -> parts[0].toLong() * 60 + parts[1].toLong()
                3 -> parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toLong()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
        override val sourceLabel: String = "yt-dlp"

        /** Number of available formats */
        val formatCount: Int = resultItem.formats.size

        /** Whether this item has format selection available */
        val hasFormats: Boolean = resultItem.formats.isNotEmpty()
    }

    /**
     * DOM-detected media item from MediaDetector JavaScript injection.
     * Quick-download only, no format selection.
     */
    data class DomDetected(val media: DetectedMedia) : BrowserMediaItem() {
        override val uniqueId: String = media.id
        override val displayTitle: String = media.title.ifBlank { "Media from ${media.pageUrl}" }
        override val thumbnailUrl: String? = media.thumbnailUrl
        override val durationSeconds: Long? = media.durationSeconds
        override val sourceLabel: String = when (media.source) {
            DetectionSource.DOM_VIDEO -> "DOM"
            DetectionSource.DOM_AUDIO -> "DOM"
            DetectionSource.SOURCE_ELEMENT -> "DOM"
            DetectionSource.OPEN_GRAPH -> "OpenGraph"
            DetectionSource.JSON_LD -> "JSON-LD"
            DetectionSource.HLS_MANIFEST -> "HLS"
            DetectionSource.DASH_MANIFEST -> "DASH"
            DetectionSource.NETWORK_INTERCEPT -> "Network"
            DetectionSource.PAGE_RESOLVED -> "Page"
            DetectionSource.YT_DLP -> "yt-dlp"
        }

        val isProtected: Boolean = media.isProtected
        val mediaKind: MediaKind = media.mediaKind
    }
}
