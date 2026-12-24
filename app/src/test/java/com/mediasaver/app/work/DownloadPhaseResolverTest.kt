package com.mediasaver.app.work

import com.mediasaver.app.work.DownloadPhaseResolver.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for mapping real yt-dlp/worker output lines to download phases.
 * Phases must come from engine events, never from timers.
 */
class DownloadPhaseResolverTest {

    @Test
    fun `merger lines map to MERGING`() {
        assertEquals(Phase.MERGING, DownloadPhaseResolver.phaseFromOutputLine("[Merger] Merging formats into \"video.mp4\""))
        assertEquals(Phase.MERGING, DownloadPhaseResolver.phaseFromOutputLine("[FFmpegMerger] Merging formats into \"out.mkv\""))
        assertEquals(Phase.MERGING, DownloadPhaseResolver.phaseFromOutputLine("Merging formats into \"x.mp4\""))
    }

    @Test
    fun `convertor and extract lines map to CONVERTING`() {
        assertEquals(Phase.CONVERTING, DownloadPhaseResolver.phaseFromOutputLine("[VideoConvertor] Converting video"))
        assertEquals(Phase.CONVERTING, DownloadPhaseResolver.phaseFromOutputLine("[AudioConvertor] Converting audio"))
        assertEquals(Phase.CONVERTING, DownloadPhaseResolver.phaseFromOutputLine("[FFmpegExtractAudio] Destination: out.mp3"))
        assertEquals(Phase.CONVERTING, DownloadPhaseResolver.phaseFromOutputLine("[ExtractAudio] Destination: out.mp3"))
    }

    @Test
    fun `post-processing lines map to SAVING`() {
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("[Metadata] Adding metadata to \"x.mp4\""))
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("[EmbedSubtitle] Adding subtitles to \"x.mp4\""))
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("[ThumbnailsConvertor] Converting thumbnail \"x.jpg\""))
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("[MoveFiles] Moving file \"a\" to \"b\""))
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("Moving file to /storage/emulated/0/Download"))
        assertEquals(Phase.SAVING, DownloadPhaseResolver.phaseFromOutputLine("Scanning Files"))
    }

    @Test
    fun `download delay maps to WAITING`() {
        assertEquals(Phase.WAITING, DownloadPhaseResolver.phaseFromOutputLine("Waiting download delay (5.00 seconds)…"))
    }

    @Test
    fun `download progress lines map to DOWNLOADING`() {
        assertEquals(Phase.DOWNLOADING, DownloadPhaseResolver.phaseFromOutputLine("[download]  45.2% of ~ 10.00MiB at  1.00MiB/s ETA 00:05"))
        assertEquals(Phase.DOWNLOADING, DownloadPhaseResolver.phaseFromOutputLine("[download]   3.4% of ~   1.00GiB at  Unknown B/s ETA Unknown"))
        assertEquals(Phase.DOWNLOADING, DownloadPhaseResolver.phaseFromOutputLine("fragment 12 of 40"))
    }

    @Test
    fun `noise lines return null so previous phase is kept`() {
        assertNull(DownloadPhaseResolver.phaseFromOutputLine(null))
        assertNull(DownloadPhaseResolver.phaseFromOutputLine(""))
        assertNull(DownloadPhaseResolver.phaseFromOutputLine("   "))
        assertNull(DownloadPhaseResolver.phaseFromOutputLine("[youtube] abc123: Downloading webpage"))
        assertNull(DownloadPhaseResolver.phaseFromOutputLine("Some random log line"))
    }

    @Test
    fun `post-process phases win over generic download text`() {
        // A merger line must not be classified as DOWNLOADING even though it is post-download.
        val merger = DownloadPhaseResolver.phaseFromOutputLine("[Merger] Merging formats into \"v.mp4\"")
        assertEquals(Phase.MERGING, merger)
    }

    @Test
    fun `status mapping covers non-active states`() {
        assertEquals(Phase.RESOLVING, DownloadPhaseResolver.phaseFromStatus("Processing"))
        assertEquals(Phase.WAITING, DownloadPhaseResolver.phaseFromStatus("Queued"))
        assertEquals(Phase.WAITING, DownloadPhaseResolver.phaseFromStatus("Scheduled"))
        assertEquals(Phase.WAITING, DownloadPhaseResolver.phaseFromStatus("QueuedPaused"))
        // Active is refined by output lines, not the status name.
        assertNull(DownloadPhaseResolver.phaseFromStatus("Active"))
        assertNull(DownloadPhaseResolver.phaseFromStatus("Error"))
        assertNull(DownloadPhaseResolver.phaseFromStatus("Cancelled"))
        assertNull(DownloadPhaseResolver.phaseFromStatus("Saved"))
        assertNull(DownloadPhaseResolver.phaseFromStatus(null))
    }
}
