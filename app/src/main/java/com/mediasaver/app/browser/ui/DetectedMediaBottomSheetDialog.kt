package com.mediasaver.app.browser.ui

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.color.MaterialColors
import com.mediasaver.app.R
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.databinding.DialogBrowserDetectedMediaBinding
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Snaptube-style bottom sheet showing ALL detectable media on the current browser page.
 *
 * Data sources — merged into one unified list:
 *  1. [resolvedResultsFlow] — yt-dlp / NewPipe server-side extracted ResultItems (rich: title,
 *     thumbnail, formats). These are preferred and shown first.
 *  2. [detectedLinksFlow] — DOM-sniffed link URLs extracted from page HTML. Converted to empty
 *     ResultItems (URL only) so they appear as selectable rows. When downloaded, yt-dlp resolves
 *     them on-the-fly exactly like Home does (same [DownloadViewModel.queueDownloads] pipeline).
 *
 * Deduplication: a URL present in both sources is only shown once (resolved version wins).
 *
 * Features:
 * - X dismiss header + title
 * - "Tout sélectionner" toggle row with circular checkmark
 * - Scrollable media list with thumbnails, duration badges, checkboxes
 * - Inline format / quality selector (1080p HD, 720p HD, 360p SD, MP3 Audio)
 * - Sticky bottom "Download (N)" button
 * - Single item → routes to DownloadBottomSheetDialog (format confirmation)
 * - Multiple items → routes to DownloadMultipleBottomSheetDialog (batch queue)
 * - queueDownloads() is NEVER called directly from this sheet (Phase 7)
 */
class DetectedMediaBottomSheetDialog(
    private val resolvedResultsFlow: StateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>>,
    private val detectedLinksFlow: StateFlow<List<DetectedLink>>,
    private val isResolvingFlow: StateFlow<Boolean>,
    private val downloadViewModel: DownloadViewModel,
    private val downloadCardViewModel: DownloadCardViewModel
) : BottomSheetDialogFragment() {

    enum class SelectedQuality {
        VIDEO_1080P,
        VIDEO_720P,
        VIDEO_360P,
        AUDIO_MP3
    }

    private var currentQuality = SelectedQuality.VIDEO_720P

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

        adapter = DetectedMediaAdapter()
        binding.rvDetectedMedia.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDetectedMedia.adapter = adapter

        // Setup quality selector chips
        setupQualitySelector()

        // Header dismiss
        binding.ivClose.setOnClickListener { dismiss() }

        // "Tout sélectionner" toggle
        binding.layoutSelectAll.setOnClickListener {
            adapter.toggleSelectAll()
        }

        // Selection change → update sticky button text and select-all indicator
        adapter.onSelectionChanged = { selectedCount, totalCount ->
            updateDownloadButtonAndSelectAll(selectedCount, totalCount)
        }

        // Sticky download button — routes single-select through DownloadBottomSheetDialog
        // and multi-select through DownloadMultipleBottomSheetDialog (Phase 7 requirement).
        // This sheet NEVER calls queueDownloads() directly.
        binding.btnDownloadSelected.setOnClickListener {
            val selected = adapter.getSelectedItems()
            if (selected.isEmpty()) {
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.protected_content),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            binding.btnDownloadSelected.isEnabled = false

            val formatUtil = com.mediasaver.app.util.FormatUtil(requireContext())
            val genericAudioFormats = formatUtil.getGenericAudioFormats(resources)
            val genericVideoFormats = formatUtil.getGenericVideoFormats(resources)

            val (downloadType, presetFormat) = when (currentQuality) {
                SelectedQuality.VIDEO_1080P -> DownloadType.video to (
                    genericVideoFormats.firstOrNull { it.format_id.startsWith("1080p") } ?: genericVideoFormats.first()
                )
                SelectedQuality.VIDEO_720P -> DownloadType.video to (
                    genericVideoFormats.firstOrNull { it.format_id.startsWith("720p") } ?: genericVideoFormats.first()
                )
                SelectedQuality.VIDEO_360P -> DownloadType.video to (
                    genericVideoFormats.firstOrNull { it.format_id.startsWith("360p") } ?: genericVideoFormats.first()
                )
                SelectedQuality.AUDIO_MP3 -> DownloadType.audio to genericAudioFormats.first()
            }

            val targetHeight = when (currentQuality) {
                SelectedQuality.VIDEO_1080P -> 1080
                SelectedQuality.VIDEO_720P  -> 720
                SelectedQuality.VIDEO_360P  -> 360
                else -> 720
            }

            val conversionResults = selected.map { resultItem ->
                com.mediasaver.app.browser.model.CandidateMediaResult.Success(resultItem).toDownloadItem { validResult ->
                    val item = downloadViewModel.createDownloadItemFromResult(
                        result = validResult,
                        givenType = downloadType
                    )
                    item.type = downloadType
                    if (presetFormat.container.isNotBlank()) {
                        item.container = presetFormat.container
                    }

                    if (downloadType == DownloadType.audio) {
                        val audioFormat = validResult.formats.firstOrNull { it.vcodec.isBlank() || it.vcodec == "none" }
                            ?: presetFormat
                        item.format = audioFormat
                    } else {
                        val matchingFormat = validResult.formats.firstOrNull { format ->
                            (format.height == targetHeight || format.format_note.contains("${targetHeight}p", ignoreCase = true)) &&
                            format.vcodec.isNotBlank() && format.vcodec != "none"
                        }
                        item.format = matchingFormat ?: presetFormat
                    }
                    item
                }
            }

            val downloadItems = conversionResults.mapNotNull { it.getOrNull() }
            if (downloadItems.isEmpty()) {
                val failureMessage = conversionResults.firstOrNull { it.isFailure }?.exceptionOrNull()?.message
                    ?: getString(R.string.protected_content)
                android.widget.Toast.makeText(requireContext(), failureMessage, android.widget.Toast.LENGTH_SHORT).show()
                binding.btnDownloadSelected.isEnabled = true
                return@setOnClickListener
            }

            if (downloadItems.size == 1) {
                // Single item: open DownloadBottomSheetDialog for format confirmation (same as Home)
                val resultItem = selected.first()
                downloadCardViewModel.setResultItem(resultItem)
                downloadCardViewModel.setDownloadItem(downloadItems.first())
                dismiss()
                requireParentFragment().findNavController()
                    .navigate(R.id.downloadBottomSheetDialog)
            } else {
                // Multi-select: insert to processing table then open DownloadMultipleBottomSheetDialog.
                // queueDownloads() is NOT called here — the multiple sheet handles queuing.
                downloadViewModel.insertToProcessing(downloadItems)
                dismiss()
                requireParentFragment().findNavController()
                    .navigate(R.id.action_browserFragment_to_downloadMultipleBottomSheetDialog2)
            }
        }

        // Observe resolving state (spinner while yt-dlp is scanning)
        viewLifecycleOwner.lifecycleScope.launch {
            isResolvingFlow.collectLatest { isResolving ->
                binding.progressBar.visibility = if (isResolving) View.VISIBLE else View.GONE
                if (isResolving) {
                    binding.tvHeaderTitle.text = getString(R.string.scan_page)
                }
            }
        }

        // ── Merge both flows into a unified deduplicated list ──────────────────────────────────
        viewLifecycleOwner.lifecycleScope.launch {
            combine(resolvedResultsFlow, detectedLinksFlow) { resolved, links ->
                val resolvedUrls = resolved.map { it.url }.toSet()

                val linkItems = links
                    .filter { link -> link.url !in resolvedUrls }
                    .map { link ->
                        com.mediasaver.app.browser.model.CandidateMediaResult.Success(
                            ResultItem(
                                0,
                                link.url,
                                link.title.ifBlank { "" },
                                "",
                                "",
                                "",
                                "",
                                "",
                                arrayListOf(),
                                "",
                                arrayListOf(),
                                "",
                                null,
                                System.currentTimeMillis()
                            )
                        )
                    }

                resolved + linkItems
            }.collectLatest { mergedList ->
                adapter.submitList(mergedList)

                val count = mergedList.size
                val isResolving = isResolvingFlow.value

                if (!isResolving) {
                    binding.tvHeaderTitle.text = if (count > 0) {
                        getString(R.string.detected_media)
                    } else {
                        getString(R.string.scan_page)
                    }
                    binding.tvEmptyMessage.visibility = if (count == 0) View.VISIBLE else View.GONE
                    binding.rvDetectedMedia.visibility = if (count == 0) View.GONE else View.VISIBLE
                    binding.layoutSelectAll.visibility = if (count > 0) View.VISIBLE else View.GONE
                    binding.layoutQualitySelection.visibility = if (count > 0) View.VISIBLE else View.GONE
                    binding.dividerQuality.visibility = if (count > 0) View.VISIBLE else View.GONE
                    binding.btnDownloadSelected.visibility = if (count > 0) View.VISIBLE else View.GONE
                } else {
                    binding.tvHeaderTitle.text = getString(R.string.scan_page)
                    if (count > 0) {
                        binding.tvEmptyMessage.visibility = View.GONE
                        binding.rvDetectedMedia.visibility = View.VISIBLE
                        binding.layoutSelectAll.visibility = View.VISIBLE
                        binding.layoutQualitySelection.visibility = View.VISIBLE
                        binding.dividerQuality.visibility = View.VISIBLE
                        binding.btnDownloadSelected.visibility = View.VISIBLE
                    } else {
                        binding.tvEmptyMessage.visibility = View.GONE
                        binding.rvDetectedMedia.visibility = View.GONE
                        binding.layoutSelectAll.visibility = View.GONE
                        binding.layoutQualitySelection.visibility = View.GONE
                        binding.dividerQuality.visibility = View.GONE
                        binding.btnDownloadSelected.visibility = View.GONE
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? com.google.android.material.bottomsheet.BottomSheetDialog ?: return
        val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(bottomSheet)
        val displayMetrics = resources.displayMetrics
        val maxHeight = (displayMetrics.heightPixels * 0.75f).toInt()
        bottomSheet.layoutParams = bottomSheet.layoutParams.apply {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        behavior.maxHeight = maxHeight
        behavior.peekHeight = (displayMetrics.heightPixels * 0.5f).toInt()
        behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
    }

    private fun setupQualitySelector() {
        updateQualityUI(currentQuality)

        binding.pillQuality1080.setOnClickListener {
            updateQualityUI(SelectedQuality.VIDEO_1080P)
        }
        binding.pillQuality720.setOnClickListener {
            updateQualityUI(SelectedQuality.VIDEO_720P)
        }
        binding.pillQuality360.setOnClickListener {
            updateQualityUI(SelectedQuality.VIDEO_360P)
        }
        binding.pillQualityAudio.setOnClickListener {
            updateQualityUI(SelectedQuality.AUDIO_MP3)
        }
    }

    private fun updateQualityUI(quality: SelectedQuality) {
        currentQuality = quality
        val onSurfaceColor = MaterialColors.getColor(
            binding.root,
            com.google.android.material.R.attr.colorOnSurface,
            Color.DKGRAY
        )
        val selectedTextColor = MaterialColors.getColor(
            binding.root,
            com.google.android.material.R.attr.colorOnPrimary,
            Color.WHITE
        )

        val pills = listOf(
            Pair(binding.pillQuality1080, SelectedQuality.VIDEO_1080P),
            Pair(binding.pillQuality720, SelectedQuality.VIDEO_720P),
            Pair(binding.pillQuality360, SelectedQuality.VIDEO_360P),
            Pair(binding.pillQualityAudio, SelectedQuality.AUDIO_MP3)
        )

        for ((pill, pillQuality) in pills) {
            val isSelected = (pillQuality == quality)
            pill.setBackgroundResource(
                if (isSelected) R.drawable.bg_quality_pill_selected
                else R.drawable.bg_quality_pill_unselected
            )
            pill.setTextColor(if (isSelected) selectedTextColor else onSurfaceColor)
        }
    }

    private fun updateDownloadButtonAndSelectAll(selectedCount: Int, totalCount: Int) {
        val downloadPrefix = getString(R.string.download_selected)
        binding.btnDownloadSelected.text = "$downloadPrefix ($selectedCount)"
        binding.btnDownloadSelected.isEnabled = selectedCount > 0
        binding.btnDownloadSelected.alpha = if (selectedCount > 0) 1.0f else 0.5f
        binding.ivSelectAll.isSelected = (selectedCount == totalCount && totalCount > 0)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
