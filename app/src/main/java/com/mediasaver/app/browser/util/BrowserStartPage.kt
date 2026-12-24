package com.mediasaver.app.browser.util

import android.content.Context
import android.text.TextUtils
import com.mediasaver.app.R
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Browser Start Page utility.
 *
 * Provides URL resolution (search vs direct navigation), start page detection,
 * and HTML loading from assets.
 */
object BrowserStartPage {

    /** Custom URL scheme for the internal Start Page. */
    const val START_PAGE_URL = "mediastart://newtab"

    /** Reserved WebView origin for the inline start page, separate from remote websites. */
    const val START_PAGE_ORIGIN = "https://appassets.androidplatform.net"

    /** Google search URL prefix. Append URL-encoded query after this. */
    const val GOOGLE_SEARCH_URL = "https://www.google.com/search?q="

    /**
     * Check whether the given URL is the internal Start Page.
     */
    fun isStartPageUrl(url: String): Boolean {
        return url == START_PAGE_URL
    }

    fun isStartPageNavigationUrl(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        uri.scheme.equals("mediastart", true) && uri.host.equals("navigate", true)
    }.getOrDefault(false)

    fun isStartPageOrigin(origin: String): Boolean = runCatching {
        val uri = java.net.URI(origin)
        uri.scheme == "https" && uri.host == "appassets.androidplatform.net" && uri.port == -1
    }.getOrDefault(false)

    /**
     * Load the start page HTML from assets.
     */
    fun loadHtml(context: Context): String {
        val searchPlaceholder = TextUtils.htmlEncode(context.getString(R.string.search))
        return try {
            context.assets.open("browser_start_page.html").use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                    reader.readText().replace("Search Google or enter address", searchPlaceholder)
                }
            }
        } catch (e: Exception) {
            // Fallback: simple Google search page
            """
            <!DOCTYPE html><html><head><meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>body{font-family:Arial,sans-serif;display:flex;justify-content:center;align-items:center;height:100vh;margin:0;background:#fff}
            .c{text-align:center}input{width:400px;padding:12px 16px;border:1px solid #dfe1e5;border-radius:24px;font-size:16px;outline:none}
            input:focus{box-shadow:0 2px 8px rgba(0,0,0,0.15)}
            </style></head><body><div class="c">
            <h1 style="font-size:48px;font-weight:400"><span style="color:#4285F4">G</span><span style="color:#EA4335">o</span><span style="color:#FBBC05">o</span><span style="color:#4285F4">g</span><span style="color:#34A853">l</span><span style="color:#EA4335">e</span></h1>
            <input type="text" placeholder="$searchPlaceholder" autofocus onkeydown="if(event.key==='Enter'&&this.value.trim()){var v=this.value.trim();if(window.AndroidBridge&&window.AndroidBridge.postMessage)window.AndroidBridge.postMessage(JSON.stringify({input:v}));else window.location.href='mediastart://navigate?input='+encodeURIComponent(v)}">
            </div></body></html>
            """.trimIndent()
        }
    }

    /**
     * Resolve user input to a navigation target URL.
     *
     * If the input looks like a URL (has a scheme, starts with www., or contains
     * a dot with no spaces), it is treated as a direct navigation target.
     * Otherwise, it is treated as a search query and routed to Google.
     *
     * @param input raw user input from the address bar or search field
     * @return the target URL to navigate to
     */
    fun resolveSearchOrUrl(input: String): String {
        val trimmed = input.trim()

        if (trimmed.isEmpty()) {
            return GOOGLE_SEARCH_URL
        }

        // Already has a scheme — navigate directly
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }

        // Starts with www. — treat as URL
        if (trimmed.startsWith("www.")) {
            return "https://$trimmed"
        }

        // Localhost with optional port (e.g. localhost:8080 or localhost)
        if (trimmed.equals("localhost", ignoreCase = true) ||
            trimmed.startsWith("localhost:", ignoreCase = true)) {
            return "https://$trimmed"
        }

        // Contains a dot and no spaces — check if it's a valid domain (not just a single dot or starting/ending with dot)
        if (trimmed.contains('.') && !trimmed.contains(' ') &&
            trimmed != "." && !trimmed.startsWith(".") && !trimmed.endsWith(".")) {
            return "https://$trimmed"
        }

        // Otherwise, treat as a search query
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return "$GOOGLE_SEARCH_URL$encoded"
    }
}
