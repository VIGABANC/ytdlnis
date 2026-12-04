package com.mediasaver.app.browser.model

import java.net.URI
import java.security.MessageDigest

data class DetectedMedia(
    val id: String,
    val pageUrl: String,
    val streamUrl: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val mimeType: String? = null,
    val format: String? = null,
    val durationSeconds: Long? = null,
    val byteSize: Long? = null,
    val mediaKind: MediaKind = MediaKind.VIDEO,
    val source: DetectionSource = DetectionSource.DOM_VIDEO,
    val isProtected: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val detectedAt: Long = System.currentTimeMillis(),
    val author: String? = null,
    val resolution: String? = null,
    val codecs: String? = null,
    val bandwidth: Long? = null
) {
    companion object {
        fun generateId(pageUrl: String, streamUrl: String): String {
            val normalized = normalizeUrl(streamUrl)
            val input = "$pageUrl|$normalized"
            return sha256(input)
        }

        fun normalizeUrl(rawUrl: String): String {
            return try {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase() ?: "https"
                val host = uri.host?.lowercase() ?: ""
                val path = uri.path ?: ""
                "$scheme://$host$path"
            } catch (e: Exception) {
                rawUrl.trim().substringBefore("?")
            }
        }

        private fun sha256(text: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }.take(16)
        }
    }
}

