package com.mediasaver.app.browser.detection

import android.webkit.JavascriptInterface
import com.mediasaver.app.browser.model.DetectedLink
import org.json.JSONArray
import org.json.JSONObject

class LinkDetector(
    private val onLinksDetected: (List<DetectedLink>) -> Unit
) {

    @JavascriptInterface
    fun onLinkBatch(json: String) {
        try {
            val array = JSONArray(json)
            val links = mutableListOf<DetectedLink>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val pageUrl = obj.optString("pageUrl", "")
                val url = obj.optString("url", "")
                if (url.isBlank() || url.startsWith("javascript:") || url.startsWith("mailto:") || url.startsWith("#")) {
                    continue
                }

                val title = obj.optString("title", "").ifBlank { url }
                val linkTypeName = obj.optString("type", "ANCHOR")
                val linkType = try {
                    DetectedLink.LinkType.valueOf(linkTypeName)
                } catch (e: Exception) {
                    DetectedLink.LinkType.ANCHOR
                }

                val link = DetectedLink(
                    id = DetectedLink.generateId(pageUrl, url),
                    url = url,
                    title = title,
                    pageUrl = pageUrl,
                    linkType = linkType
                )
                links.add(link)
            }
            if (links.isNotEmpty()) {
                onLinksDetected(links)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        /**
         * JavaScript to extract all links from the current page.
         */
        const val SCRIPT = """
(function() {
    var results = [];
    var seen = new Set();

    function addLink(url, title, type) {
        if (!url || url.length < 5) return;
        if (url.startsWith('javascript:') || url.startsWith('mailto:') || url.startsWith('#')) return;
        try {
            var absUrl = new URL(url, document.baseURI).href;
            if (seen.has(absUrl)) return;
            seen.add(absUrl);
            results.push({
                pageUrl: window.location.href,
                url: absUrl,
                title: title || '',
                type: type || 'ANCHOR'
            });
        } catch(e) {}
    }

    // 1. Scan all <a> tags with href
    document.querySelectorAll('a[href]').forEach(function(a) {
        var href = a.href;
        var title = a.textContent.trim() || a.title || '';
        addLink(href, title, 'ANCHOR');
    });

    // 2. Meta refresh tags
    document.querySelectorAll('meta[http-equiv="refresh"]').forEach(function(meta) {
        var content = meta.getAttribute('content') || '';
        var urlMatch = content.match(/url=(.*?)(?:$|&)/i);
        if (urlMatch && urlMatch[1]) {
            addLink(urlMatch[1].trim(), 'Meta Refresh', 'META_REFRESH');
        }
    });

    // 3. Canonical link
    var canonical = document.querySelector('link[rel="canonical"]');
    if (canonical && canonical.href) {
        addLink(canonical.href, 'Canonical URL', 'CANONICAL');
    }

    if (results.length > 0 && window.AndroidLinkDetector) {
        window.AndroidLinkDetector.onLinkBatch(JSON.stringify(results));
    }
})();
"""
    }
}
