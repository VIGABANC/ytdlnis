package com.mediasaver.app.browser

import com.mediasaver.app.browser.lifecycle.ScanState
import com.mediasaver.app.browser.ui.BubbleStateResolver
import com.mediasaver.app.browser.ui.FloatingDownloadBubble
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for the pure bubble state machine.
 * Every BubbleState transition is derived here from real engine inputs.
 */
class BubbleStateResolverTest {

    private fun input(
        scanState: ScanState = ScanState.DONE,
        isResolving: Boolean = false,
        mediaCount: Int = 0,
        hasPendingDomMedia: Boolean = false,
        hasError: Boolean = false,
        isDownloading: Boolean = false
    ) = BubbleStateResolver.Input(
        scanState = scanState,
        isResolving = isResolving,
        mediaCount = mediaCount,
        hasPendingDomMedia = hasPendingDomMedia,
        hasError = hasError,
        isDownloading = isDownloading
    )

    @Test
    fun `idle when nothing detected and scan finished`() {
        assertEquals(FloatingDownloadBubble.BubbleState.IDLE, BubbleStateResolver.resolve(input()))
    }

    @Test
    fun `scanning during SCANNING and SETTLING`() {
        assertEquals(FloatingDownloadBubble.BubbleState.SCANNING,
            BubbleStateResolver.resolve(input(scanState = ScanState.SCANNING)))
        assertEquals(FloatingDownloadBubble.BubbleState.SCANNING,
            BubbleStateResolver.resolve(input(scanState = ScanState.SETTLING)))
    }

    @Test
    fun `scanning wins over stale media count`() {
        assertEquals(FloatingDownloadBubble.BubbleState.SCANNING,
            BubbleStateResolver.resolve(input(scanState = ScanState.SCANNING, mediaCount = 3)))
    }

    @Test
    fun `resolving when extractor is working`() {
        assertEquals(FloatingDownloadBubble.BubbleState.RESOLVING,
            BubbleStateResolver.resolve(input(isResolving = true)))
    }

    @Test
    fun `resolving wins over idle but not over scanning`() {
        assertEquals(FloatingDownloadBubble.BubbleState.RESOLVING,
            BubbleStateResolver.resolve(input(isResolving = true, scanState = ScanState.DONE)))
        assertEquals(FloatingDownloadBubble.BubbleState.SCANNING,
            BubbleStateResolver.resolve(input(isResolving = true, scanState = ScanState.SCANNING)))
    }

    @Test
    fun `single unresolved item is MEDIA_DETECTED`() {
        assertEquals(FloatingDownloadBubble.BubbleState.MEDIA_DETECTED,
            BubbleStateResolver.resolve(input(mediaCount = 1, hasPendingDomMedia = true)))
    }

    @Test
    fun `single fully resolved item is READY`() {
        assertEquals(FloatingDownloadBubble.BubbleState.READY,
            BubbleStateResolver.resolve(input(mediaCount = 1, hasPendingDomMedia = false)))
    }

    @Test
    fun `multiple items is MULTIPLE_MEDIA`() {
        assertEquals(FloatingDownloadBubble.BubbleState.MULTIPLE_MEDIA,
            BubbleStateResolver.resolve(input(mediaCount = 4)))
        assertEquals(FloatingDownloadBubble.BubbleState.MULTIPLE_MEDIA,
            BubbleStateResolver.resolve(input(mediaCount = 4, hasPendingDomMedia = true)))
    }

    @Test
    fun `error only when nothing else to show`() {
        assertEquals(FloatingDownloadBubble.BubbleState.ERROR,
            BubbleStateResolver.resolve(input(hasError = true)))
        // Error suppressed while scanning or resolving
        assertEquals(FloatingDownloadBubble.BubbleState.SCANNING,
            BubbleStateResolver.resolve(input(hasError = true, scanState = ScanState.SCANNING)))
        assertEquals(FloatingDownloadBubble.BubbleState.RESOLVING,
            BubbleStateResolver.resolve(input(hasError = true, isResolving = true)))
        // Error suppressed when media is present
        assertEquals(FloatingDownloadBubble.BubbleState.READY,
            BubbleStateResolver.resolve(input(hasError = true, mediaCount = 1)))
    }

    @Test
    fun `downloading wins over every other state`() {
        for (state in listOf(
            ScanState.SCANNING, ScanState.SETTLING, ScanState.DONE, ScanState.IDLE
        )) {
            assertEquals(FloatingDownloadBubble.BubbleState.DOWNLOADING,
                BubbleStateResolver.resolve(input(scanState = state, isDownloading = true)))
        }
        assertEquals(FloatingDownloadBubble.BubbleState.DOWNLOADING,
            BubbleStateResolver.resolve(input(
                isDownloading = true, isResolving = true, mediaCount = 5, hasError = true
            )))
    }

    @Test
    fun `DRAG_HOVER is never produced by the resolver`() {
        val allStates = ScanState.values().toList()
        for (scan in allStates) {
            for (count in listOf(0, 1, 5)) {
                for (resolving in listOf(true, false)) {
                    for (error in listOf(true, false)) {
                        val resolved = BubbleStateResolver.resolve(
                            input(scanState = scan, mediaCount = count,
                                isResolving = resolving, hasError = error)
                        )
                        assert(resolved != FloatingDownloadBubble.BubbleState.DRAG_HOVER) {
                            "resolver produced DRAG_HOVER for scan=$scan count=$count"
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `all enum states except DRAG_HOVER are reachable`() {
        val produced = mutableSetOf<FloatingDownloadBubble.BubbleState>()
        produced += BubbleStateResolver.resolve(input())
        produced += BubbleStateResolver.resolve(input(scanState = ScanState.SCANNING))
        produced += BubbleStateResolver.resolve(input(isResolving = true))
        produced += BubbleStateResolver.resolve(input(mediaCount = 1, hasPendingDomMedia = true))
        produced += BubbleStateResolver.resolve(input(mediaCount = 1))
        produced += BubbleStateResolver.resolve(input(mediaCount = 3))
        produced += BubbleStateResolver.resolve(input(hasError = true))
        produced += BubbleStateResolver.resolve(input(isDownloading = true))

        val expected = FloatingDownloadBubble.BubbleState.values()
            .filter { it != FloatingDownloadBubble.BubbleState.DRAG_HOVER }
            .toSet()
        assertEquals(expected, produced)
    }
}
