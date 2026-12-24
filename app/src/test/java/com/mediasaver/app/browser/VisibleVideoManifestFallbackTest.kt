package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.VisibleVideoManifestFallback
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibleVideoManifestFallbackTest {
    @Test
    fun `only one currently visible unlinked video accepts a manifest`() {
        val policy = VisibleVideoManifestFallback()
        policy.updateVisibleVideos(1)
        assertTrue(policy.match("https://cdn.example/video.m3u8?token=x"))
        assertTrue(policy.match("https://cdn.example/video.mpd"))
    }

    @Test
    fun `linked offscreen absent or multiple videos reject network media`() {
        val policy = VisibleVideoManifestFallback()
        assertFalse(policy.match("https://cdn.example/video.m3u8"))
        policy.updateVisibleVideos(2)
        assertFalse(policy.match("https://cdn.example/video.m3u8"))
        policy.updateVisibleVideos(1)
        assertFalse(policy.match("https://cdn.example/video.mp4"))
    }
}
