package com.deniscerri.ytdl.browser.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM browser_bookmarks ORDER BY position ASC, createdAt DESC")
    fun getAllBookmarksFlow(): Flow<List<BrowserBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BrowserBookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BrowserBookmarkEntity)

    @Delete
    suspend fun delete(bookmark: BrowserBookmarkEntity)

    @Query("DELETE FROM browser_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BrowserHistoryDao {
    @Query("SELECT * FROM browser_history ORDER BY visitedAt DESC")
    fun getAllHistoryFlow(): Flow<List<BrowserHistoryEntity>>

    @Query("SELECT * FROM browser_history WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): BrowserHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(history: BrowserHistoryEntity): Long

    @Update
    suspend fun update(history: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browser_history")
    suspend fun clearAll()
}

@Dao
interface SiteRuleDao {
    @Query("SELECT * FROM browser_site_rules WHERE origin = :origin LIMIT 1")
    suspend fun getRule(origin: String): BrowserSiteRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setRule(rule: BrowserSiteRuleEntity)

    @Query("DELETE FROM browser_site_rules WHERE origin = :origin")
    suspend fun deleteRule(origin: String)
}

