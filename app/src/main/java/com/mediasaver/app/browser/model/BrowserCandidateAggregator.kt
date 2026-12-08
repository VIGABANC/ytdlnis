package com.mediasaver.app.browser.model

import com.mediasaver.app.browser.detection.PageContextClassifier
import com.mediasaver.app.browser.detection.AdvertisingBlocklist
import com.mediasaver.app.browser.resolve.ExtractorSupportRegistry
import com.mediasaver.app.browser.resolve.PageMediaResolver
import com.mediasaver.app.database.models.ResultItem
import java.util.Locale

const val MAX_DISPLAY_CANDIDATES = 50

/**
 * Single source of truth that merges resolved media results (including DRM failures) and
 * eligible DOM-detected item links into the unified list displayed by
 * [com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog] and counted by
 * [com.mediasaver.app.browser.ui.FloatingDownloadBubble].
 */
object BrowserCandidateAggregator {

    fun buildDisplayCandidates(
        resolvedResults: List<CandidateMediaResult>,
        detectedLinks: List<DetectedLink>
    ): List<CandidateMediaResult> {
        val merged = mutableListOf<CandidateMediaResult>()
        val seenUrls = mutableSetOf<String>()

        for (candidate in resolvedResults) {
            if (seenUrls.add(candidate.url)) {
                merged.add(candidate)
            }
        }

        for (link in detectedLinks) {
            if (merged.size >= MAX_DISPLAY_CANDIDATES) break
            if (link.url in seenUrls) continue
            if (!PageMediaResolver.isExtractableUrl(link.url)) continue
            if (AdvertisingBlocklist.isAdvertisingResource(link.url)) continue

            val isDirect = PageContextClassifier.isDirectMediaUrl(link.url)
            val isSupportedSingle = ExtractorSupportRegistry.isSupportedSingleItem(link.url)
            val isEligible = isDirect || isSupportedSingle || PageContextClassifier.isCandidateEligible(link.url)
            if (!isEligible) continue

            seenUrls.add(link.url)
            val cleanTitle = if (PageContextClassifier.isUrlLikeTitle(link.title)) {
                link.url
            } else {
                java.text.Normalizer.normalize(link.title.trim(), java.text.Normalizer.Form.NFC)
            }
            val durationStr = link.durationSeconds?.takeIf { it > 0 }?.let { secs ->
                val h = secs / 3600
                val m = (secs % 3600) / 60
                val s = secs % 60
                if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                else String.format(Locale.US, "%d:%02d", m, s)
            } ?: ""

            val item = ResultItem(
                id = 0,
                url = link.url,
                title = cleanTitle,
                author = "",
                duration = durationStr,
                thumb = link.thumbnailUrl ?: "",
                website = "",
                playlistTitle = "",
                formats = emptyList(),
                urls = "",
                chapters = null
            )
            merged.add(CandidateMediaResult.Success(item))
        }

        return merged
    }
}
