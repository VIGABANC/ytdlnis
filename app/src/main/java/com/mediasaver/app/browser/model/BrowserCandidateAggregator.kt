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
        val merged = linkedMapOf<String, CandidateMediaResult>()

        for (candidate in resolvedResults) {
            val canonical = if (candidate is CandidateMediaResult.Success) {
                candidate.item.playlistURL?.takeIf(String::isNotBlank) ?: candidate.item.url
            } else candidate.url
            merged.putIfAbsent(CanonicalMediaUrl.of(canonical), candidate)
        }

        var fallbackIndex = 0
        for (link in detectedLinks) {
            if (merged.size >= MAX_DISPLAY_CANDIDATES) break
            val key = CanonicalMediaUrl.of(link.url)
            if (key in merged) continue
            if (!PageMediaResolver.isExtractableUrl(link.url)) continue
            if (AdvertisingBlocklist.isAdvertisingResource(link.url)) continue

            val isDirect = PageContextClassifier.isDirectMediaUrl(link.url)
            val isSupportedSingle = ExtractorSupportRegistry.isSupportedSingleItem(link.url)
            val isEligible = isDirect || isSupportedSingle || PageContextClassifier.isCandidateEligible(link.url)
            if (!isEligible) continue

            fallbackIndex += 1
            val cleanTitle = MediaMetadataRules.cleanTitle(link.title)
                ?: "${runCatching { java.net.URI(link.url).host?.removePrefix("www.") }.getOrNull() ?: "Media"} $fallbackIndex"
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
                thumb = MediaMetadataRules.validThumbnail(link.thumbnailUrl).orEmpty(),
                website = "",
                playlistTitle = "",
                formats = emptyList(),
                urls = "",
                chapters = null
            )
            merged[key] = CandidateMediaResult.Success(item)
        }

        return merged.values.toList()
    }
}
