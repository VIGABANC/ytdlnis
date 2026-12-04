package com.mediasaver.app.browser.lifecycle

import android.util.Log
import java.util.concurrent.atomic.AtomicInteger

/**
 * Diagnostic counters for a single page scan session.
 *
 * Tracks how many candidates were discovered, filtered, submitted to
 * [com.mediasaver.app.browser.resolve.PageMediaResolver], resolved, or rejected.
 */
class ScanDiagnostics {
    val domElementsDiscovered = AtomicInteger(0)
    val videoCardLinksDiscovered = AtomicInteger(0)
    val rejectedByUrlClassification = AtomicInteger(0)
    val rejectedByAdFilter = AtomicInteger(0)
    val submittedToResolver = AtomicInteger(0)
    val resolverSuccesses = AtomicInteger(0)
    val resolverFailures = AtomicInteger(0)
    val rejectedDrmOrInvalid = AtomicInteger(0)
    val finalVisibleVideos = AtomicInteger(0)

    fun reset() {
        domElementsDiscovered.set(0)
        videoCardLinksDiscovered.set(0)
        rejectedByUrlClassification.set(0)
        rejectedByAdFilter.set(0)
        submittedToResolver.set(0)
        resolverSuccesses.set(0)
        resolverFailures.set(0)
        rejectedDrmOrInvalid.set(0)
        finalVisibleVideos.set(0)
    }

    fun snapshot(): Snapshot = Snapshot(
        domElementsDiscovered = domElementsDiscovered.get(),
        videoCardLinksDiscovered = videoCardLinksDiscovered.get(),
        rejectedByUrlClassification = rejectedByUrlClassification.get(),
        rejectedByAdFilter = rejectedByAdFilter.get(),
        submittedToResolver = submittedToResolver.get(),
        resolverSuccesses = resolverSuccesses.get(),
        resolverFailures = resolverFailures.get(),
        rejectedDrmOrInvalid = rejectedDrmOrInvalid.get(),
        finalVisibleVideos = finalVisibleVideos.get()
    )

    fun logSummary(pageUrl: String) {
        val s = snapshot()
        runCatching {
            Log.d(
                "ScanDiagnostics",
                "page=$pageUrl dom=${s.domElementsDiscovered} cards=${s.videoCardLinksDiscovered} " +
                    "rejUrl=${s.rejectedByUrlClassification} rejAd=${s.rejectedByAdFilter} " +
                    "submitted=${s.submittedToResolver} ok=${s.resolverSuccesses} fail=${s.resolverFailures} " +
                    "rejDrmInv=${s.rejectedDrmOrInvalid} visible=${s.finalVisibleVideos}"
            )
        }
    }

    data class Snapshot(
        val domElementsDiscovered: Int,
        val videoCardLinksDiscovered: Int,
        val rejectedByUrlClassification: Int,
        val rejectedByAdFilter: Int,
        val submittedToResolver: Int,
        val resolverSuccesses: Int,
        val resolverFailures: Int,
        val rejectedDrmOrInvalid: Int,
        val finalVisibleVideos: Int
    )
}
