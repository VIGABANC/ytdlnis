package com.mediasaver.app.browser.lifecycle

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Finite state machine coordinator for page scanning sessions.
 *
 * Enforces the required lifecycle:
 * IDLE -> SCANNING -> SETTLING -> DONE
 * (with CANCELLED and FAILED support)
 *
 * Guarantees:
 * 1. Hard budget enforcement: A scan session terminates when [ScanConfig.scanBudgetMs]
 *    elapses, regardless of background DOM mutations or network traffic.
 * 2. Quiet window settling: Transitions from SETTLING to DONE when no new candidates
 *    arrive within [ScanConfig.quietWindowMs].
 * 3. Candidate cap: Terminates immediately upon reaching [ScanConfig.maxCandidatesPerPage].
 * 4. Cancellation & cleanup: Disconnects observers, cancels pending resolver jobs,
 *    and stops UI spinners on DONE, CANCELLED, or tab navigation.
 * 5. Session provenance: All candidates are tagged with [currentSessionId] to reject
 *    stale asynchronous callbacks from previous scans or tabs.
 */
class ScanLifecycleCoordinator(
    val config: ScanConfig = ScanConfig(),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
    private val onDisconnectObserver: (() -> Unit)? = null,
    private val onCancelPendingWork: (() -> Unit)? = null,
    val diagnostics: ScanDiagnostics = ScanDiagnostics()
) {

    private val _scanState = MutableStateFlow(ScanState.IDLE)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _validatedCount = MutableStateFlow(0)
    val validatedCount: StateFlow<Int> = _validatedCount.asStateFlow()

    private val sessionCounter = AtomicLong(1L)
    var currentSessionId: Long = 1L
        private set

    var currentPageUrl: String = ""
        private set

    private var quietWindowJob: Job? = null
    private var hardBudgetJob: Job? = null
    private val seenCandidateUrls = mutableSetOf<String>()

    /**
     * Start a new scan session for the given page.
     */
    fun startScan(pageUrl: String): Long {
        cancelActiveTimers()
        onCancelPendingWork?.invoke()
        diagnostics.reset()

        val sessionId = sessionCounter.incrementAndGet()
        currentSessionId = sessionId
        currentPageUrl = pageUrl
        seenCandidateUrls.clear()
        _validatedCount.value = 0
        _scanState.value = ScanState.SCANNING

        // Start the hard budget deadline
        hardBudgetJob = scope.launch {
            delay(config.scanBudgetMs)
            if (isActive && (_scanState.value == ScanState.SCANNING || _scanState.value == ScanState.SETTLING)) {
                finishScan()
            }
        }

        // Start initial quiet window timer
        scheduleQuietWindow()

        return sessionId
    }

    /**
     * Notify coordinator that initial DOM extraction finished.
     * Transitions from SCANNING to SETTLING.
     */
    fun onInitialDomScanned(sessionId: Long) {
        if (sessionId != currentSessionId) return
        if (_scanState.value == ScanState.SCANNING) {
            _scanState.value = ScanState.SETTLING
            scheduleQuietWindow()
        }
    }

    /**
     * Notify coordinator that a new unique candidate has passed preliminary validation.
     * Resets the quiet window timer and increments candidate count.
     *
     * @return true if accepted, false if candidate cap reached or duplicate
     */
    fun onCandidateDiscovered(sessionId: Long, candidateUrl: String): Boolean {
        if (sessionId != currentSessionId) return false
        val currentState = _scanState.value
        if (currentState != ScanState.SCANNING && currentState != ScanState.SETTLING) return false

        synchronized(seenCandidateUrls) {
            if (seenCandidateUrls.contains(candidateUrl)) {
                return false
            }

            if (seenCandidateUrls.size >= config.maxCandidatesPerPage) {
                finishScan()
                return false
            }

            seenCandidateUrls.add(candidateUrl)
        }

        // Advance to SETTLING if still in SCANNING
        if (_scanState.value == ScanState.SCANNING) {
            _scanState.value = ScanState.SETTLING
        }

        // Reset the quiet window timer
        scheduleQuietWindow()

        // Check if candidate cap reached
        if (seenCandidateUrls.size >= config.maxCandidatesPerPage) {
            finishScan()
        }

        return true
    }

    /**
     * Update the number of verified displayable videos.
     */
    fun updateValidatedCount(count: Int) {
        _validatedCount.value = count
    }

    /**
     * User pressed Stop or user navigated away.
     */
    fun stop(isNavigation: Boolean = false) {
        cancelActiveTimers()
        onDisconnectObserver?.invoke()
        onCancelPendingWork?.invoke()
        _scanState.value = ScanState.CANCELLED
    }

    /**
     * Rescan the current page.
     */
    fun rescan(): Long {
        return startScan(currentPageUrl)
    }

    private fun scheduleQuietWindow() {
        quietWindowJob?.cancel()
        quietWindowJob = scope.launch {
            delay(config.quietWindowMs)
            if (isActive && (_scanState.value == ScanState.SCANNING || _scanState.value == ScanState.SETTLING)) {
                finishScan()
            }
        }
    }

    private fun finishScan() {
        cancelActiveTimers()
        onDisconnectObserver?.invoke()
        diagnostics.finalVisibleVideos.set(_validatedCount.value)
        diagnostics.logSummary(currentPageUrl)
        _scanState.value = ScanState.DONE
    }

    private fun cancelActiveTimers() {
        quietWindowJob?.cancel()
        quietWindowJob = null
        hardBudgetJob?.cancel()
        hardBudgetJob = null
    }

    /**
     * Destroy and clean up references.
     */
    fun destroy() {
        cancelActiveTimers()
        onDisconnectObserver?.invoke()
        onCancelPendingWork?.invoke()
        seenCandidateUrls.clear()
        _scanState.value = ScanState.CANCELLED
    }
}
