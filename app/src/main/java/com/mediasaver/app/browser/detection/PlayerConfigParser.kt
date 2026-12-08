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
            // Malformed JSON â€” silently ignore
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
        val author = extractAuthor(config)
        val pageTitle = optString(config, "video_title")
            ?: optString(config, "title")

        // Reject if title looks like a raw URL
        val cleanTitle = if (com.mediasaver.app.browser.detection.PageContextClassifier.isUrlLikeTitle(pageTitle)) {
            null
        } else {
            pageTitle?.trim()
        }

        val definitions = extractMediaDefinitions(config)

        for (def in definitions) {
            val videoUrl = extractVideoUrl(def) ?: continue

            // Apply SSRF filter â€” reject any non-public URL
            if (!PageMediaResolver.isExtractableUrl(videoUrl)) continue

            // Reject blob URLs â€” cannot be fetched directly
            if (videoUrl.startsWith("blob:", ignoreCase = true)) continue

            // Reject advertising resources
            if (AdvertisingBlocklist.isAdvertisingResource(videoUrl)) continue

            val quality = extractQuality(def) ?: 0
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
                isProtected = false,
                author = author
            )
            onMediaDetected(media)
        }
    }

    /**
     * Extract author/channel/uploader name from a player config object.
     */
    fun extractAuthor(config: JsonObject): String? {
        val candidates = listOf("author", "uploader", "channel", "owner", "user", "creator")
        for (key in candidates) {
            val v = optString(config, key)?.trim()
            if (!v.isNullOrEmpty() && !com.mediasaver.app.browser.detection.PageContextClassifier.isUrlLikeTitle(v)) {
                return v
            }
        }
        return null
    }

    /**
     * Parse quality from numeric (720), string ("720", "720P", "quality_720p", "4K"), or array (["720","480"]).
     */
    fun extractQuality(def: JsonObject): Int? {
        val el = def.get("quality") ?: def.get("label") ?: return null
        if (el.isJsonPrimitive) {
            return parseQualityString(el.asString)
        }
        if (el.isJsonArray) {
            var best: Int? = null
            for (item in el.asJsonArray) {
                if (item.isJsonPrimitive) {
                    val q = parseQualityString(item.asString)
                    if (q != null && (best == null || q > best)) {
                        best = q
                    }
                }
            }
            return best
        }
        return null
    }

    internal fun parseQualityString(raw: String?): Int? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("4K", ignoreCase = true)) return 2160
        trimmed.toIntOrNull()?.let { if (it > 0) return it }
        val match = Regex("(\\d{3,4})\\s*p?", RegexOption.IGNORE_CASE).find(trimmed)
        return match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    /**
     * Extract embedded `var flashvars_<id> = { ... };` or `playerConfig = { ... };` JSON objects
     * from inline script or HTML text, skipping function assignments (e.g. `getEnv`).
     */
    fun parseFlashvarsFromScript(
        scriptText: String,
        pageUrl: String,
        onMediaDetected: (DetectedMedia) -> Unit
    ) {
        val declRegex = Regex("""\b(?:var|let|const)?\s*(flashvars_[A-Za-z0-9_]+|playerConfig)\s*=\s*\{""")
        for (match in declRegex.findAll(scriptText)) {
            val openBraceIdx = match.range.last
            val jsonBlock = extractBalancedBraces(scriptText, openBraceIdx) ?: continue
            val sanitized = sanitizeJsObjectLiteral(jsonBlock)
            try {
                val element = JsonParser.parseString(sanitized)
                if (element.isJsonObject) {
                    val obj = element.asJsonObject
                    if (!obj.has("pageUrl") && pageUrl.isNotBlank()) {
                        obj.addProperty("pageUrl", pageUrl)
                    }
                    parsePlayerConfig(obj, onMediaDetected)
                }
            } catch (_: Exception) {
                // Malformed or non-JSON JS object literal â€” ignore
            }
        }
    }

    private fun extractBalancedBraces(text: String, startIdx: Int): String? {
        if (startIdx < 0 || startIdx >= text.length || text[startIdx] != '{') return null
        var depth = 0
        var inString = false
        var quoteChar = '\u0000'
        var escaped = false
        for (i in startIdx until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                if (c == '\\') {
                    escaped = true
                } else if (c == quoteChar) {
                    inString = false
                }
                continue
            }
            when (c) {
                '"', '\'' -> {
                    inString = true
                    quoteChar = c
                }
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return text.substring(startIdx, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun sanitizeJsObjectLiteral(raw: String): String {
        // Remove trailing commas before } or ] which are valid in JS but invalid in strict JSON
        return raw.replace(Regex(",\\s*([}\\]])"), "$1")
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
     * Supports numeric seconds (754), numeric strings ("754"), and formatted durations ("12:34", "1:02:03").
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
                    val parsed = parseDurationString(prim.asString)
                    if (parsed != null && parsed > 0) return parsed
                }
            }
        }
        return null
    }

    internal fun parseDurationString(raw: String?): Long? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { return if (it > 0) it else null }
        val parts = trimmed.split(":")
        if (parts.size !in 2..3) return null
        val nums = parts.map { it.toLongOrNull() ?: return null }
        if (nums.any { it < 0 }) return null
        val total = when (nums.size) {
            2 -> nums[0] * 60 + nums[1]
            3 -> nums[0] * 3600 + nums[1] * 60 + nums[2]
            else -> null
        }
        return total?.takeIf { it > 0 }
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
            if (typeof dv === 'number' && dv > 0) { dur = Math.round(dv); break; }
            if (typeof dv === 'string') {
                var trimmed = dv.trim();
                if (trimmed.indexOf(':') !== -1) {
                    var parts = trimmed.split(':').map(function(p) { return parseInt(p, 10); });
                    if (parts.length === 2 && !isNaN(parts[0]) && !isNaN(parts[1])) {
                        dur = parts[0] * 60 + parts[1]; break;
                    } else if (parts.length === 3 && !isNaN(parts[0]) && !isNaN(parts[1]) && !isNaN(parts[2])) {
                        dur = parts[0] * 3600 + parts[1] * 60 + parts[2]; break;
                    }
                } else {
                    var n = parseInt(trimmed, 10);
                    if (n > 0) { dur = n; break; }
                }
            }
        }
        var subs = null;
        for (var si = 0; si < subtitleFields.length; si++) {
            var sv = obj[subtitleFields[si]];
            if (typeof sv === 'string' && sv.length > 5) { subs = sv; break; }
        }
        var title = obj['video_title'] || obj['title'] || '';
        var author = obj['author'] || obj['uploader'] || obj['channel'] || obj['owner'] || '';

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
            var rawQ = def['quality'];
            var quality = 0;
            if (typeof rawQ === 'number') {
                quality = rawQ;
            } else if (typeof rawQ === 'string') {
                if (rawQ.toLowerCase() === '4k') quality = 2160;
                else {
                    var qm = rawQ.match(/(\d{3,4})/);
                    quality = qm ? parseInt(qm[1], 10) : 0;
                }
            } else if (Array.isArray(rawQ) && rawQ.length > 0) {
                for (var qi = 0; qi < rawQ.length; qi++) {
                    var qn = parseInt(rawQ[qi], 10) || 0;
                    if (qn > quality) quality = qn;
                }
            }
            safeDefs.push({ videoUrl: videoUrl, quality: quality });
        }
        if (safeDefs.length === 0) return null;

        return {
            pageUrl: pageUrl,
            image_url: thumb,
            video_duration: dur,
            closedCaptionsFile: subs,
            title: title,
            author: author,
            mediaDefinitions: safeDefs
        };
    }

    function scanWindow() {
        var pageUrl = window.location.href;
        var results = [];
        var seen = new Set();

        try {
            var props = Object.keys(window);
            // Prioritize flashvars* and player* globals before the general 200-object cap
            props.sort(function(a, b) {
                var aPri = /^(flashvars|player)/i.test(a) ? 0 : 1;
                var bPri = /^(flashvars|player)/i.test(b) ? 0 : 1;
                return aPri - bPri;
            });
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
