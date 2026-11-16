package com.deniscerri.ytdl.browser

import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.MediaKind
import com.deniscerri.ytdl.browser.model.SelectionFilters
import com.deniscerri.ytdl.browser.model.SelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserFoundationTest {

    @Test
    fun `test url normalization removes query params and normalizes host`() {
        val raw = "HTTPS://Example.COM/video/stream.m3u8?token=12345&sig=abc"
        val normalized = DetectedMedia.normalizeUrl(raw)
        assertEquals("https://example.com/video/stream.m3u8", normalized)
    }

    @Test
    fun `test canonical id generation is stable`() {
        val page = "https://example.com/watch"
        val stream = "https://example.com/stream.mp4?auth=xyz"
        val id1 = DetectedMedia.generateId(page, stream)
        val id2 = DetectedMedia.generateId(page, stream)
        assertEquals(id1, id2)
    }

    @Test
    fun `test selection state operations and filter`() {
        val media1 = DetectedMedia(
            id = "id1",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/video.mp4",
            title = "Test Video 1",
            mediaKind = MediaKind.VIDEO,
            isProtected = false
        )
        val media2 = DetectedMedia(
            id = "id2",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/audio.mp3",
            title = "Test Audio",
            mediaKind = MediaKind.AUDIO,
            isProtected = false
        )
        val protectedMedia = DetectedMedia(
            id = "id3",
            pageUrl = "https://example.com",
            streamUrl = "https://example.com/drm.mpd",
            title = "DRM Content",
            mediaKind = MediaKind.VIDEO,
            isProtected = true
        )
        val items = listOf(media1, media2, protectedMedia)

        var state = SelectionState()
        assertEquals(0, state.selectedIds.size)

        // Select all under ALL filter (protected must be excluded)
        state = state.selectAll(items)
        assertEquals(2, state.selectedIds.size)
        assertTrue(state.isSelected("id1"))
        assertTrue(state.isSelected("id2"))
        assertFalse(state.isSelected("id3"))

        // Invert selection
        state = state.invert(items)
        assertEquals(0, state.selectedIds.size)

        // Toggle single item
        state = state.toggle("id1")
        assertTrue(state.isSelected("id1"))
        assertFalse(state.isSelected("id2"))

        // Test filtering by kind
        val audioFilterState = state.copy(filters = SelectionFilters(mediaKind = MediaKind.AUDIO))
        val audioItems = audioFilterState.filterItems(items)
        assertEquals(1, audioItems.size)
        assertEquals("id2", audioItems[0].id)
    }
}

