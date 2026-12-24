package com.mediasaver.app.browser.engine

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.net.Uri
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
import com.mediasaver.app.browser.detection.MediaDetector
import com.mediasaver.app.browser.detection.VisibleVideoManifestFallback
import com.mediasaver.app.browser.model.BrowserNavigationState
import com.mediasaver.app.browser.model.DetectedLink
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.DetectionSource
import com.mediasaver.app.browser.model.MediaMetadataRules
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

    private val scanDiagnostics = com.mediasaver.app.browser.lifecycle.ScanDiagnostics()
    private val visibleVideoManifestFallback = VisibleVideoManifestFallback()

    // Media detection â€” feeds detectedMediaFlow and routes candidates through ResultRepository
    private val mediaDetector = MediaDetector(diagnostics = scanDiagnostics, onMediaDetected = { item ->
        // JavaScript bridge arguments are controlled by the loaded page. Never use
        // its claimed page URL to select cookies from the shared CookieManager.
        val pageUrl = navigationState.value.currentUrl
        if (pageUrl.isNotBlank() && !BrowserStartPage.isStartPageUrl(pageUrl)) {
            addDetectedMedia(item.copy(
                id = DetectedMedia.generateId(pageUrl, item.streamUrl),
                pageUrl = pageUrl,
                headers = emptyMap()
            ))
        }
    }, onPageReset = {
        clearMedia()
        _detectedLinksFlow.value = emptyList()
        visibleVideoManifestFallback.updateVisibleVideos(0)
        pageMediaResolver?.cancel()
        pageMediaResolver?.clearResolvedResults()
    }, onVisibleUnlinkedVideoCount = visibleVideoManifestFallback::updateVisibleVideos)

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
        PageMediaResolver(resultRepository, context.applicationContext, privateSession = isIncognito)
    }

    private val _resolvedResultsFlow =
        MutableStateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>>(emptyList())
    override val resolvedResultsFlow: StateFlow<List<com.mediasaver.app.browser.model.CandidateMediaResult>> =
        _resolvedResultsFlow.asStateFlow()

    private val _isResolvingFlow = MutableStateFlow(false)
    override val isResolvingFlow: StateFlow<Boolean> = _isResolvingFlow.asStateFlow()

    private val _lastErrorFlow = MutableStateFlow<String?>(null)
    override val lastErrorFlow: StateFlow<String?> = _lastErrorFlow.asStateFlow()

    // Link detection
    private val linkDetector = LinkDetector { links ->
        _detectedLinksFlow.update { current ->
            val byUrl = LinkedHashMap<String, DetectedLink>()
            current.forEach { byUrl[it.url] = it }
            links.forEach { link ->
                if (!byUrl.containsKey(link.url)) {
                    byUrl[link.url] = link
                }
            }
            byUrl.values.toList()
        }
    }

    private val _detectedLinksFlow = MutableStateFlow<List<DetectedLink>>(emptyList())
    override val detectedLinksFlow: StateFlow<List<DetectedLink>> = _detectedLinksFlow.asStateFlow()

    private val _blockedAdHostsFlow = MutableStateFlow<List<String>>(emptyList())
    override val blockedAdHostsFlow: StateFlow<List<String>> = _blockedAdHostsFlow.asStateFlow()

    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val scanCoordinator = com.mediasaver.app.browser.lifecycle.ScanLifecycleCoordinator(
        scope = coroutineScope,
        onDisconnectObserver = {
            webView.post {
                webView.evaluateJavascript(MediaDetector.DISCONNECT_SCRIPT, null)
            }
        },
        onCancelPendingWork = {
            pageMediaResolver?.cancel()
        },
        diagnostics = scanDiagnostics
    )
    override val scanStateFlow: StateFlow<com.mediasaver.app.browser.lifecycle.ScanState> = scanCoordinator.scanState

    init {
        com.mediasaver.app.browser.resolve.ExtractorSupportRegistry.init(context.applicationContext)
        setupWebView()
        // Observe resolved results and resolving state from PageMediaResolver
        pageMediaResolver?.let { resolver ->
            coroutineScope.launch {
                resolver.resolvedResults.collect { results ->
                    _resolvedResultsFlow.value = results
                    val successCount =
                        results.filterIsInstance<com.mediasaver.app.browser.model.CandidateMediaResult.Success>().size
                    val failureCount =
                        results.filterIsInstance<com.mediasaver.app.browser.model.CandidateMediaResult.Failure>().size
                    scanDiagnostics.resolverSuccesses.set(successCount)
                    scanDiagnostics.resolverFailures.set(failureCount)
                    scanDiagnostics.finalVisibleVideos.set(successCount)
                    scanCoordinator.updateValidatedCount(successCount)
                }
            }
            coroutineScope.launch {
                resolver.isResolving.collect { resolving ->
                    _isResolvingFlow.value = resolving
                }
            }
            coroutineScope.launch {
                resolver.lastError.collect { err ->
                    _lastErrorFlow.value = err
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
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = true
        }

        if (isIncognito) {
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.saveFormData = false
        } else {
            settings.cacheMode = WebSettings.LOAD_DEFAULT
        }

        installWebMessageBridges()

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (request.isForMainFrame && BrowserStartPage.isStartPageNavigationUrl(url)) {
                    if (BrowserStartPage.isStartPageUrl(navigationState.value.currentUrl)) {
                        val input = request.url.getQueryParameter("input").orEmpty()
                        if (input.isNotBlank()) view?.post {
                            view.loadUrl(BrowserStartPage.resolveSearchOrUrl(input))
                        }
                    }
                    return true
                }
                if (BrowserStartPage.isStartPageUrl(url)) {
                    @Suppress("DEPRECATION")
                    loadStartPage()
                    return true
                }
                val current = navigationState.value.currentUrl
                if (com.mediasaver.app.browser.detection.BrowserBlockingPolicy.shouldBlockNavigation(
                        targetUrl = url,
                        currentPageUrl = current,
                        hasUserGesture = request.hasGesture()
                    )
                ) {
                    Log.d(
                        "WebViewEngineImpl",
                        "Blocked navigation/redirect: url=$url from=$current hasGesture=${request.hasGesture()}"
                    )
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val rawUrl = url ?: ""
                val current = if (BrowserStartPage.isStartPageOrigin(rawUrl)) {
                    BrowserStartPage.START_PAGE_URL
                } else {
                    rawUrl
                }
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
                if (!BrowserStartPage.isStartPageUrl(current)) {
                    scanCoordinator.startScan(current)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val rawUrl = url ?: ""
                val current = if (BrowserStartPage.isStartPageOrigin(rawUrl)) {
                    BrowserStartPage.START_PAGE_URL
                } else {
                    rawUrl
                }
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
                    scanCoordinator.onInitialDomScanned(scanCoordinator.currentSessionId)
                    webView.evaluateJavascript(LinkDetector.SCRIPT, null)
                }
                // Use shared extraction coordinator (same pipeline as Home)
                if (!BrowserStartPage.isStartPageUrl(current)) {
                    resolvePageForUrl(current, null)
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val current = url ?: return
                _navigationState.update {
                    it.copy(
                        currentUrl = current,
                        canGoBack = webView.canGoBack(),
                        canGoForward = webView.canGoForward(),
                        isSecure = current.startsWith("https://")
                    )
                }
                // Handle SPA client-side navigations (history.pushState) where onPageStarted/onPageFinished do not fire.
                Log.d(
                    "WebViewEngineImpl",
                    "doUpdateVisitedHistory url=$current scanUrl=${scanCoordinator.currentPageUrl} isReload=$isReload"
                )
                if (!isReload && !BrowserStartPage.isStartPageUrl(current) && current != scanCoordinator.currentPageUrl) {
                    scanCoordinator.stop(isNavigation = true)
                    clearMedia()
                    _detectedLinksFlow.value = emptyList()
                    pageMediaResolver?.cancel()
                    pageMediaResolver?.clearResolvedResults()
                    scanCoordinator.startScan(current)
                    injectDetector()
                    extractLinks()
                    resolvePage()
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString()
                if (reqUrl != null) {
                    if (com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(reqUrl) ||
                        com.mediasaver.app.browser.detection.BrowserBlockingPolicy.isBlockedExecutableUrl(reqUrl)
                    ) {
                        scanDiagnostics.rejectedByAdFilter.incrementAndGet()
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            java.io.ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    // Intercepted requests are frequently preloads or off-screen streams.
                    // Only the reach-aware main-frame DOM detector may populate the list.
                    val pageUrl = navigationState.value.currentUrl.ifBlank { reqUrl }
                    val frameOrigin = request.requestHeaders?.get("Origin")
                        ?: request.requestHeaders?.get("Referer")
                    val permittedFrame = request.isForMainFrame ||
                        com.mediasaver.app.browser.detection.BrowserBlockingPolicy.isAllowedCandidateFrame(
                            frameOrigin,
                            pageUrl
                        )
                    if (permittedFrame && visibleVideoManifestFallback.match(reqUrl)) {
                        resolveVisibleVideoManifest(reqUrl, pageUrl)
                    }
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

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val targetUrl = view?.hitTestResult?.extra
                if (com.mediasaver.app.browser.detection.BrowserBlockingPolicy.shouldBlockPopup(
                        targetUrl = targetUrl,
                        isUserGesture = isUserGesture
                    )
                ) {
                    Log.d("WebViewEngineImpl", "Blocked popup: url=$targetUrl isUserGesture=$isUserGesture")
                    return false
                }
                // User-initiated popup (e.g. OAuth/login button): inspect URL via transport and load in current tab if safe
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val helperWebView = WebView(context)
                helperWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                        val popupUrl = req?.url?.toString()
                        if (!popupUrl.isNullOrBlank() &&
                            !com.mediasaver.app.browser.detection.BrowserBlockingPolicy.shouldBlockPopup(popupUrl, true)
                        ) {
                            webView.loadUrl(popupUrl)
                        }
                        helperWebView.destroy()
                        return true
                    }
                }
                transport.webView = helperWebView
                resultMsg.sendToTarget()
                return true
            }
        }
    }


    override fun getView(): View = webView

    override fun loadUrl(url: String) {
        scanCoordinator.stop(isNavigation = true)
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
                BrowserStartPage.START_PAGE_ORIGIN,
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
        val desktopUa =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        webView.settings.userAgentString = if (enabled) desktopUa else defaultUserAgent
        webView.reload()
    }

    override fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)?) {
        webView.evaluateJavascript(script) { onResult?.invoke(it) }
    }

    private fun injectDetector() {
        webView.evaluateJavascript(MediaDetector.SCRIPT, null)
        webView.evaluateJavascript(com.mediasaver.app.browser.detection.PlayerConfigParser.SCRIPT, null)
    }

    override fun clearMedia() {
        _detectedMediaFlow.value = emptyList()
        _blockedAdHostsFlow.value = emptyList()
        visibleVideoManifestFallback.updateVisibleVideos(0)
    }

    private fun recordBlockedAdHost(url: String) {
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: url
        _blockedAdHostsFlow.update { current -> (current + host).takeLast(100) }
    }

    private fun resolveVisibleVideoManifest(url: String, pageUrl: String) {
        if (!visibleVideoManifestFallback.match(url) ||
            com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(url) ||
            com.mediasaver.app.browser.detection.BrowserBlockingPolicy.isBlockedExecutableUrl(url)
        ) return
        pageMediaResolver?.resolveCandidate(
            streamUrl = url,
            pageUrl = pageUrl,
            fallbackTitle = "Video"
        )
    }

    override fun addDetectedMedia(media: DetectedMedia) {
        if (com.mediasaver.app.browser.detection.AdvertisingBlocklist.isAdvertisingResource(media.streamUrl)) {
            scanDiagnostics.rejectedByAdFilter.incrementAndGet()
            recordBlockedAdHost(media.streamUrl)
            return
        }
        if (!scanCoordinator.onCandidateDiscovered(scanCoordinator.currentSessionId, media.streamUrl)) {
            return
        }
        _detectedMediaFlow.update { current ->
            if (current.any { it.id == media.id }) {
                current
            } else {
                (current + media).takeLast(200)
            }
        }
        // Video card links (e.g. from feed/search/channel DOM) are page links, not direct media streams.
        // On a supported single-item page, ignore unrelated sidebar VIDEO_CARDs; on listing/other pages,
        // surface them in _detectedLinksFlow so the sheet and bubble stay in sync without spamming yt-dlp.
        if (media.source == DetectionSource.VIDEO_CARD) {
            val currentPage = navigationState.value.currentUrl
            if (com.mediasaver.app.browser.resolve.ExtractorSupportRegistry.isSupportedSingleItem(currentPage)) {
                return
            }
            val cardLink = DetectedLink(
                id = media.id,
                url = media.streamUrl,
                title = media.title.ifBlank { media.streamUrl },
                pageUrl = media.pageUrl,
                linkType = DetectedLink.LinkType.ANCHOR,
                thumbnailUrl = media.thumbnailUrl,
                durationSeconds = media.durationSeconds
            )
            _detectedLinksFlow.update { current ->
                val existingIndex = current.indexOfFirst { it.url == cardLink.url }
                if (existingIndex >= 0) {
                    val existing = current[existingIndex]
                    if ((existing.thumbnailUrl.isNullOrBlank() && !cardLink.thumbnailUrl.isNullOrBlank()) ||
                        (com.mediasaver.app.browser.detection.PageContextClassifier.isUrlLikeTitle(existing.title) &&
                                !com.mediasaver.app.browser.detection.PageContextClassifier.isUrlLikeTitle(cardLink.title))
                    ) {
                        current.toMutableList().apply { set(existingIndex, cardLink) }
                    } else {
                        current
                    }
                } else {
                    (current + cardLink).takeLast(200)
                }
            }
            val siteName = runCatching { java.net.URI(media.pageUrl).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
            val needsResolvedTitle = MediaMetadataRules.cleanTitle(media.title) == null ||
                MediaMetadataRules.isFallbackTitle(media.title, siteName)
            if ((needsResolvedTitle || MediaMetadataRules.validThumbnail(media.thumbnailUrl) == null) && pageMediaResolver != null) {
                val headers = if (isIncognito) null else extractWebViewCookies(media.streamUrl)
                pageMediaResolver?.resolveCandidate(
                    streamUrl = media.streamUrl,
                    pageUrl = media.pageUrl,
                    isProtected = media.isProtected,
                    headers = headers,
                    fallbackThumbnailUrl = media.thumbnailUrl,
                    fallbackTitle = MediaMetadataRules.cleanTitle(media.title)
                        ?.takeUnless { MediaMetadataRules.isFallbackTitle(it, siteName) }
                )
            }
            return
        }
        // Route the detected candidate through ResultRepository for extraction.
        // If pageMediaResolver is null (DB unavailable), log the candidate â€” never drop silently.
        if (pageMediaResolver == null) {
            Log.w("WebViewEngineImpl", "pageMediaResolver is null â€” cannot resolve candidate: ${media.streamUrl}")
            return
        }
        scanDiagnostics.submittedToResolver.incrementAndGet()
        val resolvedHeaders = when {
            media.headers.isNotEmpty() -> media.headers
            isIncognito || media.pageUrl.isBlank() -> null
            else -> extractWebViewCookies(media.pageUrl)
        }
        pageMediaResolver.resolveCandidate(
            streamUrl = media.streamUrl,
            pageUrl = media.pageUrl,
            isProtected = media.isProtected,
            headers = resolvedHeaders,
            quality = media.format,
            fallbackThumbnailUrl = media.thumbnailUrl,
            fallbackTitle = media.title.takeIf { it.isNotBlank() }
        )
    }

    override fun resolvePage(headers: Map<String, String>?) {
        val currentUrl = navigationState.value.currentUrl
        if (!currentUrl.isBlank()) {
            resolvePageForUrl(currentUrl, headers)
        }
    }

    private fun resolvePageForUrl(url: String, headers: Map<String, String>?) {
        val pageType = com.mediasaver.app.browser.detection.PageContextClassifier.classify(url)
        if (pageType != com.mediasaver.app.browser.detection.PageContextClassifier.PageType.LISTING) {
            // If caller didn't provide headers, extract from WebView (unless incognito)
            val resolvedHeaders = headers ?: if (isIncognito) null else extractWebViewCookies(url)
            pageMediaResolver?.resolvePage(url, resolvedHeaders)
        }
    }

    override fun extractLinks() {
        webView.post {
            webView.evaluateJavascript(LinkDetector.SCRIPT, null)
        }
    }

    override fun stopScan() {
        scanCoordinator.stop(isNavigation = false)
        pageMediaResolver?.cancel()
    }

    override fun rescan() {
        val currentUrl = navigationState.value.currentUrl
        Log.d("WebViewEngineImpl", "rescan currentUrl=$currentUrl")
        if (currentUrl.isNotBlank() && !BrowserStartPage.isStartPageUrl(currentUrl)) {
            clearMedia()
            _detectedLinksFlow.value = emptyList()
            pageMediaResolver?.clearResolvedResults()
            scanCoordinator.startScan(currentUrl)
            webView.post {
                webView.evaluateJavascript(MediaDetector.SCRIPT) { res ->
                    Log.d("WebViewEngineImpl", "rescan eval result=$res")
                }
                webView.evaluateJavascript(com.mediasaver.app.browser.detection.PlayerConfigParser.SCRIPT, null)
                webView.evaluateJavascript(LinkDetector.SCRIPT, null)
            }
            resolvePage()
        }
    }

    override fun destroy() {
        scanCoordinator.destroy()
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
     * The "X-Page-Url" key is internal â€” YTDLPUtil uses it to scope cookies to the correct domain.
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

    override fun getThumbnailRequestHeaders(imageUrl: String, pageUrl: String): Map<String, String> {
        val headers = mutableMapOf("Referer" to pageUrl, "User-Agent" to webView.settings.userAgentString)
        if (!isIncognito) {
            CookieManager.getInstance().getCookie(imageUrl)?.takeIf { it.isNotBlank() }?.let { headers["Cookie"] = it }
        }
        return headers
    }

    private fun isTrustedWebMessage(sourceOrigin: Uri, isMainFrame: Boolean): Boolean {
        if (!isMainFrame) return false
        val current = navigationState.value.currentUrl
        if (BrowserStartPage.isStartPageUrl(current)) {
            return BrowserStartPage.isStartPageOrigin(sourceOrigin.toString())
        }
        val page = runCatching { Uri.parse(current) }.getOrNull() ?: return false
        return page.scheme.equals(sourceOrigin.scheme, true) &&
            page.host.equals(sourceOrigin.host, true) && page.port == sourceOrigin.port
    }

    /** Install origin-checked WebMessage bridges, with a narrow legacy fallback for old providers. */
    private fun installWebMessageBridges() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            // addJavascriptInterface is callable from every frame and cannot prove its origin.
            // Leave detection unavailable on old providers; start-page navigation uses its URL fallback.
            return
        }
        val anyOrigin = setOf("*")
        WebViewCompat.addWebMessageListener(webView, "AndroidMediaDetector", anyOrigin) { _, message, origin, mainFrame, _ ->
            if (isTrustedWebMessage(origin, mainFrame)) mediaDetector.onMediaBatch(message.data.orEmpty())
        }
        WebViewCompat.addWebMessageListener(webView, "AndroidPlayerConfigDetector", anyOrigin) { _, message, origin, mainFrame, _ ->
            if (isTrustedWebMessage(origin, mainFrame)) mediaDetector.onPlayerConfigBatch(message.data.orEmpty())
        }
        WebViewCompat.addWebMessageListener(webView, "AndroidLinkDetector", anyOrigin) { _, message, origin, mainFrame, _ ->
            if (isTrustedWebMessage(origin, mainFrame)) linkDetector.onLinkBatch(message.data.orEmpty())
        }
        WebViewCompat.addWebMessageListener(webView, "AndroidBridge", setOf(BrowserStartPage.START_PAGE_ORIGIN)) { _, message, origin, mainFrame, _ ->
            if (!mainFrame || !BrowserStartPage.isStartPageOrigin(origin.toString()) ||
                !BrowserStartPage.isStartPageUrl(navigationState.value.currentUrl)) return@addWebMessageListener
            val input = runCatching { org.json.JSONObject(message.data.orEmpty()).optString("input") }.getOrNull().orEmpty()
            if (input.isNotBlank()) webView.post { webView.loadUrl(BrowserStartPage.resolveSearchOrUrl(input)) }
        }
    }

    companion object {
        /** @deprecated Use [IncognitoProfileUtil] instead. */
        @Deprecated(
            "Use IncognitoProfileUtil instead",
            replaceWith = ReplaceWith(
                "IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX",
                "com.mediasaver.app.browser.engine.IncognitoProfileUtil"
            )
        )
        const val INCOGNITO_PROFILE_PREFIX = "ytdlnis_private_"

        /** @deprecated Use [IncognitoProfileUtil.generateIncognitoProfileName] instead. */
        @Deprecated(
            "Use IncognitoProfileUtil instead",
            replaceWith = ReplaceWith(
                "IncognitoProfileUtil.generateIncognitoProfileName()",
                "com.mediasaver.app.browser.engine.IncognitoProfileUtil"
            )
        )
        @JvmStatic
        fun generateIncognitoProfileName(): String = IncognitoProfileUtil.generateIncognitoProfileName()

        /** @deprecated Use [IncognitoProfileUtil.isIncognitoProfile] instead. */
        @Deprecated(
            "Use IncognitoProfileUtil instead",
            replaceWith = ReplaceWith(
                "IncognitoProfileUtil.isIncognitoProfile(name)",
                "com.mediasaver.app.browser.engine.IncognitoProfileUtil"
            )
        )
        @JvmStatic
        fun isIncognitoProfile(name: String): Boolean = IncognitoProfileUtil.isIncognitoProfile(name)
    }
}

