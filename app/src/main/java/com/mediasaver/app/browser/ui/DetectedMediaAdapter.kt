package com.mediasaver.app.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mediasaver.app.R
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.browser.model.CanonicalMediaUrl
import com.mediasaver.app.browser.model.MediaMetadataRules
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.databinding.ItemBrowserDetectedMediaBinding
import java.net.URI

/**
 * Snaptube-style multi-video adapter for detected media.
 *
 * Displays detected items with circular yellow selection checkboxes,
 * 16:9 thumbnails with duration badges, title, and domain.
 * Supports batch selection ("Select All" / individual toggling).
 */
class DetectedMediaAdapter(
    var onItemClicked: ((ResultItem) -> Unit)? = null,
    var onRetryCandidate: ((CandidateMediaResult.Failure) -> Unit)? = null,
    var thumbnailHeaders: ((String) -> Map<String, String>)? = null
) : ListAdapter<CandidateMediaResult, DetectedMediaAdapter.ResultItemViewHolder>(DIFF_CALLBACK) {

    private val selection = MediaSelectionState()
    private val selectedFormatByUrl = mutableMapOf<String, com.mediasaver.app.database.models.Format>()
    var onSelectionChanged: ((selectedCount: Int, totalCount: Int) -> Unit)? = null

    companion object {
        enum class FailureCategory {
            DRM,
            SSRF,
            FORBIDDEN,
            NETWORK
        }

        fun classifyFailure(errorMessage: String): FailureCategory {
            val lower = errorMessage.lowercase()
            return when {
                lower.contains("drm") || lower.contains("protected") -> FailureCategory.DRM
                lower.contains("ssrf") || lower.contains("private") || lower.contains("security") || lower.contains("loopback") -> FailureCategory.SSRF
                lower.contains("403") || lower.contains("forbidden") || lower.contains("blocked") -> FailureCategory.FORBIDDEN
                else -> FailureCategory.NETWORK
            }
        }

        fun resolveFailureLabel(context: android.content.Context, errorMessage: String): String {
            return when (classifyFailure(errorMessage)) {
                FailureCategory.DRM -> context.getString(R.string.error_drm_protected)
                FailureCategory.SSRF -> context.getString(R.string.error_ssrf_blocked)
                FailureCategory.FORBIDDEN -> context.getString(R.string.error_http_forbidden)
                FailureCategory.NETWORK -> context.getString(R.string.error_retry_resolve)
            }
        }

        fun formatHumanError(errorMessage: String): String {
            return when (classifyFailure(errorMessage)) {
                FailureCategory.DRM -> "This video is DRM protected."
                FailureCategory.SSRF -> "Blocked for security."
                FailureCategory.FORBIDDEN -> "The site blocked this request. Try again in a few minutes."
                FailureCategory.NETWORK -> "Could not resolve — tap to retry"
            }
        }

        fun groupCandidatesByVideo(candidates: List<CandidateMediaResult>): List<CandidateMediaResult> {
            val grouped = LinkedHashMap<String, CandidateMediaResult>()
            for (candidate in candidates) {
                if (candidate !is CandidateMediaResult.Success) {
                    grouped["err:${candidate.url}"] = candidate
                    continue
                }
                val item = candidate.item
                val keyPage = CanonicalMediaUrl.of(
                    item.playlistURL?.takeIf { it.isNotBlank() } ?: item.url
                )
                val groupKey = "url:$keyPage"
                val existing = grouped[groupKey] as? CandidateMediaResult.Success
                if (existing == null) {
                    grouped[groupKey] = candidate
                } else {
                    val mergedFormats = (existing.item.formats + item.formats)
                        .distinctBy { f -> f.format_note.ifBlank { f.format_id }.lowercase() }
                    val bestThumb = MediaMetadataRules.validThumbnail(existing.item.thumb)
                        ?: MediaMetadataRules.validThumbnail(item.thumb).orEmpty()
                    val bestTitle = MediaMetadataRules.cleanTitle(existing.item.title)
                        ?: MediaMetadataRules.cleanTitle(item.title)
                        ?: existing.item.title
                    val bestAuthor = existing.item.author.ifBlank { item.author }
                    val bestDuration = existing.item.duration.ifBlank { item.duration }
                    grouped[groupKey] = CandidateMediaResult.Success(
                        existing.item.copy(
                            title = bestTitle,
                            formats = mergedFormats,
                            thumb = bestThumb,
                            author = bestAuthor,
                            duration = bestDuration
                        )
                    )
                }
            }
            return grouped.values.toList()
        }

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<CandidateMediaResult>() {
            override fun areItemsTheSame(oldItem: CandidateMediaResult, newItem: CandidateMediaResult): Boolean =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: CandidateMediaResult, newItem: CandidateMediaResult): Boolean =
                oldItem == newItem
        }
    }

    override fun submitList(list: List<CandidateMediaResult>?) {
        val grouped = list?.let { groupCandidatesByVideo(it) }
        val validItems = grouped?.filterIsInstance<CandidateMediaResult.Success>() ?: emptyList()
        // Default selection must be EMPTY (Bug 6 fix). Retain existing user selections that are still valid.
        val currentValidUrls = validItems.map { it.url }.toSet()
        selection.retain(currentValidUrls)
        selectedFormatByUrl.keys.retainAll(currentValidUrls)
        super.submitList(grouped) {
            onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
        }
    }

    fun selectAll() {
        val valid = currentList.filterIsInstance<CandidateMediaResult.Success>()
        selection.selectAll(valid.map { it.url })
        notifyDataSetChanged()
        onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
    }

    fun deselectAll() {
        selection.clear()
        notifyDataSetChanged()
        onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
    }

    fun toggleSelectAll() {
        if (isAllSelected()) {
            deselectAll()
        } else {
            selectAll()
        }
    }

    fun isAllSelected(): Boolean {
        val selectable = getSelectableCount()
        return selectable > 0 && getSelectedCount() == selectable
    }

    fun getSelectedCount(): Int =
        selection.countIn(currentList.filterIsInstance<CandidateMediaResult.Success>().map { it.url })

    fun getSelectableCount(): Int = currentList.count { it is CandidateMediaResult.Success }

    fun getSelectedFormatFor(url: String): com.mediasaver.app.database.models.Format? = selectedFormatByUrl[url]
    fun getSelectedItems(): List<ResultItem> =
        currentList.filterIsInstance<CandidateMediaResult.Success>()
            .filter { selection.contains(it.url) }
            .map { it.item }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ResultItemViewHolder {
        val binding = ItemBrowserDetectedMediaBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ResultItemViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ResultItemViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: ResultItemViewHolder) {
        super.onViewRecycled(holder)
        holder.cancelPendingThumbnail()
    }

    inner class ResultItemViewHolder(private val binding: ItemBrowserDetectedMediaBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun cancelPendingThumbnail() {
            BrowserThumbnailLoader.cancel(binding.ivThumb)
            binding.ivThumb.tag = null
            binding.ivThumb.setImageDrawable(null)
        }

        private fun itOrHeight(f: com.mediasaver.app.database.models.Format): String {
            val h = f.height
            return if (h != null && h > 0) "${h}p" else f.format_note.ifBlank { f.format_id }
        }

        fun bind(candidate: CandidateMediaResult) {
            when (candidate) {
                is CandidateMediaResult.Failure -> {
                    val context = binding.root.context
                    val category = classifyFailure(candidate.errorMessage)
                    val chipText = resolveFailureLabel(context, candidate.errorMessage)
                    binding.tvTitle.text = candidate.errorMessage.ifBlank { chipText }
                    val domain = try {
                        URI(candidate.url).host ?: ""
                    } catch (_: Exception) {
                        ""
                    }
                    binding.tvDomain.text = domain
                    binding.tvDuration.visibility = View.GONE
                    binding.root.alpha = if (category == FailureCategory.NETWORK) 0.85f else 0.55f
                    binding.root.isEnabled = category == FailureCategory.NETWORK && onRetryCandidate != null
                    binding.cbSelect.visibility = View.INVISIBLE
                    binding.tvProtected.visibility = View.VISIBLE
                    binding.tvProtected.text = chipText
                    binding.tvProtected.contentDescription = chipText
                    binding.root.setOnClickListener(
                        if (category == FailureCategory.NETWORK) {
                            View.OnClickListener { onRetryCandidate?.invoke(candidate) }
                        } else null
                    )
                    cancelPendingThumbnail()
                    binding.ivThumb.setImageResource(R.drawable.ic_camera_alt)
                }

                is CandidateMediaResult.Success -> {
                    val item = candidate.item
                    val domain = try {
                        URI(item.url).host?.removePrefix("www.") ?: item.website
                    } catch (_: Exception) { item.website }
                    binding.tvTitle.text = MediaMetadataRules.cleanTitle(item.title)
                        ?: "${domain.ifBlank { "Media" }} ${bindingAdapterPosition + 1}"
                    binding.tvDomain.text = listOfNotNull(
                        item.duration.takeIf { it.isNotBlank() }, domain.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    binding.tvDuration.visibility = View.GONE

                    binding.root.alpha = 1.0f
                    binding.root.isEnabled = true
                    binding.cbSelect.visibility = View.VISIBLE
                    binding.tvProtected.visibility = View.GONE

                    // UI-PH-01: Render author, source badge (HLS/MP4/DASH), estimated size, and quality chips
                    val hasAuthor = item.author.isNotBlank()
                    val sourceLabel = when {
                        item.url.substringBefore("?").endsWith(".m3u8", ignoreCase = true) ||
                                item.formats.any { it.format_id.startsWith("hls_", ignoreCase = true) } -> "HLS"

                        item.url.substringBefore("?").endsWith(".mpd", ignoreCase = true) -> "DASH"
                        item.formats.isNotEmpty() -> item.formats.first().container.uppercase().ifBlank { "MP4" }
                        else -> ""
                    }
                    val largestFormat = item.formats.maxByOrNull { it.filesize }
                    val maxSize = largestFormat?.filesize ?: 0L
                    binding.tvAuthor.text = item.author
                    binding.tvAuthor.visibility = if (hasAuthor) View.VISIBLE else View.GONE
                    binding.tvSourceBadge.text = sourceLabel
                    binding.tvSourceBadge.visibility = if (sourceLabel.isNotBlank()) View.VISIBLE else View.GONE
                    if (maxSize > 0L) {
                        val prefix = if (largestFormat?.isFilesizeApprox == true) "~" else ""
                        binding.tvSize.text = prefix + com.mediasaver.app.util.FileUtil.convertFileSize(maxSize)
                        binding.tvSize.visibility = View.VISIBLE
                    } else {
                        // File size is only shown when the extractor reports it.
                        binding.tvSize.visibility = View.GONE
                    }
                    binding.layoutMetaRow.visibility =
                        View.VISIBLE

                    val distinctFormats = item.formats
                        .filter { it.format_note.isNotBlank() || (it.height ?: 0) > 0 }
                        .distinctBy { f ->
                            val h = itOrHeight(f)
                            h.lowercase()
                        }
                    binding.chipGroupQualities.removeAllViews()
                    if (distinctFormats.size > 1) {
                        binding.scrollQualityChips.visibility = View.VISIBLE
                        val selectedFmt = selectedFormatByUrl[item.url] ?: distinctFormats.first()
                        for (fmt in distinctFormats) {
                            val label = itOrHeight(fmt)
                            val chip = com.google.android.material.chip.Chip(binding.root.context).apply {
                                text = label
                                isCheckable = true
                                isChecked = (fmt == selectedFmt)
                                textSize = 11f
                                setEnsureMinTouchTargetSize(false)
                                setOnClickListener {
                                    selectedFormatByUrl[item.url] = fmt
                                }
                            }
                            binding.chipGroupQualities.addView(chip)
                        }
                    } else {
                        binding.scrollQualityChips.visibility = View.GONE
                    }

                    val isSelected = selection.contains(item.url)
                    binding.cbSelect.isSelected = isSelected

                    val toggleAction = View.OnClickListener {
                        selection.toggle(item.url)
                        val pos = bindingAdapterPosition
                        if (pos != RecyclerView.NO_POSITION) {
                            notifyItemChanged(pos)
                        }
                        onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
                    }

                    binding.root.setOnClickListener(toggleAction)
                    binding.cbSelect.setOnClickListener(toggleAction)

                    cancelPendingThumbnail()
                    binding.ivThumb.tag = item.url
                    BrowserThumbnailLoader.load(
                        binding.ivThumb,
                        MediaMetadataRules.validThumbnail(item.thumb),
                        thumbnailHeaders?.invoke(item.thumb)
                    )
                }
            }
        }
    }
}
