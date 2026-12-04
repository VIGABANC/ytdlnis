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
    private val detectedLinksFlow: StateFlow<List<DetectedLink>> = kotlinx.coroutines.flow.MutableStateFlow(emptyList()),
    private val isResolvingFlow: StateFlow<Boolean>,
    private val downloadViewModel: DownloadViewModel,
    private val downloadCardViewModel: DownloadCardViewModel,
    private val scanStateFlow: StateFlow<com.mediasaver.app.browser.lifecycle.ScanState>? = null,
    private val onStopScan: (() -> Unit)? = null,
    private val onRescan: (() -> Unit)? = null,
    private val lastErrorFlow: StateFlow<String?>? = null,
    private val currentPageUrl: String? = null,
    private val onOpenInBrowser: (() -> Unit)? = null
) : BottomSheetDialogFragment() {

    enum class EmptyStateKind {
        EXTRACTOR_FAILED,
        UNSUPPORTED,
        NO_MEDIA
    }

    companion object {
        fun resolveEmptyStateKind(lastError: String?, currentPageUrl: String?): EmptyStateKind {
            if (!lastError.isNullOrBlank()) {
                return EmptyStateKind.EXTRACTOR_FAILED
            }
            if (currentPageUrl != null &&
                !com.mediasaver.app.browser.resolve.ExtractorSupportRegistry.isSupportedPlatformOrUrl(currentPageUrl)
            ) {
                return EmptyStateKind.UNSUPPORTED
            }
            return EmptyStateKind.NO_MEDIA
        }

        fun shouldShowSinglePreview(results: List<com.mediasaver.app.browser.model.CandidateMediaResult>): ResultItem? {
            if (results.size != 1) return null
            val single = results.first() as? com.mediasaver.app.browser.model.CandidateMediaResult.Success ?: return null
            return single.item.takeIf { it.thumb.isNotBlank() }
        }

        fun isVerificationWallError(lastError: String?): Boolean {
            if (lastError.isNullOrBlank()) return false
            val lower = lastError.lowercase()
            return lower.contains("age") ||
                lower.contains("sign in") ||
                lower.contains("login") ||
                lower.contains("log in") ||
                lower.contains("verify") ||
                lower.contains("cookies") ||
                lower.contains("401") ||
                lower.contains("403")
        }
    }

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

        adapter = DetectedMediaAdapter(
            onRetryCandidate = { onRescan?.invoke() }
        )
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
        updateDownloadButtonAndSelectAll(0, 0)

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
                        genericVideoFormats.firstOrNull { it.format_id.startsWith("1080p") }
                            ?: genericVideoFormats.first()
                        )

                SelectedQuality.VIDEO_720P -> DownloadType.video to (
                        genericVideoFormats.firstOrNull { it.format_id.startsWith("720p") }
                            ?: genericVideoFormats.first()
                        )

                SelectedQuality.VIDEO_360P -> DownloadType.video to (
                        genericVideoFormats.firstOrNull { it.format_id.startsWith("360p") }
                            ?: genericVideoFormats.first()
                        )

                SelectedQuality.AUDIO_MP3 -> DownloadType.audio to genericAudioFormats.first()
            }

            val targetHeight = when (currentQuality) {
                SelectedQuality.VIDEO_1080P -> 1080
                SelectedQuality.VIDEO_720P -> 720
                SelectedQuality.VIDEO_360P -> 360
                else -> 720
            }

            val conversionResults = selected.map { resultItem ->
                com.mediasaver.app.browser.model.CandidateMediaResult.Success(resultItem)
                    .toDownloadItem { validResult ->
                        val item = downloadViewModel.createDownloadItemFromResult(
                            result = validResult,
                            givenType = downloadType
                        )
                        item.type = downloadType
                        if (!currentPageUrl.isNullOrBlank()) {
                            item.referer = currentPageUrl
                        }
                        if (presetFormat.container.isNotBlank()) {
                            item.container = presetFormat.container
                        }

                        if (downloadType == DownloadType.audio) {
                            val audioFormat =
                                validResult.formats.firstOrNull { it.vcodec.isBlank() || it.vcodec == "none" }
                                    ?: presetFormat
                            item.format = audioFormat
                        } else {
                            val matchingFormat = validResult.formats.firstOrNull { format ->
                                (format.height == targetHeight || format.format_note.contains(
                                    "${targetHeight}p",
                                    ignoreCase = true
                                )) &&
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
                android.widget.Toast.makeText(requireContext(), failureMessage, android.widget.Toast.LENGTH_SHORT)
                    .show()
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

        // Observe resolved results and eligible DOM links from the shared aggregator
        viewLifecycleOwner.lifecycleScope.launch {
            combine(resolvedResultsFlow, detectedLinksFlow) { resolved, links ->
                com.mediasaver.app.browser.model.BrowserCandidateAggregator
                    .buildDisplayCandidates(resolved, links)
            }.collectLatest { displayResults ->
                adapter.submitList(displayResults)
                val currentState = scanStateFlow?.value
                    ?: (if (isResolvingFlow.value) com.mediasaver.app.browser.lifecycle.ScanState.SCANNING else com.mediasaver.app.browser.lifecycle.ScanState.DONE)
                updateUiState(displayResults, currentState, isResolvingFlow.value, lastErrorFlow?.value)
            }
        }

        // Observe scan state, resolver activity, and extractor errors together
        viewLifecycleOwner.lifecycleScope.launch {
            if (scanStateFlow != null) {
                combine(scanStateFlow, isResolvingFlow) { state, resolving ->
                    state to resolving
                }.collectLatest { (state, resolving) ->
                    val displayResults = com.mediasaver.app.browser.model.BrowserCandidateAggregator
                        .buildDisplayCandidates(resolvedResultsFlow.value, detectedLinksFlow.value)
                    updateUiState(displayResults, state, resolving, lastErrorFlow?.value)
                }
            } else {
                isResolvingFlow.collectLatest { resolving ->
                    val state =
                        if (resolving) com.mediasaver.app.browser.lifecycle.ScanState.SCANNING else com.mediasaver.app.browser.lifecycle.ScanState.DONE
                    val displayResults = com.mediasaver.app.browser.model.BrowserCandidateAggregator
                        .buildDisplayCandidates(resolvedResultsFlow.value, detectedLinksFlow.value)
                    updateUiState(displayResults, state, resolving, lastErrorFlow?.value)
                }
            }
        }

        lastErrorFlow?.let { errFlow ->
            viewLifecycleOwner.lifecycleScope.launch {
                errFlow.collectLatest { err ->
                    val displayResults = com.mediasaver.app.browser.model.BrowserCandidateAggregator
                        .buildDisplayCandidates(resolvedResultsFlow.value, detectedLinksFlow.value)
                    val currentState = scanStateFlow?.value
                        ?: (if (isResolvingFlow.value) com.mediasaver.app.browser.lifecycle.ScanState.SCANNING else com.mediasaver.app.browser.lifecycle.ScanState.DONE)
                    updateUiState(displayResults, currentState, isResolvingFlow.value, err)
                }
            }
        }
    }

    private fun updateUiState(
        results: List<com.mediasaver.app.browser.model.CandidateMediaResult>,
        state: com.mediasaver.app.browser.lifecycle.ScanState,
        isResolving: Boolean = isResolvingFlow.value,
        lastError: String? = lastErrorFlow?.value
    ) {
        val validCount = results.count { it is com.mediasaver.app.browser.model.CandidateMediaResult.Success }
        val totalCount = results.size
        val isScanning = (state == com.mediasaver.app.browser.lifecycle.ScanState.SCANNING ||
                state == com.mediasaver.app.browser.lifecycle.ScanState.SETTLING) ||
                (isResolving && state != com.mediasaver.app.browser.lifecycle.ScanState.CANCELLED)

        binding.progressBar.visibility = if (isScanning) View.VISIBLE else View.GONE

        if (isVerificationWallError(lastError)) {
            binding.bannerAgeVerification.visibility = View.VISIBLE
            binding.btnBannerOpen.setOnClickListener {
                onOpenInBrowser?.invoke()
                dismiss()
            }
            binding.btnBannerRescan.setOnClickListener {
                onRescan?.invoke()
            }
        } else {
            binding.bannerAgeVerification.visibility = View.GONE
        }

        val previewItem = shouldShowSinglePreview(DetectedMediaAdapter.groupCandidatesByVideo(results))
        if (previewItem != null) {
            binding.cardSinglePreview.visibility = View.VISIBLE
            com.squareup.picasso.Picasso.get()
                .load(previewItem.thumb)
                .placeholder(R.drawable.ic_video)
                .error(R.drawable.ic_video)
                .into(binding.ivSinglePreview)
            binding.cardSinglePreview.setOnClickListener {
                val previewUrl = previewItem.formats.firstOrNull { !it.url.isNullOrBlank() }?.url ?: previewItem.url
                runCatching {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        setDataAndType(android.net.Uri.parse(previewUrl), "video/*")
                    }
                    startActivity(intent)
                }
            }
        } else {
            binding.cardSinglePreview.visibility = View.GONE
        }

        if (isScanning) {
            binding.tvHeaderTitle.text = getString(R.string.scanning_n_found, validCount)
            binding.btnScanAction.visibility = View.VISIBLE
            binding.btnScanAction.text = getString(R.string.scan_stop)
            binding.btnScanAction.setOnClickListener { onStopScan?.invoke() }

            binding.layoutEmptyState.visibility = View.GONE
            setMediaListVisible(totalCount > 0)
        } else {
            // Finished (DONE / CANCELLED)
            binding.btnScanAction.visibility = View.VISIBLE
            binding.btnScanAction.text = getString(R.string.scan_rescan)
            binding.btnScanAction.setOnClickListener { onRescan?.invoke() }

            if (totalCount > 0) {
                binding.tvHeaderTitle.text = getString(R.string.scan_finished_n, validCount)
                binding.layoutEmptyState.visibility = View.GONE
                setMediaListVisible(true)
            } else {
                val emptyMessage = when (resolveEmptyStateKind(lastError, currentPageUrl)) {
                    EmptyStateKind.EXTRACTOR_FAILED -> getString(R.string.extractor_failed_with_reason, lastError)
                    EmptyStateKind.UNSUPPORTED -> getString(R.string.unsupported_site_or_no_media)
                    EmptyStateKind.NO_MEDIA -> getString(R.string.no_media_detected)
                }
                binding.tvHeaderTitle.text = emptyMessage
                binding.tvEmptyMessage.text = emptyMessage
                binding.layoutEmptyState.visibility = View.VISIBLE
                binding.btnEmptyRescan.setOnClickListener { onRescan?.invoke() }
                setMediaListVisible(false)
            }
        }
    }

    private fun setMediaListVisible(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        binding.rvDetectedMedia.visibility = visibility
        binding.layoutSelectAll.visibility = visibility
        binding.layoutQualitySelection.visibility = visibility
        binding.dividerQuality.visibility = visibility
        binding.btnDownloadSelected.visibility = visibility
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
