package com.mediasaver.app.browser.engine

/**
 * Pure-Kotlin utilities for incognito profile name management.
 * This is the single source of truth for private profile naming.
 * Separated from [WebViewEngineImpl] so that unit tests can exercise
 * the profile-name logic without requiring an Android context.
 */
object IncognitoProfileUtil {

    /** Canonical prefix for new private profiles. */
    const val INCOGNITO_PROFILE_PREFIX = "ytdlnis_private_"

    /** Legacy prefix used in earlier builds; kept for backward-compatible cleanup. */
    const val LEGACY_INCOGNITO_PROFILE_PREFIX = "MediaSaver_private_"

    /** Generate a unique per-session private profile name. */
    fun generateIncognitoProfileName(): String {
        return "${INCOGNITO_PROFILE_PREFIX}${java.util.UUID.randomUUID()}"
    }

    /**
     * Returns `true` if the given profile name belongs to a private browsing session.
     * Matches both the canonical prefix and the legacy prefix for backward compatibility.
     * The prefix alone (with nothing after it) is not considered a valid private profile.
     */
    fun isIncognitoProfile(name: String): Boolean {
        return (name.startsWith(INCOGNITO_PROFILE_PREFIX) && name.length > INCOGNITO_PROFILE_PREFIX.length) ||
                (name.startsWith(LEGACY_INCOGNITO_PROFILE_PREFIX) && name.length > LEGACY_INCOGNITO_PROFILE_PREFIX.length)
    }
}
