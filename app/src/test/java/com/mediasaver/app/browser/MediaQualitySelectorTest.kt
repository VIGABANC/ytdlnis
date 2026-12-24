package com.mediasaver.app.browser

import com.mediasaver.app.browser.ui.MediaQualitySelector
import com.mediasaver.app.database.models.Format
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaQualitySelectorTest {
    @Test
    fun `chooses the closest lower video format when target is absent`() {
        val formats = listOf(video("360", 360), video("480", 480), video("1080", 1080))
        assertEquals("480", MediaQualitySelector.bestVideo(formats, 720)?.format_id)
    }

    @Test
    fun `uses an available format when every format exceeds target`() {
        val formats = listOf(video("1080", 1080), video("1440", 1440))
        assertEquals("1080", MediaQualitySelector.bestVideo(formats, 720)?.format_id)
    }

    private fun video(id: String, height: Int) = Format(
        format_id = id,
        vcodec = "avc1",
        _height = height.toString()
    )
}
