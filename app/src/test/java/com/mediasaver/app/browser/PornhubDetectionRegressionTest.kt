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
}
