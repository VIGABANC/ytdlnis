package com.mediasaver.app

import com.mediasaver.app.core.ZipUtils
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipUtilsTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `input stream unzip rejects zip slip entry`() {
        val archive = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("../outside.txt"))
                zip.write("must not escape".toByteArray())
                zip.closeEntry()
            }
        }
        val target = temporaryFolder.newFolder("runtime")

        var rejected = false
        try {
            ZipUtils.unzip(ByteArrayInputStream(archive.toByteArray()), target)
        } catch (_: IllegalAccessException) {
            rejected = true
        }

        assertTrue("path traversal archive must be rejected", rejected)
        assertFalse(File(temporaryFolder.root, "outside.txt").exists())
    }
}
