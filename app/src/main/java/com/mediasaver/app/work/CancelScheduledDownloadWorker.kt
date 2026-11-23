package com.mediasaver.app.work

import android.annotation.SuppressLint
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediasaver.app.core.RuntimeManager
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.repository.DownloadRepository

class CancelScheduledDownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {
    @SuppressLint("RestrictedApi")
    override suspend fun doWork(): Result {
        if (isStopped) return Result.success()
        val dbManager = DBManager.Companion.getInstance(context)
        val dao = dbManager.downloadDao

        val runningDownloads = dao.getActiveDownloadsList()
        WorkManager.Companion.getInstance(context).cancelAllWorkByTag("download")
        runningDownloads.forEach {
            RuntimeManager.getInstance().destroyProcessById(it.id.toString())
            it.status = DownloadRepository.Status.Queued.toString()
            dao.update(it)
        }
        return Result.success()
    }
}