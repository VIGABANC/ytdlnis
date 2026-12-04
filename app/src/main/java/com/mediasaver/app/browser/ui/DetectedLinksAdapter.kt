package com.mediasaver.app.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mediasaver.app.R
import com.mediasaver.app.browser.model.DetectedLink

class DetectedLinksAdapter(
    private val onItemClick: (DetectedLink) -> Unit
) : ListAdapter<DetectedLink, DetectedLinksAdapter.ViewHolder>(DiffCallback) {

    private val selectedUrls = mutableSetOf<String>()
    var onSelectionChanged: ((Int) -> Unit)? = null

    class ViewHolder(
        val view: View,
        val tvTitle: TextView,
        val tvUrl: TextView
    ) : RecyclerView.ViewHolder(view)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_browser_detected_link, parent, false)
        return ViewHolder(
            view,
            view.findViewById(R.id.tvLinkTitle),
            view.findViewById(R.id.tvLinkUrl)
        )
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val link = getItem(position)
        val isSelected = selectedUrls.contains(link.url)
        holder.tvTitle.text = link.title
        holder.tvUrl.text = link.url
        holder.view.isSelected = isSelected
        holder.view.alpha = if (isSelected) 0.75f else 1.0f
        holder.view.setOnClickListener {
            if (selectedUrls.isNotEmpty()) {
                toggleSelection(link.url)
            } else {
                onItemClick(link)
            }
        }
        holder.view.setOnLongClickListener {
            toggleSelection(link.url)
            true
        }
    }

    fun toggleSelection(url: String) {
        if (!selectedUrls.add(url)) {
            selectedUrls.remove(url)
        }
        notifyDataSetChanged()
        onSelectionChanged?.invoke(selectedUrls.size)
    }

    fun selectAllVisible() {
        currentList.forEach { selectedUrls.add(it.url) }
        notifyDataSetChanged()
        onSelectionChanged?.invoke(selectedUrls.size)
    }

    fun selectByQuality(qualityHint: String) {
        selectedUrls.clear()
        val matched = filterLinksByQuality(currentList, qualityHint)
        matched.forEach { selectedUrls.add(it.url) }
        notifyDataSetChanged()
        onSelectionChanged?.invoke(selectedUrls.size)
    }

    fun getSelectedLinks(): List<DetectedLink> = currentList.filter { selectedUrls.contains(it.url) }

    companion object DiffCallback : DiffUtil.ItemCallback<DetectedLink>() {
        fun filterLinksByQuality(links: List<DetectedLink>, qualityHint: String): List<DetectedLink> {
            val q = qualityHint.trim().lowercase()
            if (q.isEmpty()) return links
            val matches = links.filter {
                it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
            }
            return matches.ifEmpty { links }
        }

        override fun areItemsTheSame(oldItem: DetectedLink, newItem: DetectedLink) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: DetectedLink, newItem: DetectedLink) =
            oldItem == newItem
    }
}
