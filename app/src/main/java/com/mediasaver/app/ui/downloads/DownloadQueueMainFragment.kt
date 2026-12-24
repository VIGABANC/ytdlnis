package com.mediasaver.app.ui.downloads

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.PopupMenu
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.tabs.TabLayout
import com.mediasaver.app.MainActivity
import com.mediasaver.app.R
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.HistoryItem
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.database.viewmodel.HistoryViewModel
import com.mediasaver.app.util.FileUtil
import com.mediasaver.app.util.NavbarUtil
import com.mediasaver.app.util.NotificationUtil
import com.mediasaver.app.util.UiUtil
import com.mediasaver.app.util.WorkerEventBus
import com.mediasaver.app.util.DownloadManagerSummaryFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Snaptube-style Unified Single-Page Download Manager.
 *
 * All downloads live together on ONE clean scrollable page:
 * - Section 1: "Téléchargement (X)" — Active, paused, and queued downloads with 1-tap Play/Pause
 * - Section 2: "Téléchargé" — Completed downloads with thumbnail, duration badge, and file size
 * - Global top actions: "Tout continuer" / "Tout suspendre", Clear
 */
class DownloadQueueMainFragment : Fragment() {

    private lateinit var downloadViewModel: DownloadViewModel
    private lateinit var historyViewModel: HistoryViewModel
    private lateinit var downloadCardViewModel: DownloadCardViewModel
    private lateinit var topAppBar: MaterialToolbar
    private lateinit var summaryText: TextView
    private lateinit var managerTabs: TabLayout
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: UnifiedDownloadAdapter
    private lateinit var mainActivity: MainActivity
    private lateinit var notificationUtil: NotificationUtil
    private lateinit var sharedPreferences: SharedPreferences

    private var anyActiveDownloads = false
    private var selectedSection = 0
    private var activeItems: List<DownloadItem> = emptyList()
    private var completedItems: List<HistoryItem> = emptyList()
    private var failedItems: List<DownloadItem> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        mainActivity = activity as MainActivity
        notificationUtil = NotificationUtil(mainActivity)
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        return inflater.inflate(R.layout.fragment_download_queue_main_screen, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        downloadViewModel = ViewModelProvider(requireActivity())[DownloadViewModel::class.java]
        historyViewModel = ViewModelProvider(requireActivity())[HistoryViewModel::class.java]
        downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]

        topAppBar = view.findViewById(R.id.downloads_toolbar)
        summaryText = view.findViewById(R.id.downloads_summary)
        managerTabs = view.findViewById(R.id.downloads_tabs)
        val isInNavBar = NavbarUtil.getNavBarItems(requireActivity()).any { n -> n.itemId == R.id.downloadQueueMainFragment && n.isVisible }
        if (isInNavBar) {
            topAppBar.navigationIcon = null
        } else {
            mainActivity.hideBottomNavigation()
        }
        topAppBar.setNavigationOnClickListener {
            mainActivity.onBackPressedDispatcher.onBackPressed()
        }

        setupRecyclerView(view)
        setupTabs()
        initMenu()
        observeData()
        observeWorkerEvents()
    }

    private fun setupRecyclerView(view: View) {
        recyclerView = view.findViewById(R.id.rvUnifiedDownloads)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())

        adapter = UnifiedDownloadAdapter(
            onPlayPauseClick = { item ->
                handlePlayPause(item)
            },
            onCancelClick = { item ->
                handleCancel(item)
            },
            onCompletedItemClick = { historyItem ->
                handleCompletedItemClick(historyItem)
            },
            onCompletedMoreClick = { historyItem, anchor ->
                showCompletedItemMenu(historyItem, anchor)
            },
            onHistoryClearClick = {
                handleHistoryClear()
            },
            onFailedRetry = { item ->
                downloadViewModel.reQueueDownloadItems(listOf(item.id))
            }
        )

        recyclerView.adapter = adapter
    }

    private fun handlePlayPause(item: DownloadItem) {
        val isPaused = item.status == DownloadRepository.Status.Paused.toString() ||
                item.status == DownloadRepository.Status.QueuedPaused.toString()
        val isQueued = item.status == DownloadRepository.Status.Queued.toString()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (isPaused || isQueued) {
                    downloadViewModel.resumeDownload(item.id)
                } else {
                    withContext(Dispatchers.IO) {
                        downloadViewModel.pauseDownload(item.id)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("DownloadQueueMain", "Error toggling play/pause for download ${item.id}", e)
            }
        }
    }

    private fun handleCancel(item: DownloadItem) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    downloadViewModel.cancelDownload(item.id)
                }
            } catch (e: Exception) {
                android.util.Log.e("DownloadQueueMain", "Error cancelling download ${item.id}", e)
            }
        }
    }

    private fun handleToggleAll() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (anyActiveDownloads) {
                    downloadViewModel.pauseAllDownloads()
                } else {
                    downloadViewModel.resumeAllDownloads()
                }
            } catch (e: Exception) {
                android.util.Log.e("DownloadQueueMain", "Error toggling all downloads", e)
            }
        }
    }

    private fun handleCompletedItemClick(historyItem: HistoryItem) {
        val path = historyItem.downloadPath.firstOrNull()
        if (!path.isNullOrBlank()) {
            FileUtil.openFileIntent(requireActivity(), path)
        }
    }

    private fun showCompletedItemMenu(historyItem: HistoryItem, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, R.string.open_file)
        popup.menu.add(0, 2, 1, R.string.share)
        popup.menu.add(0, 3, 2, R.string.Remove)

        popup.setOnMenuItemClickListener { menuItem ->
            val path = historyItem.downloadPath.firstOrNull()
            when (menuItem.itemId) {
                1 -> {
                    if (!path.isNullOrBlank()) {
                        FileUtil.openFileIntent(requireActivity(), path)
                    }
                    true
                }
                2 -> {
                    if (!path.isNullOrBlank()) {
                        FileUtil.shareFileIntent(requireContext(), listOf(path))
                    }
                    true
                }
                3 -> {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.Remove)
                        .setMessage(R.string.delete_file_too)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            historyViewModel.delete(historyItem, deleteFile = true)
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun handleHistoryClear() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.clear)
            .setMessage(R.string.confirm_delete_history_desc)
            .setPositiveButton(R.string.confirm_delete_history) { _, _ ->
                historyViewModel.deleteAll(deleteFile = false)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            combine(
                downloadViewModel.activeAndQueuedDownloads,
                downloadViewModel.completedHistoryDownloads,
                downloadViewModel.failedDownloads
            ) { activeList, historyList, failedList ->
                anyActiveDownloads = activeList.any { it.status == DownloadRepository.Status.Active.toString() }
                Triple(activeList, historyList, failedList)
            }.collectLatest { snapshot ->
                activeItems = snapshot.first
                completedItems = snapshot.second
                failedItems = snapshot.third
                updateTabs()
                renderSelectedSection()
            }
        }
    }

    private fun setupTabs() {
        managerTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                selectedSection = tab.position
                renderSelectedSection()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        repeat(3) { managerTabs.addTab(managerTabs.newTab()) }
    }

    private fun updateTabs() {
        managerTabs.getTabAt(0)?.text = "${getString(R.string.downloads_tab_active)} (${activeItems.size})"
        managerTabs.getTabAt(1)?.text = "${getString(R.string.downloads_tab_completed)} (${completedItems.size})"
        managerTabs.getTabAt(2)?.text = "${getString(R.string.downloads_tab_failed)} (${failedItems.size})"
    }

    private fun renderSelectedSection() {
        val list = mutableListOf<UnifiedDownloadListItem>()
        when (selectedSection) {
            1 -> if (completedItems.isNotEmpty()) {
                list.add(UnifiedDownloadListItem.CompletedHeader(completedItems.size))
                completedItems.forEach { list.add(UnifiedDownloadListItem.CompletedItem(it)) }
            }
            2 -> if (failedItems.isNotEmpty()) {
                list.add(UnifiedDownloadListItem.FailedHeader(failedItems.size))
                failedItems.forEach { list.add(UnifiedDownloadListItem.FailedItem(it)) }
            }
            else -> if (activeItems.isNotEmpty()) {
                list.add(UnifiedDownloadListItem.ActiveHeader(activeItems.size, !anyActiveDownloads))
                activeItems.forEach { list.add(UnifiedDownloadListItem.ActiveItem(it)) }
            }
        }
        if (list.isEmpty()) list.add(UnifiedDownloadListItem.EmptyState)

        updateToolbarMenu(selectedSection == 0 && activeItems.isNotEmpty(), anyActiveDownloads)
        val downloading = activeItems.filter { it.status == DownloadRepository.Status.Active.toString() }
        val eta = downloading.map { it.etaSeconds }.filter { it >= 0 }.maxOrNull()
        summaryText.text = if (activeItems.isEmpty()) {
            getString(R.string.no_active_downloads)
        } else {
            getString(
                R.string.download_manager_summary,
                activeItems.size,
                DownloadManagerSummaryFormatter.formatSpeed(downloading.sumOf { it.bytesPerSecond }),
                eta?.let { "$it s" } ?: "—"
            )
        }
        adapter.submitList(list)
    }

    private fun updateToolbarMenu(hasItems: Boolean, isDownloading: Boolean) {
        val resumePauseItem = topAppBar.menu.findItem(R.id.action_pause_resume_all)
        if (resumePauseItem != null) {
            resumePauseItem.isVisible = hasItems
            if (isDownloading) {
                resumePauseItem.setIcon(R.drawable.ic_pause_24)
                resumePauseItem.setTitle(R.string.pause_all)
            } else {
                resumePauseItem.setIcon(R.drawable.ic_play_arrow_24)
                resumePauseItem.setTitle(R.string.resume_all)
            }
        }
    }

    private fun observeWorkerEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WorkerEventBus.events.collectLatest { event ->
                    val progressBar = recyclerView.findViewWithTag<LinearProgressIndicator>("${event.downloadItemID}##progress")
                    val tvProgress = recyclerView.findViewWithTag<TextView>("${event.downloadItemID}##progressText")
                    val tvStatus = recyclerView.findViewWithTag<TextView>("${event.downloadItemID}##statusText")

                    // Phase label comes from the real engine output line
                    // (merging/converting/saving), never from a timer.
                    val phaseLabel = when (com.mediasaver.app.work.DownloadPhaseResolver.phaseFromOutputLine(event.output)) {
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.MERGING -> getString(R.string.phase_merging)
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.CONVERTING -> getString(R.string.phase_converting)
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.SAVING -> getString(R.string.phase_saving)
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.WAITING -> getString(R.string.phase_waiting)
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.DOWNLOADING -> getString(R.string.downloading)
                        com.mediasaver.app.work.DownloadPhaseResolver.Phase.RESOLVING -> getString(R.string.resolving_media)
                        null -> null
                    }

                    requireActivity().runOnUiThread {
                        try {
                            if (event.progress in 0..100) {
                                progressBar?.setProgressCompat(event.progress, true)
                                tvProgress?.text = "${event.progress} %"
                            }
                            if (phaseLabel != null) {
                                tvStatus?.text = phaseLabel
                            }
                        } catch (ignored: Exception) {}
                    }
                }
            }
        }
    }

    private fun initMenu() {
        topAppBar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_pause_resume_all -> {
                    handleToggleAll()
                    true
                }
                R.id.clear_all -> {
                    UiUtil.showGenericDeleteAllDialog(requireContext()) {
                        downloadViewModel.deleteAll()
                    }
                    true
                }
                R.id.view_scheduled -> {
                    showSubFragmentSheet(
                        DownloadStatusListFragment.newInstance(DownloadStatusListFragment.Mode.SCHEDULED),
                        getString(R.string.scheduled)
                    )
                    true
                }
                R.id.view_errored -> {
                    showSubFragmentSheet(
                        DownloadStatusListFragment.newInstance(DownloadStatusListFragment.Mode.ERRORED),
                        getString(R.string.errored)
                    )
                    true
                }
                R.id.view_cancelled -> {
                    showSubFragmentSheet(
                        DownloadStatusListFragment.newInstance(DownloadStatusListFragment.Mode.CANCELLED),
                        getString(R.string.cancelled)
                    )
                    true
                }
                R.id.view_saved -> {
                    showSubFragmentSheet(
                        DownloadStatusListFragment.newInstance(DownloadStatusListFragment.Mode.SAVED),
                        getString(R.string.saved)
                    )
                    true
                }
                else -> false
            }
        }
    }

    private fun showSubFragmentSheet(fragment: Fragment, title: String) {
        // Uses SubFragmentSheetDialog so the FragmentContainerView lives inside the
        // BottomSheetDialogFragment's own view hierarchy, avoiding the
        // IllegalArgumentException from childFragmentManager.replace on a Dialog-owned view.
        SubFragmentSheetDialog.show(childFragmentManager, fragment, title)
    }

    fun scrollToActive() {
        recyclerView.smoothScrollToPosition(0)
    }
}
