package com.mediasaver.app.work

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadRecoveryPolicyTest {
    @Test
    fun `only interrupted active tasks return to queued state`() {
        assertEquals("Queued", DownloadRecoveryPolicy.statusAfterProcessDeath("Active"))
        assertEquals("Paused", DownloadRecoveryPolicy.statusAfterProcessDeath("Paused"))
        assertEquals("Queued", DownloadRecoveryPolicy.statusAfterProcessDeath("Queued"))
        assertEquals("Error", DownloadRecoveryPolicy.statusAfterProcessDeath("Error"))
    }
}
