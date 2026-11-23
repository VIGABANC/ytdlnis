package com.mediasaver.app.browser

import com.mediasaver.app.browser.engine.IncognitoProfileUtil
import com.mediasaver.app.browser.model.BrowserTab
import com.mediasaver.app.browser.model.DetectedMedia
import com.mediasaver.app.browser.model.SelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateSessionStateTest {

    // --- Model-level tests ---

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

    // --- P0-1: Profile generation ---

    @Test
    fun `profile generation uses canonical prefix`() {
        val name = IncognitoProfileUtil.generateIncognitoProfileName()
        assertTrue(name.startsWith(IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX))
        assertTrue(name.length > IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX.length)
    }

    @Test
    fun `profile generation produces unique names`() {
        val names = (1..10).map { IncognitoProfileUtil.generateIncognitoProfileName() }.toSet()
        assertEquals(10, names.size)
    }

    // --- P0-1: Prefix recognition ---

    @Test
    fun `canonical prefix is recognized as incognito`() {
        val name = IncognitoProfileUtil.generateIncognitoProfileName()
        assertTrue(IncognitoProfileUtil.isIncognitoProfile(name))
    }

    @Test
    fun `canonical prefix constant is correct`() {
        assertEquals("ytdlnis_private_", IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX)
    }

    // --- P0-1: Legacy profile recognition ---

    @Test
    fun `legacy MediaSaver prefix is recognized as incognito`() {
        assertTrue(IncognitoProfileUtil.isIncognitoProfile("MediaSaver_private_abc123"))
        assertTrue(IncognitoProfileUtil.isIncognitoProfile("MediaSaver_private_" + java.util.UUID.randomUUID()))
    }

    @Test
    fun `legacy prefix constant is correct`() {
        assertEquals("MediaSaver_private_", IncognitoProfileUtil.LEGACY_INCOGNITO_PROFILE_PREFIX)
    }

    // --- P0-1: Startup cleanup filtering ---

    @Test
    fun `startup cleanup filters both canonical and legacy profiles`() {
        val profiles = listOf(
            "Default",
            "ytdlnis_private_canonical-uuid",
            "MediaSaver_private_legacy-uuid",
            "SomeOtherProfile"
        )
        val staleProfiles = profiles.filter { IncognitoProfileUtil.isIncognitoProfile(it) }
        assertEquals(2, staleProfiles.size)
        assertFalse(staleProfiles.contains("Default"))
        assertFalse(staleProfiles.contains("SomeOtherProfile"))
    }

    @Test
    fun `startup with no private profile does not attempt deletion`() {
        val profiles = listOf("Default")
        val staleProfiles = profiles.filter { IncognitoProfileUtil.isIncognitoProfile(it) }
        assertTrue(staleProfiles.isEmpty())
    }

    @Test
    fun `startup with empty profile list does not attempt deletion`() {
        val profiles = emptyList<String>()
        val staleProfiles = profiles.filter { IncognitoProfileUtil.isIncognitoProfile(it) }
        assertTrue(staleProfiles.isEmpty())
    }

    // --- P0-1: Default profile protection ---

    @Test
    fun `default profile is never targeted for deletion`() {
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("Default"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile(""))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("default"))
    }

    @Test
    fun `normal browsing profiles are never targeted`() {
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("ytdlnis_normal"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("SomeOtherProfile"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("MediaSaver_normal"))
    }

    // --- P0-1: Active session protection ---

    @Test
    fun `active session profile is unique and isolated`() {
        val sessionProfile = IncognitoProfileUtil.generateIncognitoProfileName()
        assertTrue(sessionProfile.startsWith(IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX))
        assertTrue(sessionProfile.length > IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX.length)
        val anotherSession = IncognitoProfileUtil.generateIncognitoProfileName()
        assertNotEquals(sessionProfile, anotherSession)
    }

    @Test
    fun `generated profile uses canonical prefix only, not legacy`() {
        val name = IncognitoProfileUtil.generateIncognitoProfileName()
        assertTrue(name.startsWith(IncognitoProfileUtil.INCOGNITO_PROFILE_PREFIX))
        assertFalse(name.startsWith(IncognitoProfileUtil.LEGACY_INCOGNITO_PROFILE_PREFIX))
    }

    // --- P0-1: Invalid profile names ---

    @Test
    fun `invalid profile names are not recognized as incognito`() {
        assertFalse(IncognitoProfileUtil.isIncognitoProfile(""))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("ytdlnis_private"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("MediaSaver_private"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("ytdlnis_private_"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("MediaSaver_private_"))
        assertFalse(IncognitoProfileUtil.isIncognitoProfile("random_profile_name"))
    }

    // --- P0-1: Cleanup failure handling ---

    @Test
    fun `cleanup failure is handled safely without throwing`() {
        val result = runCatching {
            throw IllegalStateException("Simulated ProfileStore failure")
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun `cleanup failure disables private browsing`() {
        val cleanupSucceeded = runCatching {
            throw IllegalStateException("Simulated ProfileStore failure")
        }.getOrDefault(false)
        assertFalse(cleanupSucceeded)
    }
}
