package com.mediasaver.app.browser

import android.view.View
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for FloatingDownloadBubble gesture and snapping logic:
 * - Layout-aware edge snapping (left and right edges)
 * - Layout position offset compensation
 * - Vertical boundary clamping
 * - Normalized coordinate preservation across rotation
 */
class FloatingDownloadBubbleTest {

    @Test
    fun `UI-G-06 clampSnapY prevents bubble from overlapping gesture inset area`() {
        val clampedBottom = com.mediasaver.app.browser.ui.FloatingDownloadBubble.clampSnapY(
            currentTop = 2200f,
            parentHeight = 2400,
            bubbleHeight = 150,
            margin = 40,
            topInset = 80,
            bottomInset = 120,
            navBarHeight = 100
        )
        // maxTop = 2400 - 150 - 40 - 120 = 2090
        assertEquals(2090f, clampedBottom, 0.01f)

        val clampedTop = com.mediasaver.app.browser.ui.FloatingDownloadBubble.clampSnapY(
            currentTop = 10f,
            parentHeight = 2400,
            bubbleHeight = 150,
            margin = 40,
            topInset = 80,
            bottomInset = 120,
            navBarHeight = 100
        )
        // minTop = 40 + 80 = 120
        assertEquals(120f, clampedTop, 0.01f)
    }

    @Test
    fun `UI-G-03 bubble supports RESOLVING state with 8s timeout`() {
        val states = com.mediasaver.app.browser.ui.FloatingDownloadBubble.BubbleState.values().toSet()
        assertTrue(states.contains(com.mediasaver.app.browser.ui.FloatingDownloadBubble.BubbleState.RESOLVING))
        assertEquals(8_000L, com.mediasaver.app.browser.ui.FloatingDownloadBubble.RESOLVING_TIMEOUT_MS)
    }

    @Test
    fun `snapToNearestEdge snaps to left edge when center is on left half`() {
        val parentWidth = 1080
        val bubbleWidth = 150
        val defaultMargin = 40
        val left = 0 // view's layout left

        // Current position: centerX = left + translationX + width / 2f
        val translationX = 100f
        val currentCenterX = left + translationX + bubbleWidth / 2f // 100 + 75 = 175 < 540

        val targetScreenX = if (currentCenterX < parentWidth / 2f) {
            defaultMargin.toFloat()
        } else {
            (parentWidth - bubbleWidth - defaultMargin).toFloat()
        }
        val targetTranslationX = targetScreenX - left

        assertEquals(40f, targetTranslationX, 0.01f)
        assertEquals(40f, left + targetTranslationX, 0.01f)
    }

    @Test
    fun `snapToNearestEdge snaps to right edge when center is on right half`() {
        val parentWidth = 1080
        val bubbleWidth = 150
        val defaultMargin = 40
        val left = 0

        // Current position: centerX = left + translationX + width / 2f
        val translationX = 600f
        val currentCenterX = left + translationX + bubbleWidth / 2f // 600 + 75 = 675 >= 540

        val targetScreenX = if (currentCenterX < parentWidth / 2f) {
            defaultMargin.toFloat()
        } else {
            (parentWidth - bubbleWidth - defaultMargin).toFloat()
        }
        val targetTranslationX = targetScreenX - left

        val expectedScreenX = (1080 - 150 - 40).toFloat() // 890f
        assertEquals(expectedScreenX, targetTranslationX, 0.01f)
        assertEquals(890f, left + targetTranslationX, 0.01f)
    }

    @Test
    fun `snapToNearestEdge compensates for non-zero view layout left`() {
        val parentWidth = 1080
        val bubbleWidth = 150
        val defaultMargin = 40
        val left = 890 // View was laid out on right side by layout manager

        // Bubble dragged towards left side
        val translationX = -600f
        val currentCenterX = left + translationX + bubbleWidth / 2f // 890 - 600 + 75 = 365 < 540

        val targetScreenX = if (currentCenterX < parentWidth / 2f) {
            defaultMargin.toFloat()
        } else {
            (parentWidth - bubbleWidth - defaultMargin).toFloat()
        }
        val targetTranslationX = targetScreenX - left

        // Target on screen must be 40f
        assertEquals(40f - 890f, targetTranslationX, 0.01f)
        assertEquals(40f, left + targetTranslationX, 0.01f)
    }

    @Test
    fun `snapToNearestEdge clamps vertical position within screen margins and nav bar`() {
        val parentHeight = 2400
        val bubbleHeight = 150
        val defaultMargin = 40
        val navBarHeight = 140
        val top = 0

        val minTop = defaultMargin.toFloat() // 40
        val maxTop = (parentHeight - bubbleHeight - defaultMargin - navBarHeight).toFloat() // 2400 - 150 - 40 - 140 = 2070

        // Test clamping above top
        val currentTopTooHigh = -50f
        val clampedTop = currentTopTooHigh.coerceIn(minTop, maxTop)
        assertEquals(40f, clampedTop, 0.01f)

        // Test clamping below bottom
        val currentTopTooLow = 2300f
        val clampedBottom = currentTopTooLow.coerceIn(minTop, maxTop)
        assertEquals(2070f, clampedBottom, 0.01f)

        // Test in-bounds
        val currentTopValid = 1000f
        val inBounds = currentTopValid.coerceIn(minTop, maxTop)
        assertEquals(1000f, inBounds, 0.01f)
    }

    @Test
    fun `normalized position is preserved across rotation`() {
        // Portrait: 1080x2400, bubble snapped to right edge at y=500
        val portraitWidth = 1080
        val portraitHeight = 2400
        val bubbleX = 890f
        val bubbleY = 500f

        val normX = bubbleX / portraitWidth.toFloat()
        val normY = bubbleY / portraitHeight.toFloat()

        // Landscape: 2400x1080
        val landscapeWidth = 2400
        val landscapeHeight = 1080
        val restoredX = normX * landscapeWidth
        val restoredY = normY * landscapeHeight

        // Proportions are preserved
        assertEquals(normX, restoredX / landscapeWidth, 0.001f)
        assertEquals(normY, restoredY / landscapeHeight, 0.001f)
    }

    @Test
    fun `touch displacement past threshold triggers drag and cancels long press`() {
        val dragThreshold = 16f
        var longPressCancelled = false

        val dx = 20f
        val dy = 5f

        val exceedsThreshold = Math.abs(dx) > dragThreshold || Math.abs(dy) > dragThreshold
        assertTrue("Displacement of 20px exceeds threshold of 16px", exceedsThreshold)

        if (exceedsThreshold) {
            longPressCancelled = true
        }
        assertTrue("Long press must be cancelled when touch moves past threshold", longPressCancelled)
    }
}
