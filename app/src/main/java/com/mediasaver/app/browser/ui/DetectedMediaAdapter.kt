package com.mediasaver.app.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mediasaver.app.R
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.databinding.ItemBrowserDetectedMediaBinding
import com.squareup.picasso.Picasso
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
    var onRetryCandidate: ((CandidateMediaResult.Failure) -> Unit)? = null
) : ListAdapter<CandidateMediaResult, DetectedMediaAdapter.ResultItemViewHolder>(DIFF_CALLBACK) {

    private val selectedUrls = mutableSetOf<String>()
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

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<CandidateMediaResult>() {
            override fun areItemsTheSame(oldItem: CandidateMediaResult, newItem: CandidateMediaResult): Boolean =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: CandidateMediaResult, newItem: CandidateMediaResult): Boolean =
                oldItem == newItem
        }
    }

    override fun submitList(list: List<CandidateMediaResult>?) {
        val validItems = list?.filterIsInstance<CandidateMediaResult.Success>() ?: emptyList()
        // Default selection must be EMPTY (Bug 6 fix). Retain existing user selections that are still valid.
        val currentValidUrls = validItems.map { it.url }.toSet()
        selectedUrls.retainAll(currentValidUrls)
        super.submitList(list) {
            onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
        }
    }

    fun selectAll() {
        val valid = currentList.filterIsInstance<CandidateMediaResult.Success>()
        valid.forEach { selectedUrls.add(it.url) }
        notifyDataSetChanged()
        onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
    }

    fun deselectAll() {
        selectedUrls.clear()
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

    fun getSelectedCount(): Int = currentList.count { it is CandidateMediaResult.Success && selectedUrls.contains(it.url) }

    fun getSelectableCount(): Int = currentList.count { it is CandidateMediaResult.Success }

    fun getSelectedItems(): List<ResultItem> =
        currentList.filterIsInstance<CandidateMediaResult.Success>()
            .filter { selectedUrls.contains(it.url) }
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

    inner class ResultItemViewHolder(private val binding: ItemBrowserDetectedMediaBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(candidate: CandidateMediaResult) {
            when (candidate) {
                is CandidateMediaResult.Failure -> {
                    val context = binding.root.context
                    val category = classifyFailure(candidate.errorMessage)
                    val chipText = resolveFailureLabel(context, candidate.errorMessage)
                    binding.tvTitle.text = candidate.errorMessage.ifBlank { chipText }
                    val domain = try { URI(candidate.url).host ?: "" } catch (_: Exception) { "" }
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
                    binding.ivThumb.setImageResource(R.drawable.ic_video)
                }

                is CandidateMediaResult.Success -> {
                    val item = candidate.item
                    binding.tvTitle.text = item.title.ifBlank { binding.root.context.getString(R.string.untitled) }
                    val domain = try { URI(item.url).host ?: item.website } catch (_: Exception) { item.website }
                    binding.tvDomain.text = domain

                    if (item.duration.isNotBlank()) {
                        binding.tvDuration.text = item.duration
                        binding.tvDuration.visibility = View.VISIBLE
                    } else {
                        binding.tvDuration.visibility = View.GONE
                    }

                    binding.root.alpha = 1.0f
                    binding.root.isEnabled = true
                    binding.cbSelect.visibility = View.VISIBLE
                    binding.tvProtected.visibility = View.GONE

                    val isSelected = selectedUrls.contains(item.url)
                    binding.cbSelect.isSelected = isSelected

                    val toggleAction = View.OnClickListener {
                        if (selectedUrls.contains(item.url)) {
                            selectedUrls.remove(item.url)
                        } else {
                            selectedUrls.add(item.url)
                        }
                        val pos = bindingAdapterPosition
                        if (pos != RecyclerView.NO_POSITION) {
                            notifyItemChanged(pos)
                        }
                        onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
                    }

                    binding.root.setOnClickListener(toggleAction)
                    binding.cbSelect.setOnClickListener(toggleAction)

                    binding.ivThumb.setImageDrawable(null)
                    if (item.thumb.isNotBlank()) {
                        Picasso.get()
                            .load(item.thumb)
                            .placeholder(R.drawable.ic_video)
                            .error(R.drawable.ic_video)
                            .into(binding.ivThumb)
                    } else {
                        binding.ivThumb.setImageResource(R.drawable.ic_video)
                    }
                }
            }
        }
    }
}
