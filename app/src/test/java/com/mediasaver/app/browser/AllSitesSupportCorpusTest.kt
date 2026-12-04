package com.mediasaver.app.browser

import com.google.gson.JsonParser
import com.mediasaver.app.browser.model.BrowserCandidateAggregator
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.browser.resolve.ExtractorSupportRegistry
import com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog
import com.mediasaver.app.browser.ui.DetectedMediaBottomSheetDialog.EmptyStateKind
import com.mediasaver.app.database.models.ResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStreamReader

class AllSitesSupportCorpusTest {

    @Test
    fun `all exported ytdlp corpus URLs classify as supported`() {
        val stream = javaClass.classLoader?.getResourceAsStream("ytdlp_test_corpus.json")
            ?: File("app/src/test/resources/ytdlp_test_corpus.json").takeIf { it.exists() }?.inputStream()
            ?: File("src/test/resources/ytdlp_test_corpus.json").inputStream()

        val root = stream.use { JsonParser.parseReader(InputStreamReader(it, Charsets.UTF_8)).asJsonObject }
        val tests = root.getAsJsonArray("tests")
        assertTrue("Corpus must not be empty", tests.size() > 1000)

        var matched = 0
        val unmatched = mutableListOf<String>()
        for (elem in tests) {
            val obj = elem.asJsonObject
            val ie = obj.get("ie").asString
            val url = obj.get("url").asString
            if (ExtractorSupportRegistry.isSupportedUrl(url)) {
                matched++
            } else {
                unmatched.add("$ie -> $url")
            }
        }

        val loaded = ExtractorSupportRegistry.getLoadedExtractorCount()
        val failedPatterns = ExtractorSupportRegistry.getFailedPatternCount()
        println(
            "Corpus test: total=${tests.size()}, matched=$matched, unmatched=${unmatched.size}, " +
                "loadedExtractors=$loaded, failedPatterns=$failedPatterns"
        )
        if (unmatched.isNotEmpty()) {
            println("Sample unmatched: ${unmatched.take(15).joinToString("; ")}")
        }

        assertTrue(
            "Expected all corpus URLs to match; unmatched=${unmatched.size}: ${unmatched.take(10)}",
            unmatched.isEmpty()
        )
    }

    @Test
    fun `newpipe services classify supported URLs across platforms`() {
        val sampleUrls = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://soundcloud.com/nocopyrightsounds/tracks",
            "https://nocopyrightsounds.bandcamp.com/track/sample-track",
            "https://media.ccc.de/v/37c3-1234-test"
        )
        for (url in sampleUrls) {
            assertTrue("Expected supported URL: $url", ExtractorSupportRegistry.isSupportedUrl(url))
        }
    }

    @Test
    fun `non-matching inputs are not classified as supported`() {
        val nonMatching = listOf(
            "hello world",
            "just some search query",
            "https://example.com",
            "https://example.com/about",
            "https://news.ycombinator.com/news"
        )
        for (input in nonMatching) {
            assertFalse("Expected unsupported input: $input", ExtractorSupportRegistry.isSupportedUrl(input))
            assertFalse("Expected not single item: $input", ExtractorSupportRegistry.isSupportedSingleItem(input))
        }

        // DRM-only candidate cannot be treated as a valid downloadable Success item
        val drmOnly = CandidateMediaResult.Failure(
            url = "https://example.com/protected.mpd",
            errorMessage = "Protected (DRM)",
            pageUrl = "https://example.com/player"
        )
        val aggregated = BrowserCandidateAggregator.buildDisplayCandidates(listOf(drmOnly), emptyList())
        assertEquals(1, aggregated.size)
        assertEquals(0, aggregated.count { it is CandidateMediaResult.Success })
    }

    @Test
    fun `bubble count equals sheet item count for same candidate set`() {
        val resolved = listOf(
            CandidateMediaResult.Success(
                ResultItem(
                    id = 1,
                    url = "https://vimeo.com/76979871",
                    title = "Vimeo Sample",
                    author = "Vimeo",
                    duration = "1:00",
                    thumb = "",
                    website = "Vimeo",
                    playlistTitle = "",
                    formats = emptyList(),
                    urls = "",
                    chapters = null
                )
            )
        )
        val links = listOf(
            DetectedLink("1", "https://vimeo.com/76979871", "Duplicate", "https://vimeo.com"),
            DetectedLink("2", "https://www.dailymotion.com/video/x8abcde", "Dailymotion Clip", "https://www.dailymotion.com"),
            DetectedLink("3", "https://example.com/about", "About", "https://example.com"),
            DetectedLink("4", "https://example.com/clip.mp4", "Direct MP4", "https://example.com")
        )

        val sheetItems = BrowserCandidateAggregator.buildDisplayCandidates(resolved, links)
        val bubbleCount = BrowserCandidateAggregator.buildDisplayCandidates(resolved, links).size

        assertEquals(sheetItems.size, bubbleCount)
        assertEquals(3, sheetItems.size)
    }

    @Test
    fun `extractor failure produces EXTRACTOR_FAILED state and never NO_MEDIA`() {
        val state = DetectedMediaBottomSheetDialog.resolveEmptyStateKind(
            lastError = "Sign in to confirm you're not a bot",
            currentPageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        assertEquals(EmptyStateKind.EXTRACTOR_FAILED, state)

        val unsupportedState = DetectedMediaBottomSheetDialog.resolveEmptyStateKind(
            lastError = null,
            currentPageUrl = "https://example.com/article"
        )
        assertEquals(EmptyStateKind.UNSUPPORTED, unsupportedState)

        val noMediaState = DetectedMediaBottomSheetDialog.resolveEmptyStateKind(
            lastError = null,
            currentPageUrl = "https://m.youtube.com"
        )
        assertEquals(EmptyStateKind.NO_MEDIA, noMediaState)
    }
}
