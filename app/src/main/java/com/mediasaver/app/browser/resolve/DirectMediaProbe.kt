package com.mediasaver.app.browser.resolve

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Dns
import java.net.URI
import java.util.concurrent.TimeUnit

/** Reads file metadata without downloading the body. Call on a background thread only. */
internal class DirectMediaProbe(
    client: OkHttpClient,
    private val allowedUrl: (String) -> Boolean = ::isPublicHttpUrl,
    private val allowPrivateAddresses: Boolean = false
) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(12, TimeUnit.SECONDS)
        .dns { hostname ->
            Dns.SYSTEM.lookup(hostname).also { addresses ->
                if (!allowPrivateAddresses && addresses.any { isPrivateAddress(it) }) {
                    throw java.net.UnknownHostException("Non-public media host")
                }
            }
        }
        .build()

    data class Metadata(val url: String, val byteSize: Long?, val contentType: String?)

    fun probe(url: String, headers: Map<String, String> = emptyMap()): Metadata? {
        var current = url
        var forwardedHeaders = headers
        repeat(6) { hop ->
            if (!allowedUrl(current)) return null
            val head = request(current, "HEAD", forwardedHeaders) ?: return null
            head.use { response ->
                if (response.code in 300..399) {
                    if (hop == 5) return null
                    val next = redirect(current, response.header("Location")) ?: return null
                    if (!allowedUrl(next)) return null
                    if (!sameOrigin(current, next)) {
                        forwardedHeaders = forwardedHeaders.filterKeys {
                            !it.equals("Cookie", true) && !it.equals("Authorization", true) &&
                                !it.equals("Referer", true) && !it.equals("X-Page-Url", true)
                        }
                    }
                    current = next
                    return@repeat
                }
                if (response.isSuccessful && isMedia(response.header("Content-Type"))) {
                    val size = positiveLong(response.header("Content-Length"))
                    if (size != null) return Metadata(current, size, response.header("Content-Type"))
                } else if (response.isSuccessful && isExplicitNonMedia(response.header("Content-Type"))) {
                    return null
                }
            }

            // HEAD is unsupported or omitted usable length. Range avoids a full transfer;
            // closing the response promptly also handles servers that ignore Range.
            val ranged = request(current, "GET", forwardedHeaders) ?: return null
            ranged.use { response ->
                if (response.code in 300..399) {
                    if (hop == 5) return null
                    val next = redirect(current, response.header("Location")) ?: return null
                    if (!allowedUrl(next)) return null
                    if (!sameOrigin(current, next)) {
                        forwardedHeaders = forwardedHeaders.filterKeys {
                            !it.equals("Cookie", true) && !it.equals("Authorization", true) &&
                                !it.equals("Referer", true) && !it.equals("X-Page-Url", true)
                        }
                    }
                    current = next
                    return@repeat
                }
                if (!response.isSuccessful || !isMedia(response.header("Content-Type"))) return null
                val size = if (response.code == 206) {
                    response.header("Content-Range")?.let { RANGE.matchEntire(it.trim())?.groupValues?.get(1) }
                        ?.let(::positiveLong)
                } else positiveLong(response.header("Content-Length"))
                if (size == null && response.header("Content-Type") == null) return null
                return Metadata(current, size, response.header("Content-Type"))
            }
        }
        return null
    }

    private fun request(url: String, method: String, headers: Map<String, String>) = try {
        val builder = Request.Builder().url(url)
        headers.forEach { (key, value) ->
            if (!key.equals("Range", true) && !key.equals("Host", true)) builder.header(key, value)
        }
        if (method == "GET") builder.header("Range", "bytes=0-0")
        client.newCall(builder.method(method, null).build()).execute()
    } catch (_: java.io.IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun sameOrigin(first: String, second: String): Boolean = runCatching {
        val a = URI(first)
        val b = URI(second)
        a.scheme.equals(b.scheme, true) && a.host.equals(b.host, true) && a.port == b.port
    }.getOrDefault(false)

    private fun redirect(base: String, location: String?): String? = runCatching {
        if (location.isNullOrBlank()) null else URI(base).resolve(location).toString()
    }.getOrNull()

    private fun isMedia(type: String?): Boolean = type == null ||
        type.substringBefore(';').trim().lowercase().let {
            it.startsWith("video/") || it.startsWith("audio/") ||
                it == "application/octet-stream" || it == "binary/octet-stream"
        }

    private fun isExplicitNonMedia(type: String?): Boolean = type != null && !isMedia(type)

    private fun positiveLong(raw: String?): Long? = raw?.trim()?.toLongOrNull()?.takeIf { it > 0 }

    companion object {
        private val RANGE = Regex("bytes\\s+0-0/(\\d+)", RegexOption.IGNORE_CASE)
        fun isDirectFileUrl(url: String): Boolean = runCatching {
            URI(url).path.lowercase().let { path ->
                listOf(".mp4", ".webm", ".mkv", ".ts", ".mp3", ".m4a").any(path::endsWith)
            }
        }.getOrDefault(false)

        private fun isPublicHttpUrl(url: String): Boolean {
            if (!PageMediaResolver.isExtractableUrl(url)) return false
            val host = runCatching { URI(url).host }.getOrNull() ?: return false
            return runCatching { java.net.InetAddress.getAllByName(host).none(::isPrivateAddress) }
                .getOrDefault(false)
        }

        private fun isPrivateAddress(address: java.net.InetAddress): Boolean =
            address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress ||
                address.isAnyLocalAddress || address.isMulticastAddress ||
                (address.address.size == 16 && (address.address[0].toInt() and 0xfe) == 0xfc)
    }
}
