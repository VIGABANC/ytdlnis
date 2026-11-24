package com.mediasaver.app.browser.engine

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.util.Log
import android.os.Build
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.mediasaver.app.browser.detection.LinkDetector
import com.mediasaver.app.browser.detection.ManifestParser
import com.mediasaver.app.browser.detection.MediaDetector
import com.mediasaver.app.browser.model.BrowserNavigationState
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaKind
import com.mediasaver.app.browser.resolve.PageMediaResolver
import com.mediasaver.app.browser.util.BrowserStartPage
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.models.ResultItem
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@SuppressLint("SetJavaScriptEnabled")
class WebViewEngineImpl(
    private val context: Context,
    val isIncognito: Boolean = false,
    private val incognitoProfileName: String? = null
) : BrowserEngine {

    private val webView: WebView = WebView(context)
    private val _navigationState = MutableStateFlow(BrowserNavigationState())
    override val navigationState: StateFlow<BrowserNavigationState> = _navigationState.asStateFlow()

    // Media detection — feeds detectedMediaFlow and routes candidates through ResultRepository
    private val mediaDetector = MediaDetector { item ->
        addDetectedMedia(item)
    }

    private val _detectedMediaFlow = MutableStateFlow<List<DetectedMedia>>(emptyList())
    override val detectedMediaFlow: StateFlow<List<DetectedMedia>> = _detectedMediaFlow.asStateFlow()

    private val defaultUserAgent = webView.settings.userAgentString

    // Shared extraction coordinator using the same pipeline as Home
    private val db = runCatching { DBManager.getInstance(context.applicationContext) }.getOrNull()
    private val pageMediaResolver: PageMediaResolver? = db?.let {
        val resultRepository = com.mediasaver.app.database.repository.ResultRepository(
            it.resultDao,
            it.commandTemplateDao,
            context.applicationContext
        )
        PageMediaResolver(resultRepository, context.applicationContext)
    }

    private val _resolvedResultsFlow = MutableStateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>>(emptyList())
    override val resolvedResultsFlow: StateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>> = _resolvedResultsFlow.asStateFlow()

    private val _isResolvingFlow = MutableStateFlow(false)
    override val isResolvingFlow: StateFlow<Boolean> = _isResolvingFlow.asStateFlow()

    // Link detection
    private val linkDetector = LinkDetector { links ->
        _detectedLinksFlow.value = links
    }

    private val _detectedLinksFlow = MutableStateFlow<List<DetectedLink>>(emptyList())
    override val detectedLinksFlow: StateFlow<List<DetectedLink>> = _detectedLinksFlow.asStateFlow()

    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    init {
        setupWebView()
        // Observe resolved results and resolving state from PageMediaResolver
        pageMediaResolver?.let { resolver ->
            coroutineScope.launch {
                resolver.resolvedResults.collect { results ->
                    _resolvedResultsFlow.value = results
                }
            }
            coroutineScope.launch {
                resolver.isResolving.collect { resolving ->
                    _isResolvingFlow.value = resolving
                }
            }
        }
    }

    private fun setupWebView() {
        if (isIncognito) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val profileName = incognitoProfileName ?: IncognitoProfileUtil.generateIncognitoProfileName()
                WebViewCompat.setProfile(webView, profileName)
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
        webView.addJavascriptInterface(linkDetector, "AndroidLinkDetector")
        webView.addJavascriptInterface(StartPageBridge(), "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                request?.url?.toString()?.let { url ->
                    if (BrowserStartPage.isStartPageUrl(url)) {
                        @Suppress("DEPRECATION")
                        loadStartPage()
                        return true
                    }
                }
                return false
            }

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
                // Extract links from the page
                if (!BrowserStartPage.isStartPageUrl(current)) {
                    webView.evaluateJavascript(LinkDetector.SCRIPT, null)
                }
                // Use shared extraction coordinator (same pipeline as Home)
                if (BrowserStartPage.isStartPageUrl(current)) {
                    // Don't extract media from start page
                } else {
                    // Extract WebView cookies for yt-dlp so logged-in content works.
                    // Incognito tabs must NOT leak cookies — preserve isolation.
                    val pageHeaders = if (isIncognito) {
                        null
                    } else {
                        extractWebViewCookies(current)
                    }
                    pageMediaResolver?.resolvePage(current, pageHeaders)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString()
                if (reqUrl != null) {
                    // Use request URLs instead of webView.url/title to avoid thread issues
                    // shouldInterceptRequest runs on a background thread
                    val pageUrl = request.url?.toString() ?: reqUrl
                    checkAndInterceptMedia(reqUrl, pageUrl)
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


    override fun getView(): View = webView

    override fun loadUrl(url: String) {
        clearMedia()
        _detectedLinksFlow.value = emptyList()
        pageMediaResolver?.cancel()
        pageMediaResolver?.clearResolvedResults()
        if (BrowserStartPage.isStartPageUrl(url)) {
            @Suppress("DEPRECATION")
            loadStartPage()
        } else {
            webView.loadUrl(url)
        }
    }

    @Deprecated("Use BrowserStartPage directly", replaceWith = ReplaceWith("BrowserStartPage.loadHtml(context)"))
    private fun loadStartPage() {
        val html = BrowserStartPage.loadHtml(context.applicationContext)
        webView.post {
            webView.loadDataWithBaseURL(
                "https://www.google.com",
                html,
                "text/html",
                "UTF-8",
                null
            )
            _navigationState.update {
                it.copy(
                    currentUrl = BrowserStartPage.START_PAGE_URL,
                    title = "New Tab",
                    isLoading = false,
                    progress = 100
                )
            }
        }
    }

    override fun goBack() {
        if (webView.canGoBack()) {
            clearMedia()
            pageMediaResolver?.cancel()
            pageMediaResolver?.clearResolvedResults()
            webView.goBack()
        }
    }

    override fun goForward() {
        if (webView.canGoForward()) {
            clearMedia()
            pageMediaResolver?.cancel()
            pageMediaResolver?.clearResolvedResults()
            webView.goForward()
        }
    }

    override fun reload() {
        clearMedia()
        pageMediaResolver?.cancel()
        pageMediaResolver?.clearResolvedResults()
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

    private fun injectDetector() {
        webView.evaluateJavascript(MediaDetector.SCRIPT, null)
    }

    private fun checkAndInterceptMedia(url: String, pageUrl: String = url) {
        val lower = url.lowercase()
        val isHls = lower.contains(".m3u8")
        val isDash = lower.contains(".mpd")
        val isVideoFile = lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mkv")
        val isAudioFile = lower.contains(".mp3") || lower.contains(".m4a") || lower.contains(".ogg") || lower.contains(".opus")

        if (isHls || isDash || isVideoFile || isAudioFile) {
            val title = "Media File"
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

    override fun clearMedia() {
        _detectedMediaFlow.value = emptyList()
    }

    override fun addDetectedMedia(media: DetectedMedia) {
        _detectedMediaFlow.update { current ->
            if (current.any { it.id == media.id }) {
                current
            } else {
                (current + media).takeLast(200)
            }
        }
        // Route the detected candidate through ResultRepository for extraction.
        // If pageMediaResolver is null (DB unavailable), log the candidate — never drop silently.
        if (pageMediaResolver == null) {
            Log.w("WebViewEngineImpl", "pageMediaResolver is null — cannot resolve candidate: ${media.streamUrl}")
            return
        }
        pageMediaResolver.resolveCandidate(
            streamUrl = media.streamUrl,
            pageUrl = media.pageUrl,
            isProtected = media.isProtected,
            headers = if (media.headers.isEmpty()) null else media.headers
        )
    }

    override fun resolvePage(headers: Map<String, String>?) {
        val currentUrl = navigationState.value.currentUrl
        if (!currentUrl.isBlank()) {
            // If caller didn't provide headers, extract from WebView (unless incognito)
            val resolvedHeaders = headers ?: if (isIncognito) null else extractWebViewCookies(currentUrl)
            pageMediaResolver?.resolvePage(currentUrl, resolvedHeaders)
        }
    }

    override fun extractLinks() {
        webView.post {
            webView.evaluateJavascript(LinkDetector.SCRIPT, null)
        }
    }

    override fun destroy() {
        pageMediaResolver?.cancel()
        coroutineScope.cancel()
        webView.stopLoading()
        webView.destroy()
    }

    /**
     * Extract cookies from the WebView for the given URL and return them as HTTP headers.
     *
     * This enables yt-dlp to access logged-in content (age-restricted, member-only)
     * by passing the browser's session cookies via a Netscape cookies.txt file (--cookies),
     * scoped to the page's registrable domain so yt-dlp sends them only to matching hosts.
     *
     * Returns a map with "Cookie", "User-Agent", and "X-Page-Url" headers.
     * The "X-Page-Url" key is internal — YTDLPUtil uses it to scope cookies to the correct domain.
     */
    private fun extractWebViewCookies(url: String): Map<String, String>? {
        val cookieManager = CookieManager.getInstance()
        val cookies = cookieManager.getCookie(url)
        val userAgent = webView.settings.userAgentString
        val headers = mutableMapOf<String, String>()
        if (!cookies.isNullOrBlank()) {
            headers["Cookie"] = cookies
        }
        // Pass the page URL so YTDLPUtil can scope cookies to the correct domain.
        // This is an internal key, not a real HTTP header.
        headers["X-Page-Url"] = url
        headers["User-Agent"] = userAgent
        return headers
    }

    /**
     * JavaScript bridge for the start page to communicate with Android.
     */
    inner class StartPageBridge {
        @android.webkit.JavascriptInterface
        fun navigate(input: String) {
            val url = BrowserStartPage.resolveSearchOrUrl(input)
            webView.post { webView.loadUrl(url) }
        }
    }

    companion object {
        /** @deprecated Use [IncognitoProfileUtil] instead. */
        @Deprecated("Use IncognitoProfileUtil instead", replaceWith = ReplaceWith("IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX", "com.mediasaver.app.browser.engine.IncognitoProfileUtil"))
        const val INCOGNITO_PROFILE_PREFIX = "ytdlnis_private_"

        /** @deprecated Use [IncognitoProfileUtil.generateIncognitoProfileName] instead. */
        @Deprecated("Use IncognitoProfileUtil instead", replaceWith = ReplaceWith("IncognitoProfileUtil.generateIncognitoProfileName()", "com.mediasaver.app.browser.engine.IncognitoProfileUtil"))
        @JvmStatic
        fun generateIncognitoProfileName(): String = IncognitoProfileUtil.generateIncognitoProfileName()

        /** @deprecated Use [IncognitoProfileUtil.isIncognitoProfile] instead. */
        @Deprecated("Use IncognitoProfileUtil instead", replaceWith = ReplaceWith("IncognitoProfileUtil.isIncognitoProfile(name)", "com.mediasaver.app.browser.engine.IncognitoProfileUtil"))
        @JvmStatic
        fun isIncognitoProfile(name: String): Boolean = IncognitoProfileUtil.isIncognitoProfile(name)
    }
}

