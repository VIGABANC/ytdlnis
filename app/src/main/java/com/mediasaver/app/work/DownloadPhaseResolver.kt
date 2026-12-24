package com.mediasaver.app.work

/**
 * Maps real engine output (yt-dlp/FFmpeg post-processor lines and worker status
 * strings) to a coarse download phase. Pure Kotlin so every mapping is unit-testable
 * on the JVM. No timers are involved: a phase is only reported when the engine
 * actually emitted the corresponding line.
 */
object DownloadPhaseResolver {

    enum class Phase {
        /** Extraction/resolution is still running before bytes flow (e.g. Processing status). */
        RESOLVING,
        /** An intentional pre-download delay is in effect. */
        WAITING,
        /** Media bytes are being fetched ([download] progress lines). */
        DOWNLOADING,
        /** Separate streams are being merged into one file ([Merger]/[FFmpegMerger]). */
        MERGING,
        /** FFmpeg is re-encoding or extracting audio/video ([*Convertor], [ExtractAudio]). */
        CONVERTING,
        /** Post-processing/finalising: metadata, subtitles, thumbnails, moving, scanning. */
        SAVING
    }

    /**
     * Classify a single yt-dlp/worker output line into a phase.
     * Returns null for lines that carry no phase information (progress percentages,
     * generic fragments, etc.) so callers keep the previous phase.
     */
    fun phaseFromOutputLine(line: String?): Phase? {
        if (line.isNullOrBlank()) return null
        val l = line.lowercase()
        return when {
            l.contains("[merger]") || l.contains("[ffmpegmerger]") ||
                l.contains("merging formats") -> Phase.MERGING

            l.contains("[videoconvertor]") || l.contains("[audioconvertor]") ||
                l.contains("[ffmpegvideoconvertor]") || l.contains("[ffmpegextractaudio]") ||
                l.contains("[extractaudio]") || l.contains("converting video") ||
                l.contains("converting audio") || l.contains("converting to") -> Phase.CONVERTING

            l.contains("[metadata]") || l.contains("[embedsubtitle]") ||
                l.contains("[thumbnailsconvertor]") || l.contains("[ffmpegthumbnailsconvertor]") ||
                l.contains("[movefiles]") || l.contains("moving file") ||
                l.contains("scanning files") || l.contains("[splitchapters]") ||
                l.contains("[fixupm3u8]") -> Phase.SAVING

            l.contains("waiting download delay") -> Phase.WAITING

            l.contains("[download]") || l.contains("% of ~") ||
                l.contains("eta ") || l.contains("fragment") -> Phase.DOWNLOADING

            else -> null
        }
    }

    /**
     * Map a persisted [com.mediasaver.app.database.repository.DownloadRepository.Status]
     * name to a phase for states that have no live output line.
     * Returns null for Active, which is refined by [phaseFromOutputLine].
     */
    fun phaseFromStatus(status: String?): Phase? {
        return when (status) {
            "Processing" -> Phase.RESOLVING
            "Queued", "Scheduled", "QueuedPaused" -> Phase.WAITING
            else -> null
        }
    }
}
