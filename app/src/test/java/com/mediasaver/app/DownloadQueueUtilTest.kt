package com.mediasaver.app

import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.enums.MetadataTag
import com.mediasaver.app.database.models.AudioPreferences
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.VideoPreferences
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.util.DownloadQueueUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for DownloadQueueUtil and DownloadViewModel queue/duplicate models.
 */
class DownloadQueueUtilTest {

    private fun sampleItem(
        id: Long = 1L,
        url: String = "https://example.com/watch?v=123",
        status: String = DownloadRepository.Status.Queued.toString(),
        queueOrder: Int = 1
    ): DownloadItem {
        val format = Format(
            format_id = "22",
            container = "mp4",
            vcodec = "avc1",
            acodec = "mp4a",
            encoding = "",
            filesize = 1024L,
            format_note = "720p",
            fps = "30",
            asr = "44100",
            url = url,
            lang = "en",
            tbr = "1000"
        )
        return DownloadItem(
            id = id,
            url = url,
            title = "Sample Video",
            author = "Author",
            thumb = "",
            duration = "1:00",
            type = DownloadType.video,
            format = format,
            container = "Default",
            downloadSections = "",
            allFormats = mutableListOf(format),
            downloadPath = "/sdcard/Download",
            website = "example.com",
            downloadSize = "1 MB",
            playlistTitle = "",
            audioPreferences = AudioPreferences(),
            videoPreferences = VideoPreferences(),
            extraCommands = "",
            customFileNameTemplate = "",
            SaveThumb = false,
            status = status,
            downloadStartTime = 0L,
            logID = null,
            queueOrder = queueOrder
        )
    }

    @Test
    fun `queue result preserves queued items, duplicates, and message`() {
        val queued = listOf(sampleItem(id = 10L, queueOrder = 5))
        val duplicates = listOf(DownloadViewModel.AlreadyExistsIDs(downloadItemID = 11L, historyItemID = 99L))
        val queueResult = DownloadQueueUtil.Result(
            queued = queued,
            duplicates = duplicates,
            message = "1 queued, 1 duplicate"
        )

        val vmResult = DownloadViewModel.QueueDownloadsResult(
            message = queueResult.message,
            duplicateDownloadIDs = queueResult.duplicates
        )

        assertEquals(1, queueResult.queued.size)
        assertEquals(10L, queueResult.queued.first().id)
        assertEquals(5, queueResult.queued.first().queueOrder)
        assertEquals("1 queued, 1 duplicate", vmResult.message)
        assertEquals(1, vmResult.duplicateDownloadIDs.size)
        assertEquals(99L, vmResult.duplicateDownloadIDs.first().historyItemID)
    }

    @Test
    fun `config duplicate normalization ignores path and trim differences`() {
        val cmd1 = """-P "/sdcard/A" --trim-filenames "50" -f best https://example.com/v"""
        val cmd2 = """-P "/sdcard/B" --trim-filenames "100" -f best https://example.com/v"""
        val regex = "(-P \"(.*?)\")|(--trim-filenames \"(.*?)\")".toRegex()

        val norm1 = MetadataTag.normalizeForComparison(cmd1).replace(regex, "")
        val norm2 = MetadataTag.normalizeForComparison(cmd2).replace(regex, "")

        assertEquals(norm1, norm2)
    }

    @Test
    fun `download repository status values cover queue lifecycle`() {
        val statuses = DownloadRepository.Status.entries.map { it.toString() }
        assertTrue(statuses.contains("Queued"))
        assertTrue(statuses.contains("Active"))
        assertTrue(statuses.contains("Paused"))
        assertTrue(statuses.contains("QueuedPaused"))
        assertTrue(statuses.contains("Duplicate"))
        assertTrue(statuses.contains("Cancelled"))
        assertTrue(statuses.contains("Error"))
        assertNotEquals(
            DownloadViewModel.PausedAllDownloadsState.PAUSE,
            DownloadViewModel.PausedAllDownloadsState.RESUME
        )
    }
}
