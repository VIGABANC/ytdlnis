package com.mediasaver.app.browser.resolve

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class DirectMediaProbeTest {
    private lateinit var server: MockWebServer
    private lateinit var probe: DirectMediaProbe

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        probe = DirectMediaProbe(OkHttpClient(), allowedUrl = { true }, allowPrivateAddresses = true)
    }

    @After fun tearDown() = server.shutdown()

    private fun url() = server.url("/video.mp4").toString()

    @Test fun headReturnsSizeWithoutBodyTransfer() {
        server.enqueue(MockResponse().setResponseCode(200)
            .setHeader("Content-Type", "video/mp4").setHeader("Content-Length", "345"))
        assertEquals(345L, probe.probe(url())?.byteSize)
        assertEquals("HEAD", server.takeRequest().method)
        assertEquals(1, server.requestCount)
    }

    @Test fun unsupportedHeadFallsBackToRangedGetAndUsesTotal() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Type", "video/mp4")
            .setHeader("Content-Range", "bytes 0-0/98765").setBody("x"))
        assertEquals(98765L, probe.probe(url())?.byteSize)
        assertEquals("HEAD", server.takeRequest().method)
        assertEquals("bytes=0-0", server.takeRequest().getHeader("Range"))
    }

    @Test fun missingOrInvalidLengthReturnsUnknownSize() {
        server.enqueue(MockResponse().setHeader("Content-Type", "video/mp4").setHeader("Content-Length", "oops"))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Type", "video/mp4")
            .setHeader("Content-Range", "bytes 0-0/*").setBody("x"))
        assertNull(probe.probe(url())?.byteSize)
    }

    @Test fun relativeRedirectIsFollowed() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/final.mp4"))
        server.enqueue(MockResponse().setHeader("Content-Type", "video/mp4")
            .setHeader("Content-Length", "12"))
        assertEquals(12L, probe.probe(url())?.byteSize)
        server.takeRequest()
        assertEquals("/final.mp4", server.takeRequest().path)
    }

    @Test fun htmlBodyIsRejected() {
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html")
            .setHeader("Content-Length", "500"))
        assertNull(probe.probe(url()))
        assertEquals(1, server.requestCount)
    }

    @Test fun interruptedTransferDoesNotPresentFile() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_START))
        assertNull(probe.probe(url()))
    }

    @Test fun forbiddenRedirectIsRejectedBeforeRequest() {
        val restricted = DirectMediaProbe(OkHttpClient(), allowedUrl = { it == url() }, allowPrivateAddresses = true)
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/private.mp4"))
        assertNull(restricted.probe(url()))
        assertEquals(1, server.requestCount)
    }
}
