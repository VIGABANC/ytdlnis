package com.mediasaver.app.engine.extractors.ytdlp

object DownloadConnectionPolicy {
    const val MAX_TOTAL_CONNECTIONS = 32
    private const val MAX_CONCURRENT_TASKS = 5

    fun fragmentsPerTask(configuredFragments: Int): Int {
        val configured = configuredFragments.coerceAtLeast(1)
        // A running process cannot change its fragment count when the task limit changes.
        // Reserve against the maximum supported task count so raising the setting is safe.
        return minOf(configured, (MAX_TOTAL_CONNECTIONS / MAX_CONCURRENT_TASKS).coerceAtLeast(1))
    }
}
