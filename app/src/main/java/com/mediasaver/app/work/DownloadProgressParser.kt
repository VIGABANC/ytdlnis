package com.mediasaver.app.work

import java.util.Locale

data class ParsedDownloadProgress(
    val percent: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val etaSeconds: Long
)

/** Parses the stable human readable progress line emitted by yt-dlp. */
object DownloadProgressParser {
    private val linePattern = Regex(
        """(?i)(\d+(?:\.\d+)?)%\s+of\s+(\d+(?:\.\d+)?\s*[KMGT]?i?B)(?:\s+at\s+(\d+(?:\.\d+)?\s*[KMGT]?i?B/s))?(?:\s+ETA\s+(\d{1,2}:\d{2}(?::\d{2})?))?"""
    )
    private val sizePattern = Regex("(?i)(\\d+(?:\\.\\d+)?)\\s*([KMGT]?i?B)(?:/s)?")

    fun parse(output: String): ParsedDownloadProgress? {
        val match = linePattern.find(output) ?: return null
        val percent = match.groupValues[1].toDoubleOrNull()?.toInt()?.coerceIn(0, 100) ?: return null
        val total = parseSize(match.groupValues[2]) ?: return null
        val downloaded = (total * percent / 100.0).toLong()
        val speed = parseSize(match.groupValues[3]) ?: 0L
        val eta = parseEta(match.groupValues[4]) ?: if (speed > 0) ((total - downloaded) / speed) else -1L
        return ParsedDownloadProgress(percent, downloaded, total, speed, eta)
    }

    private fun parseSize(value: String): Long? {
        if (value.isBlank()) return null
        val match = sizePattern.matchEntire(value.trim()) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].uppercase(Locale.ROOT)
        val exponent = when {
            unit.startsWith("T") -> 4
            unit.startsWith("G") -> 3
            unit.startsWith("M") -> 2
            unit.startsWith("K") -> 1
            else -> 0
        }
        return (number * Math.pow(1024.0, exponent.toDouble())).toLong()
    }

    private fun parseEta(value: String): Long? {
        if (value.isBlank()) return null
        val parts = value.split(':').mapNotNull(String::toLongOrNull)
        if (parts.size !in 2..3) return null
        return if (parts.size == 3) parts[0] * 3600 + parts[1] * 60 + parts[2]
        else parts[0] * 60 + parts[1]
    }
}
