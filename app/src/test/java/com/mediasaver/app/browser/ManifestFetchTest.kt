package com.mediasaver.app.browser

import com.mediasaver.app.browser.detection.ManifestParser
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManifestFetchTest {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()

    @Test fun rejectsRedirectWithoutFollowingIt() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/private.m3u8"))
            assertNull(ManifestParser.fetchWithClient(server.url("/master.m3u8").toString(), emptyMap(), client).first)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun rejectsOversizedManifest() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setBody("x".repeat(1024 * 1024 + 1)))
            assertNull(ManifestParser.fetchWithClient(server.url("/master.m3u8").toString(), emptyMap(), client).first)
        }
    }
}
