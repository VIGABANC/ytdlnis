package com.deniscerri.ytdl.browser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.deniscerri.ytdl.browser.detection.ManifestParser
import com.deniscerri.ytdl.browser.detection.MediaDetector
import com.deniscerri.ytdl.browser.model.BrowserNavigationState
import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.DetectionSource
import com.deniscerri.ytdl.browser.model.MediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@SuppressLint("SetJavaScriptEnabled")
class WebViewEngineImpl(
    private val context: Context,
    val isIncognito: Boolean = false
) : BrowserEngine {

    private val webView: WebView = WebView(context)
    private val _navigationState = MutableStateFlow(BrowserNavigationState())
    override val navigationState: StateFlow<BrowserNavigationState> = _navigationState.asStateFlow()

    private val _detectedMediaFlow = MutableStateFlow<List<DetectedMedia>>(emptyList())
    override val detectedMediaFlow: StateFlow<List<DetectedMedia>> = _detectedMediaFlow.asStateFlow()

    private val mediaDetector = MediaDetector { item ->
        addDetectedMedia(item)
    }

    private val defaultUserAgent = webView.settings.userAgentString

    init {
        setupWebView()
    }

    private fun setupWebView() {
        if (isIncognito) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)
            }
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false

        if (isIncognito) {
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
        } else {
            settings.cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.addJavascriptInterface(mediaDetector, "AndroidMediaDetector")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val current = url ?: ""
                _navigationState.update {
                    it.copy(
                        currentUrl = current,
                        isLoading = true,
                        progress = 10,
                        canGoBack = webView.canGoBack(),
                        canGoForward = webView.canGoForward(),
                        isSecure = current.startsWith("https://")
                    )
                }
                injectDetector()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val current = url ?: ""
                _navigationState.update {
                    it.copy(
                        currentUrl = current,
                        title = view?.title ?: it.title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = webView.canGoBack(),
                        canGoForward = webView.canGoForward(),
                        isSecure = current.startsWith("https://")
                    )
                }
                injectDetector()
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString()
                if (reqUrl != null) {
                    checkAndInterceptMedia(reqUrl)
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                // Security Requirement: Never bypass SSL errors silently
                handler?.cancel()
                _navigationState.update { it.copy(isSecure = false) }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                _navigationState.update {
                    it.copy(
                        progress = newProgress,
                        isLoading = newProgress < 100,
                        canGoBack = webView.canGoBack(),
                        canGoForward = webView.canGoForward()
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (!title.isNullOrBlank()) {
                    _navigationState.update { it.copy(title = title) }
                }
            }
        }
    }

    private fun injectDetector() {
        webView.evaluateJavascript(MediaDetector.SCRIPT, null)
    }

    private fun checkAndInterceptMedia(url: String) {
        val lower = url.lowercase()
        val isHls = lower.contains(".m3u8")
        val isDash = lower.contains(".mpd")
        val isVideoFile = lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mkv")
        val isAudioFile = lower.contains(".mp3") || lower.contains(".m4a") || lower.contains(".ogg") || lower.contains(".opus")

        if (isHls || isDash || isVideoFile || isAudioFile) {
            val pageUrl = webView.url ?: url
            val title = webView.title ?: "Media File"
            val kind = when {
                isAudioFile -> MediaKind.AUDIO
                isHls || isDash -> MediaKind.STREAM_MANIFEST
                else -> MediaKind.VIDEO
            }
            val item = DetectedMedia(
                id = DetectedMedia.generateId(pageUrl, url),
                pageUrl = pageUrl,
                streamUrl = url,
                title = title,
                format = when {
                    isHls -> "HLS Stream"
                    isDash -> "DASH Stream"
                    isVideoFile -> url.substringAfterLast(".").substringBefore("?").uppercase()
                    else -> "Audio"
                },
                mediaKind = kind,
                source = DetectionSource.NETWORK_INTERCEPT,
                isProtected = false
            )
            addDetectedMedia(item)
        }
    }

    override fun getView(): View = webView

    override fun loadUrl(url: String) {
        clearMedia()
        webView.loadUrl(url)
    }

    override fun goBack() {
        if (webView.canGoBack()) {
            clearMedia()
            webView.goBack()
        }
    }

    override fun goForward() {
        if (webView.canGoForward()) {
            clearMedia()
            webView.goForward()
        }
    }

    override fun reload() {
        clearMedia()
        webView.reload()
    }

    override fun stopLoading() {
        webView.stopLoading()
    }

    override fun setDesktopMode(enabled: Boolean) {
        val desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        webView.settings.userAgentString = if (enabled) desktopUa else defaultUserAgent
        webView.reload()
    }

    override fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)?) {
        webView.evaluateJavascript(script) { onResult?.invoke(it) }
    }

    override fun clearMedia() {
        _detectedMediaFlow.value = emptyList()
    }

    override fun addDetectedMedia(media: DetectedMedia) {
        _detectedMediaFlow.update { current ->
            if (current.any { it.id == media.id }) {
                current
            } else {
                // Bound max candidates per page to 200
                (current + media).takeLast(200)
            }
        }
    }

    override fun destroy() {
        webView.stopLoading()
        webView.destroy()
    }

    companion object {
        const val INCOGNITO_PROFILE_NAME = "ytdlnis_private_session"
    }
}

