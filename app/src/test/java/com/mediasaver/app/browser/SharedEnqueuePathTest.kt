package com.mediasaver.app.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Proof that Browser and Home share ONE enqueue path.
 *
 * Contract:
 *  - Nothing under browser/ may call DownloadViewModel.queueDownloads() directly.
 *  - Browser UI routes through the same dialogs Home uses
 *    (DownloadBottomSheetDialog / DownloadMultipleBottomSheetDialog), which are the
 *    only browser-adjacent callers of the shared queueDownloads().
 *  - queueDownloads() itself lives in DownloadViewModel and is the single entry
 *    point that persists items and schedules DownloadWorker.
 *
 * The test scans real sources so a future duplicate path fails CI.
 */
class SharedEnqueuePathTest {

    private fun repoFile(vararg segments: String): File {
        // Walk up from the test working directory (module dir or repo root)
        // until the path resolves — covers both `gradlew` layouts.
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            val candidate = segments.fold(dir) { acc, s -> File(acc, s) }
            if (candidate.exists()) return candidate
            dir = dir.parentFile
        }
        return File(segments.joinToString(File.separator)).also {
            check(it.exists()) { "Source file not found: ${segments.joinToString("/")}" }
        }
    }

    private fun readSource(vararg segments: String): String =
        repoFile(*segments).readText()

    @Test
    fun `browser sources never call queueDownloads directly`() {
        val browserDir = repoFile("app", "src", "main", "java", "com", "mediasaver", "app", "browser")
        // Match real call sites (`x.queueDownloads(`) so doc comments mentioning
        // the function name do not count as violations.
        val callPattern = Regex("""\.queueDownloads\s*\(""")
        val offenders = browserDir.walkTopDown()
            .filter { it.extension == "kt" }
            .filter { callPattern.containsMatchIn(it.readText()) }
            .map { it.name }
            .toList()
        assertTrue(
            "Browser code must enqueue via the shared Home dialogs, not queueDownloads(): $offenders",
            offenders.isEmpty()
        )
    }

    @Test
    fun `browser routes through the shared download dialogs`() {
        val fragment = readSource(
            "app", "src", "main", "java", "com", "mediasaver", "app",
            "browser", "ui", "BrowserFragment.kt"
        )
        // Bubble tap and overflow menu both funnel into openDetectedMediaSheet(),
        // which opens either DownloadBottomSheetDialog (single) or
        // DetectedMediaBottomSheetDialog (multi → shared multiple sheet).
        assertTrue(fragment.contains("openDetectedMediaSheet()"))
        assertTrue(fragment.contains("R.id.downloadBottomSheetDialog"))
        assertTrue(fragment.contains("DetectedMediaBottomSheetDialog"))
    }

    @Test
    fun `detected media sheet routes through shared dialogs not the queue`() {
        val sheet = readSource(
            "app", "src", "main", "java", "com", "mediasaver", "app",
            "browser", "ui", "DetectedMediaBottomSheetDialog.kt"
        )
        assertTrue(sheet.contains("R.id.downloadBottomSheetDialog"))
        assertTrue(sheet.contains("action_browserFragment_to_downloadMultipleBottomSheetDialog2"))
        assertFalse(Regex("""\.queueDownloads\s*\(""").containsMatchIn(sheet))
    }

    @Test
    fun `shared dialogs are the queueDownloads callers`() {
        val single = readSource(
            "app", "src", "main", "java", "com", "mediasaver", "app",
            "ui", "downloadcard", "DownloadBottomSheetDialog.kt"
        )
        assertTrue(single.contains("downloadViewModel.queueDownloads("))
    }

    @Test
    fun `queueDownloads is defined once in DownloadViewModel`() {
        val vm = readSource(
            "app", "src", "main", "java", "com", "mediasaver", "app",
            "database", "viewmodel", "DownloadViewModel.kt"
        )
        val definitions = Regex("""fun\s+queueDownloads\s*\(""").findAll(vm).count()
        assertTrue("Expected exactly one queueDownloads definition, found $definitions", definitions == 1)
    }
}
