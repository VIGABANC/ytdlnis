package com.deniscerri.ytdl.browser.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "browser_bookmarks")
data class BrowserBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val faviconUrl: String? = null,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

