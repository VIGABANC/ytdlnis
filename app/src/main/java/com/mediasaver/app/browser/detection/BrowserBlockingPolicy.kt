package com.mediasaver.app.browser.detection

import com.mediasaver.app.browser.resolve.ExtractorSupportRegistry
import java.net.URI
import java.util.Locale

/**
 * Engine-independent browser blocking, frame-origin, popup, and redirect policy.
 *
 * Designed with zero Android WebView dependencies so the exact same rules carry over
 * unchanged to the parallel GeckoView engine track.
 *
 * ## Documented Rules & Allowed Exceptions
 * 1. **Advertising & tracking**: delegates to [AdvertisingBlocklist.isAdvertisingResource].
 * 2. **Fake download links**: blocks executable/installer extensions (`.apk`, `.exe`, `.msi`,
 *    `.dmg`, `.deb`, `.bat`, `.sh`, `.scr`, `.pif`, `.vbs`).
 * 3. **Frame-origin check**: rejects media candidates originating from cross-origin iframes
 *    **unless** the iframe shares the main page's registrable domain OR is an embed URL matched
 *    by [ExtractorSupportRegistry.isSupportedUrl] (e.g. embedded YouTube/Vimeo players).
 * 4. **Popups (`onCreateWindow`)**: blocks all popups where `isUserGesture == false`, as well as
 *    any popup targeting an advertising or executable URL.
 * 5. **Redirects (`shouldOverrideUrlLoading`)**: blocks non-gesture (`hasGesture == false`)
 *    cross-registrable-domain navigations **except** to documented login, OAuth, and consent
 *    domains ([allowedAuthAndConsentHosts] / [allowedAuthSubdomainPrefixes]). User-initiated
 *    navigations (`hasGesture == true`) to non-ad, non-executable URLs are never blocked.
 */
object BrowserBlockingPolicy {

    val blockedExecutableExtensions: Set<String> = setOf(
        ".apk", ".exe", ".msi", ".dmg", ".deb", ".bat", ".sh", ".scr", ".pif", ".vbs"
    )

    /**
     * Documented login, OAuth, and consent hosts permitted during non-gesture redirects
     * (e.g., YouTube consent redirect `consent.youtube.com`, Google Sign-In `accounts.google.com`).
     */
    val allowedAuthAndConsentHosts: Set<String> = setOf(
        "accounts.google.com",
        "consent.google.com",
        "consent.youtube.com",
        "myaccount.google.com",
        "login.live.com",
        "login.microsoftonline.com",
        "appleid.apple.com",
        "github.com",
        "oauth.vk.com"
    )

    /**
     * Subdomain prefixes for site-owned or federated login/consent flows.
     */
    val allowedAuthSubdomainPrefixes: List<String> = listOf(
        "accounts.",
        "login.",
        "auth.",
        "oauth.",
        "sso.",
        "consent."
    )

    private val multiLabelTlds: Set<String> = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        "com.br", "com.mx", "com.tr", "com.cn",
        "co.in", "co.kr", "co.za", "co.nz"
    )

    fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            URI(url.trim()).host?.lowercase(Locale.US)?.trimEnd('.')
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun registrableDomain(host: String?): String? {
        if (host.isNullOrBlank()) return null
        val clean = host.lowercase(Locale.US).trimEnd('.')
        val parts = clean.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return clean
        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (lastTwo in multiLabelTlds && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun isSameRegistrableDomain(urlA: String?, urlB: String?): Boolean {
        val regA = registrableDomain(extractHost(urlA)) ?: return false
        val regB = registrableDomain(extractHost(urlB)) ?: return false
        return regA == regB
    }

    fun isAllowedAuthOrConsentHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.US)
        if (lower in allowedAuthAndConsentHosts) return true
        return allowedAuthSubdomainPrefixes.any { lower.startsWith(it) }
    }

    fun isBlockedExecutableUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val path = runCatching { URI(url.trim()).path?.lowercase(Locale.US) }.getOrNull()
            ?: url.trim().lowercase(Locale.US).substringBefore('?').substringBefore('#')
        return blockedExecutableExtensions.any { ext -> path.endsWith(ext) }
    }

    /**
     * Checks whether a candidate discovered from [frameOriginUrl] is allowed for [mainPageUrl].
     * Cross-origin iframes are rejected unless they share the main page's registrable domain
     * or match a supported extractor embed URL.
     */
    fun isAllowedCandidateFrame(frameOriginUrl: String?, mainPageUrl: String?): Boolean {
        if (frameOriginUrl.isNullOrBlank() || mainPageUrl.isNullOrBlank()) return true
        if (isSameRegistrableDomain(frameOriginUrl, mainPageUrl)) return true
        return ExtractorSupportRegistry.isSupportedUrl(frameOriginUrl)
    }

    /**
     * Returns true if a popup (`onCreateWindow`) should be blocked.
     */
    fun shouldBlockPopup(targetUrl: String?, isUserGesture: Boolean): Boolean {
        if (!isUserGesture) return true
        if (!targetUrl.isNullOrBlank()) {
            if (AdvertisingBlocklist.isAdvertisingResource(targetUrl)) return true
            if (isBlockedExecutableUrl(targetUrl)) return true
        }
        return false
    }

    /**
     * Returns true if a top-level or subframe navigation should be blocked.
     * Never blocks user-initiated navigations to non-ad, non-executable URLs.
     */
    fun shouldBlockNavigation(
        targetUrl: String,
        currentPageUrl: String?,
        hasUserGesture: Boolean
    ): Boolean {
        if (targetUrl.isBlank()) return false
        if (targetUrl.startsWith("mediastart://", ignoreCase = true)) return false
        if (AdvertisingBlocklist.isAdvertisingResource(targetUrl)) return true
        if (isBlockedExecutableUrl(targetUrl)) return true

        if (!hasUserGesture && !currentPageUrl.isNullOrBlank() &&
            (currentPageUrl.startsWith("http://", ignoreCase = true) ||
                currentPageUrl.startsWith("https://", ignoreCase = true))
        ) {
            val targetHost = extractHost(targetUrl) ?: return false
            val currentHost = extractHost(currentPageUrl) ?: return false
            if (registrableDomain(targetHost) != registrableDomain(currentHost) &&
                !isAllowedAuthOrConsentHost(targetHost)
            ) {
                return true
            }
        }
        return false
    }
}

