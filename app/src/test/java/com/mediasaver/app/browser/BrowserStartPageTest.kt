package com.mediasaver.app.browser

import com.mediasaver.app.browser.util.BrowserStartPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for BrowserStartPage URL resolution and start page detection.
 *
 * These tests validate that:
 * - Google is used for text searches
 * - DuckDuckGo is never used
 * - URLs navigate directly
 * - Domain detection works correctly
 * - Special characters are URL-encoded
 */
class BrowserStartPageTest {
    @Test
    fun fallbackNavigationAcceptsOnlyInternalRoute() {
        assertTrue(BrowserStartPage.isStartPageNavigationUrl("mediastart://navigate?input=example.com"))
        assertFalse(BrowserStartPage.isStartPageNavigationUrl("mediastart://newtab"))
        assertFalse(BrowserStartPage.isStartPageNavigationUrl("https://example.com/navigate"))
        assertFalse(BrowserStartPage.isStartPageNavigationUrl("mediastart://navigate.evil.test/?input=x"))
    }
    @org.junit.Test fun startPageOriginIsIsolatedFromRemoteSites() {
        org.junit.Assert.assertTrue(BrowserStartPage.isStartPageOrigin(BrowserStartPage.START_PAGE_ORIGIN))
        org.junit.Assert.assertFalse(BrowserStartPage.isStartPageOrigin("https://www.google.com"))
        org.junit.Assert.assertFalse(BrowserStartPage.isStartPageOrigin("http://appassets.androidplatform.net"))
        org.junit.Assert.assertFalse(BrowserStartPage.isStartPageOrigin("https://appassets.androidplatform.net.evil.example"))
    }

    // --- Google Search Tests ---

    @Test
    fun `text query uses Google search`() {
        val result = BrowserStartPage.resolveSearchOrUrl("best Android browsers")
        assertTrue(result.startsWith(BrowserStartPage.GOOGLE_SEARCH_URL))
    }

    @Test
    fun `DuckDuckGo is never used`() {
        val searchResult = BrowserStartPage.resolveSearchOrUrl("best Android browsers")
        val urlResult = BrowserStartPage.resolveSearchOrUrl("youtube.com")
        assertFalse(searchResult.lowercase().contains("duckduckgo"))
        assertFalse(urlResult.lowercase().contains("duckduckgo"))
    }

    // --- URL Navigation Tests ---

    @Test
    fun `URL with https scheme navigates directly`() {
        val result = BrowserStartPage.resolveSearchOrUrl("https://github.com")
        assertEquals("https://github.com", result)
    }

    @Test
    fun `URL with http scheme navigates directly`() {
        val result = BrowserStartPage.resolveSearchOrUrl("http://example.com")
        assertEquals("http://example.com", result)
    }

    @Test
    fun `domain without scheme gets https`() {
        val result = BrowserStartPage.resolveSearchOrUrl("youtube.com")
        assertEquals("https://youtube.com", result)
    }

    @Test
    fun `www prefix gets https`() {
        val result = BrowserStartPage.resolveSearchOrUrl("www.example.com")
        assertEquals("https://www.example.com", result)
    }

    @Test
    fun `domain with path navigates directly`() {
        val result = BrowserStartPage.resolveSearchOrUrl("github.com/repo/issues")
        assertEquals("https://github.com/repo/issues", result)
    }

    @Test
    fun `IP address treated as URL`() {
        val result = BrowserStartPage.resolveSearchOrUrl("192.168.1.1")
        assertEquals("https://192.168.1.1", result)
    }

    @Test
    fun `URL with port treated as URL`() {
        val result = BrowserStartPage.resolveSearchOrUrl("localhost:8080")
        assertEquals("https://localhost:8080", result)
    }

    // --- URL Encoding Tests ---

    @Test
    fun `special characters are URL encoded`() {
        val result = BrowserStartPage.resolveSearchOrUrl("hello world & more")
        assertTrue(result.startsWith(BrowserStartPage.GOOGLE_SEARCH_URL))
        assertTrue(result.contains("hello+world"))
        assertTrue(result.contains("%26"))
    }

    @Test
    fun `search query with spaces is encoded`() {
        val result = BrowserStartPage.resolveSearchOrUrl("kotlin coroutines tutorial")
        assertTrue(result.startsWith(BrowserStartPage.GOOGLE_SEARCH_URL))
        // Spaces should be encoded as + or %20
        assertFalse(result.contains("kotlin coroutines"))
    }

    // --- Start Page Detection Tests ---

    @Test
    fun `start page URL is recognized`() {
        assertTrue(BrowserStartPage.isStartPageUrl("mediastart://newtab"))
    }

    @Test
    fun `regular URL is not start page`() {
        assertFalse(BrowserStartPage.isStartPageUrl("https://example.com"))
    }

    @Test
    fun `Google search URL is not start page`() {
        assertFalse(BrowserStartPage.isStartPageUrl("https://www.google.com/search?q=test"))
    }

    // --- Edge Cases ---

    @Test
    fun `empty input returns Google search with empty query`() {
        val result = BrowserStartPage.resolveSearchOrUrl("")
        assertEquals(BrowserStartPage.GOOGLE_SEARCH_URL, result)
    }

    @Test
    fun `single dot is treated as search not URL`() {
        val result = BrowserStartPage.resolveSearchOrUrl(".")
        // A single dot has no meaningful domain part, treat as search
        assertTrue(result.startsWith(BrowserStartPage.GOOGLE_SEARCH_URL))
    }

    @Test
    fun `URL with subdomain navigates directly`() {
        val result = BrowserStartPage.resolveSearchOrUrl("docs.github.com/en")
        assertEquals("https://docs.github.com/en", result)
    }
}
