package com.deniscerri.ytdl.browser.engine

import android.view.View
import com.deniscerri.ytdl.browser.model.BrowserNavigationState
import com.deniscerri.ytdl.browser.model.DetectedMedia
import kotlinx.coroutines.flow.StateFlow

interface BrowserEngine {
    val navigationState: StateFlow<BrowserNavigationState>
    val detectedMediaFlow: StateFlow<List<DetectedMedia>>
    
    fun getView(): View
    fun loadUrl(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stopLoading()
    fun setDesktopMode(enabled: Boolean)
    fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)? = null)
    fun clearMedia()
    fun addDetectedMedia(media: DetectedMedia)
    fun destroy()
}

