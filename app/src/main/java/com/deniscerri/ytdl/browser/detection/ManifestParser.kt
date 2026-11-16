package com.deniscerri.ytdl.browser.detection

import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.DetectionSource
import com.deniscerri.ytdl.browser.model.MediaKind
import java.net.URI

object ManifestParser {

    data class ParsedVariant(
        val url: String,
        val resolution: String? = null,
        val bandwidth: Long? = null,
        val formatHint: String? = null
    )

    data class ManifestResult(
        val isManifest: Boolean,
        val isProtected: Boolean,
        val variants: List<ParsedVariant> = emptyList()
    )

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

        for (line in lines) {
            if (line.startsWith("#EXT-X-KEY:")) {
                // If encrypted with Widevine/FairPlay/Sample-AES
                if (line.contains("METHOD=SAMPLE-AES") || line.contains("KEYFORMAT=\"com.widevine") || line.contains("KEYFORMAT=\"com.apple.fps")) {
                    isProtected = true
                }
            } else if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val resMatch = Regex("RESOLUTION=(\\d+x\\d+)").find(line)
                currentResolution = resMatch?.groupValues?.get(1)

                val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                currentBandwidth = bwMatch?.groupValues?.get(1)?.toLongOrNull()
            } else if (line.isNotBlank() && !line.startsWith("#")) {
                val absoluteUrl = resolveUrl(baseUrl, line)
                variants.add(
                    ParsedVariant(
                        url = absoluteUrl,
                        resolution = currentResolution,
                        bandwidth = currentBandwidth,
                        formatHint = currentResolution ?: (if (currentBandwidth != null) "${currentBandwidth / 1000} kbps" else "HLS")
                    )
                )
                currentResolution = null
                currentBandwidth = null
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
}

