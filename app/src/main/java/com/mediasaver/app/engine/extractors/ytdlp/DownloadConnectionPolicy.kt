package com.mediasaver.app.engine.extractors.ytdlp

object DownloadConnectionPolicy {
    const val MAX_TOTAL_CONNECTIONS = 32

    fun fragmentsPerTask(concurrentTasks: Int, configuredFragments: Int): Int {
        val tasks = concurrentTasks.coerceIn(1, 5)
        val configured = configuredFragments.coerceAtLeast(1)
        return minOf(configured, (MAX_TOTAL_CONNECTIONS / tasks).coerceAtLeast(1))
    }
}
