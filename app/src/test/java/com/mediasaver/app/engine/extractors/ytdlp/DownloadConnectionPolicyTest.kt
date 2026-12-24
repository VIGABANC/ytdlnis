package com.mediasaver.app.engine.extractors.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadConnectionPolicyTest {
    @Test
    fun `per task fragments never exceed total connection budget`() {
        assertEquals(6, DownloadConnectionPolicy.fragmentsPerTask(8))
        assertEquals(4, DownloadConnectionPolicy.fragmentsPerTask(4))
        assertEquals(1, DownloadConnectionPolicy.fragmentsPerTask(0))
    }
}
