package com.mediasaver.app.browser

import com.mediasaver.app.browser.ui.partitionBatchConversions
import org.junit.Assert.assertEquals
import org.junit.Test

class BatchConversionPartitionTest {
    @Test
    fun `keeps every successful conversion and names each failure`() {
        val result = partitionBatchConversions(
            listOf(
                "a" to Result.success("download-a"),
                "b" to Result.failure(IllegalStateException("protected")),
                "c" to Result.success("download-c")
            )
        )

        assertEquals(listOf("a" to "download-a", "c" to "download-c"), result.converted)
        assertEquals(listOf("b" to "protected"), result.failures)
    }
}
