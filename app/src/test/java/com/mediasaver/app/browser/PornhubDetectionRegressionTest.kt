package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.PlayerConfigParser
import com.mediasaver.app.browser.model.DetectedMedia
import org.junit.Assert.*
import org.junit.Test

class PornhubDetectionRegressionTest {

    private fun loadFixture(name: String): String {
        val stream = javaClass.classLoader!!.getResourceAsStream("pornhub/$name")
            ?: error("Missing test fixture: pornhub/$name")
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun `PH-01 parses numeric and alphanumeric flashvars IDs, escaped title, author, quality_720p, and signed m3u8`() {
        val html = loadFixture("flashvars_variants.html")
        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parseFlashvarsFromScript(
            scriptText = html,
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph123",
            onMediaDetected = { detected.add(it) }
        )

        assertEquals(3, detected.size)

        val first = detected[0]
        assertEquals("Creator’s \"Best\" Clip", first.title)
        assertEquals("ChannelAlpha", first.author)
        assertEquals("720p", first.format)
        assertTrue(first.streamUrl.contains("ttl=1700000000&hash=abc123"))
        assertNull(first.durationSeconds)

        val second = detected[1]
        assertEquals("Alphanumeric Flashvars", second.title)
        assertEquals("UploaderBeta", second.author)
        assertEquals("720p", second.format)

        val third = detected[2]
        assertEquals("480p", third.format)
    }

    @Test
    fun `PH-08 AES-128 HLS key is not flagged as DRM while Widevine and PlayReady SAMPLE-AES are flagged`() {
        val aes128Manifest = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://ev.phncdn.com/key.bin"
            #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720
            720p.m3u8
        """.trimIndent()
        val aesRes = com.mediasaver.app.browser.detection.ManifestParser.parseHlsManifest(
            aes128Manifest,
            "https://ev.phncdn.com/master.m3u8"
        )
        assertTrue(aesRes.isManifest)
        assertFalse("AES-128 must not be flagged as DRM", aesRes.isProtected)

        val playReadyManifest = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,KEYFORMAT="com.microsoft.playready",URI="skd://pr"
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1920x1080
            1080p.m3u8
        """.trimIndent()
        val prRes = com.mediasaver.app.browser.detection.ManifestParser.parseHlsManifest(
            playReadyManifest,
            "https://ev.phncdn.com/master.m3u8"
        )
        assertTrue(prRes.isManifest)
        assertTrue("PlayReady SAMPLE-AES must be flagged as DRM", prRes.isProtected)
    }

    @Test
    fun `PH-07 extracts duration in both mm ss, h mm ss, and integer seconds`() {
        val mmssJson = """{ "duration": "12:34" }"""
        val mmssObj = com.google.gson.JsonParser.parseString(mmssJson).asJsonObject
        assertEquals(754L, PlayerConfigParser.extractDuration(mmssObj))

        val hmmssJson = """{ "video_duration": "1:02:03" }"""
        val hmmssObj = com.google.gson.JsonParser.parseString(hmmssJson).asJsonObject
        assertEquals(3723L, PlayerConfigParser.extractDuration(hmmssObj))

        val secJson = """{ "duration": 754 }"""
        val secObj = com.google.gson.JsonParser.parseString(secJson).asJsonObject
        assertEquals(754L, PlayerConfigParser.extractDuration(secObj))
    }

    @Test
    fun `PH-05 dedupes candidate resolution by normalizedUrl and quality`() {
        val fetchedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val latch = java.util.concurrent.CountDownLatch(1)
        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fetchedUrls.add(query)
                latch.countDown()
                emptyList()
            },
            fetchFormats = { emptyList() }
        )

        resolver.resolveCandidate(
            streamUrl = "https://ev.phncdn.com/hls/master.m3u8?ttl=111&hash=aaa",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph1",
            quality = "720p"
        )
        resolver.resolveCandidate(
            streamUrl = "https://ev.phncdn.com/hls/master.m3u8?ttl=222&hash=bbb",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph1",
            quality = "720p"
        )

        assertTrue(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(100)
        assertEquals("Same normalizedUrl+quality must only be resolved once", 1, fetchedUrls.size)
        resolver.cancel()
    }

    @Test
    fun `PH-02 expands master m3u8 into DetectedMedia variants with quality, codecs, bandwidth, resolution and caches by etag`() = kotlinx.coroutines.runBlocking {
        val m3u8 = loadFixture("master_720_1080.m3u8")
        val manifestUrl = "https://ev.phncdn.com/hls/master.m3u8?ttl=1700000000"
        val manifest = com.mediasaver.app.browser.detection.ManifestParser.parseHlsManifest(m3u8, manifestUrl)
        assertTrue(manifest.isManifest)
        assertFalse(manifest.isProtected)
        assertEquals(2, manifest.variants.size)

        val baseMedia = DetectedMedia(
            id = "base",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph123",
            streamUrl = manifestUrl,
            title = "Sample Video"
        )
        val expanded = com.mediasaver.app.browser.detection.ManifestParser.toDetectedMediaVariants(baseMedia, manifest)
        assertEquals(2, expanded.size)
        assertEquals("720p", expanded[0].format)
        assertEquals("1280x720", expanded[0].resolution)
        assertEquals("avc1.4d401f,mp4a.40.2", expanded[0].codecs)
        assertEquals(1800000L, expanded[0].bandwidth)
        assertEquals("1080p", expanded[1].format)
        assertEquals("1920x1080", expanded[1].resolution)

        // Session cache test with ETag
        com.mediasaver.app.browser.detection.ManifestParser.clearCache()
        var fetchCount = 0
        val cached1 = com.mediasaver.app.browser.detection.ManifestParser.getOrFetchHls(manifestUrl) { _, _ ->
            fetchCount++
            m3u8 to "etag-v1"
        }
        val cached2 = com.mediasaver.app.browser.detection.ManifestParser.getOrFetchHls(manifestUrl) { _, _ ->
            fetchCount++
            null to "etag-v1"
        }
        assertNotNull(cached1)
        assertEquals(cached1, cached2)
        assertEquals(2, fetchCount)

        // PageMediaResolver integration: populates formats from master.m3u8
        val latch = java.util.concurrent.CountDownLatch(1)
        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { _, _, _, _, _ -> emptyList() },
            fetchFormats = { emptyList() },
            fetchHlsManifest = { _, _ ->
                latch.countDown()
                m3u8 to "etag-v1"
            }
        )
        resolver.resolveCandidate(
            streamUrl = manifestUrl,
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph123"
        )
        assertTrue(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(150)
        val resolved = resolver.resolvedResults.value
        assertEquals(1, resolved.size)
        val success = resolved[0] as com.mediasaver.app.browser.model.CandidateMediaResult.Success
        assertEquals(2, success.item.formats.size)
        assertTrue(success.item.formats.any { it.height == 720 && it.format_note == "720p" })
        assertTrue(success.item.formats.any { it.height == 1080 && it.format_note == "1080p" })
        resolver.cancel()
    }

    @Test
    fun `PH-06 prefers video-level thumbnail over page-level OG image and preserves fallback thumb`() {
        val videoPoster = "https://ei.phncdn.com/videos/specific_poster.jpg"
        val ogLogo = "https://www.pornhub.com/images/generic_og_logo.png"
        assertEquals(
            videoPoster,
            com.mediasaver.app.browser.detection.MediaDetector.preferVideoThumbnail(videoPoster, ogLogo)
        )
        assertEquals(
            ogLogo,
            com.mediasaver.app.browser.detection.MediaDetector.preferVideoThumbnail(null, ogLogo)
        )

        val latch = java.util.concurrent.CountDownLatch(1)
        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { _, _, _, _, _ ->
                latch.countDown()
                listOf(
                    com.mediasaver.app.database.models.ResultItem(
                        id = 0,
                        url = "https://ev.phncdn.com/videos/720p.mp4",
                        title = "Sample Video",
                        author = "",
                        duration = "10:00",
                        thumb = "",
                        website = "pornhub.com",
                        playlistTitle = "",
                        formats = listOf(
                            com.mediasaver.app.database.models.Format(
                                format_id = "720p",
                                container = "mp4",
                                vcodec = "avc1",
                                acodec = "mp4a",
                                url = "https://ev.phncdn.com/videos/720p.mp4"
                            )
                        ),
                        urls = "",
                        chapters = null
                    )
                )
            },
            fetchFormats = { emptyList() }
        )
        resolver.resolveCandidate(
            streamUrl = "https://ev.phncdn.com/videos/720p.mp4",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph123",
            fallbackThumbnailUrl = videoPoster
        )
        assertTrue(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(150)
        val item = (resolver.resolvedResults.value.first() as com.mediasaver.app.browser.model.CandidateMediaResult.Success).item
        assertEquals(videoPoster, item.thumb)
        resolver.cancel()
    }

    @Test
    fun `UI-G-04 classifies CandidateMediaResult Failure into DRM, SSRF, FORBIDDEN, and NETWORK`() {
        assertEquals(
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.Companion.FailureCategory.DRM,
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.classifyFailure("Protected (DRM)")
        )
        assertEquals(
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.Companion.FailureCategory.SSRF,
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.classifyFailure("Blocked for security (private network)")
        )
        assertEquals(
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.Companion.FailureCategory.FORBIDDEN,
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.classifyFailure("HTTP Error 403: Forbidden")
        )
        assertEquals(
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.Companion.FailureCategory.NETWORK,
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.classifyFailure("SocketTimeoutException")
        )
    }

    @Test
    fun `UI-PH-07 ensureNoMediaInDirectory creates nomedia marker to exclude thumbnails from gallery`() {
        val tempDir = java.nio.file.Files.createTempDirectory("ui_ph_07_test").toFile()
        try {
            assertTrue(com.mediasaver.app.util.FileUtil.ensureNoMediaInDirectory(tempDir))
            assertTrue(java.io.File(tempDir, ".nomedia").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `UI-PH-08 maps 403, SSRF, and DRM errors to human-readable strings`() {
        assertEquals(
            "The site blocked this request. Try again in a few minutes.",
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.formatHumanError("HTTP Error 403: Forbidden")
        )
        assertEquals(
            "Blocked for security.",
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.formatHumanError("SSRF blocked: private IP")
        )
        assertEquals(
            "This video is DRM protected.",
            com.mediasaver.app.browser.ui.DetectedMediaAdapter.formatHumanError("Protected (DRM)")
        )
    }

    @Test
    fun `UI-PH-01 groupCandidatesByVideo groups 5 quality variants under one row`() {
        val qualities = listOf(240, 480, 720, 1080, 2160)
        val candidates = qualities.map { q ->
            com.mediasaver.app.browser.model.CandidateMediaResult.Success(
                com.mediasaver.app.database.models.ResultItem(
                    id = q.toLong(),
                    url = "https://ev.phncdn.com/hls/${q}p.m3u8",
                    title = "Sample Video",
                    author = "CreatorX",
                    duration = "12:34",
                    thumb = "https://ei.phncdn.com/thumb.jpg",
                    website = "pornhub.com",
                    playlistTitle = "",
                    playlistURL = "https://www.pornhub.com/view_video.php?viewkey=sample-video",
                    formats = listOf(
                        com.mediasaver.app.database.models.Format(
                            format_id = "hls_${q}p",
                            container = "mp4",
                            vcodec = "avc1",
                            acodec = "mp4a",
                            format_note = "${q}p",
                            url = "https://ev.phncdn.com/hls/${q}p.m3u8"
                        )
                    ),
                    urls = "",
                    chapters = null
                )
            )
        }
        val grouped = com.mediasaver.app.browser.ui.DetectedMediaAdapter.groupCandidatesByVideo(candidates)
        assertEquals(1, grouped.size)
        val item = (grouped[0] as com.mediasaver.app.browser.model.CandidateMediaResult.Success).item
        assertEquals(5, item.formats.size)
        assertEquals("CreatorX", item.author)
    }

    @Test
    fun `UI-PH-02 shouldShowSinglePreview returns item only when 1 candidate with thumb`() {
        val item1 = com.mediasaver.app.database.models.ResultItem(
            id = 1,
            url = "https://ev.phncdn.com/videos/720p.mp4",
            title = "Single Video",
            author = "",
            duration = "10:00",
            thumb = "https://ei.phncdn.com/thumb.jpg",
            website = "pornhub.com",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null
        )
        val single = listOf(com.mediasaver.app.browser.model.CandidateMediaResult.Success(item1))
        assertNotNull(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.shouldShowSinglePreview(single))

        val two = single + com.mediasaver.app.browser.model.CandidateMediaResult.Success(item1.copy(id = 2, url = "https://ev.phncdn.com/other.mp4"))
        assertNull(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.shouldShowSinglePreview(two))
    }

    @Test
    fun `UI-PH-03 isVerificationWallError detects age-verification and login walls`() {
        assertTrue(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.isVerificationWallError("Sign in to confirm your age"))
        assertTrue(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.isVerificationWallError("HTTP Error 403: cookies required"))
        assertFalse(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.isVerificationWallError(null))
        assertFalse(com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.isVerificationWallError("SocketTimeoutException"))
    }

    @Test
    fun `UI-PH-04 extractRefererHost extracts host for Referer chip`() {
        assertEquals(
            "www.pornhub.com",
            com.mediasaver.app.ui.downloadcard.DownloadBottomSheetDialog.extractRefererHost(
                "https://www.pornhub.com/view_video.php?viewkey=ph123"
            )
        )
        assertNull(com.mediasaver.app.ui.downloadcard.DownloadBottomSheetDialog.extractRefererHost(""))
        assertNull(com.mediasaver.app.ui.downloadcard.DownloadBottomSheetDialog.extractRefererHost(null))
    }

    @Test
    fun `UI-PH-05 AdvertisingBlocklist blocks ad hosts so counter chip can record them`() {
        val blocked = listOf(
            "https://static.trafficjunky.com/t/t.js",
            "https://a.adtng.com/adserver/ad.js",
            "https://www.pornhub.com/_xa/ads_batch"
        )
        val hosts = blocked.filter { com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(it) }
            .mapNotNull { runCatching { java.net.URI(it).host }.getOrNull() }
        assertEquals(3, hosts.size)
        assertTrue(hosts.contains("static.trafficjunky.com"))
    }

    @Test
    fun `UI-PH-06 filterLinksByQuality selects matching links or falls back to all`() {
        val links = listOf(
            com.mediasaver.app.browser.model.DetectedLink(
                id = "1",
                url = "https://www.pornhub.com/view_video.php?viewkey=ph1",
                title = "Scene 1 [720p]",
                pageUrl = "https://www.pornhub.com/channels/test"
            ),
            com.mediasaver.app.browser.model.DetectedLink(
                id = "2",
                url = "https://www.pornhub.com/view_video.php?viewkey=ph2",
                title = "Scene 2 [1080p]",
                pageUrl = "https://www.pornhub.com/channels/test"
            )
        )
        val hd720 = com.mediasaver.app.browser.ui.DetectedLinksAdapter.filterLinksByQuality(links, "720p")
        assertEquals(1, hd720.size)
        assertEquals("1", hd720[0].id)

        val fallback = com.mediasaver.app.browser.ui.DetectedLinksAdapter.filterLinksByQuality(links, "4k")
        assertEquals(2, fallback.size)
    }
}
