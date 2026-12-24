package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.MediaDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the production detector's user-reached-only contract without a parallel test detector. */
class MediaDetectorReachContractTest {
    @Test
    fun `DOM candidates require reached visible media and retain seen keys`() {
        val script = MediaDetector.SCRIPT

        assertTrue(script.contains("function reached(el)"))
        assertTrue(script.contains("r.top + window.scrollY + r.height / 2 > deepest"))
        assertTrue(script.contains("window.__MediaSaver_deepest = Math.max"))
        assertTrue(script.contains("seenKeys.has(stableKey)"))
        assertTrue(script.contains("window.__MediaSaver_seenKeys = new Set()"))
        assertTrue(script.contains("JSON.stringify({type: 'reset'})"))
        assertTrue(script.contains("return inView && !pagePermalink(video)"))
        assertTrue(script.contains("type: 'visibleVideos'"))
    }

    @Test
    fun `detector observes normal scroll and DOM updates without automated page scrolling`() {
        val script = MediaDetector.SCRIPT

        assertTrue(script.contains("addEventListener('scroll'"))
        assertTrue(script.contains("new MutationObserver"))
        assertFalse(script.contains("window.scrollTo("))
        assertFalse(script.contains("scrollIntoView("))
    }

    @Test
    fun `nested scroll containers keep their own deepest reached point`() {
        val script = MediaDetector.SCRIPT

        assertTrue(script.contains("function scrollContainerFor(el)"))
        assertTrue(script.contains("window.__MediaSaver_containerDepth"))
        assertTrue(script.contains("target.scrollTop + target.clientHeight"))
        assertTrue(script.contains("containerDepth.set(scroller, reached)"))
        assertTrue(script.contains("document.addEventListener('scroll', event"))
    }
}
