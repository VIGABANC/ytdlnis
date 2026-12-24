package com.mediasaver.app.util

import android.content.Context
import com.mediasaver.app.database.DBManager
import com.mediasaver.app.database.enums.DownloadType
import com.mediasaver.app.database.models.Format
import com.mediasaver.app.database.models.LogItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.system.exitProcess

class CrashListener(private val context: Context) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(p0: Thread, p1: Throwable) {
        try {
            runBlocking(Dispatchers.IO) {
                createLog(formatThrowable(p1))
            }
        } finally {
            exitProcess(0)
        }
    }

    private suspend fun createLog(message: String){
        kotlin.runCatching {
            val db = DBManager.getInstance(context)
            val dao = db.logDao
            dao.insert(LogItem(
                id = 0L,
                title = "APP CRASH",
                content = message,
                format = Format("", "", "", "", "", 0, "", "", "", "", "", ""),
                downloadType = DownloadType.command,
                downloadTime = System.currentTimeMillis()
            ))
        }
    }

    fun registerExceptionHandler(){
        Thread.setDefaultUncaughtExceptionHandler(this)
    }

    companion object {
        /** Keep the exception type, message, cause chain, and frames in crash history. */
        internal fun formatThrowable(error: Throwable): String {
            val seen = mutableSetOf<Throwable>()
            val output = StringBuilder()
            var current: Throwable? = error
            var depth = 0
            while (current != null && seen.add(current) && depth++ < 32) {
                if (depth > 1) output.append("\nCaused by:\n")
                output.append(current::class.java.name)
                    .append(": ")
                    .append(current.message ?: "<no message>")
                    .append('\n')
                current.stackTrace.forEach { frame -> output.append("\tat ").append(frame).append('\n') }
                current = current.cause
            }
            return output.toString().trimEnd()
        }
    }
}
