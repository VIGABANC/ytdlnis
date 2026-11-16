package com.deniscerri.ytdl.browser.model

data class BrowserNavigationState(
    val currentUrl: String = "",
    val title: String = "",
    val progress: Int = 100,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false
)

