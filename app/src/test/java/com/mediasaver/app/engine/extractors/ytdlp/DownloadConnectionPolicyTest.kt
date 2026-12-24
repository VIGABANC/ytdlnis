package com.mediasaver.app.engine.extractors.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadConnectionPolicyTest {
    @Test
    fun `per task fragments never exceed total connection budget`() {
        assertEquals(8, DownloadConnectionPolicy.fragmentsPerTask(3, 8))
        assertEquals(6, DownloadConnectionPolicy.fragmentsPerTask(5, 8))
        assertEquals(4, DownloadConnectionPolicy.fragmentsPerTask(5, 4))
        assertEquals(8, DownloadConnectionPolicy.fragmentsPerTask(0, 8))
    }
}
