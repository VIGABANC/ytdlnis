package com.mediasaver.app.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mediasaver.app.database.dao.CommandTemplateDao
import com.mediasaver.app.database.dao.CookieDao
import com.mediasaver.app.database.dao.DownloadDao
import com.mediasaver.app.database.dao.HistoryDao
import com.mediasaver.app.database.dao.LogDao
import com.mediasaver.app.database.dao.ObserveSourcesDao
import com.mediasaver.app.database.dao.ResultDao
import com.mediasaver.app.database.dao.SearchHistoryDao
import com.mediasaver.app.database.dao.TerminalDao
import com.mediasaver.app.database.models.CommandTemplate
import com.mediasaver.app.database.models.CookieItem
import com.mediasaver.app.database.models.DownloadItem
import com.mediasaver.app.database.models.HistoryItem
import com.mediasaver.app.database.models.LogItem
import com.mediasaver.app.database.models.ResultItem
import com.mediasaver.app.database.models.SearchHistoryItem
import com.mediasaver.app.database.models.TemplateShortcut
import com.mediasaver.app.database.models.TerminalItem
import com.mediasaver.app.database.models.observeSources.ObserveSourcesItem
import java.io.File

@TypeConverters(Converters::class)
@Database(
    entities = [
        ResultItem::class,
        HistoryItem::class,
        DownloadItem::class,
        CommandTemplate::class,
        SearchHistoryItem::class,
        TemplateShortcut::class,
        CookieItem::class,
        LogItem::class,
        TerminalItem::class,
        ObserveSourcesItem::class
   ],
    version = 30,
    autoMigrations = [
        AutoMigration (from = 1, to = 2),
        AutoMigration (from = 2, to = 3),
        AutoMigration (from = 3, to = 4),
        AutoMigration (from = 4, to = 5),
        AutoMigration (from = 5, to = 6),
        AutoMigration (from = 6, to = 7),
        AutoMigration (from = 7, to = 8),
        AutoMigration (from = 8, to = 9),
        AutoMigration (from = 9, to = 10),
        AutoMigration (from = 10, to = 11),
        AutoMigration (from = 11, to = 12),
        AutoMigration (from = 12, to = 13),
        // AutoMigration (from = 13, to = 14) MANUALLY HANDLED
        AutoMigration (from = 14, to = 15),
        AutoMigration (from = 15, to = 16, spec = Migrations.resetObserveSources::class),
        AutoMigration (from = 16, to = 17),
        AutoMigration (from = 17, to = 18),
        AutoMigration (from = 18, to = 19),
        AutoMigration (from = 19, to = 20),
        //AutoMigration (from = 20, to = 21) MANUALLY HANDLED
        //AutoMigration(from = 21, to = 22) MANUALLY HANDLED
        //AutoMigration(from = 22, to = 23) MANUALLY HANDLED
        //AutoMigration(from = 23, to = 24) MANUALLY HANDLED
        //AutoMigration(from = 24, to = 25) MANUALLY HANDLED
        //AutoMigration(from = 25, to = 26) MANUALLY HANDLED
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 27, to = 28),
        AutoMigration(from = 28, to = 29),
        AutoMigration(from = 29, to = 30)
    ]
)
abstract class DBManager : RoomDatabase(){
    abstract val resultDao : ResultDao
    abstract val historyDao : HistoryDao
    abstract val downloadDao : DownloadDao
    abstract val commandTemplateDao : CommandTemplateDao
    abstract val searchHistoryDao: SearchHistoryDao
    abstract val cookieDao: CookieDao
    abstract val logDao: LogDao
    abstract val terminalDao: TerminalDao
    abstract val observeSourcesDao: ObserveSourcesDao

    enum class SORTING{
        DESC, ASC
    }

    companion object {
        //prevents multiple instances of db getting created at the same time
        @Volatile
        private var instance : DBManager? = null
        //if its not null return it, otherwise create db
        fun getInstance(context: Context) : DBManager {
            return instance ?: synchronized(this){
                ensureLegacyDatabaseMigrated(context)
                val dbInstance = Room.databaseBuilder(
                    context.applicationContext,
                    DBManager::class.java,
                    "MediaSaverDatabase"
                )
                    .addTypeConverter(Converters())
                    .addMigrations(*Migrations.migrationList)
                    .enableMultiInstanceInvalidation()
                    .build()
                instance = dbInstance
                dbInstance
            }
        }

        internal fun ensureLegacyDatabaseMigrated(context: Context) {
            val legacy = context.getDatabasePath("YTDLnisDatabase")
            val current = context.getDatabasePath("MediaSaverDatabase")
            if (!legacy.exists() || current.exists()) return

            check(current.parentFile?.let { it.isDirectory || it.mkdirs() } == true) {
                "Cannot create database directory"
            }
            // The destination main file is the completion marker. Publish it last so an
            // interrupted copy is retried rather than opening a partial database.
            listOf("-wal", "-shm").forEach { suffix ->
                val src = File("${legacy.path}$suffix")
                val dst = File("${current.path}$suffix")
                if (src.exists()) src.copyTo(dst, overwrite = true)
                else check(!dst.exists() || dst.delete()) { "Cannot remove stale database sidecar" }
            }
            val temporary = File("${current.path}.migration")
            legacy.inputStream().use { input ->
                temporary.outputStream().use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            check(temporary.renameTo(current)) { "Cannot publish migrated database" }
            // Retain the original database for recovery.
        }

    }

}
