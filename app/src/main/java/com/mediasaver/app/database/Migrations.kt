package com.mediasaver.app.database

import android.annotation.SuppressLint
import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mediasaver.app.database.models.Format
import com.google.gson.Gson


object Migrations {

    @SuppressLint("Range")
    val migrationList = arrayOf(
        //Moving from one file path to multiple file paths of a history item
        Migration(13, 14){database ->
            database.query("SELECT * FROM history").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                    val path = cursor.getString(cursor.getColumnIndexOrThrow("downloadPath"))
                    database.execSQL("UPDATE history SET downloadPath = ? WHERE id = ?", arrayOf(Gson().toJson(listOf(path)), id))
                }
            }

            database.execSQL("CREATE TABLE IF NOT EXISTS `observeSources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `url` TEXT NOT NULL, `downloadItemTemplate` TEXT NOT NULL, `status` TEXT NOT NULL, `everyNr` INTEGER NOT NULL, `everyCategory` TEXT NOT NULL, `everyWeekDay` TEXT NOT NULL, `everyMonthDay` INTEGER NOT NULL, `everyTime` INTEGER NOT NULL, `startsTime` INTEGER NOT NULL, `startsMonth` TEXT NOT NULL, `endsDate` INTEGER NOT NULL DEFAULT 0, `endsAfterCount` INTEGER NOT NULL DEFAULT 0, `runCount` INTEGER NOT NULL DEFAULT 0, `retryMissingDownloads` INTEGER NOT NULL, `alreadyProcessedLinks` TEXT NOT NULL)")
        },

//        Migration(17, 18 ){ database ->
//            database.execSQL("ALTER TABLE `sources` ADD COLUMN `syncWithSource` INTEGER NOT NULL DEFAULT 0")
//        }

        //add filesizes to history
        Migration(20, 21) { database ->
            database.query("SELECT * FROM history").use { cursor ->
                while (cursor.moveToNext()) {
                    kotlin.runCatching {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                        val format = cursor.getString(cursor.getColumnIndexOrThrow("format"))
                        val parsed = Gson().fromJson(format, Format::class.java)
                        database.execSQL("UPDATE history SET filesize = ? WHERE id = ?", arrayOf(parsed.filesize, id))
                    }
                }
            }
        },

        //add preferred command template and url regexes
        Migration(21, 22) { database ->
            // Add the `preferredCommandTemplate` column as INTEGER (since SQLite does not support BOOLEAN)
            database.execSQL("ALTER TABLE commandTemplates ADD COLUMN preferredCommandTemplate INTEGER NOT NULL DEFAULT 0")

            // Add `urlRegex` as a JSON string (since lists are not supported in SQLite)
            database.execSQL("ALTER TABLE commandTemplates ADD COLUMN urlRegex TEXT NOT NULL DEFAULT '[]'")
        },

        //add available subtitles list in result and download item
        Migration(22, 23) { database ->
            //add available subtitles for result item
            database.execSQL("ALTER TABLE results ADD COLUMN availableSubtitles TEXT NOT NULL DEFAULT '[]'")

            //add available subtitles for download item
            database.execSQL("ALTER TABLE downloads ADD COLUMN availableSubtitles TEXT NOT NULL DEFAULT '[]'")
        },

        //add row number to download item, use to set autonumber metadata
        Migration(23, 24) { database ->
            //add available subtitles for download item
            database.execSQL("ALTER TABLE downloads ADD COLUMN rowNumber INTEGER NOT NULL DEFAULT 0")
        },

        //add enabled to cookies
        Migration(24, 25) { database ->
            database.execSQL("ALTER TABLE cookies ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
        },

        //add description to cookies
        Migration(25, 26) { database ->
            database.execSQL("ALTER TABLE cookies ADD COLUMN description TEXT NOT NULL DEFAULT ''")
        },
        Migration(30, 31) { database ->
            database.execSQL("ALTER TABLE downloads ADD COLUMN downloadedBytes INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE downloads ADD COLUMN totalBytes INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE downloads ADD COLUMN bytesPerSecond INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE downloads ADD COLUMN etaSeconds INTEGER NOT NULL DEFAULT -1")
            database.execSQL("ALTER TABLE downloads ADD COLUMN errorMessage TEXT NOT NULL DEFAULT ''")
        }
    )

    @DeleteTable.Entries(
        DeleteTable(
            tableName = "observeSources"
        )
    )
    class resetObserveSources : AutoMigrationSpec {
        @Override
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            // Invoked once auto migration is done
        }
    }


}
