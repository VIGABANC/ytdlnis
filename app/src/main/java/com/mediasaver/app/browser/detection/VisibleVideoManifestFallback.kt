package com.mediasaver.app.browser.detection

/** Allows a network manifest to resolve only for one currently visible, unlinked video. */
internal class VisibleVideoManifestFallback {
    @Volatile
    private var visibleUnlinkedVideoCount: Int = 0

    fun updateVisibleVideos(count: Int) {
        visibleUnlinkedVideoCount = count.coerceAtLeast(0)
    }

    fun match(url: String): Boolean {
        if (visibleUnlinkedVideoCount != 1) return false
        return ManifestParser.isHlsUrl(url) || ManifestParser.isDashUrl(url)
    }
}
