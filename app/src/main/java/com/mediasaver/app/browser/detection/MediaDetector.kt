package com.mediasaver.app.browser.detection

import android.webkit.JavascriptInterface
import com.mediasaver.app.browser.detection.PageContextClassifier
import com.mediasaver.app.browser.lifecycle.ScanDiagnostics
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import org.json.JSONArray
import org.json.JSONObject

class MediaDetector(
    private val diagnostics: ScanDiagnostics = ScanDiagnostics(),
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
                val sourceName = obj.optString("source", DetectionSource.DOM_VIDEO.name)
                if (sourceName == DetectionSource.VIDEO_CARD.name) {
                    diagnostics.videoCardLinksDiscovered.incrementAndGet()
                } else {
                    diagnostics.domElementsDiscovered.incrementAndGet()
                }
                if (streamUrl.isBlank() || streamUrl.startsWith("blob:") && !obj.optBoolean("hasRealSrc", false)) {
                    // Blob URLs without underlying real source cannot be directly fetched via HTTP
                    diagnostics.rejectedDrmOrInvalid.incrementAndGet()
                    continue
                }

                // 1. Block advertising, tracker, and executable resources immediately
                if (AdvertisingBlocklist.isAdvertisingResource(streamUrl) ||
                    BrowserBlockingPolicy.isBlockedExecutableUrl(streamUrl)
                ) {
                    diagnostics.rejectedByAdFilter.incrementAndGet()
                    continue
                }

                // 2. Reject non-video navigation, channels, profiles, canonical, and search listings
                if (!PageContextClassifier.isCandidateEligible(streamUrl)) {
                    diagnostics.rejectedByUrlClassification.incrementAndGet()
                    continue
                }

                val rawTitle = obj.optString("title", "").trim()
                // Never use raw URL or empty string as a title
                val cleanTitle = if (PageContextClassifier.isUrlLikeTitle(rawTitle)) {
                    null
                } else {
                    rawTitle
                }

                val thumbnailUrl = obj.optString("thumbnailUrl", null)?.takeIf {
                    it.isNotBlank() && !AdvertisingBlocklist.isAdvertisingResource(it)
                }
                val duration = obj.optLong("duration", 0L)
                val mimeType = obj.optString("mimeType", null)
                val source = try {
                    DetectionSource.valueOf(sourceName)
                } catch (e: Exception) {
                    DetectionSource.DOM_VIDEO
                }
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
                    title = cleanTitle ?: "",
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

    @JavascriptInterface
    fun onDebug(msg: String) {
        android.util.Log.d("MediaDetector", msg)
    }

    @JavascriptInterface
    fun onPlayerConfigBatch(json: String) {
        PlayerConfigParser.parsePlayerConfigBatch(json) { item ->
            if (PageContextClassifier.isCandidateEligible(item.streamUrl) &&
                !AdvertisingBlocklist.isAdvertisingResource(item.streamUrl)
            ) {
                onMediaDetected(item)
            }
        }
    }

    private fun isEncryptedMime(mime: String?): Boolean {
        if (mime == null) return false
        return mime.contains("encv", ignoreCase = true) ||
                mime.contains("enca", ignoreCase = true) ||
                mime.contains("drm", ignoreCase = true)
    }

    companion object {
        const val DISCONNECT_SCRIPT =
            "if (window.__MediaSaver_disconnectObserver) window.__MediaSaver_disconnectObserver();"
        const val RESCAN_SCRIPT = "if (window.__MediaSaver_rescan) window.__MediaSaver_rescan();"

        /**
         * Prefer a video-specific thumbnail (e.g., `<video poster>` or `flashvars.image_url`)
         * over a generic page-level `og:image`, rejecting blank or advertising URLs.
         */
        fun preferVideoThumbnail(videoPoster: String?, ogImage: String?): String? {
            val cleanPoster = videoPoster?.trim()?.takeIf {
                it.isNotEmpty() && !AdvertisingBlocklist.isAdvertisingResource(it)
            }
            if (cleanPoster != null) return cleanPoster
            return ogImage?.trim()?.takeIf {
                it.isNotEmpty() && !AdvertisingBlocklist.isAdvertisingResource(it)
            }
        }

        const val SCRIPT = """
(function() {
    if (window.__MediaSaver_detector_installed) {
        if (window.__MediaSaver_rescan) window.__MediaSaver_rescan();
        return;
    }
    window.__MediaSaver_detector_installed = true;

    function detectMedia() {
        try {
            if (window.AndroidMediaDetector && window.AndroidMediaDetector.onDebug) {
                window.AndroidMediaDetector.onDebug('detectMedia start url=' + window.location.href);
            }
        } catch(e) {}
        try {
        const candidatesByUrl = new Map();

        function isDurationOnly(text) {
            return /^\d{1,2}:\d{2}(:\d{2})?$/.test(text) || /^(live|shorts)$/i.test(text);
        }

        function addCandidate(url, type, mime, title, poster, duration, isEnc) {
            if (!url || url.length < 5 || url.startsWith('javascript:')) return;
            try {
                const absUrl = new URL(url, document.baseURI).href;
                const cleanTitle = (title && !isDurationOnly(title.trim())) ? title.trim() : '';
                const cleanPoster = (poster && !poster.startsWith('data:')) ? poster : null;
                const existing = candidatesByUrl.get(absUrl);
                if (existing) {
                    if (!existing.title && cleanTitle) existing.title = cleanTitle;
                    if (cleanPoster && (!existing.thumbnailUrl || existing.source === 'OPEN_GRAPH') && type !== 'OPEN_GRAPH') {
                        existing.thumbnailUrl = cleanPoster;
                    }
                    if (!existing.duration && duration) existing.duration = Math.round(duration);
                    return;
                }
                if (candidatesByUrl.size >= 25) return;
                candidatesByUrl.set(absUrl, {
                    pageUrl: window.location.href,
                    streamUrl: absUrl,
                    title: cleanTitle,
                    thumbnailUrl: cleanPoster,
                    mimeType: mime || null,
                    duration: duration ? Math.round(duration) : 0,
                    source: type,
                    isProtected: !!isEnc
                });
            } catch(e) {}
        }

        function findCardContainer(el) {
            let cur = el.parentElement;
            for (let depth = 0; depth < 5 && cur && cur !== document.body; depth++) {
                const tag = cur.tagName.toLowerCase();
                if (tag.includes('video') || tag.includes('renderer') || tag === 'article' || tag === 'li') {
                    return cur;
                }
                if (cur.className && typeof cur.className === 'string' &&
                    /card|item|video|result|thumb/i.test(cur.className)) {
                    return cur;
                }
                cur = cur.parentElement;
            }
            return el.parentElement;
        }

        function extractImgUrl(container) {
            if (!container) return null;
            const imgs = container.querySelectorAll('img');
            for (const img of imgs) {
                const src = img.currentSrc || img.src ||
                    img.getAttribute('data-src') ||
                    img.getAttribute('data-thumb') ||
                    img.getAttribute('data-original') ||
                    img.getAttribute('data-lazy-src');
                if (src && !src.startsWith('data:') && src.length > 5) {
                    return src;
                }
            }
            return null;
        }

        function collectDeep(root, selector, out) {
            if (!root) return;
            try {
                root.querySelectorAll(selector).forEach(el => out.push(el));
            } catch(e) {}
            try {
                const all = root.querySelectorAll('*');
                for (let i = 0; i < all.length; i++) {
                    if (all[i].shadowRoot) {
                        collectDeep(all[i].shadowRoot, selector, out);
                    }
                }
            } catch(e) {}
        }

        // 1. Scan <video> and <audio> elements (including Shadow DOM)
        const mediaEls = [];
        collectDeep(document, 'video, audio', mediaEls);
        mediaEls.forEach(el => {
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

        // 4. Scan video card links inside listing, search, feed and channel pages (including Shadow DOM)
        const allAnchors = [];
        collectDeep(document, 'a[href]', allAnchors);
        let matchedLinks = 0;
        const sampleHrefs = [];
        allAnchors.forEach(a => {
            const href = a.getAttribute('href') || '';
            if (sampleHrefs.length < 15) sampleHrefs.push(href);
            const lowerHref = href.toLowerCase();
            const pathOnly = lowerHref.split('?')[0].split('#')[0];
            const isVideoLink = lowerHref.includes('/watch?v=') ||
                /[?&]v=/.test(lowerHref) ||
                lowerHref.includes('/shorts/') ||
                lowerHref.includes('/view_video.php') ||
                lowerHref.includes('/video/show') ||
                lowerHref.includes('/embed/') ||
                lowerHref.includes('viewkey=') ||
                lowerHref.includes('/video/') ||
                lowerHref.includes('/clip/') ||
                /\.(mp4|m3u8|mpd|webm)$/.test(pathOnly);

            if (isVideoLink) {
                matchedLinks++;
                try {
                    const absUrl = new URL(href, document.baseURI).href;
                    const card = findCardContainer(a);
                    let cardTitle = a.getAttribute('title') || a.getAttribute('aria-label') || '';
                    if (!cardTitle || isDurationOnly(cardTitle.trim())) {
                        const titleEl = a.querySelector('h1, h2, h3, h4, [id*="title"], [class*="title"], [class*="headline"]') ||
                            (card ? card.querySelector('h1, h2, h3, h4, [id*="title"], [class*="title"], [class*="headline"]') : null);
                        cardTitle = titleEl ? titleEl.textContent.trim() : a.textContent.trim();
                    }
                    const poster = extractImgUrl(a) || extractImgUrl(card);
                    addCandidate(absUrl, 'VIDEO_CARD', 'video/mp4', cardTitle, poster, 0, false);
                } catch(e) {}
            }
        });

        const results = Array.from(candidatesByUrl.values());
        if (window.AndroidMediaDetector && window.AndroidMediaDetector.onDebug) {
            window.AndroidMediaDetector.onDebug('url=' + window.location.href + ' anchors=' + allAnchors.length + ' matched=' + matchedLinks + ' results=' + results.length + ' sample=' + sampleHrefs.join(','));
        }
        if (results.length > 0 && window.AndroidMediaDetector) {
            window.AndroidMediaDetector.onMediaBatch(JSON.stringify(results));
        }
        } catch(err) {
            if (window.AndroidMediaDetector && window.AndroidMediaDetector.onDebug) {
                window.AndroidMediaDetector.onDebug('detectMedia ERROR: ' + err);
            }
        }
    }

    // Run immediately, then observe DOM mutations with a short debounce inside the 1500ms quiet window
    detectMedia();
    let debounceTimer = null;
    const observer = new MutationObserver(() => {
        if (debounceTimer) clearTimeout(debounceTimer);
        debounceTimer = setTimeout(detectMedia, 350);
    });
    function startObserving() {
        const root = document.body || document.documentElement;
        if (root) {
            try { observer.observe(root, { childList: true, subtree: true }); } catch(e) {}
        }
    }
    startObserving();

    // Expose disconnect and rescan functions for the Android lifecycle coordinator
    window.__MediaSaver_disconnectObserver = function() {
        if (debounceTimer) clearTimeout(debounceTimer);
        try { observer.disconnect(); } catch(e) {}
    };
    window.__MediaSaver_rescan = function() {
        startObserving();
        detectMedia();
    };
})();
"""
    }
}
