package com.deniscerri.ytdl.browser

import com.deniscerri.ytdl.browser.detection.ManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestParserTest {

    @Test
    fun `test HLS manifest parsing with multi-bitrate streams`() {
        val hlsContent = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=1280x720
            http://example.com/720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2560000,RESOLUTION=1920x1080
            http://example.com/1080p.m3u8
        """.trimIndent()

        val res = ManifestParser.parseHlsManifest(hlsContent, "http://example.com/master.m3u8")
        assertTrue(res.isManifest)
        assertFalse(res.isProtected)
        assertEquals(2, res.variants.size)
        assertEquals("1280x720", res.variants[0].resolution)
        assertEquals("1920x1080", res.variants[1].resolution)
        assertEquals("http://example.com/720p.m3u8", res.variants[0].url)
    }

    @Test
    fun `test HLS DRM detection`() {
        val drmHls = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,KEYFORMAT="com.widevine",URI="skd://drm"
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=1280x720
            stream.m3u8
        """.trimIndent()

        val res = ManifestParser.parseHlsManifest(drmHls, "https://example.com/master.m3u8")
        assertTrue(res.isManifest)
        assertTrue(res.isProtected)
        assertEquals(1, res.variants.size)
        assertEquals("https://example.com/stream.m3u8", res.variants[0].url)
    }

    @Test
    fun `test DASH DRM detection`() {
        val dashXml = """
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011">
                <Period>
                    <AdaptationSet>
                        <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                        <Representation id="v1" width="1920" height="1080" bandwidth="4000000"/>
                    </AdaptationSet>
                </Period>
            </MPD>
        """.trimIndent()

        val res = ManifestParser.parseDashManifest(dashXml, "https://example.com/manifest.mpd")
        assertTrue(res.isManifest)
        assertTrue(res.isProtected)
        assertEquals(1, res.variants.size)
        assertEquals("1920x1080", res.variants[0].resolution)
    }
}

