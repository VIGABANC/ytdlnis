package com.mediasaver.app.browser.model

import com.mediasaver.app.database.models.ResultItem

/**
 * Explicit sealed type representing candidate media extraction outcomes,
 * replacing the sentinel id = -1 pattern with type-safe representations.
 */
sealed class CandidateMediaResult {
    data class Success(val item: ResultItem) : CandidateMediaResult()
    data class Failure(
        val url: String,
        val errorMessage: String,
        val pageUrl: String = ""
    ) : CandidateMediaResult() {
        /**
         * Converts this failure to a placeholder [ResultItem] for UI adapters
         * that display extraction errors to the user.
         */
        fun toPlaceholderResultItem(): ResultItem = ResultItem(
            id = -1,
            url = url,
            title = errorMessage,
            author = pageUrl,
            duration = "",
            thumb = "",
            website = "",
            playlistTitle = "",
            formats = emptyList(),
            urls = "",
            chapters = null,
            playlistURL = "",
            playlistIndex = null,
            creationTime = System.currentTimeMillis() / 1000,
            availableSubtitles = emptyList()
        )
    }
}
