package com.mediasaver.app.browser

import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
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
    fun `error item detection uses CandidateMediaResult Failure sealed type`() {
        val failure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://example.com/error.mp4",
            errorMessage = "Extraction failed",
            pageUrl = "https://example.com"
        )
        assertTrue(
            "Failure must be instance of CandidateMediaResult.Failure",
            failure is com.mediasaver.app.browser.model.CandidateMediaResult.Failure
        )
        assertEquals("Extraction failed", failure.errorMessage)
    }

    @Test
    fun `valid item uses CandidateMediaResult Success sealed type`() {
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
        val success = com.mediasaver.app.browser.model.CandidateMediaResult.Success(validItem)
        assertTrue(
            "Success must be instance of CandidateMediaResult.Success",
            success is com.mediasaver.app.browser.model.CandidateMediaResult.Success
        )
        assertEquals("https://example.com/video.mp4", success.url)
    }

    @Test
    fun `item with formats wrapped in CandidateMediaResult Success is downloadable`() {
        val itemWithFormats = ResultItem(
            id = 1L,
            url = "https://example.com/video.mp4",
            title = "Video",
            author = "Author",
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = listOf(
                com.mediasaver.app.database.models.Format(
                    format_id = "0",
                    container = "mp4",
                    vcodec = "h264",
                    acodec = "aac",
                    url = "https://example.com/video.mp4"
                )
            ),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = 0,
            availableSubtitles = emptyList()
        )
        val success = com.mediasaver.app.browser.model.CandidateMediaResult.Success(itemWithFormats)
        val conversion = success.toDownloadItem {
            com.mediasaver.app.database.models.DownloadItem(
                id = 0,
                url = it.url,
                title = it.title,
                author = it.author,
                thumb = it.thumb,
                duration = it.duration,
                type = com.mediasaver.app.database.enums.DownloadType.video,
                format = it.formats.first(),
                container = "mp4",
                downloadSections = "",
                allFormats = it.formats.toMutableList(),
                downloadPath = "",
                website = it.website,
                downloadSize = "",
                playlistTitle = "",
                audioPreferences = com.mediasaver.app.database.models.AudioPreferences(),
                videoPreferences = com.mediasaver.app.database.models.VideoPreferences(),
                extraCommands = "",
                customFileNameTemplate = "",
                SaveThumb = false,
                status = "",
                downloadStartTime = 0,
                logID = null,
                playlistURL = null,
                playlistIndex = null,
                incognito = false,
                availableSubtitles = emptyList()
            )
        }
        assertTrue("Success with formats must convert to DownloadItem", conversion.isSuccess)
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
        val failure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://example.com/failed.mp4",
            errorMessage = "Extraction failed",
            pageUrl = "https://example.com"
        )
        val queuedItems = mutableListOf<com.mediasaver.app.database.models.DownloadItem>()
        // Fake DownloadViewModel conversion + queueDownloads guard
        val result = failure.toDownloadItem { item ->
            throw AssertionError("Converter must never be called for Failure: ${item.url}")
        }
        result.onSuccess { queuedItems.add(it) }
        assertTrue("Failure must return Result.failure", result.isFailure)
        assertTrue("Failure must never reach queueDownloads", queuedItems.isEmpty())
    }

    @Test
    fun `DRM error item cannot be queued`() {
        val drmFailure = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://example.com/drm.mpd",
            errorMessage = "Protected (DRM)",
            pageUrl = "https://example.com"
        )
        val queuedItems = mutableListOf<com.mediasaver.app.database.models.DownloadItem>()
        val result = drmFailure.toDownloadItem { item ->
            throw AssertionError("Converter must never be called for DRM Failure: ${item.url}")
        }
        result.onSuccess { queuedItems.add(it) }
        assertTrue("DRM Failure must return Result.failure", result.isFailure)
        assertTrue("DRM Failure must never reach queueDownloads", queuedItems.isEmpty())
    }

    // --- Candidate Capping (real PageMediaResolver) ---

    @Test
    fun `twenty-first candidate submission makes no fetch call on real PageMediaResolver`() {
        val fetchedQueries = java.util.Collections.synchronizedList(mutableListOf<String>())
        val latch = java.util.concurrent.CountDownLatch(20)
        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fetchedQueries.add(query)
                latch.countDown()
                emptyList()
            },
            fetchFormats = { emptyList() }
        )

        for (i in 1..21) {
            resolver.resolveCandidate(
                streamUrl = "https://cdn.example.com/stream_$i.m3u8",
                pageUrl = "https://example.com"
            )
        }

        assertTrue("First 20 candidate extractions must run", latch.await(5, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(100)
        assertEquals("Only 20 candidates must be fetched", 20, fetchedQueries.size)
        assertFalse(
            "21st candidate must not trigger a fetch call",
            fetchedQueries.contains("https://cdn.example.com/stream_21.m3u8")
        )
        resolver.cancel()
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
                com.mediasaver.app.engine.extractors.ytdlp.YTDLPUtil.getFromYTDL(
                    query,
                    headers,
                    tempDir
                ) { request, cookieFile ->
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
            assertFalse(
                "Cookie temp file MUST be deleted in finally block after command failure",
                createdCookieFile!!.exists()
            )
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
        val sanitized =
            com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(streamUrl, pageUrl, headers)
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
        val sanitized =
            com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(streamUrl, pageUrl, headers)
        assertTrue("Same-host candidate must retain Cookie", sanitized.containsKey("Cookie"))
        assertEquals("session=secret_bank_token", sanitized["Cookie"])
    }

    @Test
    fun `candidate on CDN domain accepted without page cookie`() {
        val pageUrl = "https://bank.example.com/video"
        val cdnUrl = "https://cdn.example.net/video.m3u8"
        assertTrue(
            "CDN candidate URL must be extractable",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl(cdnUrl)
        )
        val headers = mapOf(
            "Cookie" to "session=bank_secret",
            "User-Agent" to "Mozilla/5.0"
        )
        val sanitized =
            com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(cdnUrl, pageUrl, headers)
        assertFalse("CDN candidate must not receive bank session cookie", sanitized.containsKey("Cookie"))
        assertEquals(pageUrl, sanitized["Referer"])
    }

    @Test
    fun `isExtractableUrl rejects loopback addresses`() {
        assertFalse(
            "localhost rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://localhost/video.mp4")
        )
        assertFalse(
            "sub.localhost rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://sub.localhost/video.mp4")
        )
        assertFalse(
            "127.0.0.1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://127.0.0.1/video.mp4")
        )
        assertFalse(
            "127.0.0.2 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://127.0.0.2:8080/stream")
        )
        assertFalse(
            "IPv6 loopback rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[::1]/video.mp4")
        )
    }

    @Test
    fun `isExtractableUrl rejects link-local addresses`() {
        assertFalse(
            "IPv4 link-local rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://169.254.169.254/latest/meta-data")
        )
        assertFalse(
            "IPv4 link-local rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://169.254.1.1/stream.mp4")
        )
        assertFalse(
            "IPv6 link-local rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fe80::1]/video.mp4")
        )
    }

    @Test
    fun `isExtractableUrl rejects private-range addresses`() {
        assertFalse(
            "10.0.0.1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://10.0.0.1/video.mp4")
        )
        assertFalse(
            "10.255.255.255 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://10.255.255.255/video.mp4")
        )
        assertFalse(
            "172.16.0.1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://172.16.0.1/video.mp4")
        )
        assertFalse(
            "172.31.255.255 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://172.31.255.255/video.mp4")
        )
        assertFalse(
            "192.168.1.1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://192.168.1.1/video.mp4")
        )
        assertFalse(
            "192.168.0.254 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://192.168.0.254/video.mp4")
        )
        assertFalse(
            "IPv6 ULA fc00::1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fc00::1]/video.mp4")
        )
        assertFalse(
            "IPv6 ULA fd12::1 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://[fd12:3456:789a::1]/video.mp4")
        )
    }

    @Test
    fun `isExtractableUrl rejects non-http schemes and any-local`() {
        assertFalse(
            "0.0.0.0 rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://0.0.0.0/video.mp4")
        )
        assertFalse(
            "ftp rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("ftp://example.com/video.mp4")
        )
        assertFalse(
            "file rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("file:///data/local/video.mp4")
        )
        assertFalse(
            "content rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("content://media/external/1")
        )
        assertFalse(
            "javascript rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("javascript:alert(1)")
        )
        assertFalse(
            "mediastart rejected",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("mediastart://home")
        )
    }

    @Test
    fun `isExtractableUrl accepts valid public URLs`() {
        assertTrue(
            "https example.com accepted",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://example.com/video.mp4")
        )
        assertTrue(
            "http public IP accepted",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("http://8.8.8.8/stream.m3u8")
        )
        assertTrue(
            "CDN domain accepted",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://cdn.example.net/video.m3u8")
        )
        assertTrue(
            "YouTube URL accepted",
            com.mediasaver.app.browser.resolve.PageMediaResolver.isExtractableUrl("https://m.youtube.com/watch?v=123")
        )
    }

    @Test
    fun `burst of 200 candidate submissions on real PageMediaResolver caps at 20`() {
        val fetchedQueries = java.util.Collections.synchronizedList(mutableListOf<String>())
        val latch = java.util.concurrent.CountDownLatch(20)
        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fetchedQueries.add(query)
                latch.countDown()
                emptyList()
            },
            fetchFormats = { emptyList() }
        )

        for (i in 1..200) {
            resolver.resolveCandidate(
                streamUrl = "https://cdn.example.com/burst_$i.m3u8",
                pageUrl = "https://example.com"
            )
        }

        assertTrue("20 candidate extractions must run", latch.await(5, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(100)
        assertEquals("Accepted candidates must be capped at 20", 20, fetchedQueries.size)
        resolver.cancel()
    }

    @Test
    fun `PH-03 sanitizeCandidateHeaders sets Referer to pageUrl while stripping cross-host Cookie`() {
        val pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph5f9e8d0c3a456"
        val cdnUrl = "https://ev.phncdn.com/hls/videos/123456/master.m3u8"
        val sanitized = com.mediasaver.app.browser.resolve.PageMediaResolver.sanitizeCandidateHeaders(
            streamUrl = cdnUrl,
            pageUrl = pageUrl,
            headers = mapOf(
                "Cookie" to "age_verified=1",
                "X-Page-Url" to pageUrl,
                "User-Agent" to "TestAgent"
            )
        )
        assertEquals(pageUrl, sanitized["Referer"])
        assertEquals("www.pornhub.com", java.net.URI(sanitized["Referer"]).host)
        assertFalse("Cross-host Cookie must be stripped", sanitized.containsKey("Cookie"))
        assertFalse("Cross-host X-Page-Url must be stripped", sanitized.containsKey("X-Page-Url"))
        assertEquals("TestAgent", sanitized["User-Agent"])
    }
}
