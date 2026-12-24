package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.PageContextClassifier

import com.mediasaver.app.browser.detection.AdvertisingBlocklist
import com.mediasaver.app.browser.detection.BrowserBlockingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserBlockingPolicyTest {

    @Test
    fun `ad and tracker hosts are blocked`() {
        assertTrue(AdvertisingBlocklist.isAdvertisingResource("https://ad.doubleclick.net/pixel.js"))
        assertTrue(AdvertisingBlocklist.isAdvertisingResource("https://cdn.popads.net/pop.js"))
        assertTrue(AdvertisingBlocklist.isAdvertisingResource("https://syndication.exoclick.com/ads.php"))
        assertTrue(AdvertisingBlocklist.isAdvertisingResource("https://www.youtube.com/redirect?event=video_click"))
        assertFalse(AdvertisingBlocklist.isAdvertisingResource("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `executable fake download urls are rejected`() {
        assertTrue(BrowserBlockingPolicy.isBlockedExecutableUrl("http://localhost:8000/fake-installer.apk"))
        assertTrue(BrowserBlockingPolicy.isBlockedExecutableUrl("https://evil.example/player.EXE?dl=1"))
        assertFalse(BrowserBlockingPolicy.isBlockedExecutableUrl("http://localhost:8000/real-sample.mp4"))
        assertFalse(PageContextClassifier.isCandidateEligible("http://localhost:8000/fake-installer.apk"))
    }

    @Test
    fun `cross-origin iframe candidates are rejected unless same domain or supported embed`() {
        assertTrue(
            BrowserBlockingPolicy.isAllowedCandidateFrame(
                frameOriginUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                mainPageUrl = "https://m.youtube.com/feed/recommended"
            )
        )
        assertTrue(
            BrowserBlockingPolicy.isAllowedCandidateFrame(
                frameOriginUrl = "https://player.vimeo.com/video/76979871",
                mainPageUrl = "https://blog.example.com/post"
            )
        )
        assertFalse(
            BrowserBlockingPolicy.isAllowedCandidateFrame(
                frameOriginUrl = "http://127.0.0.1:8001/iframe.html",
                mainPageUrl = "http://localhost:8000/"
            )
        )
        assertFalse(
            BrowserBlockingPolicy.isAllowedCandidateFrame(
                frameOriginUrl = "https://ad-network.example.net/frame.html",
                mainPageUrl = "https://example.org/video"
            )
        )
    }

    @Test
    fun `popups without user gesture or targeting ads or apks are blocked`() {
        assertTrue(BrowserBlockingPolicy.shouldBlockPopup("https://example.org/promo", isUserGesture = false))
        assertTrue(BrowserBlockingPolicy.shouldBlockPopup("https://popads.net/go", isUserGesture = true))
        assertTrue(BrowserBlockingPolicy.shouldBlockPopup("http://localhost:8000/fake.apk", isUserGesture = true))
        assertFalse(BrowserBlockingPolicy.shouldBlockPopup("https://m.youtube.com/watch?v=abc", isUserGesture = true))
    }

    @Test
    fun `non-gesture cross-domain redirects are blocked while auth consent and user clicks are allowed`() {
        assertEquals("youtube.com", BrowserBlockingPolicy.registrableDomain("m.youtube.com"))
        assertEquals("bbc.co.uk", BrowserBlockingPolicy.registrableDomain("www.bbc.co.uk"))

        // Non-gesture cross-domain redirect -> blocked
        assertTrue(
            BrowserBlockingPolicy.shouldBlockNavigation(
                targetUrl = "https://spam-redirect.example.net/offer",
                currentPageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
                hasUserGesture = false
            )
        )
        // Non-gesture redirect to consent/login domain -> allowed
        assertFalse(
            BrowserBlockingPolicy.shouldBlockNavigation(
                targetUrl = "https://consent.youtube.com/m?continue=https://m.youtube.com/",
                currentPageUrl = "https://m.youtube.com/",
                hasUserGesture = false
            )
        )
        assertFalse(
            BrowserBlockingPolicy.shouldBlockNavigation(
                targetUrl = "https://accounts.google.com/ServiceLogin",
                currentPageUrl = "https://www.youtube.com/",
                hasUserGesture = false
            )
        )
        // User-initiated navigation -> allowed
        assertFalse(
            BrowserBlockingPolicy.shouldBlockNavigation(
                targetUrl = "https://vimeo.com/76979871",
                currentPageUrl = "https://m.youtube.com/",
                hasUserGesture = true
            )
        )
    }
}

