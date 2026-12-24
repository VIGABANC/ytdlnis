package com.mediasaver.app.browser.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.PopupMenu
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.mediasaver.app.R
import com.mediasaver.app.browser.engine.BrowserEngine
import com.mediasaver.app.browser.model.BrowserAddressBarState
import com.mediasaver.app.browser.model.BrowserNavigationState
import com.mediasaver.app.browser.util.BrowserStartPage
import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.databinding.FragmentBrowserBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class BrowserFragment : Fragment() {

    private var _binding: FragmentBrowserBinding? = null
    private val binding get() = _binding!!

    private lateinit var browserViewModel: BrowserViewModel
    private lateinit var downloadViewModel: DownloadViewModel

    private var backCallback: OnBackPressedCallback? = null
    private var addressBarState = BrowserAddressBarState()
    private var addressBarTabId: String? = null
    private var lastAddressUrl = ""
    private var lastAddressIsLoading = false
    private var isRenderingAddressText = false

    private data class DetectionSnapshot(
        val mediaCount: Int,
        val isResolving: Boolean,
        val scanState: com.mediasaver.app.browser.lifecycle.ScanState,
        val hasPendingDomMedia: Boolean,
        val hasError: Boolean,
        val activeDownloads: Int
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBrowserBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        browserViewModel = ViewModelProvider(
            requireActivity(),
            BrowserViewModel.Factory(requireContext())
        )[BrowserViewModel::class.java]
        downloadViewModel = ViewModelProvider(requireActivity())[DownloadViewModel::class.java]

        // Only create initial tab if no tabs exist yet (first launch)
        if (browserViewModel.tabManager.tabs.value.isEmpty()) {
            setupInitialTab()
        } else {
            // Reattach the active tab's engine view after navigation
            val activeTabId = browserViewModel.tabManager.activeTabId.value
            if (activeTabId != null) {
                attachEngineView(activeTabId)
            } else {
                setupInitialTab()
            }
        }
        binding.root.isFocusableInTouchMode = true
        binding.root.requestFocus()
        setupControls()
        setupFloatingBubble()
        setupBackNavigation()
        observeTabCount()
    }

    private fun observeTabCount() {
        viewLifecycleOwner.lifecycleScope.launch {
            browserViewModel.tabManager.tabs.collectLatest { tabs ->
                if (tabs.size > 1) {
                    binding.tvTabCountBadge.text = tabs.size.toString()
                    binding.tvTabCountBadge.visibility = View.VISIBLE
                } else {
                    binding.tvTabCountBadge.visibility = View.GONE
                }
            }
        }
    }

    private fun setupInitialTab() {
        val tab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = false)
        attachEngineView(tab.id)
    }

    internal fun attachEngineViewFromDialog(tabId: String) = attachEngineView(tabId)

    private fun attachEngineView(tabId: String) {
        val engine = browserViewModel.tabManager.getEngine(tabId) ?: return
        if (addressBarTabId != tabId) {
            binding.etUrlOrSearch.clearFocus()
            val navigationState = engine.navigationState.value
            addressBarState = BrowserAddressBarState(navigationState.currentUrl)
            addressBarTabId = tabId
            lastAddressUrl = navigationState.currentUrl
            lastAddressIsLoading = navigationState.isLoading
            renderAddressText()
        }
        binding.webViewContainer.removeAllViews()
        val engineView = engine.getView()
        if (engineView.parent != null) {
            (engineView.parent as? ViewGroup)?.removeView(engineView)
        }
        binding.webViewContainer.addView(
            engineView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        observeEngine(engine, tabId)
    }

    private fun observeEngine(engine: BrowserEngine, tabId: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            engine.navigationState.collectLatest { state ->
                if (state.isLoading) {
                    binding.browserProgress.visibility = View.VISIBLE
                    binding.browserProgress.progress = state.progress
                    binding.btnReload.setImageResource(R.drawable.baseline_close_24)
                } else {
                    binding.browserProgress.visibility = View.GONE
                    binding.btnReload.setImageResource(R.drawable.ic_refresh)
                }

                if (browserViewModel.tabManager.activeTabId.value == tabId) {
                    updateAddressBarState(state)
                    updateNavigationControlState()
                }

                binding.ivSecurityStatus.setImageResource(
                    if (state.isSecure) R.drawable.ic_lock else R.drawable.ic_warning_shield
                )

                if (!state.isLoading && state.currentUrl.isNotBlank() && !BrowserStartPage.isStartPageUrl(state.currentUrl)) {
                    val tab = browserViewModel.tabManager.tabs.value.find { it.id == tabId }
                    val isIncognito = tab?.isIncognito ?: false
                    browserViewModel.browserRepository.recordVisit(state.currentUrl, state.title, isIncognito)
                }
            }
        }

        // Drive the floating bubble through BubbleStateResolver so every state
        // (IDLE/SCANNING/MEDIA_DETECTED/MULTIPLE_MEDIA/RESOLVING/READY/DOWNLOADING/ERROR)
        // is derived from real engine inputs rather than ad-hoc flags.
        viewLifecycleOwner.lifecycleScope.launch {
            val detection = kotlinx.coroutines.flow.combine(
                engine.resolvedResultsFlow,
                engine.detectedLinksFlow,
                engine.detectedMediaFlow,
                engine.isResolvingFlow,
                engine.scanStateFlow
            ) { resolved, links, domMedia, resolving, scanState ->
                val candidates = com.mediasaver.app.browser.model.BrowserCandidateAggregator
                    .buildDisplayCandidates(resolved, links)
                val hasResolvedSuccess = candidates.any {
                    it is com.mediasaver.app.browser.model.CandidateMediaResult.Success
                }
                DetectionSnapshot(
                    mediaCount = candidates.count {
                        it is com.mediasaver.app.browser.model.CandidateMediaResult.Success
                    },
                    isResolving = resolving,
                    scanState = scanState,
                    // DOM detections still pending only while nothing has resolved yet.
                    hasPendingDomMedia = domMedia.isNotEmpty() && !hasResolvedSuccess,
                    hasError = false,
                    activeDownloads = 0
                )
            }
            detection
                .combine(engine.lastErrorFlow) { snapshot, error ->
                    snapshot.copy(hasError = !error.isNullOrBlank())
                }
                .combine(downloadViewModel.activeAndQueuedDownloads) { snapshot, items ->
                    snapshot.copy(activeDownloads = items.size)
                }
                .collectLatest { snapshot ->
                    val state = BubbleStateResolver.resolve(
                        BubbleStateResolver.Input(
                            scanState = snapshot.scanState,
                            isResolving = snapshot.isResolving,
                            mediaCount = snapshot.mediaCount,
                            hasPendingDomMedia = snapshot.hasPendingDomMedia,
                            hasError = snapshot.hasError,
                            isDownloading = snapshot.activeDownloads > 0
                        )
                    )
                    val badgeCount = if (state == FloatingDownloadBubble.BubbleState.DOWNLOADING) {
                        snapshot.activeDownloads
                    } else {
                        snapshot.mediaCount
                    }
                    binding.floatingDownloadBubble.setBubbleState(state, badgeCount)
                }
        }

        // UI-PH-05: Observe blocked ad hosts and show counter chip
        viewLifecycleOwner.lifecycleScope.launch {
            engine.blockedAdHostsFlow.collectLatest { hosts ->
                if (hosts.isNotEmpty()) {
                    binding.chipAdBlocked.text = getString(R.string.ad_blocked_count, hosts.size)
                    binding.chipAdBlocked.visibility = View.VISIBLE
                    binding.chipAdBlocked.setOnClickListener {
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.blocked_ad_hosts_title)
                            .setMessage(hosts.distinct().joinToString("\n"))
                            .setPositiveButton(R.string.ok, null)
                            .show()
                    }
                } else {
                    binding.chipAdBlocked.visibility = View.GONE
                }
            }
        }
    }

    private fun updateAddressBarState(state: BrowserNavigationState) {
        if (state.currentUrl != lastAddressUrl) {
            if (state.isLoading || addressBarState.mode == BrowserAddressBarState.Mode.SUBMITTING) {
                addressBarState.onPageStarted(state.currentUrl)
            } else {
                addressBarState.onHistoryUrlChanged(state.currentUrl)
            }
        } else if (lastAddressIsLoading && !state.isLoading) {
            addressBarState.onPageFinished(state.currentUrl)
        }

        lastAddressUrl = state.currentUrl
        lastAddressIsLoading = state.isLoading
        renderAddressText()
    }

    private fun renderAddressText() {
        val text = if (
            addressBarState.mode == BrowserAddressBarState.Mode.VIEWING &&
            BrowserStartPage.isStartPageUrl(addressBarState.text)
        ) {
            ""
        } else {
            addressBarState.text
        }
        if (binding.etUrlOrSearch.text?.toString() != text) {
            isRenderingAddressText = true
            binding.etUrlOrSearch.setText(text)
            isRenderingAddressText = false
        }
    }

    private fun startAddressEditing() {
        addressBarState.startEditing(binding.etUrlOrSearch.text?.toString().orEmpty())
        renderAddressText()
    }

    private fun updateNavigationControlState() {
        val navigationState = browserViewModel.tabManager.getActiveEngine()?.navigationState?.value
        setNavigationButtonState(
            binding.btnBack,
            navigationState?.canGoBack == true,
            R.string.browser_back,
            R.string.browser_back_unavailable
        )
        setNavigationButtonState(
            binding.btnForward,
            navigationState?.canGoForward == true,
            R.string.browser_forward,
            R.string.browser_forward_unavailable
        )
    }

    private fun setNavigationButtonState(
        button: ImageButton,
        enabled: Boolean,
        enabledDescription: Int,
        disabledDescription: Int
    ) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.55f
        button.contentDescription = getString(if (enabled) enabledDescription else disabledDescription)
    }

    private fun updateForwardButtonVisibility() {
        val addressWidth = binding.etUrlOrSearch.width
        if (addressWidth <= 0) return

        val density = resources.displayMetrics.density
        val minimumAddressWidth = (128 * density + 0.5f).toInt()
        val forwardButtonWidth = (48 * density + 0.5f).toInt()
        val isVisible = binding.btnForward.visibility == View.VISIBLE
        val shouldBeVisible = if (isVisible) {
            addressWidth >= minimumAddressWidth
        } else {
            addressWidth - forwardButtonWidth >= minimumAddressWidth
        }

        if (shouldBeVisible != isVisible) {
            binding.btnForward.visibility = if (shouldBeVisible) View.VISIBLE else View.GONE
        }
    }

    private fun setupControls() {
        binding.etUrlOrSearch.doAfterTextChanged { text ->
            if (!isRenderingAddressText) {
                addressBarState.updateTypedText(text?.toString().orEmpty())
            }
        }
        binding.etUrlOrSearch.setOnClickListener {
            startAddressEditing()
        }
        binding.etUrlOrSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                startAddressEditing()
            } else {
                addressBarState.endEditing()
                renderAddressText()
            }
        }

        binding.etUrlOrSearch.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                val input = binding.etUrlOrSearch.text.toString().trim()
                if (input.isNotBlank()) {
                    val targetUrl = BrowserStartPage.resolveSearchOrUrl(input)
                    val engine = browserViewModel.tabManager.getActiveEngine()
                    if (engine != null) {
                        addressBarState.submit(targetUrl)?.let(engine::loadUrl)
                        renderAddressText()
                        hideKeyboard()
                    }
                }
                true
            } else {
                false
            }
        }

        binding.btnReload.setOnClickListener {
            val state = browserViewModel.tabManager.getActiveEngine()?.navigationState?.value
            if (state?.isLoading == true) {
                browserViewModel.tabManager.getActiveEngine()?.stopLoading()
            } else {
                browserViewModel.tabManager.getActiveEngine()?.reload()
            }
        }

        binding.btnBack.setOnClickListener {
            val engine = browserViewModel.tabManager.getActiveEngine()
            if (engine?.navigationState?.value?.canGoBack == true) {
                engine.goBack()
            }
        }
        binding.btnForward.setOnClickListener {
            val engine = browserViewModel.tabManager.getActiveEngine()
            if (engine?.navigationState?.value?.canGoForward == true) {
                engine.goForward()
            }
        }
        binding.btnOverflow.setOnClickListener { anchor ->
            showOverflowMenu(anchor)
        }

        binding.etUrlOrSearch.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateForwardButtonVisibility()
        }
        binding.etUrlOrSearch.post { updateForwardButtonVisibility() }

        // Tab count badge tap opens tab switcher sheet
        binding.tvTabCountBadge.setOnClickListener {
            TabSwitcherBottomSheetDialog().show(childFragmentManager, "TabSwitcher")
        }

        updateNavigationControlState()
    }

    /**
     * Setup the floating download bubble with all its behaviors.
     * Aligns Browser with Home's detection & download pipeline:
     * - Tap: opens DownloadBottomSheetDialog (same as Home) using the current page URL.
     * - Drop: opens DownloadBottomSheetDialog (same as Home) using the dropped URL.
     * - Long-press: opens detected links list (DOM-sniffed fallback for non-yt-dlp sites).
     * Migration note:
     * - Back/Forward: Browser history controls; system Back retains its existing Back/fallback behavior
     * - Home button: Moved to overflow menu
     * - Media download: Replaced by floating bubble tap → DownloadBottomSheetDialog
     * - Links: Merged into bubble badge; long-press bubble opens links list
     * - Tabs: Moved to URL bar trailing chip; tap opens tab switcher
     * - Overflow menu: Accessible from the always-visible toolbar menu button
     */
    private fun setupFloatingBubble() {
        val bubble = binding.floatingDownloadBubble
        val downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]

        // Optional disable setting (also toggleable from the overflow menu).
        // The bubble tap action remains available via the overflow menu entry.
        viewLifecycleOwner.lifecycleScope.launch {
            browserViewModel.bubbleEnabled.collectLatest { enabled ->
                if (enabled) bubble.show() else bubble.hide()
            }
        }

        // Tap: ALWAYS open the unified selection sheet.
        // Both yt-dlp resolution and DOM link extraction are triggered simultaneously.
        // The sheet shows DOM links immediately (fast) while yt-dlp scans in the background.
        // This mirrors Home's behaviour: any URL is a valid download target, resolved on-the-fly.
        bubble.onDownloadClickListener = {
            openDetectedMediaSheet()
        }

        // Long-press: open the detected links list (DOM-sniffed links only, no yt-dlp scan).
        // Spec: long-press → DetectedLinksBottomSheetDialog.
        bubble.onLongPressListener = {
            val engine = browserViewModel.tabManager.getActiveEngine()
            val currentUrl = engine?.navigationState?.value?.currentUrl
            if (engine != null && currentUrl != null &&
                currentUrl.isNotBlank() && !BrowserStartPage.isStartPageUrl(currentUrl)
            ) {

                // Trigger DOM link extraction so the sheet has data immediately.
                engine.extractLinks()

                val dialog = DetectedLinksBottomSheetDialog()
                dialog.show(childFragmentManager, "DetectedLinksBottomSheetDialog")
            }
        }

        // Bubble position persistence: save normalized position to ViewModel on every move
        bubble.onPositionChangedListener = { normX, normY ->
            browserViewModel.bubblePosition.value = Pair(normX, normY)
        }

        // Restore bubble position after view is laid out (survives rotation / tab switch)
        binding.root.post {
            browserViewModel.bubblePosition.value?.let { (normX, normY) ->
                bubble.setNormalizedPosition(normX, normY)
            }
        }

        // Drop handler: route to unified pipeline using the dropped URL
        bubble.onDropListener = { url: String ->
            if (url.isNotBlank()) {
                // Use the unified pipeline: create ResultItem from dropped URL and navigate to
                // DownloadBottomSheetDialog, exactly like Home does.
                val resultItem = downloadViewModel.createEmptyResultItem(url)
                showDownloadBottomSheet(resultItem, downloadCardViewModel)
            }
        }
    }

    /**
     * Open the detected-media flow for the current page.
     * Shared by the floating bubble tap and the overflow-menu alternative so both
     * entry points behave identically (and identically to Home's sheet).
     */
    private fun openDetectedMediaSheet() {
        val engine = browserViewModel.tabManager.getActiveEngine()
        val currentUrl = engine?.navigationState?.value?.currentUrl

        if (engine == null || currentUrl.isNullOrBlank() || BrowserStartPage.isStartPageUrl(currentUrl)) {
            return
        }

        val downloadCardViewModel =
            ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]

        if (com.mediasaver.app.browser.resolve.ExtractorSupportRegistry.isSupportedSingleItem(currentUrl)) {
            // Supported single item (any yt-dlp extractor or NewPipe service):
            // route directly through the same DownloadBottomSheetDialog Home uses.
            val resolvedItem = engine.resolvedResultsFlow.value
                .filterIsInstance<com.mediasaver.app.browser.model.CandidateMediaResult.Success>()
                .firstOrNull { it.item.url == currentUrl }
                ?.item
                ?: downloadViewModel.createEmptyResultItem(currentUrl)
            showDownloadBottomSheet(resolvedItem, downloadCardViewModel)
        } else {
            // Fire detection if not currently scanning and no valid results have been resolved yet
            val hasResolved = com.mediasaver.app.browser.model.BrowserCandidateAggregator
                .buildDisplayCandidates(engine.resolvedResultsFlow.value, engine.detectedLinksFlow.value)
                .isNotEmpty()
            val currentScanState = engine.scanStateFlow.value
            if (!hasResolved && !engine.isResolvingFlow.value &&
                (currentScanState == com.mediasaver.app.browser.lifecycle.ScanState.DONE ||
                        currentScanState == com.mediasaver.app.browser.lifecycle.ScanState.CANCELLED ||
                        currentScanState == com.mediasaver.app.browser.lifecycle.ScanState.IDLE)
            ) {
                engine.rescan()
            } else {
                engine.resolvePage()
            }
            engine.extractLinks()

            // Open the unified selection sheet backed by resolved results and finite scan lifecycle.
            val dialog = DetectedMediaBottomSheetDialog.newInstance(currentUrl)
            dialog.show(childFragmentManager, "DetectedMediaBottomSheetDialog")
        }
    }

    /**
     * Navigate to DownloadBottomSheetDialog using the same pattern as HomeFragment.
     * This ensures Browser = Home in terms of detection and download capabilities.
     */
    private fun showDownloadBottomSheet(resultItem: ResultItem, downloadCardViewModel: DownloadCardViewModel) {
        // Check if dialog is already in the back stack to avoid duplicates
        val navController = findNavController()
        val alreadyOpen = navController.currentBackStack.value
            .any { it.destination.id == R.id.downloadBottomSheetDialog }
        if (alreadyOpen) return

        // Set the result item on the shared ViewModel (same as HomeFragment)
        downloadCardViewModel.setResultItem(resultItem)
        downloadCardViewModel.setDownloadItem(null)

        // Determine download type from preferences
        val type = downloadViewModel.getDownloadType(DownloadType.video, resultItem.url)

        // Navigate to the same dialog Home uses
        val bundle = bundleOf(
            "type" to type
        )
        navController.navigate(R.id.downloadBottomSheetDialog, bundle)
    }

    private fun showOverflowMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        if (binding.btnForward.visibility != View.VISIBLE) {
            val canGoForward = browserViewModel.tabManager.getActiveEngine()
                ?.navigationState?.value?.canGoForward == true
            popup.menu.add(0, 6, 0, R.string.browser_forward).isEnabled = canGoForward
        }
        popup.menu.add(0, 1, 1, R.string.new_tab)
        val privateItem = popup.menu.add(0, 2, 2, R.string.new_incognito_tab)
        if (!browserViewModel.tabManager.canCreatePrivateTab()) {
            privateItem.isEnabled = false
        }
        popup.menu.add(0, 3, 3, R.string.desktop_site)
        popup.menu.add(0, 4, 4, R.string.clear_history)
        popup.menu.add(0, 5, 5, R.string.home)
        popup.menu.add(0, 8, 7, R.string.browser_download_media)
        val bubbleItem = popup.menu.add(0, 7, 8, R.string.browser_download_bubble).apply {
            isCheckable = true
            isChecked = browserViewModel.bubbleEnabled.value
        }

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                6 -> {
                    val engine = browserViewModel.tabManager.getActiveEngine()
                    if (engine?.navigationState?.value?.canGoForward == true) {
                        engine.goForward()
                    }
                    true
                }

                1 -> {
                    val tab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = false)
                    attachEngineView(tab.id)
                    true
                }

                2 -> {
                    if (!browserViewModel.tabManager.canCreatePrivateTab()) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            "Private browsing requires Android System WebView with multi-profile support.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val tab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = true)
                        attachEngineView(tab.id)
                    }
                    true
                }

                3 -> {
                    browserViewModel.tabManager.getActiveEngine()?.setDesktopMode(true)
                    true
                }

                4 -> {
                    viewLifecycleOwner.lifecycleScope.launch {
                        browserViewModel.browserRepository.clearHistory()
                    }
                    true
                }

                5 -> {
                    // Home action relocated from deleted toolbar
                    browserViewModel.tabManager.getActiveEngine()?.loadUrl(BrowserStartPage.START_PAGE_URL)
                    true
                }

                7 -> {
                    val enabled = !browserViewModel.bubbleEnabled.value
                    browserViewModel.setBubbleEnabled(enabled)
                    item.isChecked = enabled
                    true
                }

                8 -> {
                    openDetectedMediaSheet()
                    true
                }

                else -> false
            }
        }
        popup.show()
    }

    private fun setupBackNavigation() {
        backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val engine = browserViewModel.tabManager.getActiveEngine()
                if (engine != null && engine.navigationState.value.canGoBack) {
                    engine.goBack()
                } else {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback!!)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        backCallback?.remove()

        // Detach the active WebView from its container without destroying it.
        // The WebView remains in memory, held by the activity-scoped BrowserViewModel,
        // so it can be reattached when the user returns to the Browser tab.
        val activeTabId = browserViewModel.tabManager.activeTabId.value
        if (activeTabId != null) {
            browserViewModel.tabManager.detachWebView(activeTabId)
        }

        _binding = null
    }

    private fun hideKeyboard() {
        binding.etUrlOrSearch.clearFocus()
        val imm = requireContext().getSystemService(InputMethodManager::class.java)
        imm.hideSoftInputFromWindow(binding.etUrlOrSearch.windowToken, 0)
    }
}

