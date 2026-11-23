package com.mediasaver.app.browser.download

import android.content.Context
import androidx.preference.PreferenceManager
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.util.DownloadQueueUtil
import com.mediasaver.app.util.Extensions.isYoutubeURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

class BrowserBatchEnqueuer(
    private val context: Context,
    private val downloadViewModel: DownloadViewModel
) {
    private val db = DBManager.getInstance(context)
    private val resultDao = db.resultDao
    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)

    suspend fun enqueueMedia(
        items: List<DetectedMedia>,
        audioOnly: Boolean = false,
        downloadNow: Boolean = true
    ): List<Long> = withContext(Dispatchers.IO) {
        val eligible = items.filter { !it.isProtected }
        if (eligible.isEmpty()) return@withContext emptyList()

        val resultItems = eligible.map { media ->
            val domain = try {
                URI(media.pageUrl).host ?: "Web"
            } catch (e: Exception) {
                "Web"
            }
            // For yt-dlp extracted items, streamUrl is the webpage URL (e.g., youtube.com/watch?v=...)
            // The download worker will use yt-dlp to extract streams from that URL
            val isYtDlpSource = media.source == DetectionSource.YT_DLP
            ResultItem(
                id = 0L,
                url = media.streamUrl,
                title = media.title.ifBlank { "Media Download" },
                author = if (isYtDlpSource) domain else "",
                duration = if (media.durationSeconds != null) formatDuration(media.durationSeconds) else "",
                thumb = media.thumbnailUrl ?: "",
                website = if (isYtDlpSource) domain else "",
                playlistTitle = "",
                formats = emptyList(),
                urls = "",
                chapters = null,
                playlistURL = "",
                playlistIndex = null,
                creationTime = System.currentTimeMillis() / 1000,
                availableSubtitles = emptyList()
            )
        }

        val insertedIds = resultDao.insertMultiple(resultItems)
        downloadViewModel.turnResultItemsToProcessingDownloads(insertedIds, downloadNow = downloadNow)
        insertedIds
    }

    private fun formatDuration(seconds: Long): String {
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format("%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun getConcurrentDownloadsPreference(): Int {
        return preferences.getInt("concurrent_downloads", 1)
    }

    fun setConcurrentDownloadsPreference(count: Int) {
        val safeCount = count.coerceIn(1, 10)
        preferences.edit().putInt("concurrent_downloads", safeCount).apply()
    }
}

