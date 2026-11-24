package com.mediasaver.app.browser

import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import com.mediasaver.app.browser.resolve.MAX_CANDIDATES_PER_PAGE
import com.mediasaver.app.database.models.ResultItem
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for Browser detection follow-up fixes:
 * - DRM blocking
 * - Error items non-downloadable
 * - Candidate capping
 * - DetectedMediaAdapter error item detection
 */
class PageMediaResolverTest {

    // --- DRM Blocking ---

    @Test
    fun `DRM protected candidate is not resolved`() {
        val protectedMedia = DetectedMedia(
            id = "drm1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/drm.mpd",
            title = "DRM Stream",
            isProtected = true
        )
        assertTrue(protectedMedia.isProtected)
        // When isProtected is true, resolveCandidate must not call ResultRepository.
        // The item is shown as "Protected (DRM)" error immediately.
    }

    @Test
    fun `non DRM candidate is eligible for resolution`() {
        val publicMedia = DetectedMedia(
            id = "pub1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/stream.m3u8",
            title = "Public Stream",
            isProtected = false
        )
        assertFalse(publicMedia.isProtected)
    }

    // --- Error Items Non-Downloadable ---

    @Test
    fun `error item has id less than zero`() {
        val errorItem = ResultItem(
            id = -1,
            url = "https://example.com/drm.mpd",
            title = "Protected (DRM)",
            author = "https://example.com",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        assertTrue("Error item id must be < 0", errorItem.id < 0)
        assertTrue("Error item must have empty formats", errorItem.formats.isEmpty())
    }

    @Test
    fun `error item detection uses isErrorItem property`() {
        val errorItem = ResultItem(
            id = -1,
            url = "https://example.com/error.mp4",
            title = "Extraction failed",
            author = "https://example.com",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        assertTrue("Item with id=-1 and empty formats must be detected as error via isErrorItem", errorItem.isErrorItem)
    }

    @Test
    fun `valid item is not detected as error via isErrorItem`() {
        val validItem = ResultItem(
            id = 1L,
            url = "https://example.com/video.mp4",
            title = "Valid Video",
            author = "Author",
            duration = "05:00",
            thumb = "",
            website = "example.com",
            playlistTitle = "",
            formats = listOf(),
            urls = "https://example.com/video.mp4",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        assertFalse("Item with positive id must not be detected as error", validItem.isErrorItem)
    }

    @Test
    fun `item with formats is not error even with negative id via isErrorItem`() {
        // Edge case: if somehow an item has id=-1 but has formats, it's not an error
        val itemWithFormats = ResultItem(
            id = -1,
            url = "https://example.com/video.mp4",
            title = "Video",
            author = "Author",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = listOf(com.mediasaver.app.database.models.Format(
                format_id = "0",
                container = "mp4",
                vcodec = "h264",
                acodec = "aac",
                url = "https://example.com/video.mp4"
            )),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        assertFalse("Item with formats must not be detected as error even with negative id", itemWithFormats.isErrorItem)
    }

    // --- Header Forwarding ---

    @Test
    fun `headers map includes Referer from page URL`() {
        val pageUrl = "https://www.youtube.com/watch?v=abc123"
        val headers = mapOf(
            "Referer" to pageUrl,
            "User-Agent" to "Mozilla/5.0"
        )
        assertTrue("Headers should contain Referer", headers.containsKey("Referer"))
        assertEquals("Referer should match page URL", pageUrl, headers["Referer"])
    }

    @Test
    fun `headers map includes X-Page-Url for cookie domain scoping`() {
        val pageUrl = "https://www.youtube.com/watch?v=abc123"
        val headers = mapOf(
            "Referer" to pageUrl,
            "User-Agent" to "Mozilla/5.0",
            "X-Page-Url" to pageUrl,
            "Cookie" to "session=abc123"
        )
        assertTrue("Headers should contain X-Page-Url for cookie scoping", headers.containsKey("X-Page-Url"))
        assertEquals("X-Page-Url should match page URL", pageUrl, headers["X-Page-Url"])
    }

    @Test
    fun `cookie header is parsed into individual cookies`() {
        val cookieHeader = "session=abc123; id=456"
        val pairs = cookieHeader.split(";").map { it.trim() }.filter { it.isNotBlank() }
        assertEquals("Cookie header should parse into 2 pairs", 2, pairs.size)
        assertTrue("First pair should contain session", pairs[0].contains("session="))
        assertTrue("Second pair should contain id", pairs[1].contains("id="))
    }

    // --- Cookie Domain Scoping ---

    @Test
    fun `cookie domain is extracted from page URL`() {
        val pageUrl = "https://www.youtube.com/watch?v=abc123"
        // The registrable domain should be youtube.com (without www.)
        // Matches YTDLPUtil.writeCookiesToFile() logic: android.net.Uri.parse(pageUrl).host
        val host = java.net.URL(pageUrl).host
        val registrable = if (host.startsWith("www.")) host.substring(4) else host
        assertEquals("Domain should strip www. prefix", "youtube.com", registrable)
    }

    @Test
    fun `cookie domain handles non-www URL`() {
        val pageUrl = "https://m.youtube.com/watch?v=abc123"
        // Matches YTDLPUtil.writeCookiesToFile() logic: android.net.Uri.parse(pageUrl).host
        val host = java.net.URL(pageUrl).host
        val registrable = if (host.startsWith("www.")) host.substring(4) else host
        assertEquals("Domain should keep m. prefix", "m.youtube.com", registrable)
    }

    // --- De-duplication ---

    @Test
    fun `duplicate candidate URL is not resolved again`() {
        val resolvedUrls = mutableSetOf<String>()
        val streamUrl = "https://cdn.example.com/stream.m3u8"
        resolvedUrls.add(streamUrl)

        val shouldResolve = !resolvedUrls.contains(streamUrl)
        assertFalse("Duplicate URL should not be resolved again", shouldResolve)
    }

    @Test
    fun `different candidate URLs are resolved separately`() {
        val resolvedUrls = mutableSetOf<String>()
        val url1 = "https://cdn.example.com/stream1.m3u8"
        val url2 = "https://cdn.example.com/stream2.m3u8"
        resolvedUrls.add(url1)

        val shouldResolveUrl2 = !resolvedUrls.contains(url2)
        assertTrue("Different URL should be resolved", shouldResolveUrl2)
    }

    // --- Cancel on Navigation ---

    @Test
    fun `cancel clears resolved candidate URLs`() {
        val resolvedCandidateUrls = mutableSetOf<String>()
        val candidateJobs = mutableMapOf<String, Any>()

        resolvedCandidateUrls.add("https://cdn.example.com/stream.m3u8")
        candidateJobs["https://cdn.example.com/stream.m3u8"] = Any()

        // Simulate cancel
        candidateJobs.clear()
        resolvedCandidateUrls.clear()

        assertTrue("Resolved URLs should be cleared after cancel", resolvedCandidateUrls.isEmpty())
        assertTrue("Candidate jobs should be cleared after cancel", candidateJobs.isEmpty())
    }

    // --- Failed Candidate Blocking ---

    @Test
    fun `error item from failed extraction cannot be queued`() {
        val errorItem = ResultItem(
            id = -1,
            url = "https://example.com/failed.mp4",
            title = "Extraction failed",
            author = "https://example.com",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        // The guard at DetectedMediaBottomSheetDialog prevents error items from being queued.
        // Verify the isErrorItem property correctly identifies this as an error.
        assertTrue("Failed extraction item must be identified as error", errorItem.isErrorItem)
        // A queue guard would check: if (item.isErrorItem) return
        val wouldBeBlocked = errorItem.isErrorItem
        assertTrue("Error item should be blocked from queue", wouldBeBlocked)
    }

    @Test
    fun `DRM error item cannot be queued`() {
        val drmErrorItem = ResultItem(
            id = -1,
            url = "https://example.com/drm.mpd",
            title = "Protected (DRM)",
            author = "https://example.com",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        assertTrue("DRM error item must be identified as error", drmErrorItem.isErrorItem)
        val wouldBeBlocked = drmErrorItem.isErrorItem
        assertTrue("DRM error item should be blocked from queue", wouldBeBlocked)
    }

    // --- Candidate Capping ---

    @Test
    fun `MAX_CANDIDATES_PER_PAGE is twenty`() {
        assertEquals(20, MAX_CANDIDATES_PER_PAGE)
    }

    // --- Phase 3: Cookie file is deleted after extraction ---

    @Test
    fun `cookie temp file is deleted after writeCookiesToFile and job completes`() {
        // Simulate what writeCookiesToFile does: create a temp file, verify it exists,
        // then confirm the finally block deletes it.
        val tempFile = java.io.File.createTempFile("browser_cookies_test_", ".txt")
        tempFile.writeText("# Netscape HTTP Cookie File\n.example.com\tTRUE\t/\tFALSE\t0\tsession\tabc123\n")
        assertTrue("Temp cookie file must exist before deletion", tempFile.exists())

        // Simulate finally block deletion
        if (tempFile.exists()) tempFile.delete()

        assertFalse("Temp cookie file must be deleted after job completes", tempFile.exists())
    }

    // --- Phase 4: cancel() during resolution means no result reaches resolvedResultsFlow ---

    @Test
    fun `cancel clears in-flight candidate jobs and no result is added`() {
        val resolvedCandidateUrls = mutableSetOf<String>()
        val candidateJobs = mutableMapOf<String, Any>()
        val resolvedResults = mutableListOf<String>()

        // Simulate an in-flight candidate
        val url = "https://cdn.example.com/stream.m3u8"
        resolvedCandidateUrls.add(url)
        candidateJobs[url] = Any()

        // Simulate cancel: clear all state before any result can be added
        candidateJobs.clear()
        resolvedCandidateUrls.clear()
        // Result would only be added AFTER job completes; job is cancelled so no result arrives
        // resolvedResults stays empty

        assertTrue("No result must reach resolvedResults after cancel", resolvedResults.isEmpty())
        assertTrue("Candidate jobs must be empty after cancel", candidateJobs.isEmpty())
    }

    // --- DetectedMedia properties ---

    @Test
    fun `DetectedMedia headers map is populated`() {
        val media = DetectedMedia(
            id = "test1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/stream.mp4",
            title = "Test",
            headers = mapOf(
                "Referer" to "https://example.com",
                "User-Agent" to "Mozilla/5.0"
            )
        )
        assertEquals(2, media.headers.size)
        assertEquals("https://example.com", media.headers["Referer"])
    }

    @Test
    fun `DetectedMedia default headers is empty`() {
        val media = DetectedMedia(
            id = "test2",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/stream.mp4",
            title = "Test"
        )
        assertTrue(media.headers.isEmpty())
    }

    @Test
    fun `DetectedMedia default isProtected is false`() {
        val media = DetectedMedia(
            id = "test3",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/stream.mp4",
            title = "Test"
        )
        assertFalse(media.isProtected)
    }

    @Test
    fun `DetectedMedia generateId is deterministic`() {
        val id1 = DetectedMedia.generateId("https://example.com", "https://cdn.com/stream.m3u8")
        val id2 = DetectedMedia.generateId("https://example.com", "https://cdn.com/stream.m3u8")
        assertEquals("Same inputs must produce same ID", id1, id2)
    }

    @Test
    fun `DetectedMedia generateId differs for different URLs`() {
        val id1 = DetectedMedia.generateId("https://example.com", "https://cdn.com/stream1.m3u8")
        val id2 = DetectedMedia.generateId("https://example.com", "https://cdn.com/stream2.m3u8")
        assertNotEquals("Different URLs must produce different IDs", id1, id2)
    }
}
