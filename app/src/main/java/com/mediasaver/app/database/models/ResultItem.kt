package com.mediasaver.app.database.models

import android.os.Parcelable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

@Entity(tableName = "results")
@Parcelize
data class ResultItem(
    @PrimaryKey(autoGenerate = true)
    var id: Long,
    var url: String,
    var title: String,
    var author: String,
    val duration: String,
    val thumb: String,
    val website: String,
    var playlistTitle: String,
    var formats: List<Format> = emptyList(),
    @ColumnInfo(defaultValue = "")
    var urls: String,
    var chapters: List<ChapterItem>?,
    @ColumnInfo(defaultValue = "")
    var playlistURL: String? = "",
    @ColumnInfo(defaultValue = "")
    var playlistIndex: Int? = null,
    var creationTime: Long = System.currentTimeMillis() / 1000,
    @ColumnInfo(defaultValue = "[]")
    var availableSubtitles: List<String> = listOf()
) : Parcelable {
    /**
     * Check if this item is an error placeholder (cannot be downloaded).
     *
     * Error items are created by the browser's PageMediaResolver when extraction
     * fails or when a DRM-protected candidate is detected. They have id=-1 and
     * empty formats list.
     */
    val isErrorItem: Boolean
        get() = id < 0 && formats.isEmpty()
}