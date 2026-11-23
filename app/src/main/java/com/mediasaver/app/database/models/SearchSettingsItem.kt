package com.mediasaver.app.database.models

import androidx.preference.Preference
import com.mediasaver.app.ui.more.settings.SettingModule

data class SearchSettingsItem(
    val preference: Preference,
    val xmlId: Int,
    val module: SettingModule?,
    val groupTitle: String? = null,
    val isHeader: Boolean = false,
    var canRebind: Boolean = true,
    val englishTitle: String? = null,
    val englishSummary: String? = null,
    val englishGroupTitle: String? = null
)