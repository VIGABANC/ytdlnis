package com.mediasaver.app.browser

import com.mediasaver.app.browser.model.CanonicalMediaUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class CanonicalMediaUrlTest {
    @Test
    fun `removes tracking parameters but retains media identifiers`() {
        assertEquals(
            "https://example.test/watch?id=abc&v=xyz",
            CanonicalMediaUrl.of("HTTPS://Example.Test/watch?utm_source=feed&v=xyz&id=abc&fbclid=click#player")
        )
    }

    @Test
    fun `canonical keys make parameter order and host case irrelevant`() {
        assertEquals(
            CanonicalMediaUrl.of("https://example.test/watch?v=xyz&id=abc"),
            CanonicalMediaUrl.of("https://EXAMPLE.test/watch?id=abc&v=xyz")
        )
    }
}
