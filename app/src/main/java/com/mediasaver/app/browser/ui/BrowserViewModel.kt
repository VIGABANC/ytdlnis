package com.mediasaver.app.browser.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.mediasaver.app.browser.data.BrowserRepository
import com.mediasaver.app.browser.engine.BrowserTabManager

/**
 * ViewModel that holds BrowserTabManager and BrowserRepository at activity scope.
 * This ensures the browser state (tabs, WebView engines, navigation history) survives
 * when BrowserFragment's view is destroyed and recreated during bottom nav tab switches.
 */
class BrowserViewModel(context: Context) : ViewModel() {

    val tabManager = BrowserTabManager(context.applicationContext)
    val browserRepository = BrowserRepository(context.applicationContext)

    // Bubble position StateFlow persisted across configuration changes / rotation
    val bubblePosition = kotlinx.coroutines.flow.MutableStateFlow<Pair<Float, Float>?>(null)

    override fun onCleared() {
        super.onCleared()
        tabManager.destroy()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(context) as T
        }
    }
}
