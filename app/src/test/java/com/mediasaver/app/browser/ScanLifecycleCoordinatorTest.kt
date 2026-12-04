package com.mediasaver.app.browser

import com.mediasaver.app.browser.lifecycle.ScanConfig
import com.mediasaver.app.browser.lifecycle.ScanLifecycleCoordinator
import com.mediasaver.app.browser.lifecycle.ScanState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ScanLifecycleCoordinatorTest {

    @Test
    fun `scan session transitions from SCANNING to SETTLING to DONE via quiet window`() = runBlocking {
        var disconnected = false
        val scope = CoroutineScope(Dispatchers.Default)
        val config = ScanConfig(quietWindowMs = 150, scanBudgetMs = 2000, maxCandidatesPerPage = 10)
        val coordinator = ScanLifecycleCoordinator(
            config = config,
            scope = scope,
            onDisconnectObserver = { disconnected = true }
        )

        try {
            assertEquals(ScanState.IDLE, coordinator.scanState.value)

            val sessionId = coordinator.startScan("https://example.com/videos")
            assertEquals(ScanState.SCANNING, coordinator.scanState.value)
            assertFalse(disconnected)

            // Candidate arrives
            val accepted = coordinator.onCandidateDiscovered(sessionId, "https://example.com/video1.mp4")
            assertTrue(accepted)
            assertEquals(ScanState.SETTLING, coordinator.scanState.value)

            // Sleep less than quiet window (30ms < 150ms)
            Thread.sleep(30)
            assertEquals(ScanState.SETTLING, coordinator.scanState.value)
            assertFalse(disconnected)

            // Another candidate arrives, resetting quiet window
            coordinator.onCandidateDiscovered(sessionId, "https://example.com/video2.mp4")
            Thread.sleep(30)
            assertEquals(ScanState.SETTLING, coordinator.scanState.value)

            // Quiet window elapses with no new candidates (sleep 300ms > 150ms)
            Thread.sleep(300)
            assertEquals(ScanState.DONE, coordinator.scanState.value)
            assertTrue(disconnected)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `hard budget deadline terminates scan even under continuous candidate flood`() = runBlocking {
        var disconnected = false
        val scope = CoroutineScope(Dispatchers.Default)
        val config = ScanConfig(quietWindowMs = 200, scanBudgetMs = 300, maxCandidatesPerPage = 100)
        val coordinator = ScanLifecycleCoordinator(
            config = config,
            scope = scope,
            onDisconnectObserver = { disconnected = true }
        )

        try {
            val sessionId = coordinator.startScan("https://example.com/infinite-scroll")

            // Flood candidates every 50ms (shorter than quietWindowMs 200ms)
            for (i in 1..4) {
                Thread.sleep(50)
                coordinator.onCandidateDiscovered(sessionId, "https://example.com/video$i.mp4")
            }

            // Sleep remaining time to cross hard budget (300ms total)
            Thread.sleep(200)
            assertEquals(ScanState.DONE, coordinator.scanState.value)
            assertTrue(disconnected)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `candidate cap stops scan immediately when maximum reached`() = runBlocking {
        var disconnected = false
        val scope = CoroutineScope(Dispatchers.Default)
        val config = ScanConfig(quietWindowMs = 2000, scanBudgetMs = 10000, maxCandidatesPerPage = 3)
        val coordinator = ScanLifecycleCoordinator(
            config = config,
            scope = scope,
            onDisconnectObserver = { disconnected = true }
        )

        try {
            val sessionId = coordinator.startScan("https://example.com/list")

            assertTrue(coordinator.onCandidateDiscovered(sessionId, "https://example.com/v1.mp4"))
            assertTrue(coordinator.onCandidateDiscovered(sessionId, "https://example.com/v2.mp4"))
            assertTrue(coordinator.onCandidateDiscovered(sessionId, "https://example.com/v3.mp4"))

            // Cap reached: state is immediately DONE and observer disconnected
            assertEquals(ScanState.DONE, coordinator.scanState.value)
            assertTrue(disconnected)

            // Further candidates rejected
            assertFalse(coordinator.onCandidateDiscovered(sessionId, "https://example.com/v4.mp4"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `stale session candidates are rejected`() {
        val coordinator = ScanLifecycleCoordinator()

        val session1 = coordinator.startScan("https://example.com/page1")
        val session2 = coordinator.startScan("https://example.com/page2")

        // Candidate from session1 should be rejected
        assertFalse(coordinator.onCandidateDiscovered(session1, "https://example.com/video1.mp4"))

        // Candidate from session2 should be accepted
        assertTrue(coordinator.onCandidateDiscovered(session2, "https://example.com/video2.mp4"))
    }

    @Test
    fun `manual stop disconnects observer and marks DONE`() {
        var disconnected = false
        var cancelledWork = false
        val coordinator = ScanLifecycleCoordinator(
            onDisconnectObserver = { disconnected = true },
            onCancelPendingWork = { cancelledWork = true }
        )

        coordinator.startScan("https://example.com/page")
        assertEquals(ScanState.SCANNING, coordinator.scanState.value)

        coordinator.stop(isNavigation = false)
        assertEquals(ScanState.CANCELLED, coordinator.scanState.value)
        assertTrue(disconnected)
        assertTrue(cancelledWork)
    }

    @Test
    fun `navigation stop marks CANCELLED and disconnects observer`() {
        var disconnected = false
        val coordinator = ScanLifecycleCoordinator(
            onDisconnectObserver = { disconnected = true }
        )

        coordinator.startScan("https://example.com/page")
        coordinator.stop(isNavigation = true)
        assertEquals(ScanState.CANCELLED, coordinator.scanState.value)
        assertTrue(disconnected)
    }
}
