package com.mediasaver.app.browser.engine

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import com.mediasaver.app.App
import com.mediasaver.app.browser.model.BrowserTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BrowserTabManager(private val context: Context) {

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val engineMap = mutableMapOf<String, BrowserEngine>()

    // Session profile name for the current private browsing session
    private var currentIncognitoProfileName: String? = null

    // PROVISIONAL: Pending owner decision in ENGINE_DECISION_RECORD.md regarding fallback behavior on devices lacking MULTI_PROFILE support
    fun canCreatePrivateTab(): Boolean {
        if (App.privateBrowsingDisabled) {
            return false
        }
        return runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)
    }

    fun getActiveEngine(): BrowserEngine? {
        val id = _activeTabId.value ?: return null
        return engineMap[id]
    }

    fun getEngine(tabId: String): BrowserEngine? = engineMap[tabId]

    fun createTab(url: String = "mediastart://newtab", isIncognito: Boolean = false): BrowserTab {
        if (isIncognito && !canCreatePrivateTab()) {
            throw UnsupportedOperationException("Private browsing is not supported on this device because MULTI_PROFILE is unavailable.")
        }

        // Enforce maximum tab limit (20 tabs) to prevent OOM
        if (_tabs.value.size >= 20) {
            closeTab(_tabs.value.first().id)
        }

        val tab = BrowserTab(
            url = url,
            isIncognito = isIncognito
        )

        // Generate a session profile name when the first private tab is created
        val profileName: String? = if (isIncognito) {
            currentIncognitoProfileName ?: IncognitoProfileUtil.generateIncognitoProfileName().also {
                currentIncognitoProfileName = it
            }
        } else {
            null
        }

        val engine = WebViewEngineImpl(context, isIncognito = isIncognito, incognitoProfileName = profileName)
        engineMap[tab.id] = engine

        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        engine.loadUrl(url)
        return tab
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val closedTab = _tabs.value.find { it.id == tabId }
        val engine = engineMap.remove(tabId)
        engine?.destroy()

        _tabs.update { current ->
            current.filter { it.id != tabId }
        }

        if (_activeTabId.value == tabId) {
            _activeTabId.value = _tabs.value.lastOrNull()?.id
        }

        // If the closed tab was private, check if any private tabs remain
        if (closedTab?.isIncognito == true) {
            val remainingPrivateTabs = _tabs.value.count { it.isIncognito }
            if (remainingPrivateTabs == 0) {
                cleanupPrivateProfile()
            }
        }
    }

    fun closeAllIncognitoTabs() {
        val incognitoTabs = _tabs.value.filter { it.isIncognito }
        incognitoTabs.forEach { closeTab(it.id) }
    }

    private fun cleanupPrivateProfile() {
        val profileName = currentIncognitoProfileName ?: return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                val profileStore = ProfileStore.getInstance()
                val deleted = profileStore.deleteProfile(profileName)
                Log.d("BrowserTabManager", "Deleted session private profile $profileName: $deleted")
            }.onFailure { e ->
                Log.w("BrowserTabManager", "Unable to delete private profile $profileName: ${e.message}")
            }
        }
        currentIncognitoProfileName = null
    }

    fun updateTabInfo(tabId: String, title: String, url: String) {
        _tabs.update { current ->
            current.map {
                if (it.id == tabId) it.copy(title = title, url = url) else it
            }
        }
    }

    /**
     * Detach the WebView for the given tab from its current parent container.
     * This is called when BrowserFragment's view is destroyed during navigation.
     * The WebView is NOT destroyed — it remains in memory for reattachment.
     */
    fun detachWebView(tabId: String) {
        val engine = engineMap[tabId] ?: return
        val view = engine.getView()
        if (view.parent != null) {
            (view.parent as? ViewGroup)?.removeView(view)
        }
    }

    /**
     * Attach the WebView for the given tab to the specified container.
     * This is called when BrowserFragment's view is recreated after navigation.
     */
    fun attachWebView(tabId: String, container: ViewGroup) {
        val engine = engineMap[tabId] ?: return
        val view = engine.getView()
        if (view.parent != null) {
            (view.parent as? ViewGroup)?.removeView(view)
        }
        container.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    fun destroy() {
        engineMap.values.forEach { it.destroy() }
        engineMap.clear()
        _tabs.value = emptyList()
        _activeTabId.value = null
        cleanupPrivateProfile()
    }
}
