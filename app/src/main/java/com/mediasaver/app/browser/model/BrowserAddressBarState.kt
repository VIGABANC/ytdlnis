package com.mediasaver.app.browser.model

class BrowserAddressBarState(initialUrl: String = "") {

    enum class Mode {
        VIEWING,
        EDITING,
        SUBMITTING
    }

    var mode: Mode = Mode.VIEWING
        private set

    var text: String = initialUrl
        private set

    private var currentUrl: String = initialUrl
    private var pendingUrl: String? = null

    fun startEditing(initialText: String = currentUrl) {
        if (mode != Mode.VIEWING) return
        mode = Mode.EDITING
        text = initialText
    }

    fun updateTypedText(value: String) {
        if (mode == Mode.EDITING) {
            text = value
        }
    }

    fun onPageStarted(url: String) {
        if (mode == Mode.EDITING) {
            pendingUrl = url
        } else {
            showUrl(url)
        }
    }

    fun onPageFinished(url: String) {
        when (mode) {
            Mode.VIEWING -> showUrl(url)
            Mode.EDITING -> pendingUrl = url
            Mode.SUBMITTING -> Unit
        }
    }

    fun onHistoryUrlChanged(url: String) {
        when (mode) {
            Mode.VIEWING -> showUrl(url)
            Mode.EDITING -> pendingUrl = url
            Mode.SUBMITTING -> Unit
        }
    }

    fun endEditing() {
        if (mode != Mode.EDITING) return
        pendingUrl?.let { currentUrl = it }
        pendingUrl = null
        text = currentUrl
        mode = Mode.VIEWING
    }

    fun submit(targetUrl: String): String? {
        if (mode != Mode.EDITING || targetUrl.isBlank()) return null
        currentUrl = pendingUrl ?: currentUrl
        pendingUrl = null
        mode = Mode.SUBMITTING
        return targetUrl
    }

    private fun showUrl(url: String) {
        currentUrl = url
        pendingUrl = null
        text = url
        mode = Mode.VIEWING
    }
}