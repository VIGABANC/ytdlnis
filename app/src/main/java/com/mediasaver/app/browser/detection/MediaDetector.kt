package com.mediasaver.app.browser.detection

import android.webkit.JavascriptInterface
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import org.json.JSONArray
import org.json.JSONObject

class MediaDetector(
    private val onMediaDetected: (DetectedMedia) -> Unit
) {

    @JavascriptInterface
    fun onMediaBatch(json: String) {
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val pageUrl = obj.optString("pageUrl", "")
                val streamUrl = obj.optString("streamUrl", "")
                if (streamUrl.isBlank() || streamUrl.startsWith("blob:") && !obj.optBoolean("hasRealSrc", false)) {
                    // Blob URLs without underlying real source cannot be directly fetched via HTTP
                    continue
                }

                val title = obj.optString("title", "Media Stream")
                val thumbnailUrl = obj.optString("thumbnailUrl", null)
                val duration = obj.optLong("duration", 0L)
                val mimeType = obj.optString("mimeType", null)
                val sourceName = obj.optString("source", DetectionSource.DOM_VIDEO.name)
                val source = try { DetectionSource.valueOf(sourceName) } catch (e: Exception) { DetectionSource.DOM_VIDEO }
                val isProtected = obj.optBoolean("isProtected", false) || isEncryptedMime(mimeType)

                val mediaKind = when {
                    mimeType?.startsWith("audio") == true -> MediaKind.AUDIO
                    ManifestParser.isHlsUrl(streamUrl) || ManifestParser.isDashUrl(streamUrl) -> MediaKind.STREAM_MANIFEST
                    else -> MediaKind.VIDEO
                }

                val item = DetectedMedia(
                    id = DetectedMedia.generateId(pageUrl, streamUrl),
                    pageUrl = pageUrl,
                    streamUrl = streamUrl,
                    title = title,
                    thumbnailUrl = thumbnailUrl,
                    mimeType = mimeType,
                    format = obj.optString("format", null),
                    durationSeconds = if (duration > 0) duration else null,
                    mediaKind = mediaKind,
                    source = source,
                    isProtected = isProtected
                )
                onMediaDetected(item)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun isEncryptedMime(mime: String?): Boolean {
        if (mime == null) return false
        return mime.contains("encv", ignoreCase = true) ||
                mime.contains("enca", ignoreCase = true) ||
                mime.contains("drm", ignoreCase = true)
    }

    companion object {
        const val SCRIPT = """
(function() {
    if (window.__MediaSaver_detector_installed) return;
    window.__MediaSaver_detector_installed = true;

    function detectMedia() {
        const results = [];
        const seen = new Set();

        function addCandidate(url, type, mime, title, poster, duration, isEnc) {
            if (!url || url.length < 5 || url.startsWith('javascript:')) return;
            try {
                const absUrl = new URL(url, document.baseURI).href;
                if (seen.has(absUrl)) return;
                seen.add(absUrl);
                results.push({
                    pageUrl: window.location.href,
                    streamUrl: absUrl,
                    title: title || document.title || 'Video',
                    thumbnailUrl: poster || null,
                    mimeType: mime || null,
                    duration: duration ? Math.round(duration) : 0,
                    source: type,
                    isProtected: !!isEnc
                });
            } catch(e) {}
        }

        // 1. Scan <video> and <audio> elements
        document.querySelectorAll('video, audio').forEach(el => {
            const isAudio = el.tagName.toLowerCase() === 'audio';
            const src = el.currentSrc || el.src;
            const isEnc = !!(el.mediaKeys);
            const poster = el.poster || null;
            const dur = el.duration && !isNaN(el.duration) ? el.duration : 0;
            if (src) {
                addCandidate(src, isAudio ? 'DOM_AUDIO' : 'DOM_VIDEO', el.type, document.title, poster, dur, isEnc);
            }
            el.querySelectorAll('source').forEach(s => {
                if (s.src) {
                    addCandidate(s.src, 'SOURCE_ELEMENT', s.type, document.title, poster, dur, isEnc);
                }
            });
        });

        // 2. OpenGraph Meta Tags
        const ogVideo = document.querySelector('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]');
        if (ogVideo && ogVideo.content) {
            const ogImage = document.querySelector('meta[property="og:image"]');
            addCandidate(ogVideo.content, 'OPEN_GRAPH', 'video/mp4', document.title, ogImage ? ogImage.content : null, 0, false);
        }

        // 3. JSON-LD VideoObject
        document.querySelectorAll('script[type="application/ld+json"]').forEach(s => {
            try {
                const data = JSON.parse(s.textContent);
                const items = Array.isArray(data) ? data : (data['@graph'] || [data]);
                items.forEach(item => {
                    if (item['@type'] === 'VideoObject' || item['@type'] === 'AudioObject') {
                        const contentUrl = item.contentUrl || item.embedUrl;
                        if (contentUrl) {
                            addCandidate(contentUrl, 'JSON_LD', item.encodingFormat || null, item.name || document.title, item.thumbnailUrl || null, 0, false);
                        }
                    }
                });
            } catch(e) {}
        });

        if (results.length > 0 && window.AndroidMediaDetector) {
            window.AndroidMediaDetector.onMediaBatch(JSON.stringify(results));
        }
    }

    // Run immediately, then observe DOM mutations throttled
    detectMedia();
    let debounceTimer = null;
    const observer = new MutationObserver(() => {
        if (debounceTimer) clearTimeout(debounceTimer);
        debounceTimer = setTimeout(detectMedia, 1000);
    });
    observer.observe(document.body || document.documentElement, { childList: true, subtree: true });
})();
"""
    }
}

