package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.PageContextClassifier

import com.mediasaver.app.browser.detection.AdvertisingBlocklist
import com.mediasaver.app.browser.lifecycle.ScanConfig
import com.mediasaver.app.browser.lifecycle.ScanDiagnostics
import com.mediasaver.app.browser.lifecycle.ScanLifecycleCoordinator
import com.mediasaver.app.browser.lifecycle.ScanState
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.browser.resolve.PageMediaResolver
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.ResultItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * Pipeline tests for search-result video-card discovery, generic site classification,
 * PageMediaResolver resolution, ScanDiagnostics counters, and SPA rescan lifecycle.
 */
class SearchCardPipelineTest {

    @Test
    fun `youtube search page is listing while its video and shorts cards are eligible`() {
        val searchUrl = "https://m.youtube.com/results?search_query=tiktok"
        assertEquals(PageContextClassifier.PageType.LISTING, PageContextClassifier.classify(searchUrl))
        assertFalse(PageContextClassifier.isCandidateEligible(searchUrl))

        val searchResultCandidates = listOf(
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&pp=ygUGdGlrdG9r",
            "https://m.youtube.com/shorts/kWx123abcde",
            "https://m.youtube.com/@tiktok",
            "https://m.youtube.com/"
        )

        val eligible = searchResultCandidates.filter {
            !AdvertisingBlocklist.isAdvertisingResource(it) && PageContextClassifier.isCandidateEligible(it)
        }

        assertEquals(2, eligible.size)
        assertTrue(eligible.contains("https://m.youtube.com/watch?v=dQw4w9WgXcQ&pp=ygUGdGlrdG9r"))
        assertTrue(eligible.contains("https://m.youtube.com/shorts/kWx123abcde"))
    }

    @Test
    fun `third party unrelated video site cards are eligible while catalogue is listing`() {
        val catalogueUrl = "https://unrelated-videos.example/videos"
        val videoSlugUrl = "https://unrelated-videos.example/videos/funny-cat-2026"
        val singleVideoUrl = "https://unrelated-videos.example/video/98765"
        val adUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"

        assertEquals(PageContextClassifier.PageType.LISTING, PageContextClassifier.classify(catalogueUrl))
        assertFalse(PageContextClassifier.isCandidateEligible(catalogueUrl))

        assertEquals(PageContextClassifier.PageType.VIDEO, PageContextClassifier.classify(videoSlugUrl))
        assertTrue(PageContextClassifier.isCandidateEligible(videoSlugUrl))

        assertEquals(PageContextClassifier.PageType.VIDEO, PageContextClassifier.classify(singleVideoUrl))
        assertTrue(PageContextClassifier.isCandidateEligible(singleVideoUrl))

        assertTrue(AdvertisingBlocklist.isAdvertisingResource(adUrl))
    }

    @Test
    fun `page media resolver resolves search result video cards with metadata and thumbnails`() = runBlocking {
        val fakeDb = mapOf(
            "https://m.youtube.com/watch?v=vid1&pp=ygUGdGlrdG9r" to ResultItem(
                id = 0,
                url = "https://m.youtube.com/watch?v=vid1&pp=ygUGdGlrdG9r",
                title = "TikTok Viral Dance Compilation",
                author = "DanceChannel",
                duration = "3:45",
                thumb = "https://i.ytimg.com/vi/vid1/hqdefault.jpg",
                website = "YouTube",
                playlistTitle = "MediaSaver_SEARCH",
                formats = mutableListOf(Format(format_id = "22", container = "mp4", format_note = "720p", vcodec = "avc1")),
                urls = "",
                chapters = null
            ),
            "https://m.youtube.com/shorts/short1" to ResultItem(
                id = 0,
                url = "https://m.youtube.com/shorts/short1",
                title = "Quick TikTok Hack",
                author = "HackCreator",
                duration = "0:42",
                thumb = "https://i.ytimg.com/vi/short1/hqdefault.jpg",
                website = "YouTube",
                playlistTitle = "MediaSaver_SEARCH",
                formats = mutableListOf(Format(format_id = "18", container = "mp4", format_note = "360p", vcodec = "avc1")),
                urls = "",
                chapters = null
            )
        )

        val resolver = PageMediaResolver(
            fetchResults = { query, _, _, _, _ ->
                fakeDb[query]?.let { listOf(it) } ?: emptyList()
            },
            fetchFormats = { emptyList() }
        )

        val searchPage = "https://m.youtube.com/results?search_query=tiktok"
        resolver.resolveCandidate("https://m.youtube.com/watch?v=vid1&pp=ygUGdGlrdG9r", searchPage)
        resolver.resolveCandidate("https://m.youtube.com/shorts/short1", searchPage)
        // Ad URL must be ignored before resolution
        resolver.resolveCandidate("https://ad.doubleclick.net/ddm/trackclk", searchPage)

        // Wait briefly for IO coroutines
        val deadline = System.currentTimeMillis() + 3_000L
        while (resolver.isResolving.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
        }

        val successes = resolver.resolvedResults.value.filterIsInstance<CandidateMediaResult.Success>()
        assertEquals(2, successes.size)
        val byUrl = successes.associateBy { it.item.url }
        assertEquals("TikTok Viral Dance Compilation", byUrl["https://m.youtube.com/watch?v=vid1&pp=ygUGdGlrdG9r"]?.item?.title)
        assertEquals("https://i.ytimg.com/vi/vid1/hqdefault.jpg", byUrl["https://m.youtube.com/watch?v=vid1&pp=ygUGdGlrdG9r"]?.item?.thumb)
        assertEquals("Quick TikTok Hack", byUrl["https://m.youtube.com/shorts/short1"]?.item?.title)
    }

    @Test
    fun `ad-only page produces zero eligible candidates`() {
        val urlsOnAdPage = listOf(
            "https://static.trafficjunky.com/ads/banner.mp4",
            "https://a.adtng.com/get/ad.mp4",
            "https://pagead2.googlesyndication.com/pagead/ads",
            "https://www.pornhub.com/_xa/ads_batch"
        )

        val eligible = urlsOnAdPage.filter {
            !AdvertisingBlocklist.isAdvertisingResource(it) && PageContextClassifier.isCandidateEligible(it)
        }
        assertTrue("Ad-only page must yield 0 eligible candidates", eligible.isEmpty())
    }

    @Test
    fun `spa navigation from done homepage to search page starts fresh scan session`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val diagnostics = ScanDiagnostics()
        val coordinator = ScanLifecycleCoordinator(
            config = ScanConfig(quietWindowMs = 200, scanBudgetMs = 2000, maxCandidatesPerPage = 20),
            scope = scope,
            diagnostics = diagnostics
        )

        // 1. Homepage finishes
        val homeSession = coordinator.startScan("https://m.youtube.com/")
        coordinator.onInitialDomScanned(homeSession)
        Thread.sleep(300)
        assertEquals(ScanState.DONE, coordinator.scanState.value)

        // 2. SPA navigates to search page -> new scan session starts
        coordinator.stop(isNavigation = true)
        val searchSession = coordinator.startScan("https://m.youtube.com/results?search_query=tiktok")
        assertNotEquals(homeSession, searchSession)
        assertEquals(ScanState.SCANNING, coordinator.scanState.value)

        // 3. Search video card discovered is accepted; stale homepage session is rejected
        assertFalse(coordinator.onCandidateDiscovered(homeSession, "https://m.youtube.com/watch?v=stale"))
        assertTrue(coordinator.onCandidateDiscovered(searchSession, "https://m.youtube.com/watch?v=fresh1"))
        assertEquals(ScanState.SETTLING, coordinator.scanState.value)

        Thread.sleep(300)
        assertEquals(ScanState.DONE, coordinator.scanState.value)
        coordinator.destroy()
    }

    @Test
    fun `scan diagnostics tracks counters and resets between sessions`() {
        val diag = ScanDiagnostics()
        diag.videoCardLinksDiscovered.set(12)
        diag.rejectedByUrlClassification.set(3)
        diag.rejectedByAdFilter.set(2)
        diag.submittedToResolver.set(7)
        diag.resolverSuccesses.set(6)
        diag.resolverFailures.set(1)
        diag.finalVisibleVideos.set(6)

        val snap = diag.snapshot()
        assertEquals(12, snap.videoCardLinksDiscovered)
        assertEquals(3, snap.rejectedByUrlClassification)
        assertEquals(2, snap.rejectedByAdFilter)
        assertEquals(7, snap.submittedToResolver)
        assertEquals(6, snap.resolverSuccesses)
        assertEquals(1, snap.resolverFailures)
        assertEquals(6, snap.finalVisibleVideos)

        diag.reset()
        assertEquals(0, diag.snapshot().videoCardLinksDiscovered)
        assertEquals(0, diag.snapshot().finalVisibleVideos)
    }
}
