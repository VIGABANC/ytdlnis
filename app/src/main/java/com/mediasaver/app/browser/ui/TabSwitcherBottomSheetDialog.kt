package com.mediasaver.app.browser.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.mediasaver.app.R
import com.mediasaver.app.browser.engine.BrowserTabManager
import com.mediasaver.app.browser.model.BrowserTab
import com.mediasaver.app.databinding.DialogBrowserTabSwitcherBinding
import com.mediasaver.app.databinding.ItemBrowserTabBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * BottomSheetDialogFragment that displays all open browser tabs.
 * Allows switching between tabs, closing tabs, and opening new tabs.
 */
class TabSwitcherBottomSheetDialog : BottomSheetDialogFragment() {

    private lateinit var tabManager: BrowserTabManager

    private fun selectTab(tabId: String) {
        tabManager.selectTab(tabId)
        (parentFragment as? BrowserFragment)?.attachEngineViewFromDialog(tabId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tabManager = ViewModelProvider(requireActivity(), BrowserViewModel.Factory(requireContext()))[BrowserViewModel::class.java].tabManager
    }

    private var _binding: DialogBrowserTabSwitcherBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: TabAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogBrowserTabSwitcherBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = TabAdapter(
            activeTabIdProvider = { tabManager.activeTabId.value },
            onTabClick = { tab ->
                tabManager.selectTab(tab.id)
                selectTab(tab.id)
                dismiss()
            },
            onCloseClick = { tab ->
                tabManager.closeTab(tab.id)
                if (tabManager.tabs.value.isEmpty()) {
                    val newTab = tabManager.createTab()
                    selectTab(newTab.id)
                    dismiss()
                }
            }
        )

        binding.rvTabs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTabs.adapter = adapter

        binding.btnCloseSwitcher.setOnClickListener { dismiss() }

        binding.btnNewTabHeader.setOnClickListener {
            val tab = tabManager.createTab()
            selectTab(tab.id)
            dismiss()
        }

        binding.btnNewTab.setOnClickListener {
            val tab = tabManager.createTab()
            selectTab(tab.id)
            dismiss()
        }

        binding.btnNewIncognitoTab.isEnabled = tabManager.canCreatePrivateTab()
        binding.btnNewIncognitoTab.setOnClickListener {
            if (tabManager.canCreatePrivateTab()) {
                val tab = tabManager.createTab(isIncognito = true)
                selectTab(tab.id)
                dismiss()
            }
        }

        binding.btnEmptyNewTab.setOnClickListener {
            val tab = tabManager.createTab()
            selectTab(tab.id)
            dismiss()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            tabManager.tabs.collectLatest { tabs ->
                binding.tvSwitcherTitle.text = "${getString(R.string.tabs)} (${tabs.size})"
                binding.layoutEmptyTabs.visibility = if (tabs.isEmpty()) View.VISIBLE else View.GONE
                binding.rvTabs.visibility = if (tabs.isEmpty()) View.GONE else View.VISIBLE
                adapter.submitList(tabs)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class TabAdapter(
        private val activeTabIdProvider: () -> String?,
        private val onTabClick: (BrowserTab) -> Unit,
        private val onCloseClick: (BrowserTab) -> Unit
    ) : ListAdapter<BrowserTab, TabAdapter.TabViewHolder>(TabDiffCallback()) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabViewHolder {
            val binding = ItemBrowserTabBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return TabViewHolder(binding)
        }

        override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
            holder.bind(getItem(position))
        }

        inner class TabViewHolder(
            private val itemBinding: ItemBrowserTabBinding
        ) : RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(tab: BrowserTab) {
                val title = if (tab.title.isNotBlank()) tab.title else if (tab.url.isNotBlank()) tab.url else itemBinding.root.context.getString(R.string.new_tab)
                itemBinding.tvTabTitle.text = title
                itemBinding.tvTabUrl.text = if (tab.url.isNotBlank()) tab.url else "about:blank"
                itemBinding.ivIncognitoBadge.visibility = if (tab.isIncognito) View.VISIBLE else View.GONE

                val isActive = tab.id == activeTabIdProvider()
                itemBinding.root.isSelected = isActive

                itemBinding.root.setOnClickListener { onTabClick(tab) }
                itemBinding.btnCloseTab.setOnClickListener { onCloseClick(tab) }
            }
        }
    }

    private class TabDiffCallback : DiffUtil.ItemCallback<BrowserTab>() {
        override fun areItemsTheSame(oldItem: BrowserTab, newItem: BrowserTab): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: BrowserTab, newItem: BrowserTab): Boolean =
            oldItem == newItem
    }
}
