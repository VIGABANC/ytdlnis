package com.mediasaver.app.database.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import com.mediasaver.app.R
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.ui.downloadcard.FormatSelectionBottomSheetDialog.FormatCategory
import com.mediasaver.app.ui.downloadcard.FormatSelectionBottomSheetDialog.FormatSorting
import com.mediasaver.app.ui.downloadcard.FormatTuple
import com.mediasaver.app.ui.downloadcard.MultipleItemFormatTuple
import com.mediasaver.app.util.Extensions.isYoutubeURL
import com.mediasaver.app.util.FileUtil
import com.mediasaver.app.util.FormatUtil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File

class DownloadCardViewModel(application: Application) : AndroidViewModel(application) {
    var resultItem: ResultItem? = null
        private set

    var downloadItem: DownloadItem? = null
        private set

    fun setDownloadItem(item: DownloadItem?) {
        downloadItem = item
    }

    fun setResultItem(item: ResultItem?) {
        resultItem = item
    }
}