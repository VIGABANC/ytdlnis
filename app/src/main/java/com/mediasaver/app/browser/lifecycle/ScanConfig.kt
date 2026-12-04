package com.mediasaver.app.browser.lifecycle

/**
 * Centralized configuration for the browser page scanner.
 *
 * All timing thresholds, candidate limits, and concurrency caps are held here
 * to allow deterministic testing and consistent runtime behavior.
 *
 * @property quietWindowMs Duration of inactivity after which settling completes (default 1,500ms).
 * @property scanBudgetMs Maximum wall-clock time allowed for an entire scan session (default 8,000ms).
 * @property maxCandidatesPerPage Hard cap on unique candidates tracked per page (default 20).
 * @property resolverConcurrency Maximum number of concurrent metadata resolution jobs (default 3).
 */
data class ScanConfig(
    val quietWindowMs: Long = 1_500L,
    val scanBudgetMs: Long = 8_000L,
    val maxCandidatesPerPage: Int = 20,
    val resolverConcurrency: Int = 3
)
