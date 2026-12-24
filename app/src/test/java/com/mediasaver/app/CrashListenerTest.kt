package com.mediasaver.app

import com.mediasaver.app.util.CrashListener
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashListenerTest {
    @Test
    fun `crash formatter preserves type message cause and frames`() {
        val root = IllegalStateException("root-cause")
        val error = RuntimeException("outer", root)
        val formatted = CrashListener.formatThrowable(error)

        assertTrue(formatted.contains("java.lang.RuntimeException: outer"))
        assertTrue(formatted.contains("Caused by:"))
        assertTrue(formatted.contains("java.lang.IllegalStateException: root-cause"))
        assertTrue(formatted.contains("CrashListenerTest"))
    }
}
