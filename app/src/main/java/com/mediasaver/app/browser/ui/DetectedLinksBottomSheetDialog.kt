package com.mediasaver.app.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.databinding.DialogBrowserDetectedLinksBinding
import com.mediasaver.app.R
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.flow.StateFlow

/**
 * Bottom sheet showing links detected on the current browser page.
 *
 * Clicking a link copies its URL to the clipboard and shows a toast.
 */
class DetectedLinksBottomSheetDialog(
    private val detectedLinksFlow: StateFlow<List<DetectedLink>>,
    private val onRescan: (() -> Unit)? = null
) : BottomSheetDialogFragment() {

    private var _binding: DialogBrowserDetectedLinksBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogBrowserDetectedLinksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val adapter = DetectedLinksAdapter { link ->
            copyToClipboard(requireContext(), link.url)
            dismiss()
        }

        binding.rvDetectedLinks.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDetectedLinks.adapter = adapter

        val links = detectedLinksFlow.value
        adapter.submitList(links)

        val count = links.size
        binding.tvHeaderTitle.text = getString(R.string.found_n_links, count)

        if (count == 0) {
            binding.layoutEmptyLinks.visibility = View.VISIBLE
            binding.rvDetectedLinks.visibility = View.GONE
            binding.btnEmptyRescanLinks.setOnClickListener {
                onRescan?.invoke()
                dismiss()
            }
        } else {
            binding.layoutEmptyLinks.visibility = View.GONE
            binding.rvDetectedLinks.visibility = View.VISIBLE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Link", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, context.getString(R.string.link_copied_to_clipboard), Toast.LENGTH_SHORT).show()
    }
}
