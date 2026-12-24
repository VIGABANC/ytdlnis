package com.mediasaver.app.browser.model

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Stable identity for a media page or source URL; identifiers stay in the query. */
object CanonicalMediaUrl {
    private val trackingName = Regex("^(utm_.+|fbclid|gclid|dclid|gclsrc|msclkid|twclid|igshid|mc_cid|mc_eid|feature|si|ttl|hash)$", RegexOption.IGNORE_CASE)

    fun of(raw: String): String {
        val uri = runCatching { URI(raw.trim()).normalize() }.getOrNull() ?: return raw.trim()
        val scheme = uri.scheme?.lowercase() ?: return raw.trim()
        val host = uri.host?.lowercase() ?: return raw.trim()
        val query = uri.rawQuery
            ?.split('&')
            ?.filter(String::isNotBlank)
            ?.map { pair ->
                val rawName = pair.substringBefore('=')
                val rawValue = pair.substringAfter('=', "")
                val name = decode(rawName)
                Triple(name, decode(rawValue), pair.contains('='))
            }
            ?.filterNot { trackingName.matches(it.first) }
            ?.sortedWith(compareBy<Triple<String, String, Boolean>> { it.first }.thenBy { it.second })
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("&") { (name, value, hasEquals) ->
                encode(name) + if (hasEquals) "=${encode(value)}" else ""
            }
        val port = when {
            scheme == "https" && uri.port == 443 -> -1
            scheme == "http" && uri.port == 80 -> -1
            else -> uri.port
        }
        return runCatching {
            URI(scheme, uri.userInfo, host, port, uri.path.ifBlank { "/" }, query, null).toASCIIString()
        }.getOrElse { raw.trim() }
    }

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }.getOrDefault(value)

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
        .replace("+", "%20")
}
