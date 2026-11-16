package com.deniscerri.ytdl.browser.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

class BrowserRepository(context: Context) {
    private val db = BrowserDatabase.getInstance(context)
    val bookmarkDao = db.bookmarkDao
    val historyDao = db.historyDao
    val siteRuleDao = db.siteRuleDao

    val bookmarksFlow: Flow<List<BrowserBookmarkEntity>> = bookmarkDao.getAllBookmarksFlow()
    val historyFlow: Flow<List<BrowserHistoryEntity>> = historyDao.getAllHistoryFlow()

    suspend fun recordVisit(url: String, title: String, isIncognito: Boolean) {
        if (isIncognito || url.isBlank() || url.startsWith("about:") || url.startsWith("chrome:")) {
            return
        }
        val existing = historyDao.getByUrl(url)
        if (existing != null) {
            historyDao.update(
                existing.copy(
                    title = if (title.isNotBlank()) title else existing.title,
                    visitedAt = System.currentTimeMillis(),
                    visitCount = existing.visitCount + 1
                )
            )
        } else {
            historyDao.insert(
                BrowserHistoryEntity(
                    title = if (title.isNotBlank()) title else url,
                    url = url,
                    visitedAt = System.currentTimeMillis(),
                    visitCount = 1
                )
            )
        }
    }

    suspend fun addBookmark(title: String, url: String, faviconUrl: String? = null, isIncognito: Boolean) {
        if (isIncognito) return
        bookmarkDao.insert(
            BrowserBookmarkEntity(
                title = title.ifBlank { url },
                url = url,
                faviconUrl = faviconUrl
            )
        )
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }
}

