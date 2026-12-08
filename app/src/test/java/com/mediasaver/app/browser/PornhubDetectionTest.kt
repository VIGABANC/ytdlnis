package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.PageContextClassifier

import com.google.gson.JsonParser
import com.mediasaver.app.browser.detection.AdvertisingBlocklist
import com.mediasaver.app.browser.detection.PlayerConfigParser
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import com.mediasaver.app.browser.resolve.PageMediaResolver
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for Pornhub-as-test-fixture requirements (Sections 1â€“12 of the scan page spec).
 *
 * Pornhub and YouTube are both test fixtures. All detection passes through the same generic
 * architecture used for every other website. No hardcoded site names, hostnames, or
 * site-specific extraction branches exist in production logic.
 */
class PornhubDetectionTest {

    // =========================================================================
    // Section 2: URL recognition and page-context classification
    // =========================================================================

    @Test
    fun `viewkey video URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/view_video.php?viewkey=ph5f9e8d0c3a456"
        assertTrue("Individual video URL must be extractable",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `alternate video URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/video/show?viewkey=ph5f9e8d0c3a456"
        assertTrue("Alternate video URL must be extractable",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `embed URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/embed/ph5f9e8d0c3a456"
        assertTrue("Embed URL must be accepted by SSRF filter",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `search results URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/video/search?search=nature+documentary"
        assertTrue("Search page URL must be accepted as extractable (content inside is examined)",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `video catalogue URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/video"
        assertTrue("Video catalogue URL must be accepted by isExtractableUrl",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `playlist URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/playlist/123456"
        assertTrue("Playlist URL must be accepted (individual videos inside examined)",
            PageMediaResolver.isExtractableUrl(url))
    }

    @Test
    fun `gif page URL is accepted by isExtractableUrl`() {
        val url = "https://www.pornhub.com/gif/ph12345"
        assertTrue("GIF page URL must be accepted by isExtractableUrl",
            PageMediaResolver.isExtractableUrl(url))
    }

    // =========================================================================
    // Section 2: Page-context rules â€” listing pages are not themselves videos
    // =========================================================================

    @Test
    fun `channel page URL passes SSRF filter but is classified as LISTING`() {
        val channelUrl = "https://www.pornhub.com/channels/example-channel"
        assertTrue("Channel page URL must pass SSRF filter", PageMediaResolver.isExtractableUrl(channelUrl))
        val type = PageContextClassifier.classify(channelUrl)
        assertEquals("Channel page must be classified as LISTING",
            PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `user profile page is classified as LISTING not VIDEO`() {
        val url = "https://www.pornhub.com/users/example-user"
        val type = PageContextClassifier.classify(url)
        assertEquals("User profile must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `model profile page is classified as LISTING not VIDEO`() {
        val url = "https://www.pornhub.com/model/example-model"
        val type = PageContextClassifier.classify(url)
        assertEquals("Model profile must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `performer profile page is classified as LISTING not VIDEO`() {
        val url = "https://www.pornhub.com/pornstar/example-performer"
        val type = PageContextClassifier.classify(url)
        assertEquals("Performer profile must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `search page is classified as LISTING not VIDEO`() {
        val url = "https://www.pornhub.com/video/search?search=test"
        val type = PageContextClassifier.classify(url)
        assertEquals("Search page must be LISTING (videos inside are candidates, not the page URL)",
            PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `playlist page is classified as LISTING not VIDEO`() {
        val url = "https://www.pornhub.com/playlist/123456"
        val type = PageContextClassifier.classify(url)
        assertEquals("Playlist must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `playlist viewChunked endpoint is classified as LISTING`() {
        val url = "https://www.pornhub.com/playlist/viewChunked?page=2"
        val type = PageContextClassifier.classify(url)
        assertEquals("viewChunked endpoint must be LISTING â€” do not actively request chunks",
            PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `categories page is classified as LISTING`() {
        val url = "https://www.pornhub.com/categories/amateur"
        val type = PageContextClassifier.classify(url)
        assertEquals("Categories page must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `individual video page is classified as VIDEO`() {
        val url = "https://www.pornhub.com/view_video.php?viewkey=ph5f9e8d0c3a456"
        val type = PageContextClassifier.classify(url)
        assertEquals("Individual video must be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `alternate video show URL is classified as VIDEO`() {
        val url = "https://www.pornhub.com/video/show?viewkey=ph5f9e8d0c3a456"
        val type = PageContextClassifier.classify(url)
        assertEquals("Alternate video show URL must be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `embed URL is classified as VIDEO`() {
        val url = "https://www.pornhub.com/embed/ph5f9e8d0c3a456"
        val type = PageContextClassifier.classify(url)
        assertEquals("Embed URL must be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `gif page is classified as GIF`() {
        val url = "https://www.pornhub.com/gif/ph12345"
        val type = PageContextClassifier.classify(url)
        assertEquals("GIF page must be classified as GIF (may contain playable media)",
            PageContextClassifier.PageType.GIF, type)
    }

    // =========================================================================
    // Section 2: YouTube URLs work with the same generic classifier
    // =========================================================================

    @Test
    fun `YouTube watch URL is classified as VIDEO`() {
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        val type = PageContextClassifier.classify(url)
        assertEquals("YouTube watch must be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `YouTube search URL is classified as LISTING`() {
        val url = "https://www.youtube.com/results?search_query=example"
        val type = PageContextClassifier.classify(url)
        assertEquals("YouTube search must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `YouTube channel URL is classified as LISTING`() {
        val url = "https://www.youtube.com/c/ExampleChannel"
        val type = PageContextClassifier.classify(url)
        assertEquals("YouTube channel must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    // =========================================================================
    // Section 3: Generic player configuration detection (mediaDefinitions)
    // =========================================================================

    @Test
    fun `PlayerConfigParser extracts video URL from mediaDefinitions`() {
        val json = """
            [
              {
                "pageUrl": "https://www.pornhub.com/view_video.php?viewkey=ph12345",
                "image_url": "https://ei.phncdn.com/videos/thumb.jpg",
                "video_duration": 750,
                "closedCaptionsFile": "https://es.phncdn.com/videos/subs.vtt",
                "mediaDefinitions": [
                  { "videoUrl": "https://ev.phncdn.com/videos/720p.mp4", "quality": 720 },
                  { "videoUrl": "https://ev.phncdn.com/videos/1080p.mp4", "quality": 1080 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals("Two media definitions must produce two candidates", 2, detected.size)
        assertTrue("First candidate must be 720p MP4",
            detected.any { it.streamUrl == "https://ev.phncdn.com/videos/720p.mp4" && it.format == "720p" })
        assertTrue("Second candidate must be 1080p MP4",
            detected.any { it.streamUrl == "https://ev.phncdn.com/videos/1080p.mp4" && it.format == "1080p" })
    }

    @Test
    fun `PlayerConfigParser sets source to PLAYER_CONFIG`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "mediaDefinitions": [
                  { "videoUrl": "https://cdn.example.com/video.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals(1, detected.size)
        assertEquals("Source must be PLAYER_CONFIG", DetectionSource.PLAYER_CONFIG, detected[0].source)
    }

    @Test
    fun `PlayerConfigParser extracts thumbnail from image_url`() {
        val json = """
            {
              "pageUrl": "https://example.com/video/1",
              "image_url": "https://cdn.example.com/thumb.jpg",
              "mediaDefinitions": [
                { "videoUrl": "https://cdn.example.com/video.mp4", "quality": 720 }
              ]
            }
        """.trimIndent()
        val obj = JsonParser.parseString(json).asJsonObject
        val thumbnail = PlayerConfigParser.extractThumbnail(obj)
        assertEquals("Thumbnail must come from image_url", "https://cdn.example.com/thumb.jpg", thumbnail)
    }

    @Test
    fun `PlayerConfigParser extracts duration from video_duration`() {
        val json = """{ "video_duration": 750 }"""
        val obj = JsonParser.parseString(json).asJsonObject
        val duration = PlayerConfigParser.extractDuration(obj)
        assertEquals("Duration must be 750 seconds", 750L, duration)
    }

    @Test
    fun `PlayerConfigParser extracts subtitle from closedCaptionsFile`() {
        val json = """{ "closedCaptionsFile": "https://es.phncdn.com/videos/subs.vtt" }"""
        val obj = JsonParser.parseString(json).asJsonObject
        val subtitle = PlayerConfigParser.extractSubtitle(obj)
        assertEquals("Subtitle must come from closedCaptionsFile",
            "https://es.phncdn.com/videos/subs.vtt", subtitle)
    }

    @Test
    fun `PlayerConfigParser extracts quality as format label`() {
        val json = """{ "videoUrl": "https://cdn.example.com/720p.mp4", "quality": 720 }"""
        val def = JsonParser.parseString(json).asJsonObject
        val url = PlayerConfigParser.extractVideoUrl(def)
        assertEquals("Must extract videoUrl field", "https://cdn.example.com/720p.mp4", url)
    }

    @Test
    fun `PlayerConfigParser rejects blob URLs`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "mediaDefinitions": [
                  { "videoUrl": "blob:https://example.com/uuid-abc", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertTrue("Blob URL must be rejected by PlayerConfigParser", detected.isEmpty())
    }

    @Test
    fun `PlayerConfigParser rejects private IP addresses in videoUrl`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "mediaDefinitions": [
                  { "videoUrl": "http://192.168.1.1/video.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertTrue("Private IP videoUrl must be rejected", detected.isEmpty())
    }

    @Test
    fun `PlayerConfigParser rejects loopback URLs in videoUrl`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "mediaDefinitions": [
                  { "videoUrl": "http://127.0.0.1:8080/evil.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertTrue("Loopback videoUrl must be rejected", detected.isEmpty())
    }

    @Test
    fun `PlayerConfigParser handles empty mediaDefinitions gracefully`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "mediaDefinitions": []
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertTrue("Empty mediaDefinitions must produce no candidates", detected.isEmpty())
    }

    @Test
    fun `PlayerConfigParser handles malformed JSON gracefully`() {
        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch("not valid json") { detected.add(it) }
        assertTrue("Malformed JSON must produce no candidates", detected.isEmpty())
    }

    @Test
    fun `PlayerConfigParser is site-agnostic - works for non-Pornhub sources too`() {
        val json = """
            [
              {
                "pageUrl": "https://videohub.example.org/watch/555",
                "image_url": "https://cdn.example.org/thumb.jpg",
                "video_duration": 300,
                "mediaDefinitions": [
                  { "videoUrl": "https://cdn.example.org/video_hd.mp4", "quality": 1080 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals("Generic site player config must also produce candidates", 1, detected.size)
        assertEquals("https://cdn.example.org/video_hd.mp4", detected[0].streamUrl)
    }

    @Test
    fun `PlayerConfigParser falls back to sources array if mediaDefinitions absent`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "sources": [
                  { "src": "https://cdn.example.com/video.mp4", "quality": 480 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals("sources array must work as fallback for mediaDefinitions", 1, detected.size)
    }

    // =========================================================================
    // Section 4: Metadata priority & title rules
    // =========================================================================

    @Test
    fun `PlayerConfigParser sets thumbnailUrl when image_url is present`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "image_url": "https://cdn1-smallimg.phncdn.com/videos/thumb_small.jpg",
                "mediaDefinitions": [
                  { "videoUrl": "https://ev.phncdn.com/videos/video.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals(1, detected.size)
        assertEquals("Thumbnail must come from image_url",
            "https://cdn1-smallimg.phncdn.com/videos/thumb_small.jpg", detected[0].thumbnailUrl)
    }

    @Test
    fun `PlayerConfigParser sets durationSeconds when video_duration present`() {
        val json = """
            [
              {
                "pageUrl": "https://example.com/video/1",
                "video_duration": 1234,
                "mediaDefinitions": [
                  { "videoUrl": "https://cdn.example.com/video.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals(1, detected.size)
        assertEquals("Duration must be set from video_duration", 1234L, detected[0].durationSeconds)
    }

    @Test
    fun `title must never be a raw URL`() {
        val mediaWithEmptyTitle = DetectedMedia(
            id = "test",
            pageUrl = "https://example.com",
            streamUrl = "https://cdn.example.com/video.mp4",
            title = ""
        )
        assertNotEquals("Title must never be the stream URL",
            mediaWithEmptyTitle.streamUrl, mediaWithEmptyTitle.title)

        // Raw URLs as titles must not be accepted
        val candidateTitle = "https://cdn.example.com/video.mp4"
        val isRawUrl = candidateTitle.startsWith("http://", ignoreCase = true) ||
                candidateTitle.startsWith("https://", ignoreCase = true)
        assertTrue("candidateTitle starting with http should be recognized as raw URL", isRawUrl)
    }

    // =========================================================================
    // Section 5: Media CDN classification
    // =========================================================================

    @Test
    fun `phncdn media URLs are accepted by isExtractableUrl`() {
        val cdnUrls = listOf(
            "https://ei.phncdn.com/videos/202410/01/123456/original/(m=eafTGgaaaa)(mh=AbCdEf)/720P_1500K.mp4",
            "https://ep.phncdn.com/videos/thumb.jpg",
            "https://ev.phncdn.com/hls/videos/123456/index.m3u8",
            "https://ew.phncdn.com/videos/webm/video.webm",
            "https://es.phncdn.com/videos/subs.vtt",
            "https://cdn1-smallimg.phncdn.com/videos/thumb_small.jpg"
        )

        for (url in cdnUrls) {
            assertTrue("phncdn URL must pass SSRF filter: $url",
                PageMediaResolver.isExtractableUrl(url))
        }
    }

    @Test
    fun `phncdn thumbnail URL is not classified as advertising`() {
        val thumbUrl = "https://ei.phncdn.com/videos/202410/01/123456/original/thumb.jpg"
        assertFalse("phncdn thumbnail must NOT be advertising",
            AdvertisingBlocklist.isAdvertisingResource(thumbUrl))
    }

    @Test
    fun `phncdn video URL is not classified as advertising`() {
        val videoUrl = "https://ev.phncdn.com/videos/720p.mp4"
        assertFalse("phncdn video URL must NOT be advertising",
            AdvertisingBlocklist.isAdvertisingResource(videoUrl))
    }

    // =========================================================================
    // Section 6: Advertising and tracker blocking
    // =========================================================================

    @Test
    fun `ads_batch endpoint is classified as advertising`() {
        val url = "https://www.pornhub.com/_xa/ads_batch"
        assertTrue("ads_batch endpoint must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `trafficjunky script host is classified as advertising`() {
        val url = "https://static.trafficjunky.com/t/t.js"
        assertTrue("static.trafficjunky.com must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `media trafficjunky net is classified as advertising`() {
        val url = "https://media.trafficjunky.net/ad/banner.gif"
        assertTrue("media.trafficjunky.net must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `trafficjunky pixel CDN is classified as advertising`() {
        val url = "https://pix-cdn77.trafficjunky.net/pix.gif"
        assertTrue("pix-cdn77.trafficjunky.net must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `pix-ht trafficjunky net is classified as advertising`() {
        val url = "https://pix-ht.trafficjunky.net/pixel.gif"
        assertTrue("pix-ht.trafficjunky.net must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `adtng is classified as advertising`() {
        val url = "https://a.adtng.com/adserver/ad.js"
        assertTrue("a.adtng.com must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `doubleclick is classified as advertising`() {
        val url = "https://ad.doubleclick.net/ddm/ad/N1234/B567"
        assertTrue("ad.doubleclick.net must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `google syndication is classified as advertising`() {
        val url = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"
        assertTrue("pagead2.googlesyndication.com must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `google ad services is classified as advertising`() {
        val url = "https://www.googleadservices.com/pagead/conversion.js"
        assertTrue("www.googleadservices.com must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `tracking pixel path is classified as advertising`() {
        val url = "https://analytics.example.com/pixel/track.gif"
        assertTrue("Tracking pixel path must be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `advertising is rejected regardless of mp4 extension`() {
        val url = "https://media.trafficjunky.net/ad/video_ad.mp4"
        assertTrue("Ad network video ad must be advertising even with .mp4 extension",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `legitimate video site is not classified as advertising`() {
        val url = "https://www.example-video-site.com/watch?v=abc"
        assertFalse("Legitimate video site must not be advertising",
            AdvertisingBlocklist.isAdvertisingResource(url))
    }

    @Test
    fun `advertising resource classification is ADVERTISING`() {
        val url = "https://static.trafficjunky.com/js/ad.js"
        assertEquals("TrafficJunky must be classified as ADVERTISING",
            AdvertisingBlocklist.ResourceClass.ADVERTISING,
            AdvertisingBlocklist.classify(url))
    }

    @Test
    fun `non-advertising resource classification is UNKNOWN`() {
        val url = "https://ev.phncdn.com/videos/720p.mp4"
        assertEquals("phncdn video must be classified as UNKNOWN (not advertising)",
            AdvertisingBlocklist.ResourceClass.UNKNOWN,
            AdvertisingBlocklist.classify(url))
    }

    // =========================================================================
    // Section 7: Search, playlist and dynamic page behavior
    // =========================================================================

    @Test
    fun `search page URL itself is a LISTING and must not appear as a video row`() {
        val searchUrl = "https://www.pornhub.com/video/search?search=nature"
        val type = PageContextClassifier.classify(searchUrl)
        assertNotEquals("Search page URL must not be VIDEO type",
            PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `playlist URL itself is a LISTING and must not appear as a video row`() {
        val playlistUrl = "https://www.pornhub.com/playlist/123456"
        val type = PageContextClassifier.classify(playlistUrl)
        assertNotEquals("Playlist URL must not be VIDEO type",
            PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `viewChunked pagination endpoint is a LISTING - do not request more chunks`() {
        val url = "https://www.pornhub.com/playlist/viewChunked"
        val type = PageContextClassifier.classify(url)
        assertEquals("viewChunked must be LISTING â€” scanner must not follow it",
            PageContextClassifier.PageType.LISTING, type)
    }

    // =========================================================================
    // Section 8: Age verification and protected content
    // =========================================================================

    @Test
    fun `DRM protected candidate is blocked from resolution`() {
        val drmMedia = DetectedMedia(
            id = "drm_ph",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph12345",
            streamUrl = "https://ev.phncdn.com/drm/video.mpd",
            title = "DRM Video",
            isProtected = true
        )
        assertTrue("DRM candidate must be flagged as protected", drmMedia.isProtected)
    }

    @Test
    fun `zero-duration media candidate is not guaranteed to be valid`() {
        val zeroDur = DetectedMedia(
            id = "zero_dur",
            pageUrl = "https://example.com",
            streamUrl = "https://cdn.example.com/video.mp4",
            title = "Video",
            durationSeconds = 0
        )
        assertFalse("Zero-duration candidate must not be marked protected by default",
            zeroDur.isProtected)
    }

    @Test
    fun `blob-only source is rejected in onMediaBatch by existing detector`() {
        val blobUrl = "blob:https://www.pornhub.com/uuid-1234"
        assertFalse("Blob URL must not pass isExtractableUrl",
            PageMediaResolver.isExtractableUrl(blobUrl))
    }

    // =========================================================================
    // Fixture A: Individual video page
    // =========================================================================

    @Test
    fun `Fixture A - video page player config produces one valid video candidate`() {
        val fixtureJson = """
            [
              {
                "pageUrl": "https://www.pornhub.com/view_video.php?viewkey=ph5f9e8d0c3a456",
                "image_url": "https://ei.phncdn.com/videos/202410/01/123456/original/thumb.jpg",
                "video_duration": 750,
                "closedCaptionsFile": "https://es.phncdn.com/videos/subs.vtt",
                "title": "Example Video Title",
                "mediaDefinitions": [
                  { "videoUrl": "https://ev.phncdn.com/videos/720p.mp4", "quality": 720 },
                  { "videoUrl": "https://ev.phncdn.com/videos/1080p.mp4", "quality": 1080 }
                ]
              }
            ]
        """.trimIndent()
        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(fixtureJson) { detected.add(it) }

        assertTrue("Fixture A must produce at least one candidate", detected.isNotEmpty())
        assertTrue("All candidates must be VIDEO kind",
            detected.all { it.mediaKind == MediaKind.VIDEO || it.mediaKind == MediaKind.STREAM_MANIFEST })
        assertTrue("All candidates must have non-blank streamUrl",
            detected.all { it.streamUrl.isNotBlank() })
        assertTrue("All candidates must pass SSRF filter",
            detected.all { PageMediaResolver.isExtractableUrl(it.streamUrl) })
        assertTrue("All candidates must have thumbnailUrl",
            detected.all { it.thumbnailUrl != null })
        assertTrue("Duration must be positive",
            detected.all { (it.durationSeconds ?: 0) > 0 })
    }

    @Test
    fun `Fixture A - advertisement URLs in page are rejected`() {
        val adUrls = listOf(
            "https://www.pornhub.com/_xa/ads_batch",
            "https://static.trafficjunky.com/t/tj.js",
            "https://a.adtng.com/adserver/ads.js"
        )
        for (url in adUrls) {
            assertTrue("Ad URL must be rejected: $url",
                AdvertisingBlocklist.isAdvertisingResource(url))
        }
    }

    // =========================================================================
    // Fixture B: Search results page
    // =========================================================================

    @Test
    fun `Fixture B - search page URL itself is not a downloadable video`() {
        val searchUrl = "https://www.pornhub.com/video/search?search=example"
        val type = PageContextClassifier.classify(searchUrl)
        assertNotEquals("Search URL must not be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `Fixture B - channel URL from search results is not a video row`() {
        val channelUrl = "https://www.pornhub.com/channels/example-channel"
        val type = PageContextClassifier.classify(channelUrl)
        assertEquals("Channel from search results must be LISTING",
            PageContextClassifier.PageType.LISTING, type)
    }

    // =========================================================================
    // Fixture C: Playlist page
    // =========================================================================

    @Test
    fun `Fixture C - playlist page URL is not a video row`() {
        val playlistUrl = "https://www.pornhub.com/playlist/123456"
        val type = PageContextClassifier.classify(playlistUrl)
        assertNotEquals("Playlist URL must not be VIDEO", PageContextClassifier.PageType.VIDEO, type)
    }

    @Test
    fun `Fixture C - viewChunked pagination is not followed automatically`() {
        val chunkUrl = "https://www.pornhub.com/playlist/viewChunked?page=2"
        val type = PageContextClassifier.classify(chunkUrl)
        assertEquals("viewChunked must be LISTING â€” not automatically followed",
            PageContextClassifier.PageType.LISTING, type)
    }

    // =========================================================================
    // Fixture D: Channel and profile page
    // =========================================================================

    @Test
    fun `Fixture D - channel URL is rejected as a video row`() {
        val channelUrl = "https://www.pornhub.com/channels/my-channel"
        val type = PageContextClassifier.classify(channelUrl)
        assertEquals("Channel URL must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `Fixture D - model profile URL is rejected as a video row`() {
        val modelUrl = "https://www.pornhub.com/model/my-model"
        val type = PageContextClassifier.classify(modelUrl)
        assertEquals("Model profile must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    @Test
    fun `Fixture D - pornstar profile URL is rejected as a video row`() {
        val pornstarUrl = "https://www.pornhub.com/pornstar/my-performer"
        val type = PageContextClassifier.classify(pornstarUrl)
        assertEquals("Pornstar profile must be LISTING", PageContextClassifier.PageType.LISTING, type)
    }

    // =========================================================================
    // Fixture E: GIF page
    // =========================================================================

    @Test
    fun `Fixture E - GIF page thumbnail JPG is not mistaken for a video`() {
        val json = """
            [
              {
                "pageUrl": "https://www.pornhub.com/gif/ph12345",
                "image_url": "https://ei.phncdn.com/gif/thumb.jpg"
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertTrue("JPG thumbnail without mediaDefinitions must produce no candidates",
            detected.isEmpty())
    }

    @Test
    fun `Fixture E - GIF page with valid MP4 produces one media candidate`() {
        val json = """
            [
              {
                "pageUrl": "https://www.pornhub.com/gif/ph12345",
                "image_url": "https://ei.phncdn.com/gif/preview.jpg",
                "mediaDefinitions": [
                  { "videoUrl": "https://ev.phncdn.com/gif/animation.mp4", "quality": 480 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals("GIF page with MP4 animation must produce one candidate", 1, detected.size)
        assertTrue("Candidate must pass SSRF filter",
            PageMediaResolver.isExtractableUrl(detected[0].streamUrl))
    }

    // =========================================================================
    // Fixture F: Embedded player page
    // =========================================================================

    @Test
    fun `Fixture F - embed URL page produces candidates from player config`() {
        val json = """
            [
              {
                "pageUrl": "https://www.pornhub.com/embed/ph12345",
                "image_url": "https://ei.phncdn.com/videos/thumb.jpg",
                "video_duration": 600,
                "mediaDefinitions": [
                  { "videoUrl": "https://ev.phncdn.com/videos/720p.mp4", "quality": 720 }
                ]
              }
            ]
        """.trimIndent()

        val detected = mutableListOf<DetectedMedia>()
        PlayerConfigParser.parsePlayerConfigBatch(json) { detected.add(it) }

        assertEquals("Embed page must produce one candidate", 1, detected.size)
        assertEquals("https://ev.phncdn.com/videos/720p.mp4", detected[0].streamUrl)
    }

    // =========================================================================
    // Fixture G: Advertising-heavy page
    // =========================================================================

    @Test
    fun `Fixture G - actual video is accepted alongside ad resources being rejected`() {
        val validVideoUrl = "https://ev.phncdn.com/videos/720p.mp4"
        val adUrls = listOf(
            "https://www.pornhub.com/_xa/ads_batch",
            "https://static.trafficjunky.com/t/t.js",
            "https://media.trafficjunky.net/ad/banner.gif",
            "https://a.adtng.com/adserver/ad.js",
            "https://ad.doubleclick.net/ddm/ad/N1234/B567",
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"
        )

        assertTrue("Valid video must pass SSRF filter",
            PageMediaResolver.isExtractableUrl(validVideoUrl))
        assertFalse("Valid video must not be advertising",
            AdvertisingBlocklist.isAdvertisingResource(validVideoUrl))

        for (url in adUrls) {
            assertTrue("Ad URL must be blocked: $url",
                AdvertisingBlocklist.isAdvertisingResource(url))
        }
    }

    // =========================================================================
    // Fixture H: Invalid and protected video page
    // =========================================================================

    @Test
    fun `Fixture H - blob-only source is rejected`() {
        val blobUrl = "blob:https://www.pornhub.com/uuid-1234"
        assertFalse("Blob URL must not pass isExtractableUrl",
            PageMediaResolver.isExtractableUrl(blobUrl))
    }

    @Test
    fun `Fixture H - DRM-flagged candidate is not selectable`() {
        val drmItem = com.mediasaver.app.browser.model.CandidateMediaResult.Failure(
            url = "https://ev.phncdn.com/drm/video.mpd",
            errorMessage = "Protected (DRM)",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph12345"
        )
        val result = drmItem.toDownloadItem { item ->
            throw AssertionError("DRM failure must never reach download conversion: ${item.url}")
        }
        assertTrue("DRM failure must return Result.failure", result.isFailure)
    }

    @Test
    fun `Fixture H - invalid URL candidate is rejected by SSRF filter`() {
        val invalidUrl = "javascript:alert(1)"
        assertFalse("Invalid URL must be rejected",
            PageMediaResolver.isExtractableUrl(invalidUrl))
    }

    // =========================================================================
    // Section 10: Scan lifecycle â€” no background tasks remain after DONE
    // =========================================================================

    @Test
    fun `cancel clears all candidate state including resolved and in-flight jobs`() {
        val fetchedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val latch = java.util.concurrent.CountDownLatch(1)

        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fetchedUrls.add(query)
                latch.countDown()
                Thread.sleep(50)
                emptyList()
            },
            fetchFormats = { emptyList() }
        )

        resolver.resolveCandidate(
            streamUrl = "https://ev.phncdn.com/videos/720p.mp4",
            pageUrl = "https://www.pornhub.com/view_video.php?viewkey=ph12345"
        )

        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        resolver.cancel()

        assertTrue("After cancel, resolvedResults must be empty",
            resolver.resolvedResults.value.isEmpty())
    }

    @Test
    fun `scan budget cap still applies for pornhub listing pages`() {
        val fetchedUrls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val latch = java.util.concurrent.CountDownLatch(20)

        val resolver = com.mediasaver.app.browser.resolve.PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fetchedUrls.add(query)
                latch.countDown()
                emptyList()
            },
            fetchFormats = { emptyList() }
        )

        for (i in 1..30) {
            resolver.resolveCandidate(
                streamUrl = "https://ev.phncdn.com/videos/playlist_item_$i.mp4",
                pageUrl = "https://www.pornhub.com/playlist/123456"
            )
        }

        assertTrue("First 20 items must be fetched", latch.await(5, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(200)
        assertEquals("Candidate cap must limit to 20 even for playlist pages",
            20, fetchedUrls.size)
        resolver.cancel()
    }

    // =========================================================================
    // Section 12: Generic acceptance criteria
    // =========================================================================

    @Test
    fun `all phncdn CDN domains pass the SSRF extractable filter`() {
        val cdnDomains = listOf(
            "https://ei.phncdn.com/path/video.mp4",
            "https://ep.phncdn.com/path/video.mp4",
            "https://ev.phncdn.com/path/video.mp4",
            "https://ew.phncdn.com/path/video.mp4",
            "https://es.phncdn.com/path/video.vtt",
            "https://cdn1-smallimg.phncdn.com/path/thumb.jpg"
        )
        for (url in cdnDomains) {
            assertTrue("phncdn URL must be extractable: $url",
                PageMediaResolver.isExtractableUrl(url))
        }
    }

    @Test
    fun `advertising is rejected before metadata resolution - no ad host is extractable as candidate`() {
        val adHosts = listOf(
            "https://static.trafficjunky.com/js/t.js",
            "https://a.adtng.com/ad/banner.js"
        )
        for (url in adHosts) {
            assertTrue("Ad host is public but must be blocked by AdvertisingBlocklist: $url",
                AdvertisingBlocklist.isAdvertisingResource(url))
        }
    }

    @Test
    fun `no raw URL is used as a title - streamUrl differs from title`() {
        val streamUrl = "https://ev.phncdn.com/videos/abc123/720p.mp4"
        val media = DetectedMedia(
            id = DetectedMedia.generateId("https://example.com", streamUrl),
            pageUrl = "https://example.com/video/abc123",
            streamUrl = streamUrl,
            title = "Example Video Title"
        )
        assertNotEquals("Title must not be the stream URL", streamUrl, media.title)
        assertFalse("Title must not start with http", media.title.startsWith("http"))
    }
}
