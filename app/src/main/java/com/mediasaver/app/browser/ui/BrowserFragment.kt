package com.mediasaver.app.browser.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.PopupMenu
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.mediasaver.app.R
import com.mediasaver.app.browser.util.BrowserStartPage
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.databinding.FragmentBrowserBinding
import com.mediasaver.app.util.Extensions.isURL
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BrowserFragment : Fragment() {

    private var _binding: FragmentBrowserBinding? = null
    private val binding get() = _binding!!

    private lateinit var browserViewModel: BrowserViewModel
    private lateinit var downloadViewModel: DownloadViewModel

    private var backCallback: OnBackPressedCallback? = null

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
        browserViewModel = ViewModelProvider(requireActivity(), BrowserViewModel.Factory(requireContext()))[BrowserViewModel::class.java]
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
        setupControls()
        setupBackNavigation()
        observeTabCount()
    }

    private fun observeTabCount() {
        viewLifecycleOwner.lifecycleScope.launch {
            browserViewModel.tabManager.tabs.collectLatest { tabs ->
                binding.tvTabCountBadge.text = tabs.size.toString()
            }
        }
    }

    private fun setupInitialTab() {
        val tab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = false)
        attachEngineView(tab.id)
    }

    private fun attachEngineView(tabId: String) {
        val engine = browserViewModel.tabManager.getEngine(tabId) ?: return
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

    private fun observeEngine(engine: com.mediasaver.app.browser.engine.BrowserEngine, tabId: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            engine.navigationState.collectLatest { state ->
                binding.btnBack.isEnabled = state.canGoBack
                binding.btnForward.isEnabled = state.canGoForward

                if (state.isLoading) {
                    binding.browserProgress.visibility = View.VISIBLE
                    binding.browserProgress.progress = state.progress
                    binding.btnReload.setImageResource(R.drawable.baseline_close_24)
                } else {
                    binding.browserProgress.visibility = View.GONE
                    binding.btnReload.setImageResource(R.drawable.ic_refresh)
                }

                if (!binding.etUrlOrSearch.hasFocus()) {
                    val displayUrl = if (BrowserStartPage.isStartPageUrl(state.currentUrl)) {
                        ""
                    } else {
                        state.currentUrl
                    }
                    binding.etUrlOrSearch.setText(displayUrl)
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

        // Observe resolved results from server-side extraction only (same pipeline as Home)
        viewLifecycleOwner.lifecycleScope.launch {
            engine.resolvedResultsFlow.collectLatest { resolvedResults ->
                if (resolvedResults.isNotEmpty()) {
                    binding.tvMediaBadge.text = resolvedResults.size.toString()
                    binding.tvMediaBadge.visibility = View.VISIBLE
                } else {
                    binding.tvMediaBadge.visibility = View.GONE
                }
            }
        }

        // Observe detected links and update badge
        viewLifecycleOwner.lifecycleScope.launch {
            engine.detectedLinksFlow.collectLatest { links ->
                if (links.isNotEmpty()) {
                    binding.tvLinksBadge.text = links.size.toString()
                    binding.tvLinksBadge.visibility = View.VISIBLE
                } else {
                    binding.tvLinksBadge.visibility = View.GONE
                }
            }
        }
    }

    private fun setupControls() {
        binding.etUrlOrSearch.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                val input = binding.etUrlOrSearch.text.toString().trim()
                if (input.isNotBlank()) {
                    val targetUrl = BrowserStartPage.resolveSearchOrUrl(input)
                    browserViewModel.tabManager.getActiveEngine()?.loadUrl(targetUrl)
                    hideKeyboard()
                }
                true
            } else {
                false
            }
        }

        binding.btnBack.setOnClickListener {
            browserViewModel.tabManager.getActiveEngine()?.goBack()
        }

        binding.btnForward.setOnClickListener {
            browserViewModel.tabManager.getActiveEngine()?.goForward()
        }

        binding.btnReload.setOnClickListener {
            val state = browserViewModel.tabManager.getActiveEngine()?.navigationState?.value
            if (state?.isLoading == true) {
                browserViewModel.tabManager.getActiveEngine()?.stopLoading()
            } else {
                browserViewModel.tabManager.getActiveEngine()?.reload()
            }
        }

        binding.btnHome.setOnClickListener {
            browserViewModel.tabManager.getActiveEngine()?.loadUrl(BrowserStartPage.START_PAGE_URL)
        }

        binding.btnMediaContainer.setOnClickListener {
            val engine = browserViewModel.tabManager.getActiveEngine() ?: return@setOnClickListener
            // Trigger a fresh extraction on demand (same pipeline as Home)
            engine.resolvePage()

            val downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]
            val dialog = DetectedMediaBottomSheetDialog(
                engine.resolvedResultsFlow,
                engine.isResolvingFlow,
                downloadViewModel,
                downloadCardViewModel
            )
            dialog.show(childFragmentManager, "DetectedMediaBottomSheetDialog")
        }

        binding.btnLinksContainer.setOnClickListener {
            val engine = browserViewModel.tabManager.getActiveEngine() ?: return@setOnClickListener
            // Trigger a fresh link extraction
            engine.extractLinks()

            val dialog = DetectedLinksBottomSheetDialog(
                engine.detectedLinksFlow
            )
            dialog.show(childFragmentManager, "DetectedLinksBottomSheetDialog")
        }

        binding.btnTabsContainer.setOnClickListener {
            val activeTabId = browserViewModel.tabManager.activeTabId.value
            val isCurrentIncognito = browserViewModel.tabManager.tabs.value.find { it.id == activeTabId }?.isIncognito ?: false
            val targetIncognito = isCurrentIncognito && browserViewModel.tabManager.canCreatePrivateTab()
            val newTab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = targetIncognito)
            attachEngineView(newTab.id)
        }

        binding.btnMenu.setOnClickListener { v ->
            showOverflowMenu(v)
        }
    }

    private fun showOverflowMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, R.string.new_tab)
        val privateItem = popup.menu.add(0, 2, 1, R.string.new_incognito_tab)
        if (!browserViewModel.tabManager.canCreatePrivateTab()) {
            privateItem.isEnabled = false
        }
        popup.menu.add(0, 3, 2, R.string.desktop_site)
        popup.menu.add(0, 4, 3, R.string.clear_history)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    val tab = browserViewModel.tabManager.createTab("mediastart://newtab", isIncognito = false)
                    attachEngineView(tab.id)
                    true
                }
                2 -> {
                    // PROVISIONAL: Pending owner decision in ENGINE_DECISION_RECORD.md regarding fallback behavior on unsupported devices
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

