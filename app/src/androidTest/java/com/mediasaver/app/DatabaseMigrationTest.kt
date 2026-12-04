package com.mediasaver.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mediasaver.app.database.DBManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @Test
    fun legacyDatabaseIsCopiedToMediaSaverDatabaseWhilePreservingOriginal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacy = context.getDatabasePath("YTDLnisDatabase")
        val current = context.getDatabasePath("MediaSaverDatabase")

        listOf("", "-wal", "-shm").forEach { suffix ->
            File("${legacy.path}$suffix").delete()
            File("${current.path}$suffix").delete()
        }

        try {
            legacy.parentFile?.mkdirs()
            legacy.writeText("legacy-db")
            File("${legacy.path}-wal").writeText("legacy-wal")
            File("${legacy.path}-shm").writeText("legacy-shm")

            DBManager.ensureLegacyDatabaseMigrated(context)

            assertTrue("MediaSaverDatabase should exist", current.exists())
            assertEquals("legacy-db", current.readText())
            assertTrue("MediaSaverDatabase-wal should exist", File("${current.path}-wal").exists())
            assertTrue("MediaSaverDatabase-shm should exist", File("${current.path}-shm").exists())
            assertTrue("Legacy YTDLnisDatabase should still exist", legacy.exists())
        } finally {
            listOf("", "-wal", "-shm").forEach { suffix ->
                File("${legacy.path}$suffix").delete()
                File("${current.path}$suffix").delete()
            }
        }
    }
}
