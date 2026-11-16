package com.deniscerri.ytdl.browser.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.browser.download.BrowserBatchEnqueuer
import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.MediaKind
import com.deniscerri.ytdl.browser.model.SelectionFilters
import com.deniscerri.ytdl.browser.model.SelectionState
import com.deniscerri.ytdl.database.viewmodel.DownloadViewModel
import com.deniscerri.ytdl.databinding.DialogBrowserDetectedMediaBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

class DetectedMediaBottomSheetDialog(
    private val rawMediaList: List<DetectedMedia>,
    private val downloadViewModel: DownloadViewModel
) : BottomSheetDialogFragment() {

    private var _binding: DialogBrowserDetectedMediaBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: DetectedMediaAdapter
    private var selectionState = SelectionState()
    private lateinit var batchEnqueuer: BrowserBatchEnqueuer

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogBrowserDetectedMediaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        batchEnqueuer = BrowserBatchEnqueuer(requireContext(), downloadViewModel)

        adapter = DetectedMediaAdapter { media ->
            selectionState = selectionState.toggle(media.id)
            updateUi()
        }

        binding.rvDetectedMedia.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDetectedMedia.adapter = adapter

        // Setup filter chips
        binding.chipFilterAll.setOnClickListener {
            selectionState = selectionState.copy(filters = selectionState.filters.copy(mediaKind = MediaKind.ALL))
            updateUi()
        }
        binding.chipFilterVideo.setOnClickListener {
            selectionState = selectionState.copy(filters = selectionState.filters.copy(mediaKind = MediaKind.VIDEO))
            updateUi()
        }
        binding.chipFilterAudio.setOnClickListener {
            selectionState = selectionState.copy(filters = selectionState.filters.copy(mediaKind = MediaKind.AUDIO))
            updateUi()
        }

        binding.btnSelectAll.setOnClickListener {
            selectionState = selectionState.selectAll(rawMediaList)
            updateUi()
        }

        binding.btnInvertSelection.setOnClickListener {
            selectionState = selectionState.invert(rawMediaList)
            updateUi()
        }

        binding.btnDownloadSelected.setOnClickListener {
            enqueueSelected(audioOnly = false)
        }

        binding.btnDownloadAudioOnly.setOnClickListener {
            enqueueSelected(audioOnly = true)
        }

        // Initially select all eligible items
        selectionState = selectionState.selectAll(rawMediaList)
        updateUi()
    }

    private fun updateUi() {
        val filtered = selectionState.filterItems(rawMediaList)
        adapter.submitList(filtered)
        adapter.updateSelectionState(selectionState)

        val selectedCount = filtered.count { selectionState.isSelected(it.id) && !it.isProtected }
        binding.tvHeaderTitle.text = "Found ${filtered.size} · Selected $selectedCount"

        binding.tvEmptyMessage.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvDetectedMedia.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE

        binding.btnDownloadSelected.isEnabled = selectedCount > 0
        binding.btnDownloadAudioOnly.isEnabled = selectedCount > 0
    }

    private fun enqueueSelected(audioOnly: Boolean) {
        val filtered = selectionState.filterItems(rawMediaList)
        val selected = filtered.filter { selectionState.isSelected(it.id) && !it.isProtected }

        if (selected.isEmpty()) return

        viewLifecycleOwner.lifecycleScope.launch {
            binding.btnDownloadSelected.isEnabled = false
            binding.btnDownloadAudioOnly.isEnabled = false
            val enqueuedIds = batchEnqueuer.enqueueMedia(selected, audioOnly = audioOnly, downloadNow = true)
            Toast.makeText(
                requireContext(),
                "Added ${enqueuedIds.size} downloads to queue",
                Toast.LENGTH_SHORT
            ).show()
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
