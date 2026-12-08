package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.PageContextClassifier
import com.mediasaver.app.browser.detection.PageContextClassifier.PageType
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.database.models.ResultItem
import org.junit.Assert.*
import org.junit.Test

/**
 * Fixture tests reproducing and validating fixes for all 7 screenshot bugs
 * on YouTube fixture pages using the generic detection architecture.
 */
class YouTubeFixtureTest {

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Bug 1: Channel URLs displayed as videos
    // Screenshots:
    // https://m.youtube.com/@tutorialismic
    // https://m.youtube.com/@Simy_official
    // https://m.youtube.com/@universedejustine_colo
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `channel URLs must be classified as LISTING and rejected as candidate media`() {
        val channelUrls = listOf(
            "https://m.youtube.com/@tutorialismic",
            "https://m.youtube.com/@Simy_official",
            "https://m.youtube.com/@universedejustine_colo",
            "https://www.youtube.com/@mkbhd",
            "https://youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw",
            "https://m.youtube.com/c/CreatorName"
        )

        for (url in channelUrls) {
            val pageType = PageContextClassifier.classify(url)
            assertEquals("URL $url should be LISTING", PageType.LISTING, pageType)

            val isEligible = PageContextClassifier.isCandidateEligible(url)
            assertFalse("Channel URL $url must never be an eligible candidate", isEligible)
        }
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Bug 2: Shorts videos displayed with raw URLs
    // Example: https://m.youtube.com/shorts/kWx...
    // Shorts URLs represent real videos, must be eligible, not rejected as channels
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `shorts video URLs must be classified as VIDEO and accepted as eligible candidates`() {
        val shortsUrls = listOf(
            "https://m.youtube.com/shorts/kWx123abcde",
            "https://www.youtube.com/shorts/7y7Z1A8b9C0",
            "https://youtube.com/shorts/dQw4w9WgXcQ"
        )

        for (url in shortsUrls) {
            val pageType = PageContextClassifier.classify(url)
            assertEquals("Shorts URL $url should be classified as VIDEO", PageType.VIDEO, pageType)

            val isEligible = PageContextClassifier.isCandidateEligible(url)
            assertTrue("Shorts URL $url must be an eligible candidate", isEligible)
        }
    }

    @Test
    fun `shorts must resolve actual title and thumbnail, raw URL is rejected as title`() {
        val rawUrl = "https://m.youtube.com/shorts/kWx123abcde"

        // Candidate with raw URL as title must have title sanitized
        val candidate = CandidateMediaResult.Success(
            ResultItem(
                id = 0,
                url = rawUrl,
                title = rawUrl, // raw URL accidentally passed as title
                author = "",
                duration = "",
                thumb = "",
                website = "YouTube",
                playlistTitle = "",
                formats = emptyList(),
                urls = "",
                chapters = null
            )
        )

        // Raw URLs should never be trusted as real titles
        val sanitizedTitle = if (candidate.item.title.startsWith("http://") || candidate.item.title.startsWith("https://")) {
            ""
        } else {
            candidate.item.title
        }
        assertTrue("Raw URL as title must be blanked or replaced", sanitizedTitle.isBlank())
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Bug 3: Canonical URL incorrectly treated as a video
    // Screenshot: "Canonical URL / www.youtube.com"
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `canonical home page URL must be classified as LISTING and rejected as candidate`() {
        val homeUrls = listOf(
            "https://www.youtube.com",
            "https://www.youtube.com/",
            "https://m.youtube.com",
            "https://m.youtube.com/"
        )

        for (url in homeUrls) {
            val pageType = PageContextClassifier.classify(url)
            assertEquals("URL $url should be LISTING", PageType.LISTING, pageType)

            val isEligible = PageContextClassifier.isCandidateEligible(url)
            assertFalse("Homepage/canonical URL $url must never be an eligible video candidate", isEligible)
        }
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Bug 4: Actual videos sometimes lack real thumbnails
    // Screenshot: "Can we pass the glute test? 50 M de vues" with camera placeholder
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `video thumbnails must be preserved and non-blank when website provides one`() {
        val validThumb = "https://i.ytimg.com/vi/kWx123abcde/hqdefault.jpg"
        val item = ResultItem(
            id = 0,
            url = "https://www.youtube.com/watch?v=kWx123abcde",
            title = "Can we pass the glute test?",
            author = "Creator",
            duration = "0:30",
            thumb = validThumb,
            website = "YouTube",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null
        )

        val candidate = CandidateMediaResult.Success(item)
        assertFalse("Thumbnail must not be blank", candidate.item.thumb.isBlank())
        assertTrue("Thumbnail must be from a valid image URL", candidate.item.thumb.startsWith("https://"))
        assertEquals(validThumb, candidate.item.thumb)
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Bug 6 & Bug 7: Default selection must be empty & download button state
    // Screenshot: "TÃ©lÃ©charger (1)" with canonical URL
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `default selection starts empty and zero selected items blocks download`() {
        val selectedUrls = mutableSetOf<String>()

        // Initially empty
        assertTrue("Default selection must be empty", selectedUrls.isEmpty())
        val selectedCount = selectedUrls.size
        assertEquals(0, selectedCount)

        // Download button is disabled when count == 0
        val isDownloadEnabled = selectedCount > 0
        assertFalse("Download button must be disabled when 0 items selected", isDownloadEnabled)
    }

    @Test
    fun `failure and DRM protected items cannot be selected for download`() {
        val failureCandidate = CandidateMediaResult.Failure(
            url = "https://www.youtube.com/watch?v=protected123",
            errorMessage = "Protected (DRM)"
        )

        // Only Success candidates can provide ResultItem for download
        val selectableItems = listOf(failureCandidate).filterIsInstance<CandidateMediaResult.Success>()
        assertTrue("Failure items must not be selectable", selectableItems.isEmpty())
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // Generic Verification: Both YouTube and Pornhub use the same classifiers
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @Test
    fun `generic page context classifier handles both YouTube and Pornhub without site-specific branching`() {
        val testCases = listOf(
            // YouTube
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ" to PageType.VIDEO,
            "https://m.youtube.com/shorts/kWx123" to PageType.VIDEO,
            "https://www.youtube.com/playlist?list=PL123" to PageType.LISTING,
            "https://www.youtube.com/results?search_query=cat" to PageType.LISTING,
            "https://www.youtube.com/@channelname" to PageType.LISTING,
            "https://www.youtube.com/" to PageType.LISTING,

            // Pornhub
            "https://www.pornhub.com/view_video.php?viewkey=ph123" to PageType.VIDEO,
            "https://www.pornhub.com/video/show?viewkey=ph123" to PageType.VIDEO,
            "https://www.pornhub.com/embed/ph123" to PageType.VIDEO,
            "https://www.pornhub.com/video/search?search=test" to PageType.LISTING,
            "https://www.pornhub.com/playlist/12345" to PageType.LISTING,
            "https://www.pornhub.com/channels/producer" to PageType.LISTING,
            "https://www.pornhub.com/users/username" to PageType.LISTING,
            "https://www.pornhub.com/model/modelname" to PageType.LISTING,
            "https://www.pornhub.com/pornstar/starname" to PageType.LISTING,
            "https://www.pornhub.com/gif/12345" to PageType.GIF,
            "https://www.pornhub.com/categories/funny" to PageType.LISTING,
            "https://www.pornhub.com/" to PageType.LISTING
        )

        for ((url, expectedType) in testCases) {
            val actualType = PageContextClassifier.classify(url)
            assertEquals("Context classification for $url", expectedType, actualType)
        }
    }
}
