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
        holder.tvTitle.text = link.title
        holder.tvUrl.text = link.url
        holder.view.setOnClickListener {
            onItemClick(link)
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<DetectedLink>() {
        override fun areItemsTheSame(oldItem: DetectedLink, newItem: DetectedLink) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: DetectedLink, newItem: DetectedLink) =
            oldItem == newItem
    }
}
