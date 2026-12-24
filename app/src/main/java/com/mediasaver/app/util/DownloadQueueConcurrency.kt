package com.mediasaver.app.util

import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

object DownloadQueueConcurrency {
    const val PREFERENCE_KEY = "concurrent_downloads"
    const val DEFAULT_LIMIT = 3
    const val MAX_LIMIT = 5

    fun coerceConfiguredLimit(value: Int?): Int = (value ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)

    fun observe(preferences: SharedPreferences): Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == PREFERENCE_KEY) {
                trySend(coerceConfiguredLimit(prefs.getInt(PREFERENCE_KEY, DEFAULT_LIMIT)))
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(coerceConfiguredLimit(preferences.getInt(PREFERENCE_KEY, DEFAULT_LIMIT)))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}
