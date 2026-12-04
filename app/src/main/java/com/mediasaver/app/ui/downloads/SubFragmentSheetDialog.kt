package com.mediasaver.app.ui.downloads

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.mediasaver.app.R

/**
 * A self-contained [BottomSheetDialogFragment] that hosts any [Fragment] in its own
 * [FragmentContainerView].  This avoids the [IllegalArgumentException] that occurs
 * when calling [childFragmentManager.beginTransaction().replace()] on a container
 * that belongs to a standalone [android.app.Dialog] rather than the host Fragment's
 * view hierarchy.
 *
 * Usage:
 *   SubFragmentSheetDialog.show(childFragmentManager, DownloadStatusListFragment.newInstance(DownloadStatusListFragment.Mode.SCHEDULED), "Title")
 */
class SubFragmentSheetDialog : BottomSheetDialogFragment() {

    companion object {
        private const val TAG = "SubFragmentSheetDialog"
        private const val ARG_TITLE = "arg_title"
        private const val ARG_FRAGMENT_TAG = "arg_fragment_tag"

        fun show(
            parentFragmentManager: androidx.fragment.app.FragmentManager,
            fragment: Fragment,
            title: String
        ) {
            val dialog = SubFragmentSheetDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_TITLE, title)
                }
            }
            // Store the pending fragment so the dialog can retrieve it after inflation
            parentFragmentManager.setFragmentResult(TAG, Bundle())
            dialog.pendingFragment = fragment
            dialog.show(parentFragmentManager, TAG)
        }
    }

    // Held in memory between show() and onViewCreated(); not Parcelable on purpose
    // because it is only used before the first save-state cycle.
    var pendingFragment: Fragment? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()

        // Build the sheet content programmatically to avoid needing a separate layout file
        val root = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setBackgroundColor(
                com.google.android.material.color.MaterialColors.getColor(
                    ctx,
                    com.google.android.material.R.attr.colorSurface,
                    android.graphics.Color.WHITE
                )
            )
        }

        // Drag handle
        val handle = com.google.android.material.bottomsheet.BottomSheetDragHandleView(ctx)
        handle.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        root.addView(handle)

        // Title
        val tvTitle = TextView(ctx).apply {
            text = arguments?.getString(ARG_TITLE) ?: ""
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(
                com.google.android.material.color.MaterialColors.getColor(
                    ctx,
                    com.google.android.material.R.attr.colorOnSurface,
                    android.graphics.Color.BLACK
                )
            )
            val pad = (20 * ctx.resources.displayMetrics.density).toInt()
            val padB = (12 * ctx.resources.displayMetrics.density).toInt()
            setPadding(pad, 0, pad, padB)
        }
        root.addView(tvTitle)

        // Fragment container — this view IS in this dialog's own view hierarchy
        val container420dp = (420 * ctx.resources.displayMetrics.density).toInt()
        val fragmentContainer = FragmentContainerView(ctx).apply {
            id = R.id.sheetFragmentContainer
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                container420dp
            )
        }
        root.addView(fragmentContainer)

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Insert the pending fragment into the container that IS part of this dialog's hierarchy
        val frag = pendingFragment ?: return
        if (savedInstanceState == null) {
            childFragmentManager.beginTransaction()
                .replace(R.id.sheetFragmentContainer, frag)
                .commit()
        }
    }
}
