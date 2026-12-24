package com.mediasaver.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for the Download button configuration summary.
 */
class DownloadSummaryFormatterTest {

    @Test
    fun `video summary includes resolution fps codec and container`() {
        val summary = DownloadSummaryFormatter.summarize(
            type = "video",
            formatNote = "1080p",
            height = 1080,
            fps = "30",
            vcodec = "avc1.640028",
            acodec = "mp4a.40.2",
            container = "mp4",
            bitrate = "2500"
        )
        assertEquals("1080p 30fps H.264 MP4", summary)
    }

    @Test
    fun `resolution falls back to format note when height missing`() {
        val summary = DownloadSummaryFormatter.summarize(
            type = "video", formatNote = "720p60", height = null,
            fps = null, vcodec = "vp9", acodec = null,
            container = "webm", bitrate = null
        )
        assertEquals("720p VP9 WEBM", summary)
    }

    @Test
    fun `audio summary prefers codec and bitrate`() {
        val summary = DownloadSummaryFormatter.summarize(
            type = "audio",
            formatNote = "audio only",
            height = null,
            fps = null,
            vcodec = "none",
            acodec = "mp4a.40.2",
            container = "m4a",
            bitrate = "128"
        )
        assertEquals("AAC 128kbps", summary)
    }

    @Test
    fun `audio mp3 container produces MP3 label`() {
        val summary = DownloadSummaryFormatter.summarize(
            type = "audio", formatNote = null, height = null, fps = null,
            vcodec = "none", acodec = "none", container = "mp3", bitrate = "320"
        )
        assertEquals("MP3 320kbps", summary)
    }

    @Test
    fun `empty when nothing known`() {
        assertEquals("", DownloadSummaryFormatter.summarize(
            type = "video", formatNote = null, height = null, fps = null,
            vcodec = "none", acodec = "none", container = "", bitrate = null
        ))
        assertEquals("", DownloadSummaryFormatter.summarize(
            type = null, formatNote = null, height = null, fps = null,
            vcodec = null, acodec = null, container = null, bitrate = null
        ))
    }

    @Test
    fun `hevc and av1 codec labels`() {
        assertEquals("2160p HEVC MP4", DownloadSummaryFormatter.summarize(
            type = "video", formatNote = null, height = 2160, fps = null,
            vcodec = "hev1.1.6.L120.90", acodec = "mp4a", container = "mp4", bitrate = null
        ))
        assertEquals("AV1 MP4", DownloadSummaryFormatter.summarize(
            type = "video", formatNote = null, height = null, fps = null,
            vcodec = "av01.0.08M.08", acodec = null, container = "mp4", bitrate = null
        ))
    }

    @Test
    fun `fps zero or invalid is omitted`() {
        assertEquals("1080p MP4", DownloadSummaryFormatter.summarize(
            type = "video", formatNote = null, height = 1080, fps = "0",
            vcodec = "none", acodec = null, container = "mp4", bitrate = null
        ))
        assertEquals("720p WEBM", DownloadSummaryFormatter.summarize(
            type = "video", formatNote = null, height = 720, fps = "abc",
            vcodec = "none", acodec = null, container = "webm", bitrate = null
        ))
    }
}
