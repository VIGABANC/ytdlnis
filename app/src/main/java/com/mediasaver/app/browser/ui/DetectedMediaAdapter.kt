package com.mediasaver.app.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mediasaver.app.R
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
    var onItemClicked: ((ResultItem) -> Unit)? = null
) : ListAdapter<ResultItem, DetectedMediaAdapter.ResultItemViewHolder>(DIFF_CALLBACK) {

    private val selectedUrls = mutableSetOf<String>()
    var onSelectionChanged: ((selectedCount: Int, totalCount: Int) -> Unit)? = null

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ResultItem>() {
            override fun areItemsTheSame(oldItem: ResultItem, newItem: ResultItem): Boolean =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: ResultItem, newItem: ResultItem): Boolean =
                oldItem == newItem
        }

        fun isErrorItem(item: ResultItem): Boolean = item.isErrorItem
    }

    override fun submitList(list: List<ResultItem>?) {
        val nonErrorItems = list?.filter { !it.isErrorItem } ?: emptyList()
        // By default, select all valid detected items (matching Snaptube playlist flow)
        if (selectedUrls.isEmpty()) {
            nonErrorItems.forEach { selectedUrls.add(it.url) }
        } else {
            // Retain existing selections that are still in list, add any new ones
            val currentValidUrls = nonErrorItems.map { it.url }.toSet()
            selectedUrls.retainAll(currentValidUrls)
        }
        super.submitList(list) {
            onSelectionChanged?.invoke(getSelectedCount(), getSelectableCount())
        }
    }

    fun selectAll() {
        val nonError = currentList.filter { !it.isErrorItem }
        nonError.forEach { selectedUrls.add(it.url) }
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

    fun getSelectedCount(): Int = currentList.count { selectedUrls.contains(it.url) && !it.isErrorItem }

    fun getSelectableCount(): Int = currentList.count { !it.isErrorItem }

    fun getSelectedItems(): List<ResultItem> =
        currentList.filter { selectedUrls.contains(it.url) && !it.isErrorItem }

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

        fun bind(item: ResultItem) {
            val error = isErrorItem(item)

            binding.tvTitle.text = item.title.ifBlank { binding.root.context.getString(R.string.untitled) }
            val domain = try { URI(item.url).host ?: item.website } catch (e: Exception) { item.website }
            binding.tvDomain.text = domain

            // Duration badge overlaid on thumbnail
            if (item.duration.isNotBlank()) {
                binding.tvDuration.text = item.duration
                binding.tvDuration.visibility = View.VISIBLE
            } else {
                binding.tvDuration.visibility = View.GONE
            }

            if (error) {
                binding.root.alpha = 0.5f
                binding.root.isEnabled = false
                binding.cbSelect.visibility = View.INVISIBLE
                binding.tvProtected.visibility = View.VISIBLE
                binding.tvProtected.text = binding.root.context.getString(R.string.protected_content)
                binding.root.setOnClickListener(null)
            } else {
                binding.root.alpha = 1.0f
                binding.root.isEnabled = true
                binding.cbSelect.visibility = View.VISIBLE
                binding.tvProtected.visibility = View.GONE

                val isSelected = selectedUrls.contains(item.url)
                binding.cbSelect.isSelected = isSelected

                // Tapping row or checkbox ONLY toggles selection — does not open format picker.
                // The user confirms the full batch via the yellow "Download Selected (N)" button.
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
            }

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
