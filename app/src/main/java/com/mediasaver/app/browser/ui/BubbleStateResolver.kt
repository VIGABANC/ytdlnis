package com.mediasaver.app.browser.ui

import com.mediasaver.app.browser.lifecycle.ScanState

/**
 * Pure mapping from detection/download inputs to [FloatingDownloadBubble.BubbleState].
 *
 * Kept free of Android dependencies so every transition is unit-testable on the JVM.
 * [FloatingDownloadBubble.BubbleState.DRAG_HOVER] is intentionally not produced here:
 * it is driven by the view's own drag/drag-enter handling.
 */
object BubbleStateResolver {

    data class Input(
        /** Finite scan lifecycle state for the current page. */
        val scanState: ScanState,
        /** True while the extractor is resolving detected candidates. */
        val isResolving: Boolean,
        /** Number of display candidates (resolved results + eligible links). */
        val mediaCount: Int,
        /** True while raw DOM detections exist that have not been resolved yet. */
        val hasPendingDomMedia: Boolean,
        /** True when the last extraction produced an error and nothing is shown. */
        val hasError: Boolean,
        /** True while at least one download is active. */
        val isDownloading: Boolean
    )

    fun resolve(input: Input): FloatingDownloadBubble.BubbleState {
        if (input.isDownloading) {
            return FloatingDownloadBubble.BubbleState.DOWNLOADING
        }
        val scanning = input.scanState == ScanState.SCANNING ||
            input.scanState == ScanState.SETTLING
        if (input.hasError && input.mediaCount == 0 && !scanning && !input.isResolving) {
            return FloatingDownloadBubble.BubbleState.ERROR
        }
        if (scanning) {
            return FloatingDownloadBubble.BubbleState.SCANNING
        }
        if (input.isResolving) {
            return FloatingDownloadBubble.BubbleState.RESOLVING
        }
        return when {
            input.mediaCount <= 0 -> FloatingDownloadBubble.BubbleState.IDLE
            input.mediaCount > 1 -> FloatingDownloadBubble.BubbleState.MULTIPLE_MEDIA
            input.hasPendingDomMedia -> FloatingDownloadBubble.BubbleState.MEDIA_DETECTED
            else -> FloatingDownloadBubble.BubbleState.READY
        }
    }
}
