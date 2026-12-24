package com.mediasaver.app.util

/**
 * Builds the short configuration summary shown on the primary Download button
 * (e.g. "1080p 30fps H.264 MP4", "MP3 192kbps").
 *
 * Pure Kotlin with primitive parameters only so the mapping is unit-testable
 * on the JVM. Returns an empty string when nothing meaningful is known —
 * callers should then keep the plain "Download" label.
 */
object DownloadSummaryFormatter {

    private val RESOLUTION_REGEX = Regex("""(\d{3,4})\s*[pP]""")

    fun summarize(
        type: String?,
        formatNote: String?,
        height: Int?,
        fps: String?,
        vcodec: String?,
        acodec: String?,
        container: String?,
        bitrate: String?
    ): String {
        val tokens = LinkedHashSet<String>()

        val isAudio = type.equals("audio", ignoreCase = true)
        val resolution = resolveResolution(formatNote, height)
        if (!isAudio && resolution != null) {
            tokens.add(resolution)
        }

        val fpsValue = fps?.trim()?.toFloatOrNull()
        if (!isAudio && fpsValue != null && fpsValue > 0f) {
            tokens.add("${fpsValue.toInt()}fps")
        }

        if (isAudio) {
            val codec = shortCodec(acodec, vcodec)
                ?: container?.takeIf { it.contains("mp3", true) }?.let { "MP3" }
            if (codec != null) tokens.add(codec.uppercase())
            bitrateKbps(bitrate)?.let { tokens.add("${it}kbps") }
        } else {
            shortCodec(vcodec)?.let { tokens.add(it) }
            container?.trim()?.takeIf { it.isNotBlank() && !it.equals("none", true) }
                ?.let { tokens.add(it.uppercase()) }
        }

        return tokens.take(4).joinToString(" ")
    }

    private fun resolveResolution(formatNote: String?, height: Int?): String? {
        height?.takeIf { it > 0 }?.let { return "${it}p" }
        return formatNote?.let { RESOLUTION_REGEX.find(it)?.groupValues?.get(1) + "p" }
    }

    /** Short human codec label; null for missing/"none"/"unknown" values. */
    private fun shortCodec(primary: String?, fallback: String? = null): String? {
        for (raw in listOfNotNull(primary, fallback)) {
            val c = raw.trim().lowercase()
            if (c.isEmpty() || c == "none" || c == "unknown") continue
            for ((prefix, label) in CODEC_LABELS) {
                if (c.startsWith(prefix)) return label
            }
            // Strip common version suffixes: avc1.640028 -> avc1, mp4a.40.2 -> mp4a
            return c.substringBefore('.').ifBlank { null }
        }
        return null
    }

    private fun bitrateKbps(bitrate: String?): Int? {
        val value = bitrate?.trim()?.toFloatOrNull() ?: return null
        return if (value > 0f) value.toInt() else null
    }

    private val CODEC_LABELS = listOf(
        "hev1" to "HEVC", "hvc1" to "HEVC", "h265" to "HEVC",
        "av01" to "AV1",
        "vp09" to "VP9", "vp9" to "VP9",
        "avc1" to "H.264", "h264" to "H.264",
        "mp4a" to "AAC", "opus" to "Opus", "vorbis" to "Vorbis"
    )
}
