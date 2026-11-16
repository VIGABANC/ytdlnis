package com.deniscerri.ytdl.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.SelectionState
import com.deniscerri.ytdl.databinding.ItemBrowserDetectedMediaBinding
import com.squareup.picasso.Picasso
import java.net.URI

class DetectedMediaAdapter(
    private val onToggleSelection: (DetectedMedia) -> Unit
) : ListAdapter<DetectedMedia, DetectedMediaAdapter.ViewHolder>(DIFF_CALLBACK) {

    private var selectionState = SelectionState()

    fun updateSelectionState(newState: SelectionState) {
        selectionState = newState
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBrowserDetectedMediaBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item, selectionState.isSelected(item.id))
    }

    inner class ViewHolder(private val binding: ItemBrowserDetectedMediaBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DetectedMedia, isSelected: Boolean) {
            binding.tvTitle.text = item.title
            val domain = try { URI(item.pageUrl).host ?: item.pageUrl } catch (e: Exception) { item.pageUrl }
            binding.tvDomain.text = domain

            binding.tvFormat.text = item.format ?: (if (item.mimeType != null) item.mimeType.substringAfter("/") else "Media")

            if (item.durationSeconds != null && item.durationSeconds > 0) {
                val mins = item.durationSeconds / 60
                val secs = item.durationSeconds % 60
                binding.tvDuration.text = String.format("%02d:%02d", mins, secs)
                binding.tvDuration.visibility = View.VISIBLE
            } else {
                binding.tvDuration.visibility = View.GONE
            }

            if (item.isProtected) {
                binding.tvProtected.visibility = View.VISIBLE
                binding.cbSelect.isEnabled = false
                binding.cbSelect.isChecked = false
                binding.root.alpha = 0.6f
            } else {
                binding.tvProtected.visibility = View.GONE
                binding.cbSelect.isEnabled = true
                binding.cbSelect.isChecked = isSelected
                binding.root.alpha = 1.0f
            }

            if (!item.thumbnailUrl.isNullOrBlank()) {
                Picasso.get()
                    .load(item.thumbnailUrl)
                    .placeholder(R.drawable.ic_video)
                    .into(binding.ivThumb)
            } else {
                binding.ivThumb.setImageResource(R.drawable.ic_video)
            }

            binding.cbSelect.setOnClickListener {
                if (!item.isProtected) {
                    onToggleSelection(item)
                }
            }

            binding.root.setOnClickListener {
                if (!item.isProtected) {
                    onToggleSelection(item)
                }
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<DetectedMedia>() {
            override fun areItemsTheSame(oldItem: DetectedMedia, newItem: DetectedMedia): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: DetectedMedia, newItem: DetectedMedia): Boolean =
                oldItem == newItem
        }
    }
}

