package com.mediasaver.app.browser.detection

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import com.mediasaver.app.browser.resolve.PageMediaResolver

/**
 * Generic parser for player configuration objects embedded in page JavaScript.
 *
 * Many video websites expose their media definitions through runtime JavaScript variables
 * that follow a consistent structure:
 * - A list of media definitions (e.g. `mediaDefinitions`)
 * - Each definition contains a media URL (e.g. `videoUrl`)
 * - Each definition may include a quality label (e.g. `quality`)
 * - The root object may include thumbnail (`image_url`) and duration (`video_duration`)
 * - The root object may include subtitle references (e.g. `closedCaptionsFile`)
 *
 * This parser is intentionally site-agnostic. It does NOT:
 * - Hardcode any hostname or site name
 * - Execute arbitrary JavaScript
 * - Trust a URL merely because it appears in a configuration object
 *
 * All candidate URLs extracted here must still pass [PageMediaResolver.isExtractableUrl]
 * and go through the standard validation pipeline before being shown to the user.
 *
 * Uses Gson for JSON parsing to ensure pure JVM compatibility across Android and unit test runtimes.
 */
object PlayerConfigParser {

    /**
     * Parse a JSON string representing a player configuration batch report from the page.
     *
     * @param json the JSON string from the JavaScript bridge
     * @param onMediaDetected callback invoked for each valid [DetectedMedia] found
     */
    fun parsePlayerConfigBatch(
        json: String,
        onMediaDetected: (DetectedMedia) -> Unit
    ) {
        try {
            val element = JsonParser.parseString(json)
            if (element.isJsonArray) {
                val array = element.asJsonArray
                for (item in array) {
                    if (item.isJsonObject) {
                        parsePlayerConfig(item.asJsonObject, onMediaDetected)
                    }
                }
            } else if (element.isJsonObject) {
                parsePlayerConfig(element.asJsonObject, onMediaDetected)
            }
        } catch (e: Exception) {
            // Malformed JSON — silently ignore
        }
    }

    /**
     * Parse a single player configuration object.
     */
    fun parsePlayerConfig(
        config: JsonObject,
        onMediaDetected: (DetectedMedia) -> Unit
    ) {
        val pageUrl = optString(config, "pageUrl") ?: ""

        val thumbnailUrl = extractThumbnail(config)
        val durationSeconds = extractDuration(config)
        val pageTitle = optString(config, "video_title")
            ?: optString(config, "title")

        // Reject if title looks like a raw URL
        val cleanTitle = if (com.mediasaver.app.browser.PageContextClassifier.isUrlLikeTitle(pageTitle)) {
            null
        } else {
            pageTitle?.trim()
        }

        val definitions = extractMediaDefinitions(config)

        for (def in definitions) {
            val videoUrl = extractVideoUrl(def) ?: continue

            // Apply SSRF filter — reject any non-public URL
            if (!PageMediaResolver.isExtractableUrl(videoUrl)) continue

            // Reject blob URLs — cannot be fetched directly
            if (videoUrl.startsWith("blob:", ignoreCase = true)) continue

            // Reject advertising resources
            if (AdvertisingBlocklist.isAdvertisingResource(videoUrl)) continue

            val quality = optInt(def, "quality") ?: 0
            val defFormat = if (quality > 0) "${quality}p" else null

            val media = DetectedMedia(
                id = DetectedMedia.generateId(pageUrl, videoUrl),
                pageUrl = pageUrl,
                streamUrl = videoUrl,
                title = cleanTitle ?: "",
                thumbnailUrl = thumbnailUrl,
                durationSeconds = durationSeconds,
                format = defFormat,
                mediaKind = resolveMediaKind(videoUrl),
                source = DetectionSource.PLAYER_CONFIG,
                isProtected = false
            )
            onMediaDetected(media)
        }
    }

    /**
     * Extract thumbnail URL from a player config object.
     */
    fun extractThumbnail(config: JsonObject): String? {
        val candidates = listOf("image_url", "thumbnail_url", "thumbnailUrl", "poster", "thumb")
        for (key in candidates) {
            val v = optString(config, key)?.trim()
            if (!v.isNullOrEmpty() && PageMediaResolver.isExtractableUrl(v) && !AdvertisingBlocklist.isAdvertisingResource(v)) {
                return v
            }
        }
        return null
    }

    /**
     * Extract video duration in seconds from a player config object.
     */
    fun extractDuration(config: JsonObject): Long? {
        val candidates = listOf("video_duration", "duration", "durationSeconds")
        for (key in candidates) {
            val el = config.get(key) ?: continue
            if (el.isJsonPrimitive) {
                val prim = el.asJsonPrimitive
                if (prim.isNumber) {
                    val n = prim.asLong
                    if (n > 0) return n
                } else if (prim.isString) {
                    val n = prim.asString.trim().toLongOrNull()
                    if (n != null && n > 0) return n
                }
            }
        }
        return null
    }

    /**
     * Extract subtitle/caption file URL from a player config object.
     */
    fun extractSubtitle(config: JsonObject): String? {
        val candidates = listOf("closedCaptionsFile", "subtitleUrl", "captionsUrl", "subs_url")
        for (key in candidates) {
            val v = optString(config, key)?.trim()
            if (!v.isNullOrEmpty() && PageMediaResolver.isExtractableUrl(v) && !AdvertisingBlocklist.isAdvertisingResource(v)) {
                return v
            }
        }
        return null
    }

    /**
     * Find and return a list of media definition objects from the config.
     */
    fun extractMediaDefinitions(config: JsonObject): List<JsonObject> {
        val knownFields = listOf("mediaDefinitions", "media_definitions", "sources", "streams", "formats")
        for (field in knownFields) {
            val el = config.get(field)
            if (el != null && el.isJsonArray) {
                val arr = el.asJsonArray
                val list = mutableListOf<JsonObject>()
                for (item in arr) {
                    if (item.isJsonObject && extractVideoUrl(item.asJsonObject) != null) {
                        list.add(item.asJsonObject)
                    }
                }
                if (list.isNotEmpty()) return list
            }
        }

        // Fall back: scan all array fields
        for ((_, el) in config.entrySet()) {
            if (el != null && el.isJsonArray) {
                val arr = el.asJsonArray
                val list = mutableListOf<JsonObject>()
                for (item in arr) {
                    if (item.isJsonObject && extractVideoUrl(item.asJsonObject) != null) {
                        list.add(item.asJsonObject)
                    }
                }
                if (list.isNotEmpty()) return list
            }
        }

        return emptyList()
    }

    /**
     * Extract a video URL from a media definition object.
     */
    fun extractVideoUrl(def: JsonObject): String? {
        val candidates = listOf("videoUrl", "video_url", "url", "src", "file", "stream_url")
        for (key in candidates) {
            val v = optString(def, key)?.trim()
            if (!v.isNullOrEmpty() && v.length > 5 && !v.startsWith("javascript:", ignoreCase = true)) {
                return v
            }
        }
        return null
    }

    private fun optString(obj: JsonObject, key: String): String? {
        val el = obj.get(key) ?: return null
        return if (el.isJsonPrimitive && el.asJsonPrimitive.isString) {
            el.asString
        } else if (el.isJsonPrimitive) {
            el.asString
        } else null
    }

    private fun optInt(obj: JsonObject, key: String): Int? {
        val el = obj.get(key) ?: return null
        return if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
            el.asInt
        } else if (el.isJsonPrimitive) {
            el.asString.toIntOrNull()
        } else null
    }

    private fun resolveMediaKind(url: String): MediaKind {
        val lower = url.substringBefore("?").lowercase()
        return when {
            lower.endsWith(".m3u8") -> MediaKind.STREAM_MANIFEST
            lower.endsWith(".mpd") -> MediaKind.STREAM_MANIFEST
            lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
                lower.endsWith(".ogg") || lower.endsWith(".opus") -> MediaKind.AUDIO
            else -> MediaKind.VIDEO
        }
    }

    const val SCRIPT = """
(function() {
    if (window.__MediaSaver_playerConfig_installed) return;
    window.__MediaSaver_playerConfig_installed = true;

    var mediaUrlFields = ['videoUrl', 'video_url', 'url', 'src', 'file', 'stream_url'];
    var definitionFields = ['mediaDefinitions', 'media_definitions', 'sources', 'streams', 'formats'];
    var thumbFields = ['image_url', 'thumbnail_url', 'thumbnailUrl', 'poster', 'thumb'];
    var durationFields = ['video_duration', 'duration', 'durationSeconds'];
    var subtitleFields = ['closedCaptionsFile', 'subtitleUrl', 'captionsUrl', 'subs_url'];

    function looksLikeMediaDef(obj) {
        if (!obj || typeof obj !== 'object') return false;
        for (var i = 0; i < mediaUrlFields.length; i++) {
            var v = obj[mediaUrlFields[i]];
            if (typeof v === 'string' && v.length > 5 && (v.startsWith('http') || v.startsWith('//'))) {
                return true;
            }
        }
        return false;
    }

    function extractFromObject(obj, pageUrl) {
        if (!obj || typeof obj !== 'object') return null;

        var defs = null;
        for (var di = 0; di < definitionFields.length; di++) {
            var arr = obj[definitionFields[di]];
            if (Array.isArray(arr) && arr.length > 0 && looksLikeMediaDef(arr[0])) {
                defs = arr;
                break;
            }
        }
        if (!defs) {
            var keys = Object.keys(obj);
            for (var ki = 0; ki < keys.length && ki < 50; ki++) {
                var val = obj[keys[ki]];
                if (Array.isArray(val) && val.length > 0 && looksLikeMediaDef(val[0])) {
                    defs = val;
                    break;
                }
            }
        }
        if (!defs || defs.length === 0) return null;

        var thumb = null;
        for (var ti = 0; ti < thumbFields.length; ti++) {
            var tv = obj[thumbFields[ti]];
            if (typeof tv === 'string' && tv.length > 5) { thumb = tv; break; }
        }
        var dur = 0;
        for (var dui = 0; dui < durationFields.length; dui++) {
            var dv = obj[durationFields[dui]];
            if (typeof dv === 'number' && dv > 0) { dur = dv; break; }
            if (typeof dv === 'string') { var n = parseInt(dv, 10); if (n > 0) { dur = n; break; } }
        }
        var subs = null;
        for (var si = 0; si < subtitleFields.length; si++) {
            var sv = obj[subtitleFields[si]];
            if (typeof sv === 'string' && sv.length > 5) { subs = sv; break; }
        }
        var title = obj['video_title'] || obj['title'] || '';

        var safeDefs = [];
        for (var i = 0; i < defs.length && i < 20; i++) {
            var def = defs[i];
            if (!looksLikeMediaDef(def)) continue;
            var videoUrl = null;
            for (var fi = 0; fi < mediaUrlFields.length; fi++) {
                var fv = def[mediaUrlFields[fi]];
                if (typeof fv === 'string' && fv.length > 5) { videoUrl = fv; break; }
            }
            if (!videoUrl) continue;
            var quality = typeof def['quality'] === 'number' ? def['quality'] :
                (typeof def['quality'] === 'string' ? parseInt(def['quality'], 10) || 0 : 0);
            safeDefs.push({ videoUrl: videoUrl, quality: quality });
        }
        if (safeDefs.length === 0) return null;

        return {
            pageUrl: pageUrl,
            image_url: thumb,
            video_duration: dur,
            closedCaptionsFile: subs,
            title: title,
            mediaDefinitions: safeDefs
        };
    }

    function scanWindow() {
        var pageUrl = window.location.href;
        var results = [];
        var seen = new Set();

        try {
            var props = Object.keys(window);
            var checked = 0;
            for (var i = 0; i < props.length && checked < 200; i++) {
                var key = props[i];
                if (key.startsWith('__MediaSaver') || key.startsWith('Android') ||
                    key === 'window' || key === 'document' || key === 'location' ||
                    key === 'navigator' || key === 'history' || key === 'screen') continue;
                try {
                    var val = window[key];
                    if (!val || typeof val !== 'object') continue;
                    checked++;
                    var extracted = extractFromObject(val, pageUrl);
                    if (extracted) {
                        var sig = JSON.stringify(extracted.mediaDefinitions[0]);
                        if (!seen.has(sig)) {
                            seen.add(sig);
                            results.push(extracted);
                        }
                    }
                } catch(e) {}
            }
        } catch(e) {}

        if (results.length > 0 && window.AndroidPlayerConfigDetector) {
            try {
                window.AndroidPlayerConfigDetector.onPlayerConfigBatch(JSON.stringify(results));
            } catch(e) {}
        }
    }

    if (document.readyState === 'complete') {
        setTimeout(scanWindow, 500);
    } else {
        window.addEventListener('load', function() { setTimeout(scanWindow, 500); });
    }
    var debounceTimer = null;
    var observer = new MutationObserver(function() {
        if (debounceTimer) clearTimeout(debounceTimer);
        debounceTimer = setTimeout(scanWindow, 1500);
    });
    observer.observe(document.documentElement, { childList: true, subtree: false });
})();
"""
}
