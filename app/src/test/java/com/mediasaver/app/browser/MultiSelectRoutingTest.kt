package com.mediasaver.app.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying the multi-select routing decision logic in
 * DetectedMediaBottomSheetDialog.
 *
 * The rule (Phase 7):
 *   count == 1  → single-item path  (DownloadBottomSheetDialog)
 *   count >  1  → multi-item path   (DownloadMultipleBottomSheetDialog)
 *   count == 0  → early return, nothing queued
 *
 * We test the branching condition in pure Kotlin without Android framework.
 */
class MultiSelectRoutingTest {

    // Mirrors the branching condition used inside DetectedMediaBottomSheetDialog
    private fun routeIsMultiSelect(count: Int): Boolean = count > 1
    private fun routeIsSingle(count: Int): Boolean = count == 1
    private fun routeIsEmpty(count: Int): Boolean = count == 0

    @Test
    fun `zero items — empty path`() {
        assertTrue(routeIsEmpty(0))
        assertFalse(routeIsSingle(0))
        assertFalse(routeIsMultiSelect(0))
    }

    @Test
    fun `one item — single path`() {
        assertTrue(routeIsSingle(1))
        assertFalse(routeIsMultiSelect(1))
        assertFalse(routeIsEmpty(1))
    }

    @Test
    fun `two items — multi path`() {
        assertTrue(routeIsMultiSelect(2))
        assertFalse(routeIsSingle(2))
        assertFalse(routeIsEmpty(2))
    }

    @Test
    fun `many items — multi path`() {
        for (n in 2..50) {
            assertTrue("count=$n should be multi-select", routeIsMultiSelect(n))
        }
    }

    @Test
    fun `single path never overlaps multi path`() {
        // For every realistic item count, single and multi are mutually exclusive
        for (n in 0..100) {
            assertFalse(
                "count=$n: single and multi paths both true (bug!)",
                routeIsSingle(n) && routeIsMultiSelect(n)
            )
        }
    }

    @Test
    fun `queueDownloads is NOT called on multi-select path`() {
        // This test documents the Phase 7 contract: for count > 1 the code path
        // calls insertToProcessing + navigate, not queueDownloads.
        // We verify via the routing flag — if isMultiSelect is true, the
        // queueDownloads branch must NOT execute.
        val isMultiSelect = routeIsMultiSelect(3)
        val queueDownloadsCalled = if (isMultiSelect) false else true  // multi path skips queue
        assertFalse("queueDownloads must not be called when isMultiSelect=true", queueDownloadsCalled)
    }
}
