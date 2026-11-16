package com.deniscerri.ytdl.browser.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.PopupMenu
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.browser.data.BrowserRepository
import com.deniscerri.ytdl.browser.engine.BrowserTabManager
import com.deniscerri.ytdl.database.viewmodel.DownloadViewModel
import com.deniscerri.ytdl.databinding.FragmentBrowserBinding
import com.deniscerri.ytdl.util.Extensions.isURL
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BrowserFragment : Fragment() {

    private var _binding: FragmentBrowserBinding? = null
    private val binding get() = _binding!!

    private lateinit var tabManager: BrowserTabManager
    private lateinit var browserRepository: BrowserRepository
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
        val context = requireContext()
        tabManager = BrowserTabManager(context)
        browserRepository = BrowserRepository(context)
        downloadViewModel = ViewModelProvider(requireActivity())[DownloadViewModel::class.java]

        setupInitialTab()
        setupControls()
        setupBackNavigation()
    }

    private fun setupInitialTab() {
        val tab = tabManager.createTab("https://duckduckgo.com", isIncognito = false)
        attachEngineView(tab.id)
    }

    private fun attachEngineView(tabId: String) {
        val engine = tabManager.getEngine(tabId) ?: return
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

    private fun observeEngine(engine: com.deniscerri.ytdl.browser.engine.BrowserEngine, tabId: String) {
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

                if (!binding.etUrlOrSearch.hasFocus() && state.currentUrl.isNotBlank()) {
                    binding.etUrlOrSearch.setText(state.currentUrl)
                }

                binding.ivSecurityStatus.setImageResource(
                    if (state.isSecure) R.drawable.ic_lock else R.drawable.ic_warning_shield
                )

                if (!state.isLoading && state.currentUrl.isNotBlank()) {
                    val tab = tabManager.tabs.value.find { it.id == tabId }
                    val isIncognito = tab?.isIncognito ?: false
                    browserRepository.recordVisit(state.currentUrl, state.title, isIncognito)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            engine.detectedMediaFlow.collectLatest { mediaList ->
                val eligibleCount = mediaList.count { !it.isProtected }
                if (mediaList.isNotEmpty()) {
                    binding.tvMediaBadge.text = mediaList.size.toString()
                    binding.tvMediaBadge.visibility = View.VISIBLE
                } else {
                    binding.tvMediaBadge.visibility = View.GONE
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
                    val targetUrl = if (input.isURL()) {
                        if (!input.startsWith("http://") && !input.startsWith("https://")) {
                            "https://$input"
                        } else input
                    } else {
                        "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(input, "UTF-8")
                    }
                    tabManager.getActiveEngine()?.loadUrl(targetUrl)
                    binding.etUrlOrSearch.clearFocus()
                }
                true
            } else {
                false
            }
        }

        binding.btnBack.setOnClickListener {
            tabManager.getActiveEngine()?.goBack()
        }

        binding.btnForward.setOnClickListener {
            tabManager.getActiveEngine()?.goForward()
        }

        binding.btnReload.setOnClickListener {
            val state = tabManager.getActiveEngine()?.navigationState?.value
            if (state?.isLoading == true) {
                tabManager.getActiveEngine()?.stopLoading()
            } else {
                tabManager.getActiveEngine()?.reload()
            }
        }

        binding.btnHome.setOnClickListener {
            tabManager.getActiveEngine()?.loadUrl("https://duckduckgo.com")
        }

        binding.btnMediaContainer.setOnClickListener {
            val mediaList = tabManager.getActiveEngine()?.detectedMediaFlow?.value ?: emptyList()
            val dialog = DetectedMediaBottomSheetDialog(mediaList, downloadViewModel)
            dialog.show(childFragmentManager, "DetectedMediaBottomSheetDialog")
        }

        binding.btnTabsContainer.setOnClickListener {
            val activeTabId = tabManager.activeTabId.value
            val isCurrentIncognito = tabManager.tabs.value.find { it.id == activeTabId }?.isIncognito ?: false
            val targetIncognito = isCurrentIncognito && tabManager.canCreatePrivateTab()
            val newTab = tabManager.createTab("https://duckduckgo.com", isIncognito = targetIncognito)
            attachEngineView(newTab.id)
            binding.tvTabCountBadge.text = tabManager.tabs.value.size.toString()
        }

        binding.btnMenu.setOnClickListener { v ->
            showOverflowMenu(v)
        }
    }

    private fun showOverflowMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, R.string.new_tab)
        val privateItem = popup.menu.add(0, 2, 1, R.string.new_incognito_tab)
        if (!tabManager.canCreatePrivateTab()) {
            privateItem.isEnabled = false
        }
        popup.menu.add(0, 3, 2, R.string.desktop_site)
        popup.menu.add(0, 4, 3, R.string.clear_history)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    val tab = tabManager.createTab("https://duckduckgo.com", isIncognito = false)
                    attachEngineView(tab.id)
                    binding.tvTabCountBadge.text = tabManager.tabs.value.size.toString()
                    true
                }
                2 -> {
                    // PROVISIONAL: Pending owner decision in ENGINE_DECISION_RECORD.md regarding fallback behavior on unsupported devices
                    if (!tabManager.canCreatePrivateTab()) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            "Private browsing requires Android System WebView with multi-profile support.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val tab = tabManager.createTab("https://duckduckgo.com", isIncognito = true)
                        attachEngineView(tab.id)
                        binding.tvTabCountBadge.text = tabManager.tabs.value.size.toString()
                    }
                    true
                }
                3 -> {
                    tabManager.getActiveEngine()?.setDesktopMode(true)
                    true
                }
                4 -> {
                    viewLifecycleOwner.lifecycleScope.launch {
                        browserRepository.clearHistory()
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
                val engine = tabManager.getActiveEngine()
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
        tabManager.destroy()
        _binding = null
    }
}

