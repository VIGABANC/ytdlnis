package com.mediasaver.app.database.viewmodel

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.preference.PreferenceManager
import androidx.room.withTransaction
import androidx.work.WorkManager
import com.mediasaver.app.App
import com.mediasaver.app.BuildConfig
import com.mediasaver.app.core.packages.RuntimePackageTrust
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.models.RestoreAppDataItem
import com.mediasaver.app.database.models.SearchSettingsItem
import com.mediasaver.app.database.repository.CommandTemplateRepository
import com.mediasaver.app.database.repository.CookieRepository
import com.mediasaver.app.database.repository.DownloadRepository
import com.mediasaver.app.database.repository.HistoryRepository
import com.mediasaver.app.database.repository.ObserveSourcesRepository
import com.mediasaver.app.database.repository.ResultRepository
import com.mediasaver.app.database.repository.SearchHistoryRepository
import com.mediasaver.app.ui.more.settings.SettingsRegistry
import com.mediasaver.app.util.BackupSettingsUtil
import com.mediasaver.app.util.FileUtil
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Calendar


class SettingsViewModel(private val application: Application) : AndroidViewModel(application) {
    private val workManager : WorkManager = WorkManager.getInstance(application)
    private val preferences : SharedPreferences = PreferenceManager.getDefaultSharedPreferences(application)

    private val historyRepository : HistoryRepository
    private val resultRepository : ResultRepository
    private val downloadRepository : DownloadRepository
    private val cookieRepository : CookieRepository
    private val commandTemplateRepository : CommandTemplateRepository
    private val searchHistoryRepository : SearchHistoryRepository
    private val observeSourcesRepository : ObserveSourcesRepository

    private val _settingsFlow = MutableStateFlow<List<SearchSettingsItem>>(emptyList())
    val settingsFlow: StateFlow<Pair<List<SearchSettingsItem>, String>>
    private val _searchQuery = MutableStateFlow("")

    init {
        val dbManager = DBManager.getInstance(application)
        historyRepository = HistoryRepository(dbManager.historyDao)
        resultRepository = ResultRepository(dbManager.resultDao, dbManager.commandTemplateDao, application)
        downloadRepository = DownloadRepository(dbManager.downloadDao)
        cookieRepository = CookieRepository(dbManager.cookieDao, application)
        commandTemplateRepository = CommandTemplateRepository(dbManager.commandTemplateDao)
        searchHistoryRepository = SearchHistoryRepository(dbManager.searchHistoryDao)
        observeSourcesRepository = ObserveSourcesRepository(dbManager.observeSourcesDao)

        settingsFlow = combine(_settingsFlow, _searchQuery) { items, query ->
            if (query.isBlank()) {
                Pair(emptyList(), "")
            } else {
                Pair(items, query)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Pair(emptyList(), ""))
    }

    fun indexSearchSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            val indexedItems = SettingsRegistry.indexAll(App.instance)
            _settingsFlow.emit(indexedItems)
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    suspend fun backup(items: List<String> = listOf()) : Result<String> {
        var list = items
        if (list.isEmpty()) {
            list = listOf(
                "settings",
                "searchResults",
                "downloads",
                "queued",
                "scheduled",
                "cancelled",
                "errored",
                "saved",
                "cookies",
                "templates",
                "shortcuts",
                "searchHistory",
                "observeSources"
            )
        }

        val json = JsonObject()
        json.addProperty("app", "MediaSaver_backup")
        list.forEach {
            runCatching {
                when(it){
                    "settings" -> json.add("settings", BackupSettingsUtil.backupSettings(preferences))
                    "searchResults" -> json.add("searchResults", BackupSettingsUtil.backupSearchResults(resultRepository))
                    "downloads" -> json.add("downloads", BackupSettingsUtil.backupHistory(historyRepository))
                    "queued" -> json.add("queued", BackupSettingsUtil.backupQueuedDownloads(downloadRepository))
                    "scheduled" -> json.add("scheduled", BackupSettingsUtil.backupScheduledDownloads(downloadRepository))
                    "cancelled" -> json.add("cancelled", BackupSettingsUtil.backupCancelledDownloads(downloadRepository))
                    "errored" -> json.add("errored", BackupSettingsUtil.backupErroredDownloads(downloadRepository))
                    "saved" -> json.add("saved", BackupSettingsUtil.backupSavedDownloads(downloadRepository))
                    "cookies" -> json.add("cookies", BackupSettingsUtil.backupCookies(cookieRepository))
                    "templates" -> json.add("templates", BackupSettingsUtil.backupCommandTemplates(commandTemplateRepository))
                    "shortcuts" -> json.add("shortcuts", BackupSettingsUtil.backupShortcuts(commandTemplateRepository))
                    "searchHistory" -> json.add("search_history", BackupSettingsUtil.backupSearchHistory(searchHistoryRepository))
                    "observeSources" -> json.add("observe_sources", BackupSettingsUtil.backupObserveSources(observeSourcesRepository))
                }
            }.onFailure {err ->
                return Result.failure(err)
            }
        }

        val currentTime = Calendar.getInstance()
        val fileName = "MediaSaver_Backup_${BuildConfig.VERSION_NAME}_${currentTime.get(
            Calendar.YEAR)}-${currentTime.get(Calendar.MONTH) + 1}-${currentTime.get(
            Calendar.DAY_OF_MONTH)}_${currentTime.get(Calendar.HOUR)}-${currentTime.get(Calendar.MINUTE)}-${currentTime.get(Calendar.SECOND)}.json"

        // write to cache first, then let FileUtil move it. It knows how to reach SD cards, USB drives and other providers
        val tempDir = File(application.cacheDir, "backups/${System.currentTimeMillis()}")
        return withContext(Dispatchers.IO) {
            try {
                tempDir.mkdirs()
                File(tempDir, fileName).writeText(GsonBuilder().setPrettyPrinting().create().toJson(json))

                val destination = preferences.getString("backup_path", "").orEmpty().ifBlank { FileUtil.getBackupPath(application) }
                val movedFiles = FileUtil.moveFile(tempDir, application, destination, false) { }
                val path = movedFiles.firstOrNull()
                    ?: throw IOException("Couldn't save the backup to ${FileUtil.formatPath(destination)}")

                // for folders granted through the system picker, return a uri the file can actually be opened with
                val savedUri = if (destination.startsWith("content://")) {
                    runCatching { DocumentFile.fromTreeUri(application, destination.toUri())?.findFile(fileName)?.uri?.toString() }.getOrNull()
                } else null
                Result.success(savedUri ?: path)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    suspend fun restoreData(data: RestoreAppDataItem, context: Context, resetData: Boolean = false) : Boolean {
        return try {
            // Validate preferences before the database transaction can change any rows.
            data.settings?.filterNot { RuntimePackageTrust.isTrustPreferenceKey(it.key) }?.forEach {
                if (it.type == "Int") it.value.toInt()
                if (it.type == "Boolean") require(it.value == "true" || it.value == "false")
            }
            withContext(Dispatchers.IO) {
                DBManager.getInstance(application).withTransaction {
                data.searchResults?.let {
                    if (resetData) resultRepository.deleteAll()
                    it.forEach { item -> resultRepository.insert(item) }
                }
                data.downloads?.let {
                    if (resetData) historyRepository.deleteAll(false)
                    it.forEach { item -> historyRepository.insert(item) }
                }
                data.queued?.let {
                    if (resetData) downloadRepository.deleteQueued()
                    it.forEach { item -> downloadRepository.insert(item) }
                }
                data.scheduled?.let {
                    if (resetData) downloadRepository.deleteScheduled()
                    it.forEach { item -> downloadRepository.insert(item) }
                }
                data.cancelled?.let {
                    if (resetData) downloadRepository.deleteCancelled()
                    it.forEach { item -> downloadRepository.insert(item) }
                }
                data.errored?.let {
                    if (resetData) downloadRepository.deleteErrored()
                    it.forEach { item -> downloadRepository.insert(item) }
                }
                data.saved?.let {
                    if (resetData) downloadRepository.deleteSaved()
                    it.forEach { item -> downloadRepository.insert(item) }
                }
                data.cookies?.let {
                    if (resetData) cookieRepository.deleteAll()
                    it.forEach { item -> cookieRepository.insert(item) }
                }
                data.templates?.let {
                    if (resetData) commandTemplateRepository.deleteAll()
                    it.forEach { item -> commandTemplateRepository.insert(item) }
                }
                data.shortcuts?.let {
                    if (resetData) commandTemplateRepository.deleteAllShortcuts()
                    it.forEach { item -> commandTemplateRepository.insertShortcut(item) }
                }
                data.searchHistory?.let {
                    if (resetData) searchHistoryRepository.deleteAll()
                    it.forEach { item -> searchHistoryRepository.insert(item.query) }
                }
                data.observeSources?.let {
                    if (resetData) observeSourcesRepository.deleteAll()
                    it.forEach { item -> observeSourcesRepository.insert(item) }
                }
                }
            }
            data.settings?.let { settings ->
                val editor = PreferenceManager.getDefaultSharedPreferences(context).edit()
                settings.filterNot { RuntimePackageTrust.isTrustPreferenceKey(it.key) }.forEach { item ->
                    when (item.type) {
                        "String" -> editor.putString(item.key, item.value)
                        "Boolean" -> editor.putBoolean(item.key, item.value.toBoolean())
                        "Int" -> editor.putInt(item.key, item.value.toInt())
                        "HashSet" -> editor.putStringSet(item.key, item.value.removeSurrounding("[", "]")
                            .split(",").map(String::trim).filter(String::isNotEmpty).toSet())
                    }
                }
                check(editor.commit()) { "Could not restore settings" }
            }
            if (data.cookies != null) cookieRepository.updateCookieFile()
            if (!data.queued.isNullOrEmpty()) downloadRepository.startDownloadWorker(listOf(), application).getOrThrow()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

}
