package com.mediasaver.app.browser.model

import java.net.URI

object MediaMetadataRules {
    private val duration = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")
    private val count = Regex("^\\d+(?:[.,]\\d+)?\\s*(k|m|b)?\\s*(views?|plays?|likes?|comments?|subscribers?)$", RegexOption.IGNORE_CASE)
    private val date = Regex("^(?:\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|(?:\\d+\\s+)?(?:seconds?|minutes?|hours?|days?|weeks?|months?|years?)\\s+ago)$", RegexOption.IGNORE_CASE)
    private val actionLabels = setOf("play", "watch", "watch now", "play video", "video", "shorts", "live")
    private val blockedImagePart = Regex("(^|[/_.\\-])(icon|avatar|profile|logo|sprite|emoji|channel)([/_.\\-]|$)", RegexOption.IGNORE_CASE)

    fun cleanTitle(raw: String?): String? {
        val value = raw.orEmpty().replace(Regex("\\s+"), " ").trim().take(200)
        if (value.isBlank() || duration.matches(value) || count.matches(value) || date.matches(value)) return null
        if (Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b").containsMatchIn(value) ||
            Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:k|m|b)?\\s*(?:views?|plays?|likes?|comments?|subscribers?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(value) ||
            Regex("\\b(?:\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|\\d+\\s+(?:seconds?|minutes?|hours?|days?|weeks?|months?|years?)\\s+ago)\\b", RegexOption.IGNORE_CASE).containsMatchIn(value)
        ) return null
        if (value.lowercase() in actionLabels) return null
        if (Regex("^(?:(?:channel|profile|user)\\s+)?(?:avatar|logo|icon|thumbnail)$", RegexOption.IGNORE_CASE).matches(value)) return null
        if (value.matches(Regex("(?i)^https?://\\S+$"))) return null
        return value
    }

    fun isFallbackTitle(raw: String?, siteName: String): Boolean =
        cleanTitle(raw)?.startsWith(siteName, ignoreCase = true) == true

    fun resolvedTitle(currentTitle: String?, incomingTitle: String?, siteName: String): String? {
        val current = cleanTitle(currentTitle)
        val incoming = cleanTitle(incomingTitle)
        return if (current == null || isFallbackTitle(current, siteName)) incoming ?: current else current
    }

    fun youtubeThumbnail(mediaUrl: String): String? {
        val uri = runCatching { URI(mediaUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (host != "youtube.com" && !host.endsWith(".youtube.com") && host != "youtu.be") return null
        val queryId = uri.rawQuery.orEmpty().split('&').firstNotNullOfOrNull { entry ->
            val (name, value) = entry.split('=', limit = 2).let { it.getOrNull(0) to it.getOrNull(1) }
            value?.takeIf { name == "v" }
        }
        val pathId = uri.path.orEmpty().split('/').filter(String::isNotBlank).let { segments ->
            if (host == "youtu.be") segments.firstOrNull()
            else if (segments.size >= 2 && segments.first() in setOf("shorts", "embed", "live")) segments[1]
            else null
        }
        val id = (queryId ?: pathId)?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return null
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun fallbackTitle(siteName: String, index: Int): String =
        "${siteName.ifBlank { "Media" }} ${index.coerceAtLeast(1)}"

    fun validThumbnail(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
        if (blockedImagePart.containsMatchIn(uri.path.orEmpty())) return null
        return uri.toASCIIString()
    }
}
