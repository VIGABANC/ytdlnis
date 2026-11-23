package com.mediasaver.app.browser.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.databinding.DialogBrowserDetectedMediaBinding
import com.mediasaver.app.ui.downloadcard.DownloadBottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Bottom sheet showing media detected on the current browser page.
 *
 * Uses only server-side extraction (yt-dlp/NewPipe via ResultRepository),
 * the same pipeline as the Home screen. Observes the results flow and shows
 * a loading indicator while extraction is in progress. Clicking an item opens
 * the format selection dialog for downloading.
 */
class DetectedMediaBottomSheetDialog(
    private val resolvedResultsFlow: StateFlow<List<ResultItem>>,
    private val isResolvingFlow: StateFlow<Boolean>,
    private val downloadViewModel: DownloadViewModel,
    private val downloadCardViewModel: DownloadCardViewModel
) : BottomSheetDialogFragment() {

    private var _binding: DialogBrowserDetectedMediaBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: DetectedMediaAdapter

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

        adapter = DetectedMediaAdapter(
            onItemClicked = { resultItem ->
                openFormatSelection(resultItem)
            }
        )

        binding.rvDetectedMedia.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDetectedMedia.adapter = adapter

        // Observe resolving state to show/hide loading indicator
        viewLifecycleOwner.lifecycleScope.launch {
            isResolvingFlow.collectLatest { isResolving ->
                binding.progressBar.visibility = if (isResolving) View.VISIBLE else View.GONE
                binding.tvEmptyMessage.visibility = if (isResolving) View.GONE else View.INVISIBLE
                binding.tvHeaderTitle.text = if (isResolving) "Scanning page..." else ""
            }
        }

        // Observe resolved results and update UI when they arrive
        viewLifecycleOwner.lifecycleScope.launch {
            resolvedResultsFlow.collectLatest { results ->
                adapter.submitList(results)

                val count = results.size
                if (!isResolvingFlow.value) {
                    binding.tvHeaderTitle.text = if (count > 0) "Found $count" else ""
                    binding.tvEmptyMessage.visibility = if (count == 0) View.VISIBLE else View.GONE
                    binding.rvDetectedMedia.visibility = if (count == 0) View.GONE else View.VISIBLE
                }
            }
        }
    }

    private fun openFormatSelection(resultItem: ResultItem) {
        downloadCardViewModel.setResultItem(resultItem)
        downloadCardViewModel.setDownloadItem(null)
        val dialog = DownloadBottomSheetDialog()
        dialog.arguments = Bundle().apply {
            putSerializable("type", DownloadType.video)
        }
        dialog.show(childFragmentManager, "DownloadBottomSheetDialog")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
