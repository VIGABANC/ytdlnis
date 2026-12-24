package com.mediasaver.app.ui.downloads

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.mediasaver.app.R
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.HistoryItem
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.browser.model.MediaMetadataRules
import com.mediasaver.app.browser.ui.BrowserThumbnailLoader
import com.mediasaver.app.util.FileUtil

/**
 * Snaptube-style unified download manager list item.
 */
sealed class UnifiedDownloadListItem {
    data class ActiveHeader(val count: Int, val isAllPaused: Boolean) : UnifiedDownloadListItem()
    data class ActiveItem(val item: DownloadItem) : UnifiedDownloadListItem()
    data class CompletedHeader(val count: Int) : UnifiedDownloadListItem()
    data class CompletedItem(val item: HistoryItem) : UnifiedDownloadListItem()
    data class FailedHeader(val count: Int) : UnifiedDownloadListItem()
    data class FailedItem(val item: DownloadItem) : UnifiedDownloadListItem()
    object EmptyState : UnifiedDownloadListItem()
}

/**
 * Unified single-page adapter displaying active, queued, and completed downloads
 * on a single scrollable screen with 1-tap Play/Pause controls.
 */
class UnifiedDownloadAdapter(
    private val onPlayPauseClick: (DownloadItem) -> Unit,
    private val onCancelClick: (DownloadItem) -> Unit,
    private val onCompletedItemClick: (HistoryItem) -> Unit,
    private val onCompletedMoreClick: (HistoryItem, View) -> Unit,
    private val onHistoryClearClick: () -> Unit,
    private val onFailedRetry: (DownloadItem) -> Unit
) : ListAdapter<UnifiedDownloadListItem, RecyclerView.ViewHolder>(DIFF_CALLBACK) {

    companion object {
        const val VIEW_TYPE_HEADER_ACTIVE = 0
        const val VIEW_TYPE_ITEM_ACTIVE = 1
        const val VIEW_TYPE_HEADER_COMPLETED = 2
        const val VIEW_TYPE_ITEM_COMPLETED = 3
        const val VIEW_TYPE_EMPTY = 4
        const val VIEW_TYPE_HEADER_FAILED = 5
        const val VIEW_TYPE_ITEM_FAILED = 6

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<UnifiedDownloadListItem>() {
            override fun areItemsTheSame(
                oldItem: UnifiedDownloadListItem,
                newItem: UnifiedDownloadListItem
            ): Boolean {
                return when {
                    oldItem is UnifiedDownloadListItem.ActiveHeader && newItem is UnifiedDownloadListItem.ActiveHeader -> true
                    oldItem is UnifiedDownloadListItem.ActiveItem && newItem is UnifiedDownloadListItem.ActiveItem ->
                        oldItem.item.id == newItem.item.id
                    oldItem is UnifiedDownloadListItem.CompletedHeader && newItem is UnifiedDownloadListItem.CompletedHeader -> true
                    oldItem is UnifiedDownloadListItem.CompletedItem && newItem is UnifiedDownloadListItem.CompletedItem ->
                        oldItem.item.id == newItem.item.id
                    oldItem is UnifiedDownloadListItem.FailedHeader && newItem is UnifiedDownloadListItem.FailedHeader -> true
                    oldItem is UnifiedDownloadListItem.FailedItem && newItem is UnifiedDownloadListItem.FailedItem ->
                        oldItem.item.id == newItem.item.id
                    oldItem is UnifiedDownloadListItem.EmptyState && newItem is UnifiedDownloadListItem.EmptyState -> true
                    else -> false
                }
            }

            override fun areContentsTheSame(
                oldItem: UnifiedDownloadListItem,
                newItem: UnifiedDownloadListItem
            ): Boolean {
                return oldItem == newItem
            }
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position)) {
            is UnifiedDownloadListItem.ActiveHeader -> VIEW_TYPE_HEADER_ACTIVE
            is UnifiedDownloadListItem.ActiveItem -> VIEW_TYPE_ITEM_ACTIVE
            is UnifiedDownloadListItem.CompletedHeader -> VIEW_TYPE_HEADER_COMPLETED
            is UnifiedDownloadListItem.CompletedItem -> VIEW_TYPE_ITEM_COMPLETED
            is UnifiedDownloadListItem.FailedHeader -> VIEW_TYPE_HEADER_FAILED
            is UnifiedDownloadListItem.FailedItem -> VIEW_TYPE_ITEM_FAILED
            is UnifiedDownloadListItem.EmptyState -> VIEW_TYPE_EMPTY
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_HEADER_ACTIVE, VIEW_TYPE_HEADER_COMPLETED -> {
                val view = inflater.inflate(R.layout.item_unified_download_header, parent, false)
                HeaderViewHolder(view)
            }
            VIEW_TYPE_ITEM_ACTIVE -> {
                val view = inflater.inflate(R.layout.item_unified_download_active, parent, false)
                ActiveItemViewHolder(view)
            }
            VIEW_TYPE_ITEM_COMPLETED -> {
                val view = inflater.inflate(R.layout.item_unified_download_completed, parent, false)
                CompletedItemViewHolder(view)
            }
            VIEW_TYPE_HEADER_FAILED -> {
                val view = inflater.inflate(R.layout.item_unified_download_header, parent, false)
                HeaderViewHolder(view)
            }
            VIEW_TYPE_ITEM_FAILED -> {
                val view = inflater.inflate(R.layout.item_unified_download_failed, parent, false)
                FailedItemViewHolder(view)
            }
            else -> {
                val view = inflater.inflate(R.layout.item_unified_download_empty, parent, false)
                EmptyViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is UnifiedDownloadListItem.ActiveHeader -> (holder as HeaderViewHolder).bindActive(item)
            is UnifiedDownloadListItem.ActiveItem -> (holder as ActiveItemViewHolder).bind(item.item)
            is UnifiedDownloadListItem.CompletedHeader -> (holder as HeaderViewHolder).bindCompleted(item)
            is UnifiedDownloadListItem.CompletedItem -> (holder as CompletedItemViewHolder).bind(item.item)
            is UnifiedDownloadListItem.FailedHeader -> (holder as HeaderViewHolder).bindFailed(item)
            is UnifiedDownloadListItem.FailedItem -> (holder as FailedItemViewHolder).bind(item.item)
            is UnifiedDownloadListItem.EmptyState -> {}
        }
    }

    inner class HeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tvSectionTitle)
        private val layoutCompletedActions: View = itemView.findViewById(R.id.layoutCompletedActions)
        private val btnHistoryClear: View = itemView.findViewById(R.id.btnHistoryClear)

        fun bindActive(header: UnifiedDownloadListItem.ActiveHeader) {
            val context = itemView.context
            val titlePrefix = context.getString(R.string.section_downloading)
            tvTitle.text = "$titlePrefix (${header.count})"

            layoutCompletedActions.visibility = View.GONE
        }

        fun bindCompleted(header: UnifiedDownloadListItem.CompletedHeader) {
            val context = itemView.context
            tvTitle.text = context.getString(R.string.section_downloaded)

            layoutCompletedActions.visibility = View.VISIBLE

            btnHistoryClear.setOnClickListener { onHistoryClearClick() }
        }

        fun bindFailed(header: UnifiedDownloadListItem.FailedHeader) {
            tvTitle.text = "${itemView.context.getString(R.string.errored)} (${header.count})"
            layoutCompletedActions.visibility = View.GONE
        }
    }

    inner class ActiveItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivThumbnail: ImageView = itemView.findViewById(R.id.ivThumbnail)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvSubtitle: TextView = itemView.findViewById(R.id.tvSubtitle)
        private val progressBar: LinearProgressIndicator = itemView.findViewById(R.id.progressBar)
        private val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        private val tvProgress: TextView = itemView.findViewById(R.id.tvProgress)
        private val btnPlayPause: MaterialButton = itemView.findViewById(R.id.btnPlayPause)
        private val btnCancel: ImageView = itemView.findViewById(R.id.btnCancel)

        fun bind(downloadItem: DownloadItem) {
            val context = itemView.context
            tvTitle.text = downloadItem.title.ifBlank { downloadItem.url }
            val site = downloadItem.website.ifBlank {
                runCatching { java.net.URI(downloadItem.url).host.orEmpty() }.getOrDefault("")
            }
            val quality = downloadItem.format.format_note.ifBlank {
                downloadItem.format.height?.takeIf { it > 0 }?.let { "${it}p" }
                    ?: downloadItem.format.container.uppercase().takeIf(String::isNotBlank).orEmpty()
            }
            tvSubtitle.text = listOf(site, quality).filter(String::isNotBlank).joinToString(" · ")
            val progressPercent = if (downloadItem.totalBytes > 0) {
                (downloadItem.downloadedBytes * 100 / downloadItem.totalBytes).toInt().coerceIn(0, 100)
            } else 0
            progressBar.setProgressCompat(progressPercent, false)
            tvProgress.text = buildString {
                if (downloadItem.totalBytes > 0) {
                    append("$progressPercent% · ")
                    append(FileUtil.convertFileSize(downloadItem.downloadedBytes))
                    append(" / ")
                    append(FileUtil.convertFileSize(downloadItem.totalBytes))
                }
                if (downloadItem.bytesPerSecond > 0) {
                    if (isNotEmpty()) append(" · ")
                    append(FileUtil.convertFileSize(downloadItem.bytesPerSecond))
                    append("/s")
                }
                if (downloadItem.etaSeconds >= 0 && downloadItem.totalBytes > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("${downloadItem.etaSeconds}s")
                }
            }.ifEmpty { "0 %" }

            // Assign tags so live events from WorkerEventBus can update smoothly
            progressBar.tag = "${downloadItem.id}##progress"
            tvProgress.tag = "${downloadItem.id}##progressText"
            tvStatus.tag = "${downloadItem.id}##statusText"

            val isPaused = downloadItem.status == DownloadRepository.Status.Paused.toString() ||
                    downloadItem.status == DownloadRepository.Status.QueuedPaused.toString()
            val isQueued = downloadItem.status == DownloadRepository.Status.Queued.toString()

            if (isPaused) {
                tvStatus.text = context.getString(R.string.exo_download_paused)
                btnPlayPause.setIconResource(R.drawable.ic_play_arrow_24)
                btnPlayPause.contentDescription = context.getString(R.string.resume)
                progressBar.isIndeterminate = false
            } else if (isQueued) {
                tvStatus.text = context.getString(R.string.in_queue)
                btnPlayPause.setIconResource(R.drawable.ic_play_arrow_24)
                btnPlayPause.contentDescription = context.getString(R.string.resume)
                progressBar.isIndeterminate = false
            } else {
                tvStatus.text = context.getString(R.string.downloading)
                btnPlayPause.setIconResource(R.drawable.ic_pause_24)
                btnPlayPause.contentDescription = context.getString(R.string.pause)
            }

            val thumbnailUrl = downloadItem.thumb.takeIf(String::isNotBlank)
                ?: MediaMetadataRules.youtubeThumbnail(downloadItem.url).orEmpty()
            loadThumbnail(ivThumbnail, thumbnailUrl, downloadItem.referer.ifBlank { downloadItem.url }, downloadItem.incognito)

            btnPlayPause.setOnClickListener { onPlayPauseClick(downloadItem) }
            btnCancel.setOnClickListener { onCancelClick(downloadItem) }
        }
    }

    inner class CompletedItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivThumbnail: ImageView = itemView.findViewById(R.id.ivThumbnail)
        private val tvDuration: TextView = itemView.findViewById(R.id.tvDuration)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvDetails: TextView = itemView.findViewById(R.id.tvDetails)
        private val btnMore: ImageView = itemView.findViewById(R.id.btnMore)

        fun bind(historyItem: HistoryItem) {
            tvTitle.text = historyItem.title.ifBlank { "Untitled" }

            val fileSize = FileUtil.convertFileSize(historyItem.filesize)
            val duration = historyItem.duration.ifBlank { "" }

            val details = when {
                duration.isNotBlank() && fileSize != "?" -> "▶ $duration  |  $fileSize"
                duration.isNotBlank() -> "▶ $duration"
                fileSize != "?" -> fileSize
                else -> ""
            }
            tvDetails.text = details

            if (duration.isNotBlank()) {
                tvDuration.text = duration
                tvDuration.visibility = View.VISIBLE
            } else {
                tvDuration.visibility = View.GONE
            }

            val thumbnailUrl = historyItem.thumb.takeIf(String::isNotBlank)
                ?: MediaMetadataRules.youtubeThumbnail(historyItem.url).orEmpty()
            loadThumbnail(ivThumbnail, thumbnailUrl, historyItem.url, incognito = false)

            itemView.setOnClickListener { onCompletedItemClick(historyItem) }
            btnMore.setOnClickListener { onCompletedMoreClick(historyItem, btnMore) }
        }
    }

    inner class FailedItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView.findViewById(R.id.tvFailedTitle)
        private val error: TextView = itemView.findViewById(R.id.tvFailedError)
        private val retry: MaterialButton = itemView.findViewById(R.id.btnFailedRetry)

        fun bind(item: DownloadItem) {
            title.text = item.title.ifBlank { item.url }
            error.text = item.errorMessage.ifBlank { itemView.context.getString(R.string.failed_download) }
            retry.setOnClickListener { onFailedRetry(item) }
        }
    }

    private fun loadThumbnail(view: ImageView, url: String, referer: String, incognito: Boolean) {
        val headers = mutableMapOf("User-Agent" to WebSettings.getDefaultUserAgent(view.context))
        if (referer.isNotBlank()) headers["Referer"] = referer
        if (!incognito) {
            CookieManager.getInstance().getCookie(url)?.takeIf(String::isNotBlank)?.let { headers["Cookie"] = it }
        }
        BrowserThumbnailLoader.load(view, url, headers)
    }

    inner class EmptyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
