package com.mediasaver.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.content.ContextWrapper
import com.mediasaver.app.database.DBManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @Test
    fun failedSidecarCopyDoesNotPublishMainDatabase() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(target.cacheDir, "database-migration-failure-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(target) {
            override fun getDatabasePath(name: String): File = File(testDir, name)
        }
        try {
            context.getDatabasePath("YTDLnisDatabase").writeText("legacy-db")
            File(testDir, "YTDLnisDatabase-wal").writeText("legacy-wal")
            File(testDir, "MediaSaverDatabase-wal").apply {
                mkdir()
                File(this, "blocker").writeText("x")
            }
            try {
                DBManager.ensureLegacyDatabaseMigrated(context)
                fail("Expected the sidecar copy to fail")
            } catch (_: java.io.IOException) {
                assertFalse(context.getDatabasePath("MediaSaverDatabase").exists())
                assertTrue(context.getDatabasePath("YTDLnisDatabase").exists())
            }
        } finally {
            testDir.deleteRecursively()
        }
    }

    @Test
    fun legacyDatabaseIsCopiedToMediaSaverDatabaseWhilePreservingOriginal() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(target.cacheDir, "database-migration-test-${System.nanoTime()}").apply { mkdirs() }
        val context = object : ContextWrapper(target) {
            override fun getDatabasePath(name: String): File = File(testDir, name)
        }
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
            testDir.delete()
        }
    }
}
