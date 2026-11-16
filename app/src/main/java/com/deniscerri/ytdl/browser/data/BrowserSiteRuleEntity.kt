package com.deniscerri.ytdl.browser.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "browser_site_rules")
data class BrowserSiteRuleEntity(
    @PrimaryKey
    val origin: String,
    val desktopMode: Boolean = false,
    val blockMediaDetection: Boolean = false,
    val blockPopups: Boolean = true
)

