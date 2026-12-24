package com.mediasaver.app.browser

import com.mediasaver.app.browser.model.MediaMetadataRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaMetadataRulesTest {
    @Test
    fun `rejects duration views dates and play labels as titles`() {
        listOf("12:34", "1.2M views", "2 days ago", "2026-12-24", "Play", "A title · 12:34 · 2K views").forEach {
            assertNull(it, MediaMetadataRules.cleanTitle(it))
        }
    }

    @Test
    fun `normalizes valid title and skips icon thumbnails`() {
        assertEquals("A real title", MediaMetadataRules.cleanTitle("  A   real title  "))
        assertNull(MediaMetadataRules.validThumbnail("https://cdn.test/avatar/channel.jpg"))
        assertEquals("https://cdn.test/thumb.jpg", MediaMetadataRules.validThumbnail("https://cdn.test/thumb.jpg"))
    }

    @Test
    fun `resolved title replaces generated site and number placeholder`() {
        assertEquals(
            "A real video title",
            MediaMetadataRules.resolvedTitle("m.youtube.com 6", "A real video title", "m.youtube.com")
        )
    }
}
