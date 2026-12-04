package com.mediasaver.app.browser.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserAddressBarStateTest {

    @Test
    fun `viewing tracks page start finish and history URLs`() {
        val state = BrowserAddressBarState()

        state.onPageStarted("https://example.org/")
        assertEquals("https://example.org/", state.text)

        state.onPageFinished("https://example.org/")
        assertEquals("https://example.org/", state.text)

        state.onHistoryUrlChanged("https://example.org/#section")
        assertEquals("https://example.org/#section", state.text)
        assertEquals(BrowserAddressBarState.Mode.VIEWING, state.mode)
    }

    @Test
    fun `editing preserves typed text and shows latest pending URL on exit`() {
        val state = BrowserAddressBarState("https://page-a.example/")
        state.startEditing()
        state.updateTypedText("draft text")

        state.onPageStarted("https://page-b.example/")
        state.onPageFinished("https://page-b.example/")
        state.onHistoryUrlChanged("https://page-b.example/#latest")

        assertEquals(BrowserAddressBarState.Mode.EDITING, state.mode)
        assertEquals("draft text", state.text)

        state.endEditing()

        assertEquals(BrowserAddressBarState.Mode.VIEWING, state.mode)
        assertEquals("https://page-b.example/#latest", state.text)
    }

    @Test
    fun `editing without page updates restores the current URL`() {
        val state = BrowserAddressBarState("https://page-a.example/")
        state.startEditing()
        state.updateTypedText("unfinished input")

        state.endEditing()

        assertEquals(BrowserAddressBarState.Mode.VIEWING, state.mode)
        assertEquals("https://page-a.example/", state.text)
    }

    @Test
    fun `submitting ignores finish and history updates until navigation starts`() {
        val state = BrowserAddressBarState("https://page-a.example/")
        state.startEditing()
        state.updateTypedText("https://page-b.example/")

        assertEquals("https://page-b.example/", state.submit("https://page-b.example/"))
        assertEquals(BrowserAddressBarState.Mode.SUBMITTING, state.mode)

        state.onPageFinished("https://page-a.example/")
        state.onHistoryUrlChanged("https://page-a.example/#old")

        assertEquals("https://page-b.example/", state.text)
        assertEquals(BrowserAddressBarState.Mode.SUBMITTING, state.mode)

        state.onPageStarted("https://page-b.example/redirected")

        assertEquals(BrowserAddressBarState.Mode.VIEWING, state.mode)
        assertEquals("https://page-b.example/redirected", state.text)
    }

    @Test
    fun `blank submission leaves the field in editing mode`() {
        val state = BrowserAddressBarState("https://page-a.example/")
        state.startEditing()

        assertNull(state.submit("  "))

        assertEquals(BrowserAddressBarState.Mode.EDITING, state.mode)
    }

    @Test
    fun `UI-G-08 RTL query and URL submission preserve state cleanly`() {
        val state = BrowserAddressBarState("")
        state.startEditing()
        val submitted = state.submit("بحث فيديو")
        assertEquals("بحث فيديو", submitted)
        assertEquals(BrowserAddressBarState.Mode.SUBMITTING, state.mode)

        val url = "https://www.pornhub.com/view_video.php?viewkey=ph123"
        state.onPageStarted(url)
        assertEquals(BrowserAddressBarState.Mode.VIEWING, state.mode)
        assertEquals(url, state.text)
    }
}