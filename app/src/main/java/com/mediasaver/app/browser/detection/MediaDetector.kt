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
    private val onMediaDetected: (DetectedMedia) -> Unit,
    private val onPageReset: () -> Unit = {},
    private val onVisibleUnlinkedVideoCount: (Int) -> Unit = {}
) {

    @JavascriptInterface
    fun onMediaBatch(json: String) {
        try {
            if (json.length > 500_000) return
            if (json.trimStart().startsWith("{")) {
                val message = JSONObject(json)
                when (message.optString("type")) {
                    "reset" -> onPageReset()
                    "visibleVideos" -> onVisibleUnlinkedVideoCount(message.optInt("count").coerceIn(0, 100))
                }
                return
            }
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
        const candidatesByUrl = new Map();
        const seenKeys = window.__MediaSaver_seenKeys || (window.__MediaSaver_seenKeys = new Set());
        let deepest = window.__MediaSaver_deepest || 0;
        deepest = Math.max(deepest, window.scrollY + window.innerHeight);
        window.__MediaSaver_deepest = deepest;
        const containerDepth = window.__MediaSaver_containerDepth || (window.__MediaSaver_containerDepth = new WeakMap());

        function canonicalKey(raw) {
            try {
                const url = new URL(raw, document.baseURI);
                url.hash = '';
                const tracking = /^(utm_.+|fbclid|gclid|dclid|gclsrc|msclkid|twclid|igshid|mc_cid|mc_eid|feature|si)$/i;
                for (const name of [...url.searchParams.keys()]) if (tracking.test(name)) url.searchParams.delete(name);
                url.searchParams.sort();
                return url.href;
            } catch(e) { return String(raw || '').trim(); }
        }

        const siteName = document.querySelector('meta[property="og:site_name"]')?.content?.trim() || location.hostname.replace(/^www\./i, '');
        const singleVideoPage = /\/watch\/?(?:\?|$)|\/(shorts|reels?|videos?|status|video|clip)\/[\w-]+/i.test(location.pathname + location.search) ||
            /^video\./i.test(document.querySelector('meta[property="og:type"]')?.content || '');
        let fallbackIndex = 0;
        const jsonLdVideos = [];
        function collectVideoObjects(value) {
            if (Array.isArray(value)) { value.forEach(collectVideoObjects); return; }
            if (!value || typeof value !== 'object') return;
            const types = Array.isArray(value['@type']) ? value['@type'] : [value['@type']];
            if (types.some(type => type === 'VideoObject' || type === 'AudioObject')) jsonLdVideos.push(value);
            if (value['@graph']) collectVideoObjects(value['@graph']);
        }
        document.querySelectorAll('script[type="application/ld+json"]').forEach(script => {
            try { collectVideoObjects(JSON.parse(script.textContent)); } catch(e) {}
        });

        function matchingJsonLd(url) {
            const key = canonicalKey(url);
            return jsonLdVideos.find(item => [item.contentUrl, item.embedUrl, item.url].filter(Boolean).some(value => canonicalKey(Array.isArray(value) ? value[0] : value) === key)) ||
                ((singleVideoPage || jsonLdVideos.length === 1) ? jsonLdVideos[0] : null);
        }

        function validTitle(raw) {
            const value = String(raw || '').replace(/\s+/g, ' ').trim().slice(0, 200);
            if (!value || /^\d{1,2}:\d{2}(?::\d{2})?$/.test(value) ||
                /^https?:\/\/\S+$/i.test(value) ||
                /\b\d{1,2}:\d{2}(?::\d{2})?\b/.test(value) ||
                /\b\d+(?:[.,]\d+)?\s*(?:k|m|b)?\s*(?:views?|plays?|likes?|comments?|subscribers?)\b/i.test(value) ||
                /^(?:(?:channel|profile|user)\s+)?(?:avatar|logo|icon|thumbnail)$/i.test(value) ||
                /^\d+(?:[.,]\d+)?\s*(?:k|m|b)?\s*(?:views?|plays?|likes?|comments?|subscribers?)$/i.test(value) ||
                /^(?:\d{4}[-/.]\d{1,2}[-/.]\d{1,2}|\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}|(?:\d+\s+)?(?:seconds?|minutes?|hours?|days?|weeks?|months?|years?)\s+ago)$/i.test(value) ||
                /^(play|watch|watch now|play video|video|shorts|live)$/i.test(value)) return '';
            return value;
        }

        function validImage(raw) {
            if (!raw) return null;
            try {
                const url = new URL(raw, document.baseURI);
                if (!/^https?:$/.test(url.protocol) || /(^|[/_.-])(icon|avatar|profile|logo|sprite|emoji|channel)([/_.-]|$)/i.test(url.pathname)) return null;
                return url.href;
            } catch(e) { return null; }
        }

        function jsonLdThumbnail(item) {
            if (!item) return null;
            const value = Array.isArray(item.thumbnailUrl) ? item.thumbnailUrl[0] : item.thumbnailUrl;
            return validImage(typeof value === 'object' ? value.url : value);
        }

        function titleFor(element, card, jsonLdName) {
            const heading = card?.querySelector('h1,h2,h3,h4,h5,h6,[itemprop="name"],[class*="title" i],[id*="title" i]');
            const imgAlt = card?.querySelector('img[alt]')?.getAttribute('alt');
            const candidates = [heading?.textContent, jsonLdName, element?.getAttribute?.('title'), element?.getAttribute?.('aria-label'), imgAlt,
                singleVideoPage ? document.querySelector('meta[property="og:title"]')?.content : null];
            for (const candidate of candidates) {
                const value = validTitle(candidate);
                if (value) return value;
            }
            fallbackIndex += 1;
            return siteName + ' ' + fallbackIndex;
        }

        function scrollContainerFor(el) {
            let parent = el.parentElement;
            while (parent && parent !== document.body && parent !== document.documentElement) {
                const overflow = getComputedStyle(parent).overflowY;
                if ((overflow === 'auto' || overflow === 'scroll' || overflow === 'overlay') && parent.scrollHeight > parent.clientHeight + 1) return parent;
                parent = parent.parentElement;
            }
            return null;
        }

        function reached(el) {
            if (!el || !el.getBoundingClientRect) return false;
            const r = el.getBoundingClientRect();
            if (r.width < 80 || r.height < 40 || r.right <= 0 || r.left >= window.innerWidth) return false;
            const style = getComputedStyle(el);
            if (style.display === 'none' || style.visibility === 'hidden' || Number(style.opacity) === 0) return false;
            if (r.top + window.scrollY + r.height / 2 > deepest) return false;
            const scroller = scrollContainerFor(el);
            if (!scroller) return true;
            let reached = containerDepth.get(scroller);
            if (reached === undefined) {
                reached = scroller.scrollTop + scroller.clientHeight;
                containerDepth.set(scroller, reached);
            }
            const localMiddle = scroller.scrollTop + r.top - scroller.getBoundingClientRect().top - scroller.clientTop + r.height / 2;
            return localMiddle <= reached;
        }

        function addCandidate(url, type, mime, title, poster, duration, isEnc, element) {
            if (!url || url.length < 5 || url.startsWith('javascript:')) return;
            if (!reached(element)) return;
            try {
                const absUrl = new URL(url, document.baseURI).href;
                const stableKey = canonicalKey(absUrl);
                const cleanTitle = validTitle(title);
                const cleanPoster = validImage(poster);
                const existing = candidatesByUrl.get(stableKey);
                if (existing) {
                    if (cleanTitle && (!existing.title || existing.title.startsWith(siteName + ' '))) existing.title = cleanTitle;
                    if (!existing.thumbnailUrl && cleanPoster) {
                        existing.thumbnailUrl = cleanPoster;
                    }
                    if (!existing.duration && duration) existing.duration = Math.round(duration);
                    return;
                }
                if (seenKeys.has(stableKey)) return;
                if (candidatesByUrl.size >= 25) return;
                candidatesByUrl.set(stableKey, {
                    key: stableKey,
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
            const imgs = [ ...(container.matches?.('img') ? [container] : []), ...container.querySelectorAll('img') ];
            for (const img of imgs) {
                const label = [img.alt, img.className, img.id, img.getAttribute('role')].join(' ').toLowerCase();
                if (/icon|avatar|profile|logo|sprite|emoji|channel/.test(label)) continue;
                const width = img.naturalWidth || img.width;
                const height = img.naturalHeight || img.height;
                if (width > 0 && height > 0 && (width < 96 || height < 54)) continue;
                const srcset = img.getAttribute('srcset') || img.getAttribute('data-srcset') || '';
                const largestSrc = srcset.split(',').map(part => {
                    const [url, descriptor] = part.trim().split(/\s+/);
                    const size = Number.parseInt(descriptor || '0', 10) || 0;
                    return { url, size };
                }).sort((a, b) => b.size - a.size)[0]?.url;
                for (const candidate of [img.currentSrc, img.getAttribute('src'), img.getAttribute('data-src'), img.getAttribute('data-thumb'), img.getAttribute('data-original'), img.getAttribute('data-lazy-src'), largestSrc]) {
                    const valid = validImage(candidate);
                    if (valid) return valid;
                }
            }
            const nodes = [container, ...container.querySelectorAll('*')];
            for (const node of nodes) {
                const background = getComputedStyle(node).backgroundImage;
                const match = background.match(/url\(["']?(.*?)["']?\)/i);
                const valid = match ? validImage(match[1]) : null;
                if (valid) return valid;
            }
            return null;
        }

        function pagePermalink(el) {
            const links = [el.closest('a[href]'), ...(el.closest('article')?.querySelectorAll('a[href]') || [])];
            for (const link of links) {
                if (!link) continue;
                try {
                    const u = new URL(link.getAttribute('href'), document.baseURI);
                    const path = u.pathname + u.search;
                    if (/\/watch\/?\?|\/(shorts|reels?|videos?|status|video|clip)\/[\w-]+|view_video\.php|viewkey=/i.test(path)) return u.href;
                } catch(e) {}
            }
            return null;
        }

        let currentVideoId = null;
        try {
            const pageUri = new URL(window.location.href);
            if (/youtube\.com$/i.test(pageUri.hostname) || /\.youtube\.com$/i.test(pageUri.hostname)) {
                currentVideoId = pageUri.searchParams.get('v') || pageUri.pathname.match(/\/(?:shorts|live|embed)\/([^/?]+)/i)?.[1] || null;
                if (!currentVideoId) {
                    try { currentVideoId = new URL(document.querySelector('link[rel="canonical"]')?.href || '').searchParams.get('v'); } catch(e) {}
                }
                if (!currentVideoId) {
                    try { currentVideoId = new URL(document.querySelector('meta[property="og:url"]')?.content || '').searchParams.get('v'); } catch(e) {}
                }
                if (!currentVideoId && window.ytInitialPlayerResponse?.videoDetails) currentVideoId = window.ytInitialPlayerResponse.videoDetails.videoId || null;
            }
        } catch(e) {}

        const visibleUnlinkedVideos = Array.from(document.querySelectorAll('video')).filter(video => {
            const r = video.getBoundingClientRect();
            const style = getComputedStyle(video);
            const inView = r.width >= 80 && r.height >= 40 && r.right > 0 && r.left < innerWidth && r.bottom > 0 && r.top < innerHeight && style.display !== 'none' && style.visibility !== 'hidden' && Number(style.opacity) !== 0;
            return inView && !pagePermalink(video);
        });
        if (window.AndroidMediaDetector) window.AndroidMediaDetector.postMessage(JSON.stringify({type: 'visibleVideos', count: visibleUnlinkedVideos.length}));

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
            const card = findCardContainer(el);
            const dur = el.duration && !isNaN(el.duration) ? el.duration : 0;
            const permalink = pagePermalink(el) || (currentVideoId ? window.location.href : null);
            const jsonLd = matchingJsonLd(permalink || src || location.href);
            const poster = validImage(el.poster) || extractImgUrl(card) || jsonLdThumbnail(jsonLd) ||
                (singleVideoPage ? validImage(document.querySelector('meta[property="og:image"]')?.content) : null);
            const title = titleFor(el, card, jsonLd?.name);
            if (permalink) {
                addCandidate(permalink, 'VIDEO_CARD', null, title, poster, dur, isEnc, el);
            } else if (src) {
                addCandidate(src, isAudio ? 'DOM_AUDIO' : 'DOM_VIDEO', el.type, title, poster, dur, isEnc, el);
            }
            if (!permalink) el.querySelectorAll('source').forEach(s => {
                if (s.src) {
                    addCandidate(s.src, 'SOURCE_ELEMENT', s.type, title, poster, dur, isEnc, el);
                }
            });
        });

        // 2. OpenGraph Meta Tags
        const ogVideo = document.querySelector('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]');
        if (singleVideoPage && ogVideo?.content) {
            const mediaElement = document.querySelector('video, audio, iframe[src]') || document.querySelector('a[href]');
            if (mediaElement) {
                const jsonLd = matchingJsonLd(ogVideo.content);
                addCandidate(
                    ogVideo.content,
                    'OPEN_GRAPH',
                    'video/mp4',
                    titleFor(mediaElement, findCardContainer(mediaElement), jsonLd?.name),
                    validImage(mediaElement.poster) || extractImgUrl(findCardContainer(mediaElement)) || jsonLdThumbnail(jsonLd) || validImage(document.querySelector('meta[property="og:image"]')?.content),
                    0,
                    !!mediaElement.mediaKeys,
                    mediaElement
                );
            }
        }

        // 3. JSON-LD VideoObject
        jsonLdVideos.forEach(item => {
            const contentUrl = item.contentUrl || item.embedUrl || item.url;
            if (!contentUrl) return;
            const targetUrl = Array.isArray(contentUrl) ? contentUrl[0] : (typeof contentUrl === 'object' ? contentUrl.url : contentUrl);
            if (!targetUrl) return;
            const targetKey = canonicalKey(targetUrl);
            const mediaElement = Array.from(document.querySelectorAll('video,audio,iframe[src],a[href]')).find(element => {
                const value = element.currentSrc || element.src || element.getAttribute('href') || '';
                return canonicalKey(value) === targetKey && reached(element);
            }) || (singleVideoPage || jsonLdVideos.length === 1 ? document.querySelector('video,audio,iframe[src],a[href]') : null);
            if (!mediaElement) return;
            const card = findCardContainer(mediaElement);
            addCandidate(
                targetUrl,
                'JSON_LD',
                item.encodingFormat || null,
                titleFor(mediaElement, card, item.name),
                validImage(mediaElement.poster) || extractImgUrl(card) || jsonLdThumbnail(item) || (singleVideoPage ? validImage(document.querySelector('meta[property="og:image"]')?.content) : null),
                0,
                !!mediaElement.mediaKeys,
                mediaElement
            );
        });

        // 4. Scan video card links inside listing, search, feed and channel pages (including Shadow DOM)
        const allAnchors = [];
        collectDeep(document, 'a[href]', allAnchors);
        allAnchors.forEach(a => {
            const href = a.getAttribute('href') || '';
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
                /\.(mp4|m3u8|mpd|webm|mkv|mov|m4a|mp3|ogg|opus)$/.test(pathOnly);

            if (isVideoLink) {
                try {
                    const absUrl = new URL(href, document.baseURI).href;
                    if (currentVideoId) {
                        let candidateId = null;
                        try {
                            const candidateUri = new URL(absUrl);
                            candidateId = candidateUri.searchParams.get('v') || candidateUri.pathname.match(/\/(?:shorts|live|embed|video)\/([^/?]+)/i)?.[1] || null;
                        } catch(e) {}
                        // On a YouTube watch page, card links are recommendations and
                        // must not be offered as downloadable media. Keep only the
                        // card that points at the currently displayed video; links
                        // without a video id are not attributable to this page.
                        if (candidateId !== currentVideoId) return;
                    }
                    const card = findCardContainer(a);
                    const jsonLd = matchingJsonLd(absUrl);
                    const cardTitle = titleFor(a, card, jsonLd?.name);
                    const poster = extractImgUrl(a) || extractImgUrl(card) || jsonLdThumbnail(jsonLd) ||
                        (singleVideoPage ? validImage(document.querySelector('meta[property="og:image"]')?.content) : null);
                    addCandidate(absUrl, 'VIDEO_CARD', 'video/mp4', cardTitle, poster, 0, false, a);
                } catch(e) {}
            }
        });

        const embedPattern = /youtube(-nocookie)?\.com\/embed\/|player\.vimeo\.com\/video\/|dailymotion\.com\/embed\//i;
        document.querySelectorAll('iframe[src]').forEach(frame => {
            const src = frame.getAttribute('src') || '';
            if (embedPattern.test(src)) {
                const card = findCardContainer(frame);
                const jsonLd = matchingJsonLd(src);
                const poster = extractImgUrl(card) || jsonLdThumbnail(jsonLd) ||
                    (singleVideoPage ? validImage(document.querySelector('meta[property="og:image"]')?.content) : null);
                addCandidate(src, 'VIDEO_CARD', 'video/mp4', titleFor(frame, card, jsonLd?.name), poster, 0, false, frame);
            }
        });

        const results = Array.from(candidatesByUrl.values()).filter(item => !seenKeys.has(item.key));
        results.forEach(item => seenKeys.add(item.key));
        if (results.length > 0 && window.AndroidMediaDetector) {
            window.AndroidMediaDetector.postMessage(JSON.stringify(results));
        }
        } catch(err) {}
    }

    // Record the deepest viewport bottom immediately so a fast scroll cannot skip a page segment.
    window.__MediaSaver_deepest = Math.max(window.__MediaSaver_deepest || 0, window.scrollY + window.innerHeight);
    let currentRoute = location.pathname + location.search;
    function resetForRoute() {
        const nextRoute = location.pathname + location.search;
        if (nextRoute === currentRoute) return;
        currentRoute = nextRoute;
        window.__MediaSaver_seenKeys = new Set();
        window.__MediaSaver_deepest = 0;
        window.__MediaSaver_containerDepth = new WeakMap();
        if (window.AndroidMediaDetector) window.AndroidMediaDetector.postMessage(JSON.stringify({type: 'reset'}));
        setTimeout(() => {
            window.__MediaSaver_deepest = window.scrollY + window.innerHeight;
            detectMedia();
        }, 600);
    }
    const originalPushState = history.pushState;
    history.pushState = function(...args) { const result = originalPushState.apply(this, args); resetForRoute(); return result; };
    const originalReplaceState = history.replaceState;
    history.replaceState = function(...args) { const result = originalReplaceState.apply(this, args); resetForRoute(); return result; };
    addEventListener('popstate', resetForRoute);
    document.addEventListener('scroll', event => {
        window.__MediaSaver_deepest = Math.max(window.__MediaSaver_deepest || 0, window.scrollY + window.innerHeight);
        const target = event.target;
        if (target && target.nodeType === 1 && target !== document.documentElement && target !== document.body) {
            const depths = window.__MediaSaver_containerDepth || (window.__MediaSaver_containerDepth = new WeakMap());
            depths.set(target, Math.max(depths.get(target) || 0, target.scrollTop + target.clientHeight));
        }
        if (debounceTimer) clearTimeout(debounceTimer);
        debounceTimer = setTimeout(detectMedia, 150);
    }, { capture: true, passive: true });

    // Run immediately and rescan after relevant DOM changes.
    detectMedia();
    let debounceTimer = null;
    const observer = new MutationObserver(() => {
        if (debounceTimer) clearTimeout(debounceTimer);
        debounceTimer = setTimeout(detectMedia, 350);
    });
    function startObserving() {
        const root = document.body || document.documentElement;
        if (root) {
            try { observer.observe(root, { childList: true, subtree: true, attributes: true, attributeFilter: ['src', 'href', 'poster', 'class', 'style'] }); } catch(e) {}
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
