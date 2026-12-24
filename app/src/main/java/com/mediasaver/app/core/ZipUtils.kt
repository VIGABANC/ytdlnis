package com.mediasaver.app.core

import android.system.Os
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.io.IOUtils
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

object ZipUtils {
    fun unzip(sourceFile: File?, targetDirectory: File) {
        requireNotNull(sourceFile) { "ZIP source is required" }
        targetDirectory.mkdirs()
        val targetRoot = targetDirectory.canonicalFile
        ZipFile(sourceFile).use { zipFile ->
            val entries = zipFile.entries
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val entryDestination = File(targetDirectory, entry.name)
                // prevent zipSlip
                if (!entryDestination.canonicalPath.startsWith(targetRoot.path + File.separator)) {
                    throw IllegalAccessException("Entry is outside of the target dir: " + entry.name)
                }
                if (entry.isDirectory) {
                    entryDestination.mkdirs()
                } else if (entry.isUnixSymlink) {
                    zipFile.getInputStream(entry).use { `in` ->
                        val symlink = IOUtils.toString(`in`, StandardCharsets.UTF_8)
                        val parent = entryDestination.parentFile
                            ?: throw IllegalAccessException("Symlink entry has no parent: ${entry.name}")
                        val linkTarget = File(parent, symlink).canonicalFile
                        if (!linkTarget.path.startsWith(targetRoot.path + File.separator) && linkTarget != targetRoot) {
                            throw IllegalAccessException("Symlink target is outside of the target dir: $symlink")
                        }
                        parent.mkdirs()
                        Os.symlink(symlink, entryDestination.absolutePath)
                    }
                } else {
                    entryDestination.parentFile?.mkdirs()
                    zipFile.getInputStream(entry).use { `in` ->
                        FileOutputStream(entryDestination).use { out ->
                            IOUtils.copy(
                                `in`,
                                out
                            )
                        }
                    }
                }
            }
        }
    }

    fun unzip(inputStream: InputStream?, targetDirectory: File) {
        val stream = requireNotNull(inputStream) { "ZIP input stream is required" }
        targetDirectory.mkdirs()
        val targetRoot = targetDirectory.canonicalFile
        ZipArchiveInputStream(BufferedInputStream(stream)).use { zis ->
            while (true) {
                val entry = zis.nextZipEntry ?: break
                val entryDestination = File(targetDirectory, entry.name)
                // prevent zipSlip
                if (!entryDestination.canonicalPath.startsWith(targetRoot.path + File.separator)) {
                    throw IllegalAccessException("Entry is outside of the target dir: " + entry.name)
                }
                if (entry.isDirectory) {
                    entryDestination.mkdirs()
                } else {
                    val parent = entryDestination.parentFile
                        ?: throw IllegalAccessException("ZIP entry has no parent: ${entry.name}")
                    parent.mkdirs()
                    FileOutputStream(entryDestination).use { out -> IOUtils.copy(zis, out) }
                }
            }
        }
    }
}
