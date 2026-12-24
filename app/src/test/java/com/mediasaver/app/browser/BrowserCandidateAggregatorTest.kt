package com.mediasaver.app.browser

import com.mediasaver.app.browser.model.BrowserCandidateAggregator
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.browser.model.DetectedLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the single merge point used by both the bubble badge and the
 * detected-media sheet: deduplication, ad filtering, eligibility filtering,
 * display cap, and per-item metadata binding.
 */
class BrowserCandidateAggregatorTest {

    private fun link(
        url: String,
        title: String = "",
        thumb: String? = null,
        duration: Long? = null
    ) = DetectedLink(
        id = DetectedLink.generateId("https://page.example/watch", url),
        url = url,
        title = title,
        pageUrl = "https://page.example/watch",
        thumbnailUrl = thumb,
        durationSeconds = duration
    )

    private fun success(url: String, title: String = "Resolved $url") =
        CandidateMediaResult.Success(
            com.mediasaver.app.database.models.ResultItem(
                id = 0, url = url, title = title, author = "uploader",
                duration = "3:21", thumb = "https://img.example/$url.jpg",
                website = "", playlistTitle = "", formats = emptyList(),
                urls = "", chapters = null
            )
        )

    @Test
    fun `duplicate URLs appear once and resolved version wins`() {
        val url = "https://cdn.example.com/video.mp4"
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = listOf(success(url)),
            detectedLinks = listOf(link(url, title = "DOM title"))
        )
        assertEquals(1, candidates.size)
        val item = (candidates.single() as CandidateMediaResult.Success).item
        assertEquals("Resolved $url", item.title)
    }

    @Test
    fun `advertising links are filtered out`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = emptyList(),
            detectedLinks = listOf(
                link("https://ad.doubleclick.net/adj/N1234"),
                link("https://static.trafficjunky.com/banner.mp4"),
                link("https://cdn.example.com/real-video.mp4", title = "Real")
            )
        )
        assertEquals(1, candidates.size)
        assertEquals("https://cdn.example.com/real-video.mp4",
            (candidates.single() as CandidateMediaResult.Success).item.url)
    }

    @Test
    fun `ineligible links are filtered out`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = emptyList(),
            detectedLinks = listOf(
                link("https://example.com/page/about-us"),       // not media, not supported
                link("javascript:void(0)"),                        // non-http
                link("https://cdn.example.com/clip.mp4", title = "Clip")
            )
        )
        assertEquals(1, candidates.size)
        assertTrue(candidates.single() is CandidateMediaResult.Success)
    }

    @Test
    fun `each DOM item binds its own metadata not the page title`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = emptyList(),
            detectedLinks = listOf(
                link("https://cdn.example.com/a.mp4", title = "First Video",
                    thumb = "https://img.example/a.jpg", duration = 125),
                link("https://cdn.example.com/b.mp4", title = "Second Video",
                    thumb = "https://img.example/b.jpg", duration = 60)
            )
        )
        assertEquals(2, candidates.size)
        val first = (candidates[0] as CandidateMediaResult.Success).item
        val second = (candidates[1] as CandidateMediaResult.Success).item
        assertEquals("First Video", first.title)
        assertEquals("https://img.example/a.jpg", first.thumb)
        assertEquals("2:05", first.duration)
        assertEquals("Second Video", second.title)
        assertEquals("https://img.example/b.jpg", second.thumb)
        assertEquals("1:00", second.duration)
    }

    @Test
    fun `url-like titles use a site and index fallback`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = emptyList(),
            detectedLinks = listOf(
                link("https://cdn.example.com/x.mp4", title = "https://cdn.example.com/x.mp4")
            )
        )
        val item = (candidates.single() as CandidateMediaResult.Success).item
        assertEquals("cdn.example.com 1", item.title)
    }

    @Test
    fun `same title with different canonical media URLs stays as two rows`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            emptyList(),
            listOf(
                link("https://cdn.example.com/a.mp4?video_id=1&utm_source=x", "Same title"),
                link("https://cdn.example.com/a.mp4?video_id=2", "Same title")
            )
        )
        assertEquals(2, candidates.size)
    }

    @Test
    fun `tracking variations of the same URL merge into one row`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            emptyList(),
            listOf(
                link("https://cdn.example.com/a.mp4?id=abc&utm_source=feed", "A"),
                link("https://cdn.example.com/a.mp4?id=abc&fbclid=track", "A")
            )
        )
        assertEquals(1, candidates.size)
    }

    @Test
    fun `display candidates are capped`() {
        val links = (1..80).map { link("https://cdn.example.com/v$it.mp4") }
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = emptyList(),
            detectedLinks = links
        )
        assertEquals(com.mediasaver.app.browser.model.MAX_DISPLAY_CANDIDATES, candidates.size)
    }

    @Test
    fun `failures are preserved alongside successes`() {
        val candidates = BrowserCandidateAggregator.buildDisplayCandidates(
            resolvedResults = listOf(
                success("https://cdn.example.com/ok.mp4"),
                CandidateMediaResult.Failure("https://cdn.example.com/drm.mpd", "Protected (DRM)")
            ),
            detectedLinks = emptyList()
        )
        assertEquals(2, candidates.size)
        assertTrue(candidates.any { it is CandidateMediaResult.Failure })
    }
}
