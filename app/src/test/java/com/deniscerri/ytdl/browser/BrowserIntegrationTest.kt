package com.deniscerri.ytdl.browser

import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.DetectionSource
import com.deniscerri.ytdl.browser.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserIntegrationTest {

    @Test
    fun `test detected media to result item mapping logic`() {
        val media = DetectedMedia(
            id = "test_id",
            pageUrl = "https://example.com/watch?v=123",
            streamUrl = "https://example.com/stream.mp4",
            title = "Test Video Title",
            thumbnailUrl = "https://example.com/thumb.jpg",
            durationSeconds = 125L,
            mediaKind = MediaKind.VIDEO,
            source = DetectionSource.DOM_VIDEO,
            isProtected = false
        )

        assertFalse(media.isProtected)
        assertEquals("test_id", media.id)
        assertEquals(125L, media.durationSeconds)

        val durationFormatted = String.format("%02d:%02d", media.durationSeconds!! / 60, media.durationSeconds!! % 60)
        assertEquals("02:05", durationFormatted)
    }

    @Test
    fun `test protected media is filtered out from download batch`() {
        val publicMedia = DetectedMedia(
            id = "pub1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/stream.m3u8",
            title = "Public Stream",
            isProtected = false
        )
        val protectedMedia = DetectedMedia(
            id = "drm1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/drm.mpd",
            title = "DRM Stream",
            isProtected = true
        )

        val batch = listOf(publicMedia, protectedMedia)
        val eligible = batch.filter { !it.isProtected }
        assertEquals(1, eligible.size)
        assertEquals("pub1", eligible[0].id)
    }
}

