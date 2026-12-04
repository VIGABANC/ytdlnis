package com.mediasaver.app.ui.downloads

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.paging.PagingData
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mediasaver.app.R
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.DownloadItemSimple
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.database.viewmodel.DownloadCardViewModel
import com.mediasaver.app.database.viewmodel.DownloadViewModel
import com.mediasaver.app.database.viewmodel.YTDLPViewModel
import com.mediasaver.app.ui.adapter.GenericDownloadAdapter
import com.mediasaver.app.util.DragSelectTouchListener
import com.mediasaver.app.util.Extensions.enableFastScroll
import com.mediasaver.app.util.Extensions.forceFastScrollMode
import com.mediasaver.app.util.Extensions.toListString
import com.mediasaver.app.util.UiUtil
import it.xabaras.android.recyclerview.swipedecorator.RecyclerViewSwipeDecorator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Parameterized status-filtered download list fragment replacing the separate
 * Cancelled, Errored, Saved, and Scheduled download list fragments.
 */
class DownloadStatusListFragment : Fragment(), GenericDownloadAdapter.OnItemClickListener {

    enum class Mode(
        val status: DownloadRepository.Status,
        val swipePrefKey: String,
        val headerMenuRes: Int,
        val contextMenuRes: Int,
        val showScheduledTime: Boolean,
        val swipeRightIconRes: Int
    ) {
        CANCELLED(
            status = DownloadRepository.Status.Cancelled,
            swipePrefKey = "cancelled",
            headerMenuRes = R.menu.cancelled_header_menu,
            contextMenuRes = R.menu.cancelled_downloads_menu_context,
            showScheduledTime = false,
            swipeRightIconRes = R.drawable.ic_refresh
        ),
        ERRORED(
            status = DownloadRepository.Status.Error,
            swipePrefKey = "errored",
            headerMenuRes = R.menu.errored_header_menu,
            contextMenuRes = R.menu.cancelled_downloads_menu_context,
            showScheduledTime = false,
            swipeRightIconRes = R.drawable.ic_refresh
        ),
        SAVED(
            status = DownloadRepository.Status.Saved,
            swipePrefKey = "saved",
            headerMenuRes = R.menu.saved_header_menu,
            contextMenuRes = R.menu.saved_downloads_menu_context,
            showScheduledTime = false,
            swipeRightIconRes = R.drawable.ic_downloads
        ),
        SCHEDULED(
            status = DownloadRepository.Status.Scheduled,
            swipePrefKey = "scheduled",
            headerMenuRes = R.menu.scheduled_header_menu,
            contextMenuRes = R.menu.scheduled_downloads_menu_context,
            showScheduledTime = true,
            swipeRightIconRes = R.drawable.ic_downloads
        )
    }

    companion object {
        private const val ARG_MODE = "mode"

        fun newInstance(mode: Mode): DownloadStatusListFragment {
            return DownloadStatusListFragment().apply {
                arguments = bundleOf(ARG_MODE to mode.name)
            }
        }
    }

    private val mode: Mode by lazy {
        val name = arguments?.getString(ARG_MODE) ?: Mode.CANCELLED.name
        runCatching { Mode.valueOf(name) }.getOrDefault(Mode.CANCELLED)
    }

    private lateinit var downloadViewModel: DownloadViewModel
    private lateinit var ytdlpViewModel: YTDLPViewModel
    private lateinit var downloadCardViewModel: DownloadCardViewModel
    private lateinit var recyclerView: RecyclerView
    private lateinit var preferences: SharedPreferences
    private lateinit var adapter: GenericDownloadAdapter
    private lateinit var noResults: RelativeLayout
    private lateinit var listHeader: ConstraintLayout
    private lateinit var count: TextView
    private lateinit var headerMenuBtn: TextView
    private var actionMode: ActionMode? = null
    private var totalSize = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.generic_list, container, false)
        downloadViewModel = ViewModelProvider(requireActivity())[DownloadViewModel::class.java]
        ytdlpViewModel = ViewModelProvider(requireActivity())[YTDLPViewModel::class.java]
        downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]
        preferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        return view
    }

    @SuppressLint("RestrictedApi", "SetTextI18n")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = GenericDownloadAdapter(
            this,
            requireActivity(),
            showScheduledTime = mode.showScheduledTime
        )

        noResults = view.findViewById(R.id.no_results)
        recyclerView = view.findViewById(R.id.download_recyclerview)
        recyclerView.forceFastScrollMode()
        recyclerView.adapter = adapter
        DragSelectTouchListener.attach(recyclerView)
        recyclerView.enableFastScroll()

        val swipePrefs = preferences.getStringSet(
            "swipe_gesture",
            requireContext().resources.getStringArray(R.array.swipe_gestures_values).toSet()
        ) ?: emptySet()
        if (swipePrefs.contains(mode.swipePrefKey)) {
            ItemTouchHelper(simpleCallback).attachToRecyclerView(recyclerView)
        }
        recyclerView.layoutManager = GridLayoutManager(context, resources.getInteger(R.integer.grid_size))

        lifecycleScope.launch {
            pagingFlowForMode().collectLatest {
                adapter.submitData(it)
            }
        }

        listHeader = view.findViewById(R.id.list_header)
        count = view.findViewById(R.id.count)
        headerMenuBtn = view.findViewById(R.id.dropdown_menu)

        headerMenuBtn.setOnClickListener { anchor ->
            val popup = PopupMenu(requireActivity(), anchor)
            popup.menuInflater.inflate(mode.headerMenuRes, popup.menu)
            popup.setOnMenuItemClickListener { menuItem ->
                handleHeaderMenuClick(menuItem.itemId)
                true
            }
            popup.show()
        }

        downloadViewModel.getTotalSize(listOf(mode.status)).observe(viewLifecycleOwner) { size ->
            totalSize = size
            listHeader.isVisible = size > 0
            count.text = "$size ${getString(R.string.items)}"
            noResults.visibility = if (size == 0) View.VISIBLE else View.GONE
        }
    }

    private fun pagingFlowForMode(): Flow<PagingData<DownloadItemSimple>> = when (mode) {
        Mode.CANCELLED -> downloadViewModel.cancelledDownloads
        Mode.ERRORED -> downloadViewModel.erroredDownloads
        Mode.SAVED -> downloadViewModel.savedDownloads
        Mode.SCHEDULED -> downloadViewModel.scheduledDownloads
    }

    private fun handleHeaderMenuClick(itemId: Int) {
        when (itemId) {
            R.id.download_all -> {
                lifecycleScope.launch {
                    val ids = withContext(Dispatchers.IO) {
                        downloadViewModel.getIDsByStatus(listOf(mode.status))
                    }
                    downloadViewModel.reQueueDownloadItems(ids)
                }
            }
            R.id.download_now -> {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        downloadViewModel.resetScheduleItemForAllScheduledItemsAndStartDownload()
                    }
                }
            }
            R.id.delete_all -> {
                UiUtil.showGenericDeleteAllDialog(requireContext()) {
                    when (mode) {
                        Mode.CANCELLED -> downloadViewModel.deleteCancelled()
                        Mode.ERRORED -> downloadViewModel.deleteErrored()
                        Mode.SAVED -> downloadViewModel.deleteSaved()
                        Mode.SCHEDULED -> downloadViewModel.deleteScheduled()
                    }
                }
            }
            R.id.copy_urls -> {
                lifecycleScope.launch {
                    val urls = withContext(Dispatchers.IO) {
                        downloadViewModel.getURLsByStatus(listOf(mode.status))
                    }
                    UiUtil.copyToClipboard(urls.joinToString("\n"), requireActivity())
                }
            }
        }
    }

    override fun onActionButtonClick(itemID: Long) {
        when (mode) {
            Mode.ERRORED -> {
                lifecycleScope.launch {
                    val item = withContext(Dispatchers.IO) {
                        downloadViewModel.getItemByID(itemID)
                    }
                    if (item.logID != null) {
                        actionMode?.finish()
                        findNavController().navigate(
                            R.id.downloadLogFragment,
                            bundleOf("logID" to item.logID!!)
                        )
                    }
                    actionMode?.finish()
                }
            }
            Mode.SCHEDULED -> {
                lifecycleScope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            downloadViewModel.resetScheduleTimeForItemsAndStartDownload(listOf(itemID))
                        }
                    }.onFailure {
                        Toast.makeText(requireContext(), it.message, Toast.LENGTH_LONG).show()
                    }
                    actionMode?.finish()
                }
            }
            Mode.CANCELLED, Mode.SAVED -> {
                lifecycleScope.launch {
                    runCatching {
                        val item = withContext(Dispatchers.IO) {
                            downloadViewModel.getItemByID(itemID)
                        }
                        withContext(Dispatchers.IO) {
                            downloadViewModel.queueDownloads(listOf(item), mode == Mode.CANCELLED)
                        }
                        actionMode?.finish()
                    }.onFailure {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.error_restarting_download),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    override fun onCardClick(itemID: Long) {
        lifecycleScope.launch {
            val item = withContext(Dispatchers.IO) {
                downloadViewModel.getItemByID(itemID)
            }

            UiUtil.showDownloadItemDetailsCard(
                item,
                requireActivity(),
                DownloadRepository.Status.valueOf(item.status),
                ytdlpViewModel,
                preferences,
                removeItem = { it: DownloadItem, sheet: BottomSheetDialog ->
                    removeItem(it, sheet)
                },
                downloadItem = {
                    if (mode == Mode.SCHEDULED) {
                        it.downloadStartTime = 0
                    }
                    lifecycleScope.launch {
                        downloadViewModel.queueDownloads(
                            listOf(it),
                            ignoreDuplicates = mode == Mode.SCHEDULED
                        )
                    }
                },
                longClickDownloadButton = {
                    downloadCardViewModel.setResultItem(downloadViewModel.createResultItemFromDownload(it))
                    downloadCardViewModel.setDownloadItem(it)
                    findNavController().navigate(
                        R.id.downloadBottomSheetDialog,
                        bundleOf("type" to it.type)
                    )
                },
                scheduleButtonClick = if (mode == Mode.SCHEDULED) {
                    { downloadItem ->
                        UiUtil.showDatePicker(parentFragmentManager, preferences) { cal ->
                            Toast.makeText(
                                context,
                                "${getString(R.string.download_rescheduled_to)} ${cal.time}",
                                Toast.LENGTH_LONG
                            ).show()
                            downloadItem.downloadStartTime = cal.timeInMillis
                            lifecycleScope.launch {
                                downloadViewModel.queueDownloads(
                                    listOf(downloadItem),
                                    ignoreDuplicates = true
                                )
                            }
                        }
                    }
                } else {
                    {}
                }
            )
        }
    }

    override fun onCardSelect(isChecked: Boolean, position: Int) {
        lifecycleScope.launch {
            val selectedObjects = adapter.getSelectedObjectsCount(totalSize)
            if (actionMode == null) {
                actionMode = (activity as AppCompatActivity?)?.startSupportActionMode(contextualActionBar)
            }
            actionMode?.apply {
                if (selectedObjects == 0) {
                    finish()
                } else {
                    title = "$selectedObjects ${getString(R.string.selected)}"
                    menu.findItem(R.id.select_between)?.isVisible = false
                    if (selectedObjects == 2) {
                        val selectedIDs = contextualActionBar.getSelectedIDs().sortedBy { it }
                        val idsInMiddle = withContext(Dispatchers.IO) {
                            downloadViewModel.getIDsBetweenTwoItems(
                                selectedIDs.first(),
                                selectedIDs.last(),
                                listOf(mode.status).toListString()
                            )
                        }
                        menu.findItem(R.id.select_between)?.isVisible = idsInMiddle.isNotEmpty()
                    }
                }
            }

            if (isChecked) {
                if (actionMode == null) {
                    actionMode = (activity as AppCompatActivity?)?.startSupportActionMode(contextualActionBar)
                } else {
                    actionMode?.title = "$selectedObjects ${getString(R.string.selected)}"
                }
            } else {
                actionMode?.title = "$selectedObjects ${getString(R.string.selected)}"
                if (selectedObjects == 0) {
                    actionMode?.finish()
                }
            }
        }
    }

    private fun removeItem(item: DownloadItem, bottomSheet: BottomSheetDialog?) {
        bottomSheet?.hide()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("${getString(R.string.you_are_going_to_delete)} \"${item.title}\"!")
            .setNegativeButton(getString(R.string.cancel)) { dialogInterface: DialogInterface, _: Int ->
                dialogInterface.cancel()
            }
            .setPositiveButton(getString(R.string.ok)) { _: DialogInterface?, _: Int ->
                downloadViewModel.deleteDownload(item.id)
            }
            .show()
    }

    private val contextualActionBar = object : ActionMode.Callback {
        override fun onCreateActionMode(modeObj: ActionMode?, menu: Menu?): Boolean {
            modeObj!!.menuInflater.inflate(mode.contextMenuRes, menu)
            modeObj.title = "${adapter.getSelectedObjectsCount(totalSize)} ${getString(R.string.selected)}"
            headerMenuBtn.isEnabled = false
            return true
        }

        override fun onPrepareActionMode(modeObj: ActionMode?, menu: Menu?): Boolean = false

        override fun onActionItemClicked(modeObj: ActionMode?, item: MenuItem?): Boolean {
            return when (item!!.itemId) {
                R.id.select_between -> {
                    lifecycleScope.launch {
                        val selectedIDs = getSelectedIDs().sortedBy { it }
                        val idsInMiddle = withContext(Dispatchers.IO) {
                            downloadViewModel.getIDsBetweenTwoItems(
                                selectedIDs.first(),
                                selectedIDs.last(),
                                listOf(mode.status).toListString()
                            )
                        }.toMutableList()
                        idsInMiddle.addAll(selectedIDs)
                        if (idsInMiddle.isNotEmpty()) {
                            adapter.checkMultipleItems(idsInMiddle)
                            actionMode?.title = "${idsInMiddle.count()} ${getString(R.string.selected)}"
                        }
                        modeObj?.menu?.findItem(R.id.select_between)?.isVisible = false
                    }
                    true
                }
                R.id.delete_results -> {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(getString(R.string.you_are_going_to_delete_multiple_items))
                        .setNegativeButton(getString(R.string.cancel)) { dialogInterface: DialogInterface, _: Int ->
                            dialogInterface.cancel()
                        }
                        .setPositiveButton(getString(R.string.ok)) { _: DialogInterface?, _: Int ->
                            lifecycleScope.launch {
                                val selectedObjects = getSelectedIDs()
                                adapter.clearCheckedItems()
                                downloadViewModel.deleteAllWithID(selectedObjects)
                                actionMode?.finish()
                            }
                        }
                        .show()
                    true
                }
                R.id.redownload, R.id.download -> {
                    lifecycleScope.launch {
                        val selectedObjects = getSelectedIDs()
                        if (mode == Mode.SCHEDULED) {
                            withContext(Dispatchers.IO) {
                                downloadViewModel.resetScheduleTimeForItemsAndStartDownload(selectedObjects)
                            }
                        } else {
                            val showDownloadCard = preferences.getBoolean("download_card", true)
                            if (showDownloadCard) {
                                if (selectedObjects.size == 1) {
                                    val itm = withContext(Dispatchers.IO) {
                                        downloadViewModel.getItemByID(selectedObjects.first())
                                    }
                                    downloadCardViewModel.setResultItem(downloadViewModel.createResultItemFromDownload(itm))
                                    downloadCardViewModel.setDownloadItem(itm)
                                    withContext(Dispatchers.Main) {
                                        findNavController().navigate(
                                            R.id.downloadBottomSheetDialog,
                                            bundleOf("type" to itm.type)
                                        )
                                    }
                                } else {
                                    CoroutineScope(SupervisorJob()).launch(Dispatchers.IO) {
                                        downloadViewModel.turnDownloadItemsToProcessingDownloads(selectedObjects)
                                    }
                                    withContext(Dispatchers.Main) {
                                        findNavController().navigate(
                                            R.id.downloadMultipleBottomSheetDialog2,
                                            bundleOf("currentDownloadIDs" to selectedObjects.toLongArray())
                                        )
                                    }
                                }
                            } else {
                                downloadViewModel.reQueueDownloadItems(selectedObjects)
                            }
                        }
                        adapter.clearCheckedItems()
                        actionMode?.finish()
                    }
                    true
                }
                R.id.select_all -> {
                    adapter.checkAll()
                    modeObj?.title = "(${adapter.getSelectedObjectsCount(totalSize)}) ${resources.getString(R.string.all_items_selected)}"
                    true
                }
                R.id.invert_selected -> {
                    adapter.invertSelected()
                    val selectedObjects = adapter.getSelectedObjectsCount(totalSize)
                    actionMode?.title = "$selectedObjects ${getString(R.string.selected)}"
                    if (selectedObjects == 0) actionMode?.finish()
                    true
                }
                R.id.copy_urls -> {
                    lifecycleScope.launch {
                        val selectedObjects = getSelectedIDs()
                        val urls = withContext(Dispatchers.IO) {
                            downloadViewModel.getURLsByIds(selectedObjects)
                        }
                        UiUtil.copyToClipboard(urls.joinToString("\n"), requireActivity())
                        actionMode?.finish()
                    }
                    true
                }
                else -> false
            }
        }

        override fun onDestroyActionMode(modeObj: ActionMode?) {
            actionMode = null
            adapter.clearCheckedItems()
            headerMenuBtn.isEnabled = true
        }

        suspend fun getSelectedIDs(): List<Long> {
            return if (adapter.inverted || adapter.checkedItems.isEmpty()) {
                withContext(Dispatchers.IO) {
                    downloadViewModel.getItemIDsNotPresentIn(
                        adapter.checkedItems.toList(),
                        listOf(mode.status)
                    )
                }
            } else {
                adapter.checkedItems.toList()
            }
        }
    }

    private val simpleCallback: ItemTouchHelper.SimpleCallback =
        object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun isItemViewSwipeEnabled() = !DragSelectTouchListener.isDragging

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val itemID = viewHolder.itemView.tag.toString().toLong()
                val position = viewHolder.bindingAdapterPosition
                when (direction) {
                    ItemTouchHelper.LEFT -> {
                        lifecycleScope.launch {
                            val deletedItem = withContext(Dispatchers.IO) {
                                downloadViewModel.getItemByID(itemID)
                            }
                            downloadViewModel.deleteDownload(deletedItem.id)
                            Snackbar.make(
                                recyclerView,
                                "${getString(R.string.you_are_going_to_delete)}: ${deletedItem.title.ifEmpty { deletedItem.url }}",
                                Snackbar.LENGTH_INDEFINITE
                            ).setAction(getString(R.string.undo)) {
                                downloadViewModel.insert(deletedItem)
                            }.show()
                        }
                    }
                    ItemTouchHelper.RIGHT -> {
                        onActionButtonClick(itemID)
                        adapter.notifyItemChanged(position)
                    }
                }
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                RecyclerViewSwipeDecorator.Builder(
                    requireContext(),
                    c,
                    recyclerView,
                    viewHolder,
                    dX,
                    dY,
                    actionState,
                    isCurrentlyActive
                )
                    .addSwipeLeftBackgroundColor(Color.RED)
                    .addSwipeLeftActionIcon(R.drawable.baseline_delete_24)
                    .addSwipeRightBackgroundColor(
                        MaterialColors.getColor(
                            requireContext(),
                            R.attr.colorOnSurfaceInverse,
                            Color.TRANSPARENT
                        )
                    )
                    .addSwipeRightActionIcon(mode.swipeRightIconRes)
                    .create()
                    .decorate()
                super.onChildDraw(
                    c,
                    recyclerView,
                    viewHolder,
                    dX,
                    dY,
                    actionState,
                    isCurrentlyActive
                )
            }
        }
}
