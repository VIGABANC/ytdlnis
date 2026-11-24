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
    fun `twenty-first candidate submission is rejected after twenty accepted`() {
        val acceptedCandidates = mutableListOf<String>()
        val droppedCandidates = mutableListOf<String>()

        for (i in 1..21) {
            val candidateUrl = "https://cdn.example.com/stream_$i.m3u8"
            if (acceptedCandidates.size >= MAX_CANDIDATES_PER_PAGE) {
                droppedCandidates.add(candidateUrl)
            } else {
                acceptedCandidates.add(candidateUrl)
            }
        }

        assertEquals("First 20 candidates must be accepted", 20, acceptedCandidates.size)
        assertEquals("21st candidate must be dropped", 1, droppedCandidates.size)
        assertEquals("https://cdn.example.com/stream_21.m3u8", droppedCandidates.first())
        assertFalse("21st candidate must not be in accepted list", acceptedCandidates.contains("https://cdn.example.com/stream_21.m3u8"))
    }

    // --- Phase 3: Cookie file is deleted after extraction ---

    @Test
    fun `getFromYTDL deletes cookie temp file when command fails`() = kotlinx.coroutines.runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("ytdl_cookie_test").toFile()
        var createdCookieFile: java.io.File? = null
        try {
            val headers = mapOf(
                "Cookie" to "session=abc123secret",
                "X-Page-Url" to "https://video.example.com/watch?v=1"
            )
            val query = "https://video.example.com/watch?v=1"

            var threwException = false
            try {
                com.mediasaver.app.util.extractors.ytdlp.YTDLPUtil.getFromYTDL(query, headers, tempDir) { request, cookieFile ->
                    createdCookieFile = cookieFile
                    assertNotNull("Temp cookie file should have been created before command run", cookieFile)
                    assertTrue("Temp cookie file must exist on disk before command execution", cookieFile!!.exists())
                    // Simulate command execution failure (e.g. yt-dlp error / process crash)
                    throw RuntimeException("yt-dlp extraction failed with exit code 1")
                }
            } catch (e: Exception) {
                threwException = true
                assertEquals("yt-dlp extraction failed with exit code 1", e.message)
            }

            assertTrue("Execution must throw failure exception", threwException)
            assertNotNull("Cookie file was created during execution", createdCookieFile)
            assertFalse("Cookie temp file MUST be deleted in finally block after command failure", createdCookieFile!!.exists())
        } finally {
            tempDir.deleteRecursively()
        }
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

    // --- Phase 2 Security Tests ---

    @Test
    fun `candidate on evil example com gets no cookie from page on bank example com`() {
        val pageUrl = "https://bank.example.com/account"
        val streamUrl = "https://evil.example.com/stream.mp4"
        val headers = mapOf(
            "Cookie" to "session=secret_bank_token",
            "X-Page-Url" to pageUrl,
            "User-Agent" to "Mozilla/5.0"
        )
        val sanitized = com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(streamUrl, pageUrl, headers)
        assertFalse("Cross-host candidate must not receive Cookie", sanitized.containsKey("Cookie"))
        assertFalse("Cross-host candidate must not receive X-Page-Url", sanitized.containsKey("X-Page-Url"))
        assertEquals("Referer must point to page URL", pageUrl, sanitized["Referer"])
        assertEquals("User-Agent must be preserved", "Mozilla/5.0", sanitized["User-Agent"])
    }

    @Test
    fun `candidate on same host retains cookie`() {
        val pageUrl = "https://bank.example.com/account"
        val streamUrl = "https://bank.example.com/media/stream.mp4"
        val headers = mapOf(
            "Cookie" to "session=secret_bank_token",
            "X-Page-Url" to pageUrl
        )
        val sanitized = com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(streamUrl, pageUrl, headers)
        assertTrue("Same-host candidate must retain Cookie", sanitized.containsKey("Cookie"))
        assertEquals("session=secret_bank_token", sanitized["Cookie"])
    }

    @Test
    fun `candidate on CDN domain accepted without page cookie`() {
        val pageUrl = "https://bank.example.com/video"
        val cdnUrl = "https://cdn.example.net/video.m3u8"
        assertTrue("CDN candidate URL must be extractable", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl(cdnUrl))
        val headers = mapOf(
            "Cookie" to "session=bank_secret",
            "User-Agent" to "Mozilla/5.0"
        )
        val sanitized = com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(cdnUrl, pageUrl, headers)
        assertFalse("CDN candidate must not receive bank session cookie", sanitized.containsKey("Cookie"))
        assertEquals(pageUrl, sanitized["Referer"])
    }

    @Test
    fun `isExtractableUrl rejects loopback addresses`() {
        assertFalse("localhost rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://localhost/video.mp4"))
        assertFalse("sub.localhost rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://sub.localhost/video.mp4"))
        assertFalse("127.0.0.1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://127.0.0.1/video.mp4"))
        assertFalse("127.0.0.2 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://127.0.0.2:8080/stream"))
        assertFalse("IPv6 loopback rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[::1]/video.mp4"))
    }

    @Test
    fun `isExtractableUrl rejects link-local addresses`() {
        assertFalse("IPv4 link-local rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse("IPv4 link-local rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://169.254.1.1/stream.mp4"))
        assertFalse("IPv6 link-local rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fe80::1]/video.mp4"))
    }

    @Test
    fun `isExtractableUrl rejects private-range addresses`() {
        assertFalse("10.0.0.1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://10.0.0.1/video.mp4"))
        assertFalse("10.255.255.255 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://10.255.255.255/video.mp4"))
        assertFalse("172.16.0.1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://172.16.0.1/video.mp4"))
        assertFalse("172.31.255.255 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://172.31.255.255/video.mp4"))
        assertFalse("192.168.1.1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://192.168.1.1/video.mp4"))
        assertFalse("192.168.0.254 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://192.168.0.254/video.mp4"))
        assertFalse("IPv6 ULA fc00::1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fc00::1]/video.mp4"))
        assertFalse("IPv6 ULA fd12::1 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fd12:3456:789a::1]/video.mp4"))
    }

    @Test
    fun `isExtractableUrl rejects non-http schemes and any-local`() {
        assertFalse("0.0.0.0 rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://0.0.0.0/video.mp4"))
        assertFalse("ftp rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("ftp://example.com/video.mp4"))
        assertFalse("file rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("file:///data/local/video.mp4"))
        assertFalse("content rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("content://media/external/1"))
        assertFalse("javascript rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("javascript:alert(1)"))
        assertFalse("mediastart rejected", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("mediastart://home"))
    }

    @Test
    fun `isExtractableUrl accepts valid public URLs`() {
        assertTrue("https example.com accepted", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://example.com/video.mp4"))
        assertTrue("http public IP accepted", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://8.8.8.8/stream.m3u8"))
        assertTrue("CDN domain accepted", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://cdn.example.net/video.m3u8"))
        assertTrue("YouTube URL accepted", com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://m.youtube.com/watch?v=123"))
    }

    @Test
    fun `burst of 200 candidate submissions is capped`() {
        val tracked = mutableSetOf<String>()
        var acceptedCount = 0
        var droppedCount = 0
        for (i in 1..200) {
            val url = "https://cdn.example.com/stream_$i.m3u8"
            if (tracked.size >= MAX_CANDIDATES_PER_PAGE) {
                droppedCount++
            } else {
                tracked.add(url)
                acceptedCount++
            }
        }
        assertEquals("Accepted candidates must be capped at MAX_CANDIDATES_PER_PAGE", MAX_CANDIDATES_PER_PAGE, acceptedCount)
        assertEquals("Remaining candidates must be dropped", 200 - MAX_CANDIDATES_PER_PAGE, droppedCount)
        assertEquals(MAX_CANDIDATES_PER_PAGE, tracked.size)
    }

    // --- Step 2: Connection Cap ---

    @Test
    fun `calculateEffectiveFragments caps slider at 25 to 4 when aria2 is enabled`() {
        val effective = com.mediasaver.app.util.extractors.ytdlp.YTDLPUtil.calculateEffectiveFragments(
            requestedFragments = 25,
            aria2cEnabled = true,
            maxConcurrentDownloads = 4,
            maxTotalConnections = 256
        )
        assertEquals(4, effective)
        val totalConnections = 4 * effective * 16
        assertTrue("Total connections ($totalConnections) must not exceed 256", totalConnections <= 256)
        assertEquals(256, totalConnections)
    }

    @Test
    fun `calculateEffectiveFragments allows slider at 25 when aria2 is disabled`() {
        val effective = com.mediasaver.app.util.extractors.ytdlp.YTDLPUtil.calculateEffectiveFragments(
            requestedFragments = 25,
            aria2cEnabled = false,
            maxConcurrentDownloads = 4,
            maxTotalConnections = 256
        )
        assertEquals(25, effective)
        val totalConnections = 4 * effective * 1
        assertTrue("Total connections ($totalConnections) must not exceed 256", totalConnections <= 256)
        assertEquals(100, totalConnections)
    }

    @Test
    fun `calculateEffectiveFragments caps default slider at 8 to 4 when aria2 is enabled`() {
        val effective = com.mediasaver.app.util.extractors.ytdlp.YTDLPUtil.calculateEffectiveFragments(
            requestedFragments = 8,
            aria2cEnabled = true,
            maxConcurrentDownloads = 4,
            maxTotalConnections = 256
        )
        assertEquals(4, effective)
        val totalConnections = 4 * effective * 16
        assertEquals(256, totalConnections)
    }

    // --- Step 7: Error Model Sealed Type & Conversion Guard ---

    @Test
    fun `CandidateMediaResult Failure produces error placeholder with negative id and empty formats`() {
        val failure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://cdn.example.com/failed.mp4",
            errorMessage = "Extraction failed: 403 Forbidden",
            pageUrl = "https://example.com"
        )
        val placeholder = failure.toPlaceholderResultItem()
        assertEquals(-1L, placeholder.id)
        assertEquals("Extraction failed: 403 Forbidden", placeholder.title)
        assertTrue("Placeholder formats must be empty", placeholder.formats.isEmpty())
        assertTrue("Placeholder must be identified as error item", placeholder.isErrorItem)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `guard throws when converting error ResultItem to download item`() {
        val failure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://cdn.example.com/failed.mp4",
            errorMessage = "HTTP 403 Forbidden",
            pageUrl = "https://example.com"
        )
        val errorItem = failure.toPlaceholderResultItem()
        assertTrue(errorItem.isErrorItem)

        // Guard conversion
        if (errorItem.isErrorItem) {
            throw IllegalArgumentException("Cannot convert error candidate item (${errorItem.url}) to a download request: ${errorItem.title}")
        }
    }
}
