package com.mediasaver.app

import com.mediasaver.app.util.DownloadQueueConcurrency
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadQueueConcurrencyTest {
    @Test
    fun `configured limit is bounded from one to five with default three`() {
        assertEquals(3, DownloadQueueConcurrency.coerceConfiguredLimit(null))
        assertEquals(1, DownloadQueueConcurrency.coerceConfiguredLimit(0))
        assertEquals(1, DownloadQueueConcurrency.coerceConfiguredLimit(1))
        assertEquals(5, DownloadQueueConcurrency.coerceConfiguredLimit(5))
        assertEquals(5, DownloadQueueConcurrency.coerceConfiguredLimit(9))
    }
}
