package com.mediasaver.app.browser.ui

import com.mediasaver.app.database.models.Format

object MediaQualitySelector {
    fun bestVideo(formats: List<Format>, requestedHeight: Int): Format? {
        val videos = formats.filter { it.vcodec.isNotBlank() && !it.vcodec.equals("none", true) }
        if (videos.isEmpty()) return null
        val ranked = videos.map { it to (it.height ?: parseHeight(it.format_note)) }
        val lower = ranked.filter { (_, height) -> height != null && height <= requestedHeight }
        if (lower.isNotEmpty()) return lower.maxByOrNull { it.second ?: 0 }?.first
        val sized = ranked.filter { it.second != null }
        if (sized.isNotEmpty()) return sized.minByOrNull { it.second ?: Int.MAX_VALUE }?.first
        return videos.first()
    }

    fun bestAudio(formats: List<Format>): Format? = formats.firstOrNull {
        it.vcodec.isBlank() || it.vcodec.equals("none", true)
    }

    private fun parseHeight(note: String): Int? =
        Regex("(?:^|\\D)(\\d{3,4})p(?:\\D|$)", RegexOption.IGNORE_CASE)
            .find(note)?.groupValues?.getOrNull(1)?.toIntOrNull()
}
