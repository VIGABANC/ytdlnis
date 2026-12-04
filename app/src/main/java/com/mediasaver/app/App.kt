package com.mediasaver.app

import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import androidx.preference.PreferenceManager
import com.mediasaver.app.browser.engine.IncognitoProfileUtil
import com.mediasaver.app.core.RuntimeManager
import com.mediasaver.app.core.models.ExecuteException
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.repository.ObserveSourcesRepository
import com.mediasaver.app.services.BgUtilsPoTokenGeneratorService
import com.mediasaver.app.util.ApkInstallUtil
import com.mediasaver.app.util.BgUtilsPoTokenGeneratorUtil
import com.mediasaver.app.util.Extensions.hasReachedEnd
import com.mediasaver.app.util.NotificationUtil
import com.mediasaver.app.util.ObserveAlarmScheduler
import com.mediasaver.app.util.ThemeUtil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class App : Application() {

    override fun onCreate() {
        super.onCreate()
        cleanupStalePrivateProfile()
        instance = this

        val sharedPreferences =  PreferenceManager.getDefaultSharedPreferences(this@App)
        setDefaultValues()
        ThemeUtil.init(this)

        val processName = getProcessNameImpl()
        if (processName.endsWith(":incognito_process") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix("incognito_store")
            return
        }

        // Pre-initialize WebView on background thread for faster browser startup
        startUpWebViewEarly()

        applicationScope = CoroutineScope(SupervisorJob())
        applicationScope.launch((Dispatchers.IO)) {
            try {
                createNotificationChannels()
                initLibraries()

                val appVer = sharedPreferences.getString("version", "")!!
                if(appVer.isEmpty() || appVer != BuildConfig.VERSION_NAME){
                    sharedPreferences.edit(commit = true){
                        putString("version", BuildConfig.VERSION_NAME)
                    }
                }

                val db = DBManager.getInstance(this@App)
                val scheduler = ObserveAlarmScheduler(this@App)
                db.observeSourcesDao.getAllSources()
                    .filter { it.status == ObserveSourcesRepository.SourceStatus.ACTIVE && !it.hasReachedEnd() }
                    .forEach { scheduler.schedule(it) }         // idempotent: FLAG_UPDATE_CURRENT updates in place

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@App, e.message, Toast.LENGTH_SHORT).show()
                }
                e.printStackTrace()
            }
        }
    }
    @Throws(ExecuteException::class)
    private fun initLibraries() {
        RuntimeManager.getInstance().init(this)
    }

    private fun setDefaultValues(){
        val SPL = 1
        val sp = PreferenceManager.getDefaultSharedPreferences(this)
        if (sp.getInt("spl", 0) != SPL) {
            PreferenceManager.setDefaultValues(this, R.xml.root_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.downloading_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.general_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.processing_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.folders_preference, true)
            PreferenceManager.setDefaultValues(this, R.xml.updating_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.ytdlp_update_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.app_update_preferences, true)
            PreferenceManager.setDefaultValues(this, R.xml.advanced_preferences, true)
            sp.edit().putInt("spl", SPL).apply()
        }

    }

    private fun createNotificationChannels() {
        val notificationUtil = NotificationUtil(this)
        notificationUtil.createNotificationChannel()
    }

    private fun getProcessNameImpl() : String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            packageName
        }
    }

    private fun cleanupStalePrivateProfile() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            return
        }
        if (!runCatching {
            val profileStore = ProfileStore.getInstance()
            val profiles = profileStore.getAllProfileNames()
            val staleProfiles = profiles.filter { IncognitoProfileUtil.isIncognitoProfile(it) }
            if (staleProfiles.isNotEmpty()) {
                for (profileName in staleProfiles) {
                    profileStore.deleteProfile(profileName)
                    Log.d(TAG, "Cold-start cleanup: deleted stale private profile $profileName")
                }
            }
            true
        }.getOrDefault(false)) {
            Log.w(TAG, "Cold-start cleanup failed, disabling private browsing")
            privateBrowsingDisabled = true
        }
    }

    /**
     * Pre-initialize WebView on a background thread for faster browser startup.
     * Disabled: WebViewCompat.startUpWebView() API not available in current AndroidX WebKit version.
     */
    private fun startUpWebViewEarly() {
        webViewStartupReady = true
    }

    companion object {
        private const val TAG = "App"
        private lateinit var applicationScope: CoroutineScope
        lateinit var instance: App
        var privateBrowsingDisabled = false
        var webViewStartupReady = false  // Tracks if WebView pre-initialization is complete
    }
}
