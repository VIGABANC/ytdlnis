package com.mediasaver.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadManagerSummaryFormatterTest {
    @Test
    fun `shows active count total speed and longest known eta`() {
        assertEquals(
            "2 active · 4.8 MB/s · 12 s left",
            DownloadManagerSummaryFormatter.format(2, 5_000_000L, 12L)
        )
    }

    @Test
    fun `shows waiting state when nothing is active`() {
        assertEquals("No active downloads", DownloadManagerSummaryFormatter.format(0, 0L, null))
    }
}
