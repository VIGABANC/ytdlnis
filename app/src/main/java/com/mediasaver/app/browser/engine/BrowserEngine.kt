package com.mediasaver.app.browser.engine

import android.view.View
import com.mediasaver.app.browser.model.BrowserNavigationState
import com.mediasaver.app.browser.model.CandidateMediaResult
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.browser.model.DetectedMedia
import kotlinx.coroutines.flow.StateFlow

interface BrowserEngine {
    val navigationState: StateFlow<BrowserNavigationState>
    val detectedMediaFlow: StateFlow<List<DetectedMedia>>
    val resolvedResultsFlow: StateFlow<List<CandidateMediaResult>>
    val isResolvingFlow: StateFlow<Boolean>
    val lastErrorFlow: StateFlow<String?>
    val detectedLinksFlow: StateFlow<List<DetectedLink>>
    val scanStateFlow: StateFlow<com.mediasaver.app.browser.lifecycle.ScanState>
    val blockedAdHostsFlow: StateFlow<List<String>>
        get() = kotlinx.coroutines.flow.MutableStateFlow(emptyList())

    fun getView(): View
    /** Headers needed to load a page thumbnail using the browser session. */
    fun getThumbnailRequestHeaders(imageUrl: String, pageUrl: String): Map<String, String> =
        mapOf("Referer" to pageUrl)
    fun loadUrl(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stopLoading()
    fun setDesktopMode(enabled: Boolean)
    fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)? = null)
    fun clearMedia()
    fun addDetectedMedia(media: DetectedMedia)
    fun resolvePage(headers: Map<String, String>? = null)
    fun extractLinks()
    fun stopScan()
    fun rescan()
    fun destroy()
}

