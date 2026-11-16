package com.deniscerri.ytdl.browser.engine

import android.content.Context
import android.util.Log
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import com.deniscerri.ytdl.browser.model.BrowserTab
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

    // PROVISIONAL: Pending owner decision in ENGINE_DECISION_RECORD.md regarding fallback behavior on devices lacking MULTI_PROFILE support
    fun canCreatePrivateTab(): Boolean {
        return runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)
    }

    fun getActiveEngine(): BrowserEngine? {
        val id = _activeTabId.value ?: return null
        return engineMap[id]
    }

    fun getEngine(tabId: String): BrowserEngine? = engineMap[tabId]

    fun createTab(url: String = "https://duckduckgo.com", isIncognito: Boolean = false): BrowserTab {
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
        val engine = WebViewEngineImpl(context, isIncognito = isIncognito)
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
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                val profileStore = ProfileStore.getInstance()
                val deleted = profileStore.deleteProfile(WebViewEngineImpl.INCOGNITO_PROFILE_NAME)
                Log.d("BrowserTabManager", "Deleted temporary private profile: $deleted")
            }.onFailure { e ->
                Log.w("BrowserTabManager", "Unable to delete private profile: ${e.message}")
            }
        }
    }

    fun updateTabInfo(tabId: String, title: String, url: String) {
        _tabs.update { current ->
            current.map {
                if (it.id == tabId) it.copy(title = title, url = url) else it
            }
        }
    }

    fun destroy() {
        engineMap.values.forEach { it.destroy() }
        engineMap.clear()
        _tabs.value = emptyList()
        _activeTabId.value = null
        cleanupPrivateProfile()
    }
}
