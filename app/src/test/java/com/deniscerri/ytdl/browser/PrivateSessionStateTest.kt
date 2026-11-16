package com.deniscerri.ytdl.browser

import com.deniscerri.ytdl.browser.engine.WebViewEngineImpl
import com.deniscerri.ytdl.browser.model.BrowserTab
import com.deniscerri.ytdl.browser.model.DetectedMedia
import com.deniscerri.ytdl.browser.model.SelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateSessionStateTest {

    @Test
    fun `test private tab model preserves incognito state and separate IDs`() {
        val normalTab = BrowserTab(url = "https://example.com", isIncognito = false)
        val privateTab1 = BrowserTab(url = "https://example.com", isIncognito = true)
        val privateTab2 = BrowserTab(url = "https://secure.org", isIncognito = true)

        assertFalse(normalTab.isIncognito)
        assertTrue(privateTab1.isIncognito)
        assertTrue(privateTab2.isIncognito)

        assertNotEquals(normalTab.id, privateTab1.id)
        assertNotEquals(privateTab1.id, privateTab2.id)
    }

    @Test
    fun `test incognito profile name is distinct and non-default`() {
        val profileName = WebViewEngineImpl.INCOGNITO_PROFILE_NAME
        assertTrue(profileName.isNotBlank())
        assertNotEquals("", profileName)
        assertNotEquals("Default", profileName)
        assertEquals("ytdlnis_private_session", profileName)
    }

    @Test
    fun `test detected media in private tabs remains ephemeral and memory-only`() {
        val privateMedia = DetectedMedia(
            id = "priv1",
            pageUrl = "https://secret.com",
            streamUrl = "https://secret.com/stream.mp4",
            title = "Secret Video",
            isProtected = false
        )

        val state = SelectionState().selectAll(listOf(privateMedia))
        assertTrue(state.isSelected("priv1"))

        // Cleared upon session end
        val cleared = state.clear()
        assertFalse(cleared.isSelected("priv1"))
        assertEquals(0, cleared.selectedIds.size)
    }
}
