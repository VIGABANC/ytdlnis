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
}
