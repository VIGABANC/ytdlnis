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
 * Adapter for the browser media detection bottom sheet.
 *
 * Displays only server-side extraction results (ResultItem from yt-dlp/NewPipe).
 * Clicking an item opens the format selection dialog.
 */
class DetectedMediaAdapter(
    private val onItemClicked: (ResultItem) -> Unit
) : ListAdapter<ResultItem, DetectedMediaAdapter.ResultItemViewHolder>(DIFF_CALLBACK) {

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ResultItem>() {
            override fun areItemsTheSame(oldItem: ResultItem, newItem: ResultItem): Boolean =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: ResultItem, newItem: ResultItem): Boolean =
                oldItem == newItem
        }
    }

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
            binding.tvTitle.text = item.title.ifBlank { "Untitled" }
            val domain = try { URI(item.url).host ?: item.website } catch (e: Exception) { item.website }
            binding.tvDomain.text = domain

            // Show format count badge
            val formatCount = item.formats.size
            binding.tvFormat.text = if (formatCount > 0) "$formatCount formats" else "Media"

            // Duration is already formatted as a string (e.g. "03:45")
            if (!item.duration.isBlank()) {
                binding.tvDuration.text = item.duration
                binding.tvDuration.visibility = View.VISIBLE
            } else {
                binding.tvDuration.visibility = View.GONE
            }

            // No checkbox or protected badge for server-side results
            binding.tvProtected.visibility = View.GONE
            binding.cbSelect.visibility = View.GONE
            binding.root.alpha = 1.0f

            if (!item.thumb.isBlank()) {
                Picasso.get()
                    .load(item.thumb)
                    .placeholder(R.drawable.ic_video)
                    .into(binding.ivThumb)
            } else {
                binding.ivThumb.setImageResource(R.drawable.ic_video)
            }

            // Click opens format selection
            binding.root.setOnClickListener {
                onItemClicked(item)
            }
        }
    }
}

