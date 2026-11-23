package com.mediasaver.app.ui.downloadcard

import com.mediasaver.app.database.models.ResultItem

interface GUISync {
    fun updateTitleAuthor(t: String, a: String)
    fun updateUI(res: ResultItem?)
}