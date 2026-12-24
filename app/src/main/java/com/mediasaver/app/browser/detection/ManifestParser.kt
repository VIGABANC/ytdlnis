package com.mediasaver.app.browser.detection

import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object ManifestParser {
    private const val MAX_MANIFEST_BYTES = 1024 * 1024
    private val manifestClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(12, TimeUnit.SECONDS)
        .dns { host ->
            Dns.SYSTEM.lookup(host).also { addresses ->
                if (addresses.any { it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress || it.isSiteLocalAddress || it.isMulticastAddress || (it.address.size == 16 && (it.address[0].toInt() and 0xfe) == 0xfc) }) {
                    throw java.net.UnknownHostException("Non-public manifest host")
                }
            }
        }
        .build()

    data class ParsedVariant(
        val url: String,
        val resolution: String? = null,
        val bandwidth: Long? = null,
        val formatHint: String? = null,
        val codecs: String? = null,
        val qualityLabel: String? = null
    )

    data class ManifestResult(
        val isManifest: Boolean,
        val isProtected: Boolean,
        val variants: List<ParsedVariant> = emptyList()
    )

    private data class CachedManifest(
        val etag: String?,
        val result: ManifestResult
    )

    private val sessionCache = ConcurrentHashMap<String, CachedManifest>()

    fun clearCache() {
        sessionCache.clear()
    }

    fun getCachedManifest(url: String, etag: String? = null): ManifestResult? {
        val cached = sessionCache[url] ?: return null
        if (etag != null && cached.etag != null && cached.etag != etag) return null
        return cached.result
    }

    fun putCachedManifest(url: String, etag: String?, result: ManifestResult) {
        sessionCache[url] = CachedManifest(etag, result)
    }

    fun isHlsUrl(url: String): Boolean {
        val path = url.substringBefore("?").lowercase()
        return path.endsWith(".m3u8")
    }

    fun isDashUrl(url: String): Boolean {
        val path = url.substringBefore("?").lowercase()
        return path.endsWith(".mpd")
    }

    fun parseHlsManifest(content: String, baseUrl: String): ManifestResult {
        if (!content.contains("#EXTM3U")) {
            return ManifestResult(isManifest = false, isProtected = false)
        }

        var isProtected = false
        val variants = mutableListOf<ParsedVariant>()
        val lines = content.lines().map { it.trim() }

        var currentResolution: String? = null
        var currentBandwidth: Long? = null
        var currentCodecs: String? = null

        for (line in lines) {
            if (line.startsWith("#EXT-X-KEY:")) {
                // AES-128 is standard HLS encryption (handled by yt-dlp), NOT DRM.
                // Only flag as DRM when a DRM key system (Widevine, PlayReady, FairPlay) is present.
                val hasDrmKeyFormat = line.contains("com.widevine", ignoreCase = true) ||
                    line.contains("com.microsoft.playready", ignoreCase = true) ||
                    line.contains("com.apple.fps", ignoreCase = true) ||
                    line.contains("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed", ignoreCase = true) ||
                    line.contains("9a04f079-9840-4286-ab92-e65be0885f95", ignoreCase = true)
                if (hasDrmKeyFormat && !line.contains("METHOD=AES-128", ignoreCase = true)) {
                    isProtected = true
                }
            } else if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val resMatch = Regex("RESOLUTION=(\\d+x\\d+)").find(line)
                currentResolution = resMatch?.groupValues?.get(1)

                val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                currentBandwidth = bwMatch?.groupValues?.get(1)?.toLongOrNull()

                val codecsMatch = Regex("CODECS=\"([^\"]+)\"").find(line)
                currentCodecs = codecsMatch?.groupValues?.get(1)
            } else if (line.isNotBlank() && !line.startsWith("#")) {
                val absoluteUrl = resolveUrl(baseUrl, line)
                val height = currentResolution?.substringAfter("x")?.toIntOrNull()
                val qualityLabel = if (height != null && height > 0) "${height}p" else null
                variants.add(
                    ParsedVariant(
                        url = absoluteUrl,
                        resolution = currentResolution,
                        bandwidth = currentBandwidth,
                        formatHint = qualityLabel ?: currentResolution ?: (if (currentBandwidth != null) "${currentBandwidth / 1000} kbps" else "HLS"),
                        codecs = currentCodecs,
                        qualityLabel = qualityLabel
                    )
                )
                currentResolution = null
                currentBandwidth = null
                currentCodecs = null
            }
        }

        return ManifestResult(
            isManifest = true,
            isProtected = isProtected,
            variants = variants
        )
    }

    fun parseDashManifest(content: String, baseUrl: String): ManifestResult {
        if (!content.contains("<MPD") && !content.contains("urn:mpeg:dash:schema:mpd:2011")) {
            return ManifestResult(isManifest = false, isProtected = false)
        }

        // Check DRM indicators
        val isProtected = content.contains("ContentProtection", ignoreCase = true) &&
                (content.contains("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed", ignoreCase = true) || // Widevine
                        content.contains("9a04f079-9840-4286-ab92-e65be0885f95", ignoreCase = true) || // PlayReady
                        content.contains("cenc", ignoreCase = true))

        val variants = mutableListOf<ParsedVariant>()
        val repRegex = Regex("<Representation[^>]+>", RegexOption.DOT_MATCHES_ALL)
        val matches = repRegex.findAll(content)

        for (match in matches) {
            val repTag = match.value
            val width = Regex("width=\"(\\d+)\"").find(repTag)?.groupValues?.get(1)
            val height = Regex("height=\"(\\d+)\"").find(repTag)?.groupValues?.get(1)
            val bw = Regex("bandwidth=\"(\\d+)\"").find(repTag)?.groupValues?.get(1)?.toLongOrNull()

            val resolution = if (width != null && height != null) "${width}x${height}" else null
            variants.add(
                ParsedVariant(
                    url = baseUrl,
                    resolution = resolution,
                    bandwidth = bw,
                    formatHint = resolution ?: (if (bw != null) "${bw / 1000} kbps" else "DASH")
                )
            )
        }

        return ManifestResult(
            isManifest = true,
            isProtected = isProtected,
            variants = variants
        )
    }

    fun resolveUrl(base: String, relative: String): String {
        return try {
            val baseUri = URI(base)
            baseUri.resolve(relative).toString()
        } catch (e: Exception) {
            relative
        }
    }

    /**
     * Convert parsed HLS variants into individual [DetectedMedia] items with quality, codecs,
     * bandwidth, and resolution populated.
     */
    fun toDetectedMediaVariants(
        baseMedia: DetectedMedia,
        manifest: ManifestResult
    ): List<DetectedMedia> {
        if (!manifest.isManifest || manifest.variants.isEmpty()) return emptyList()
        return manifest.variants.map { variant ->
            val quality = variant.qualityLabel ?: variant.formatHint
            DetectedMedia(
                id = DetectedMedia.generateId(baseMedia.pageUrl, variant.url),
                pageUrl = baseMedia.pageUrl,
                streamUrl = variant.url,
                title = baseMedia.title,
                thumbnailUrl = baseMedia.thumbnailUrl,
                mimeType = "application/x-mpegURL",
                format = quality,
                durationSeconds = baseMedia.durationSeconds,
                mediaKind = MediaKind.STREAM_MANIFEST,
                source = DetectionSource.HLS_MANIFEST,
                isProtected = manifest.isProtected,
                headers = baseMedia.headers,
                author = baseMedia.author,
                resolution = variant.resolution,
                codecs = variant.codecs,
                bandwidth = variant.bandwidth
            )
        }
    }

    /**
     * Fetch (if not cached for the session with matching ETag) and parse an HLS master playlist.
     * Intended to be called off the main thread.
     */
    suspend fun getOrFetchHls(
        url: String,
        headers: Map<String, String> = emptyMap(),
        fetcher: suspend (String, Map<String, String>) -> Pair<String?, String?> = ::defaultFetch
    ): ManifestResult? {
        val (body, etag) = fetcher(url, headers)
        getCachedManifest(url, etag)?.let { return it }
        val content = body ?: return null
        val parsed = parseHlsManifest(content, url)
        if (parsed.isManifest) {
            putCachedManifest(url, etag, parsed)
        }
        return parsed
    }

    fun defaultFetch(url: String, headers: Map<String, String>): Pair<String?, String?> {
        return fetchWithClient(url, headers, manifestClient)
    }

    internal fun fetchWithClient(url: String, headers: Map<String, String>, client: OkHttpClient): Pair<String?, String?> {
        return try {
            val target = URI(url)
            if (target.scheme !in listOf("http", "https") || target.host.isNullOrBlank() || target.userInfo != null) return null to null
            val request = Request.Builder().url(url).apply {
                headers.forEach { (key, value) ->
                    if (!key.equals("X-Page-Url", true) && !key.equals("Host", true)) header(key, value)
                }
            }.build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null to null
                val stream = response.body.byteStream()
                val bytes = stream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > MAX_MANIFEST_BYTES) return null to null
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                String(bytes, Charsets.UTF_8) to response.header("ETag")
            }
        } catch (_: Exception) {
            null to null
        }
    }
}

