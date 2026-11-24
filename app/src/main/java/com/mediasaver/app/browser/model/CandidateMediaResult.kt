package com.mediasaver.app.browser.model

import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.ResultItem

/**
 * Explicit sealed type representing candidate media extraction outcomes.
 * Replaces the sentinel id = -1 pattern across the entire browser candidate flow.
 */
sealed class CandidateMediaResult {
    abstract val url: String

    data class Success(val item: ResultItem) : CandidateMediaResult() {
        override val url: String get() = item.url
    }

    data class Failure(
        override val url: String,
        val errorMessage: String,
        val pageUrl: String = ""
    ) : CandidateMediaResult()

    /**
     * Safely converts a candidate to a [DownloadItem] via [converter].
     * A [Failure] returns [Result.failure] and never throws or reaches download queuing.
     */
    fun toDownloadItem(converter: (ResultItem) -> DownloadItem): Result<DownloadItem> = when (this) {
        is Success -> Result.success(converter(item))
        is Failure -> Result.failure(
            IllegalStateException(errorMessage.ifBlank { "Cannot download failed candidate: $url" })
        )
    }
}
