package com.mediasaver.app.browser

import com.mediasaver.app.browser.ui.MediaSelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSelectionStateTest {
    @Test
    fun selectAllIgnoresLaterItems() {
        val selection = MediaSelectionState()
        selection.selectAll(listOf("a"))
        assertEquals(1, selection.countIn(listOf("a", "b")))
        assertTrue(selection.contains("a"))
        assertFalse(selection.contains("b"))
    }

    @Test
    fun individualSelectionAndClearStayKeyedToCurrentCandidates() {
        val selection = MediaSelectionState()
        selection.toggle("a")
        selection.toggle("b")
        selection.retain(setOf("b", "c"))
        assertFalse(selection.contains("a"))
        assertTrue(selection.contains("b"))
        assertEquals(1, selection.countIn(listOf("b", "c")))

        selection.clear()
        assertEquals(0, selection.countIn(listOf("b", "c")))
    }
}
